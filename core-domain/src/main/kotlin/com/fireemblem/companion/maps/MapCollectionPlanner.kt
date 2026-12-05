package com.fireemblem.companion.maps

import java.util.PriorityQueue
import java.util.concurrent.CancellationException
import kotlin.math.ceil
import kotlin.math.roundToInt

data class MapCollectionTarget(
    val id: String,
    val title: String,
    val pinIds: List<String>,
)

data class MapRouteLeg(
    val mode: Mode,
    val nodes: List<Int>,
    val pixels: Double,
    val fare: Int = 0,
    val stationId: String? = null,
    val fromTitle: String? = null,
    val toTitle: String? = null,
) {
    enum class Mode { WALK, STATION }
}

data class MapCollectionStop(
    val order: Int,
    val pinId: String,
    val title: String,
    val node: Int,
    val legPixels: Double,
    val cells: Int,
    val turns: Int,
    val fare: Int,
    val coveredMaterials: List<String>,
)

data class MapPlannedItinerary(
    val chapterId: String,
    val startNode: Int,
    val startName: String,
    val pathNodes: List<Int>,
    val legs: List<MapRouteLeg>,
    val stops: List<MapCollectionStop>,
    val totalPixels: Double,
    val totalCells: Int,
    val totalTurns: Int,
    val totalHours: Double,
    val totalFare: Int,
    val missingMaterials: List<String>,
) {
    fun toMapRoute(): MapRoute = MapRoute(
        nodes = pathNodes,
        pixels = totalPixels,
        cells = totalCells.toDouble(),
        turns = totalTurns,
        hours = totalHours,
    )
}

object MapCollectionPlanner {
    private const val STATION_EDGE_EPSILON = 0.001

    private class ShortestTree(
        val distances: DoubleArray,
        val previous: IntArray,
        val trips: Array<MapStationEdge?>,
        val lengths: DoubleArray,
    )

    private data class AdjEdge(
        val to: Int,
        val weight: Double,
        val trip: MapStationEdge?,
    )

    fun planRoute(
        chapter: MapChapter,
        nodeCount: Int,
        roads: List<MapRoadRule>,
        startPoint: MapPoint,
        endPoint: MapPoint,
        access: MapAccessResult? = null,
        stationEdges: List<MapStationEdge> = emptyList(),
        fame: Int = 99,
        discoveries: Set<String> = emptySet(),
        isCancelled: () -> Boolean = { false },
    ): MapPlannedItinerary? {
        val startNode = startPoint.node ?: return null
        val endNode = endPoint.node ?: return null
        if (access != null && (startNode in access.blockedNodes || endNode in access.blockedNodes)) return null

        val adj = buildAdjacency(chapter, nodeCount, roads, access, stationEdges, fame, discoveries)
        val tree = runDijkstra(nodeCount, startNode, adj, isCancelled)
        if (!tree.distances[endNode].isFinite()) return null

        val stopNodes = listOf(StopChoice(endNode, endPoint.id, endPoint.title, emptyList()))
        return assembleItinerary(chapter, startNode, startPoint.title, stopNodes) { u ->
            if (u == startNode) tree else runDijkstra(nodeCount, u, adj, isCancelled)
        }
    }

    fun planCollection(
        chapter: MapChapter,
        nodeCount: Int,
        pointsById: Map<String, MapPoint>,
        roads: List<MapRoadRule>,
        targets: List<MapCollectionTarget>,
        startNode: Int = chapter.startNode,
        startTitle: String = chapter.title,
        access: MapAccessResult? = null,
        stationEdges: List<MapStationEdge> = emptyList(),
        fame: Int = 99,
        discoveries: Set<String> = emptySet(),
        isCancelled: () -> Boolean = { false },
    ): MapPlannedItinerary {
        require(nodeCount > 0 && startNode in 0 until nodeCount) { "起点超出路网范围" }
        require(access == null || startNode !in access.blockedNodes) { "当前起点受通行条件限制" }

        val adj = buildAdjacency(chapter, nodeCount, roads, access, stationEdges, fame, discoveries)
        val cache = mutableMapOf<Int, ShortestTree>()
        fun treeFrom(node: Int): ShortestTree = cache.getOrPut(node) { runDijkstra(nodeCount, node, adj, isCancelled) }

        val missing = mutableListOf<String>()
        var remaining = targets.mapNotNull { target ->
            val accessiblePins = target.pinIds.filter { pid ->
                val pt = pointsById[pid]
                val node = pt?.node
                node != null &&
                    (access == null || (pid !in access.blockedPins && node !in access.blockedNodes))
            }
            if (accessiblePins.isEmpty()) {
                missing.add(target.title)
                null
            } else {
                target.copy(pinIds = accessiblePins)
            }
        }

        val chosen = mutableListOf<StopChoice>()
        var cursor = startNode
        while (remaining.isNotEmpty()) {
            if (isCancelled()) throw CancellationException()
            val distances = treeFrom(cursor).distances
            var bestStop: StopChoice? = null
            var bestGain = -1
            var bestDist = Double.POSITIVE_INFINITY

            for (target in remaining) {
                for (pid in target.pinIds) {
                    val pt = pointsById[pid] ?: continue
                    val node = pt.node ?: continue
                    val dist = distances[node]
                    if (!dist.isFinite()) continue
                    val covered = remaining.filter { rem ->
                        rem.pinIds.any { cand -> pointsById[cand]?.node == node }
                    }
                    val gain = covered.size
                    if (gain > bestGain || (gain == bestGain && dist < bestDist - 1e-6)) {
                        bestGain = gain
                        bestDist = dist
                        bestStop = StopChoice(
                            node = node,
                            pinId = pid,
                            title = pt.title,
                            materials = covered.map { it.title },
                        )
                    }
                }
            }

            if (bestStop == null) {
                missing.addAll(remaining.map { it.title })
                break
            }
            chosen.add(bestStop)
            remaining = remaining.filter { target -> target.title !in bestStop.materials }
            cursor = bestStop.node
        }

        // 2-opt tour improvement (up to 60 passes)
        fun tourLength(stops: List<StopChoice>): Double {
            var total = 0.0
            var u = startNode
            for (s in stops) {
                val d = treeFrom(u).distances[s.node]
                if (!d.isFinite()) return Double.POSITIVE_INFINITY
                total += d
                u = s.node
            }
            return total
        }

        val optimized = chosen.toMutableList()
        if (optimized.size >= 2) {
            for (pass in 0 until 60) {
                if (isCancelled()) throw CancellationException()
                var improved = false
                val base = tourLength(optimized)
                outer@ for (i in 0 until optimized.size - 1) {
                    for (j in i + 1 until optimized.size) {
                        val candidate = mutableListOf<StopChoice>().apply {
                            addAll(optimized.subList(0, i))
                            addAll(optimized.subList(i, j + 1).reversed())
                            addAll(optimized.subList(j + 1, optimized.size))
                        }
                        if (tourLength(candidate) < base - 1e-6) {
                            optimized.clear()
                            optimized.addAll(candidate)
                            improved = true
                            break@outer
                        }
                    }
                }
                if (!improved) break
            }
        }

        return assembleItinerary(chapter, startNode, startTitle, optimized, missing, ::treeFrom)
    }

    private data class StopChoice(
        val node: Int,
        val pinId: String,
        val title: String,
        val materials: List<String>,
    )

    private fun buildAdjacency(
        chapter: MapChapter,
        nodeCount: Int,
        roads: List<MapRoadRule>,
        access: MapAccessResult?,
        stationEdges: List<MapStationEdge>,
        fame: Int,
        discoveries: Set<String>,
    ): Array<MutableList<AdjEdge>> {
        val adj = Array(nodeCount) { mutableListOf<AdjEdge>() }
        for ((idx, road) in roads.withIndex()) {
            require(road.from in 0 until nodeCount && road.to in 0 until nodeCount && road.distance.isFinite() && road.distance >= 0) {
                "路网存在无效边"
            }
            if (access != null) {
                if (idx in access.blockedEdgeIndices || road.from in access.blockedNodes || road.to in access.blockedNodes) continue
            } else {
                if (chapter.id != "salvation" && road.requiredFame > fame) continue
                if (road.discoveryAny.isNotEmpty() && road.discoveryAny.none { it in discoveries }) continue
            }
            adj[road.from].add(AdjEdge(road.to, road.distance, null))
            if (!road.directed) {
                adj[road.to].add(AdjEdge(road.from, road.distance, null))
            }
        }
        val activeStations = access?.usableStationEdges ?: stationEdges
        for (st in activeStations) {
            if (st.fromNode !in 0 until nodeCount || st.toNode !in 0 until nodeCount) continue
            if (access != null && (st.fromNode in access.blockedNodes || st.toNode in access.blockedNodes)) continue
            adj[st.fromNode].add(AdjEdge(st.toNode, STATION_EDGE_EPSILON, st))
        }
        return adj
    }

    private fun runDijkstra(
        nodeCount: Int,
        start: Int,
        adj: Array<MutableList<AdjEdge>>,
        isCancelled: () -> Boolean,
    ): ShortestTree {
        val dist = DoubleArray(nodeCount) { Double.POSITIVE_INFINITY }
        val prev = IntArray(nodeCount) { -1 }
        val trips = arrayOfNulls<MapStationEdge>(nodeCount)
        val lengths = DoubleArray(nodeCount)
        val queue = PriorityQueue(compareBy<Pair<Int, Double>> { it.second }.thenBy { it.first })
        dist[start] = 0.0
        queue.add(start to 0.0)
        while (queue.isNotEmpty()) {
            if (isCancelled()) throw CancellationException()
            val (u, d) = queue.remove()
            if (d != dist[u]) continue
            for (edge in adj[u]) {
                val nd = d + edge.weight
                if (nd < dist[edge.to]) {
                    dist[edge.to] = nd
                    prev[edge.to] = u
                    trips[edge.to] = edge.trip
                    lengths[edge.to] = if (edge.trip != null) 0.0 else edge.weight
                    queue.add(edge.to to nd)
                }
            }
        }
        return ShortestTree(dist, prev, trips, lengths)
    }

    private fun assembleItinerary(
        chapter: MapChapter,
        startNode: Int,
        startName: String,
        stops: List<StopChoice>,
        missing: List<String> = emptyList(),
        treeProvider: (Int) -> ShortestTree,
    ): MapPlannedItinerary {
        val cellPx = chapter.cellPixels.takeIf { it.isFinite() && it > 0 } ?: 1.0
        val cellsPerTurn = chapter.cellsPerTurn.takeIf { it.isFinite() && it > 0 } ?: 3.0
        val hoursPerTurn = chapter.hoursPerTurn.takeIf { it.isFinite() && it > 0 } ?: 6.0

        val pathNodes = mutableListOf(startNode)
        val legs = mutableListOf<MapRouteLeg>()
        val resultStops = mutableListOf<MapCollectionStop>()
        var totalPixels = 0.0
        var totalCells = 0
        var totalTurns = 0
        var totalFare = 0
        var cursor = startNode

        stops.forEachIndexed { idx, stop ->
            val tree = treeProvider(cursor)
            val segNodes = mutableListOf<Int>()
            var cur = stop.node
            while (cur >= 0) {
                segNodes.add(cur)
                if (cur == cursor) break
                cur = tree.previous[cur]
            }
            segNodes.reverse()
            if (segNodes.firstOrNull() != cursor) return@forEachIndexed

            var segPixels = 0.0
            var segFare = 0
            val walkBuffer = mutableListOf(cursor)
            for (i in 1 until segNodes.size) {
                val n = segNodes[i]
                val stepLen = tree.lengths[n]
                segPixels += stepLen
                val trip = tree.trips[n]
                if (trip != null) {
                    if (walkBuffer.size > 1) {
                        val walkPx = computeWalkPixels(walkBuffer, tree)
                        legs.add(MapRouteLeg(MapRouteLeg.Mode.WALK, walkBuffer.toList(), walkPx))
                    }
                    legs.add(
                        MapRouteLeg(
                            mode = MapRouteLeg.Mode.STATION,
                            nodes = listOf(segNodes[i - 1], n),
                            pixels = 0.0,
                            fare = trip.fare,
                            stationId = trip.stationId,
                            fromTitle = trip.fromTitle,
                            toTitle = trip.toTitle,
                        )
                    )
                    segFare += trip.fare
                    walkBuffer.clear()
                    walkBuffer.add(n)
                } else {
                    walkBuffer.add(n)
                }
            }
            if (walkBuffer.size > 1) {
                val walkPx = computeWalkPixels(walkBuffer, tree)
                legs.add(MapRouteLeg(MapRouteLeg.Mode.WALK, walkBuffer.toList(), walkPx))
            }

            if (segNodes.size > 1) {
                pathNodes.addAll(segNodes.drop(1))
            }
            val cells = if (segPixels <= 1e-6) 0 else maxOf(1, (segPixels / cellPx).roundToInt())
            val turns = if (cells == 0) 0 else ceil(cells / cellsPerTurn).toInt()
            resultStops.add(
                MapCollectionStop(
                    order = idx + 1,
                    pinId = stop.pinId,
                    title = stop.title,
                    node = stop.node,
                    legPixels = segPixels,
                    cells = cells,
                    turns = turns,
                    fare = segFare,
                    coveredMaterials = stop.materials,
                )
            )
            totalPixels += segPixels
            totalCells += cells
            totalTurns += turns
            totalFare += segFare
            cursor = stop.node
        }

        return MapPlannedItinerary(
            chapterId = chapter.id,
            startNode = startNode,
            startName = startName,
            pathNodes = pathNodes,
            legs = legs,
            stops = resultStops,
            totalPixels = totalPixels,
            totalCells = totalCells,
            totalTurns = totalTurns,
            totalHours = totalTurns * hoursPerTurn,
            totalFare = totalFare,
            missingMaterials = missing,
        )
    }

    private fun computeWalkPixels(nodes: List<Int>, tree: ShortestTree): Double {
        var total = 0.0
        for (i in 1 until nodes.size) {
            total += tree.lengths[nodes[i]]
        }
        return total
    }
}
