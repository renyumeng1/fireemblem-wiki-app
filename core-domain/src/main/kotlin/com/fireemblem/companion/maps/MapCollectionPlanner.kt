package com.fireemblem.companion.maps

import java.util.concurrent.CancellationException
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class CarriageUseMode(val label: String) {
    AUTO("自动算入马车"),
    CONFIRMED_ONLY("仅已确认班次"),
    WALK_ONLY("仅步行"),
}

data class MapPlanningOptions(
    val carriageMode: CarriageUseMode = CarriageUseMode.AUTO,
    val goldBudget: Int? = null,
    val carriageTurnsPerRide: Int = 0,
) {
    val effectiveBudgetCap: Int?
        get() = when {
            carriageMode == CarriageUseMode.WALK_ONLY -> 0
            goldBudget == null -> null
            else -> goldBudget.coerceAtLeast(0)
        }
}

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
    val advisoryNote: String? = null,
    val carriageTurns: Int = 0,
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
    val legs: List<MapRouteLeg> = emptyList(),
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
    val walkOnlyTurns: Int? = null,
    val walkOnlyCells: Int? = null,
    val carriageRideCount: Int = 0,
    val unlimitedCarriageTurns: Int? = null,
    val unlimitedCarriageFare: Int? = null,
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
    private const val EPS = 1e-6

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
        options: MapPlanningOptions = MapPlanningOptions(),
        isCancelled: () -> Boolean = { false },
    ): MapPlannedItinerary? {
        val startNode = startPoint.node ?: return null
        val endNode = endPoint.node ?: return null
        if (access != null && isPointBlockedForPlanning(startPoint.id, startNode, access, options)) return null
        if (access != null && isPointBlockedForPlanning(endPoint.id, endNode, access, options)) return null

        val activeStations = resolveStations(access, stationEdges, options)
        val engine = TransitPlannerEngine(
            chapter = chapter,
            nodeCount = nodeCount,
            roads = roads,
            access = access,
            stations = activeStations,
            fame = fame,
            discoveries = discoveries,
            carriageTurnsPerRide = options.carriageTurnsPerRide,
            isCancelled = isCancelled,
        )

        val budget = options.effectiveBudgetCap
        val bestLeg = engine.bestLeg(startNode, endNode, budget) ?: return null
        val stops = listOf(
            StopChoice(
                node = endNode,
                pinId = endPoint.id,
                title = endPoint.title,
                materials = emptyList(),
            ),
        )
        val walkCompare = if (bestLeg.fare > 0) engine.bestLeg(startNode, endNode, maxBudget = 0) else null
        val unlimitedLeg = if (budget != null && activeStations.isNotEmpty()) {
            engine.bestLeg(startNode, endNode, maxBudget = null)
        } else {
            null
        }
        return engine.assembleItinerary(
            startNode = startNode,
            startName = startPoint.title,
            stops = stops,
            chosenLegs = listOf(bestLeg),
            missing = emptyList(),
            walkOnlyTurns = walkCompare?.turns,
            walkOnlyCells = walkCompare?.walkCells,
            unlimitedTurns = unlimitedLeg?.turns,
            unlimitedFare = unlimitedLeg?.fare,
        )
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
        options: MapPlanningOptions = MapPlanningOptions(),
        isCancelled: () -> Boolean = { false },
    ): MapPlannedItinerary {
        require(nodeCount > 0 && startNode in 0 until nodeCount) { "起点超出路网范围" }
        require(access == null || startNode !in access.blockedNodes) { "当前起点受通行条件限制" }

        val activeStations = resolveStations(access, stationEdges, options)
        val engine = TransitPlannerEngine(
            chapter = chapter,
            nodeCount = nodeCount,
            roads = roads,
            access = access,
            stations = activeStations,
            fame = fame,
            discoveries = discoveries,
            carriageTurnsPerRide = options.carriageTurnsPerRide,
            isCancelled = isCancelled,
        )

        val budget = options.effectiveBudgetCap
        val missing = mutableListOf<String>()
        val filteredTargets = targets.mapNotNull { target ->
            val accessiblePins = target.pinIds.filter { pid ->
                val pt = pointsById[pid]
                val node = pt?.node
                node != null && (access == null || !isPointBlockedForPlanning(pid, node, access, options))
            }
            if (accessiblePins.isEmpty()) {
                missing.add(target.title)
                null
            } else {
                target.copy(pinIds = accessiblePins)
            }
        }

        if (filteredTargets.isEmpty()) {
            return engine.emptyItinerary(startNode, startTitle, missing)
        }

        val solution = engine.solveCollection(
            startNode = startNode,
            pointsById = pointsById,
            targets = filteredTargets,
            budget = budget,
        )
        missing.addAll(solution.missingTitles)

        val coveredTargets = filteredTargets.filter { it.title !in solution.missingTitles }
        val walkComparison = if (solution.totalFare > 0 && solution.stops.isNotEmpty() && coveredTargets.isNotEmpty()) {
            val walkSol = engine.solveCollection(
                startNode = startNode,
                pointsById = pointsById,
                targets = coveredTargets,
                budget = 0,
            )
            if (walkSol.missingTitles.isEmpty() && walkSol.stops.isNotEmpty()) walkSol else null
        } else {
            null
        }

        val unlimitedComparison = if (budget != null && activeStations.isNotEmpty() && filteredTargets.isNotEmpty()) {
            val unlimSol = engine.solveCollection(
                startNode = startNode,
                pointsById = pointsById,
                targets = filteredTargets,
                budget = null,
            )
            if (unlimSol.missingTitles.size <= solution.missingTitles.size && unlimSol.stops.isNotEmpty()) unlimSol else null
        } else {
            null
        }

        return engine.assembleItinerary(
            startNode = startNode,
            startName = startTitle,
            stops = solution.stops,
            chosenLegs = solution.legs,
            missing = missing.distinct(),
            walkOnlyTurns = walkComparison?.totalTurns,
            walkOnlyCells = walkComparison?.totalCells,
            unlimitedTurns = unlimitedComparison?.takeIf { it.missingTitles.size == solution.missingTitles.size }?.totalTurns,
            unlimitedFare = unlimitedComparison?.takeIf { it.missingTitles.size == solution.missingTitles.size }?.totalFare,
        )
    }

    private fun resolveStations(
        access: MapAccessResult?,
        stationEdges: List<MapStationEdge>,
        options: MapPlanningOptions,
    ): List<MapStationEdge> = when (options.carriageMode) {
        CarriageUseMode.WALK_ONLY -> emptyList()
        CarriageUseMode.CONFIRMED_ONLY -> access?.usableStationEdges ?: stationEdges
        CarriageUseMode.AUTO -> {
            if (access == null) {
                stationEdges
            } else {
                access.expressStationEdges
            }
        }
    }

    private fun isPointBlockedForPlanning(
        pinId: String,
        node: Int,
        access: MapAccessResult,
        options: MapPlanningOptions,
    ): Boolean {
        if (node in access.blockedNodes) return true
        return when (options.carriageMode) {
            CarriageUseMode.AUTO -> {
                if (access.expressStationEdges.size > access.usableStationEdges.size) {
                    pinId in access.directBlockedPins
                } else {
                    pinId in access.blockedPins
                }
            }
            CarriageUseMode.CONFIRMED_ONLY, CarriageUseMode.WALK_ONLY -> pinId in access.blockedPins
        }
    }

    private data class StopChoice(
        val node: Int,
        val pinId: String,
        val title: String,
        val materials: List<String>,
    )

    private data class CollectionSolution(
        val stops: List<StopChoice>,
        val legs: List<LegSpec>,
        val totalTurns: Int,
        val totalFare: Int,
        val totalCells: Int,
        val missingTitles: List<String>,
    )

    private sealed interface HubStep {
        data class Walk(val fromHub: Int, val toHub: Int, val walkPx: Double) : HubStep
        data class Ride(val edge: MapStationEdge, val turns: Int) : HubStep
    }

    private data class HubChain(
        val entryHub: Int,
        val exitHub: Int,
        val fare: Int,
        val walkPx: Double,
        val carriageTurns: Int,
        val steps: List<HubStep>,
    )

    private data class LegSpec(
        val fromNode: Int,
        val toNode: Int,
        val fare: Int,
        val walkPx: Double,
        val walkCells: Int,
        val carriageTurns: Int,
        val turns: Int,
        val chain: HubChain?,
    )

    private data class TourEval(
        val totalTurns: Int,
        val totalFare: Int,
        val totalWalkPx: Double,
        val legs: List<LegSpec>,
    )

    private data class CandidateNode(
        val index: Int,
        val node: Int,
        val repPinId: String,
        val repTitle: String,
        val coverMask: Int,
        val coveredTargetIndices: List<Int>,
    )

    private class WalkEdge(val to: Int, val distance: Double)

    private class WalkTree(
        val dist: DoubleArray,
        val prev: IntArray,
    )

    private class TransitPlannerEngine(
        private val chapter: MapChapter,
        private val nodeCount: Int,
        roads: List<MapRoadRule>,
        access: MapAccessResult?,
        private val stations: List<MapStationEdge>,
        fame: Int,
        discoveries: Set<String>,
        private val carriageTurnsPerRide: Int,
        private val isCancelled: () -> Boolean,
    ) {
        private val cellPx = chapter.cellPixels.takeIf { it.isFinite() && it > 0 } ?: 1.0
        private val cellsPerTurn = chapter.cellsPerTurn.takeIf { it.isFinite() && it > 0 } ?: 3.0
        private val hoursPerTurn = chapter.hoursPerTurn.takeIf { it.isFinite() && it > 0 } ?: 6.0

        private val forwardAdj = Array(nodeCount) { mutableListOf<WalkEdge>() }
        private val reverseAdj = Array(nodeCount) { mutableListOf<WalkEdge>() }
        private val walkFromCache = mutableMapOf<Int, WalkTree>()

        private val hubNodes: List<Int>
        private val hubIndexOf: Map<Int, Int>
        private val walkFromHub: Array<WalkTree>
        private val walkToHubDist: Array<DoubleArray>
        private val hubChains: Array<Array<List<HubChain>>>
        private val paretoCache = mutableMapOf<Long, List<LegSpec>>()

        init {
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
                forwardAdj[road.from].add(WalkEdge(road.to, road.distance))
                reverseAdj[road.to].add(WalkEdge(road.from, road.distance))
                if (!road.directed) {
                    forwardAdj[road.to].add(WalkEdge(road.from, road.distance))
                    reverseAdj[road.from].add(WalkEdge(road.to, road.distance))
                }
            }

            val validStations = stations.filter { st ->
                st.fromNode in 0 until nodeCount &&
                    st.toNode in 0 until nodeCount &&
                    (access == null || (st.fromNode !in access.blockedNodes && st.toNode !in access.blockedNodes))
            }

            val hubs = validStations.flatMap { listOf(it.fromNode, it.toNode) }.distinct().sorted()
            hubNodes = hubs
            hubIndexOf = hubs.withIndex().associate { it.value to it.index }
            walkFromHub = Array(hubs.size) { h ->
                val tree = runWalkDijkstra(hubs[h], forwardAdj)
                walkFromCache[hubs[h]] = tree
                tree
            }
            walkToHubDist = Array(hubs.size) { h ->
                runWalkDijkstra(hubs[h], reverseAdj).dist
            }
            hubChains = buildHubChains(hubs, validStations)
        }

        private fun effectiveCarriageTurns(st: MapStationEdge): Int =
            if (carriageTurnsPerRide <= 0) 0 else carriageTurnsPerRide * st.cycle.coerceAtLeast(1)

        private fun calcCells(walkPx: Double): Int =
            if (walkPx <= EPS) 0 else maxOf(1, (walkPx / cellPx).roundToInt())

        private fun calcTurns(walkCells: Int, carriageTurns: Int): Int {
            val walkTurns = if (walkCells == 0) 0 else ceil(walkCells / cellsPerTurn).toInt()
            return walkTurns + carriageTurns
        }

        private fun walkFrom(node: Int): WalkTree =
            walkFromCache.getOrPut(node) { runWalkDijkstra(node, forwardAdj) }

        private fun runWalkDijkstra(start: Int, adj: Array<MutableList<WalkEdge>>): WalkTree {
            val dist = DoubleArray(nodeCount) { Double.POSITIVE_INFINITY }
            val prev = IntArray(nodeCount) { -1 }
            var heapNodes = IntArray(256)
            var heapDists = DoubleArray(256)
            var heapSize = 0

            fun push(n: Int, d: Double) {
                if (heapSize == heapNodes.size) {
                    heapNodes = heapNodes.copyOf(heapNodes.size * 2)
                    heapDists = heapDists.copyOf(heapDists.size * 2)
                }
                var i = heapSize++
                while (i > 0) {
                    val p = (i - 1) ushr 1
                    val pd = heapDists[p]
                    if (pd < d || (pd == d && heapNodes[p] <= n)) break
                    heapNodes[i] = heapNodes[p]
                    heapDists[i] = pd
                    i = p
                }
                heapNodes[i] = n
                heapDists[i] = d
            }

            fun pop(): Int {
                val topNode = heapNodes[0]
                heapSize--
                val tailNode = heapNodes[heapSize]
                val tailDist = heapDists[heapSize]
                var i = 0
                val half = heapSize ushr 1
                while (i < half) {
                    var child = (i shl 1) + 1
                    val right = child + 1
                    if (right < heapSize && (heapDists[right] < heapDists[child] ||
                            (heapDists[right] == heapDists[child] && heapNodes[right] < heapNodes[child]))
                    ) {
                        child = right
                    }
                    val cd = heapDists[child]
                    if (tailDist < cd || (tailDist == cd && tailNode <= heapNodes[child])) break
                    heapNodes[i] = heapNodes[child]
                    heapDists[i] = cd
                    i = child
                }
                heapNodes[i] = tailNode
                heapDists[i] = tailDist
                return topNode
            }

            dist[start] = 0.0
            push(start, 0.0)
            var pops = 0
            while (heapSize > 0) {
                if ((pops++ and 1023) == 0 && isCancelled()) throw CancellationException()
                val d = heapDists[0]
                val u = pop()
                if (d != dist[u]) continue
                val edges = adj[u]
                for (i in 0 until edges.size) {
                    val e = edges[i]
                    val nd = d + e.distance
                    if (nd < dist[e.to]) {
                        dist[e.to] = nd
                        prev[e.to] = u
                        push(e.to, nd)
                    }
                }
            }
            return WalkTree(dist, prev)
        }

        private data class HubLabelState(
            val hub: Int,
            val fare: Int,
            val walkPx: Double,
            val carriageTurns: Int,
            val lastWasWalk: Boolean,
            val steps: List<HubStep>,
        )

        private fun buildHubChains(hubs: List<Int>, validStations: List<MapStationEdge>): Array<Array<List<HubChain>>> {
            val hCount = hubs.size
            val result = Array(hCount) { Array(hCount) { emptyList<HubChain>() } }
            if (hCount == 0) return result

            val stByFromHub = Array(hCount) { mutableListOf<MapStationEdge>() }
            for (st in validStations) {
                val fh = hubIndexOf[st.fromNode] ?: continue
                if (st.toNode in hubIndexOf) {
                    stByFromHub[fh].add(st)
                }
            }

            for (entryHub in 0 until hCount) {
                val settledPerHub = Array(hCount) { mutableListOf<HubLabelState>() }
                val queue = ArrayDeque<HubLabelState>()
                for (st in stByFromHub[entryHub]) {
                    val th = hubIndexOf.getValue(st.toNode)
                    val ct = effectiveCarriageTurns(st)
                    val s = HubLabelState(th, st.fare, 0.0, ct, lastWasWalk = false, steps = listOf(HubStep.Ride(st, ct)))
                    if (insertHubLabel(settledPerHub[th], s)) {
                        queue.addLast(s)
                    }
                }

                while (queue.isNotEmpty()) {
                    if (isCancelled()) throw CancellationException()
                    val cur = queue.removeFirst()
                    if (cur.steps.size >= 8) continue

                    // Try next carriage ride from cur.hub
                    for (st in stByFromHub[cur.hub]) {
                        val th = hubIndexOf.getValue(st.toNode)
                        val nf = cur.fare + st.fare
                        val nct = cur.carriageTurns + effectiveCarriageTurns(st)
                        val nxt = HubLabelState(th, nf, cur.walkPx, nct, lastWasWalk = false, steps = cur.steps + HubStep.Ride(st, effectiveCarriageTurns(st)))
                        if (insertHubLabel(settledPerHub[th], nxt)) {
                            queue.addLast(nxt)
                        }
                    }

                    // Try intermediate walk to another hub if last step was a Ride
                    if (!cur.lastWasWalk) {
                        val walkDists = walkFromHub[cur.hub].dist
                        for (otherHub in 0 until hCount) {
                            if (otherHub == cur.hub) continue
                            val wd = walkDists[hubs[otherHub]]
                            if (!wd.isFinite()) continue
                            val nxt = HubLabelState(
                                hub = otherHub,
                                fare = cur.fare,
                                walkPx = cur.walkPx + wd,
                                carriageTurns = cur.carriageTurns,
                                lastWasWalk = true,
                                steps = cur.steps + HubStep.Walk(cur.hub, otherHub, wd),
                            )
                            if (insertHubLabel(settledPerHub[otherHub], nxt)) {
                                queue.addLast(nxt)
                            }
                        }
                    }
                }

                for (exitHub in 0 until hCount) {
                    result[entryHub][exitHub] = settledPerHub[exitHub]
                        .filter { !it.lastWasWalk }
                        .map { HubChain(entryHub, exitHub, it.fare, it.walkPx, it.carriageTurns, it.steps) }
                }
            }
            return result
        }

        private fun insertHubLabel(bucket: MutableList<HubLabelState>, candidate: HubLabelState): Boolean {
            for (existing in bucket) {
                if (existing.lastWasWalk == candidate.lastWasWalk &&
                    existing.fare <= candidate.fare &&
                    existing.walkPx <= candidate.walkPx + EPS &&
                    existing.carriageTurns <= candidate.carriageTurns
                ) {
                    return false
                }
            }
            bucket.removeAll { existing ->
                existing.lastWasWalk == candidate.lastWasWalk &&
                    candidate.fare <= existing.fare &&
                    candidate.walkPx <= existing.walkPx + EPS &&
                    candidate.carriageTurns <= existing.carriageTurns
            }
            if (bucket.size >= 48) return false
            bucket.add(candidate)
            return true
        }

        fun paretoLegs(u: Int, v: Int, maxBudget: Int?): List<LegSpec> {
            val all = computeAllParetoLegs(u, v)
            return if (maxBudget == null) all else all.filter { it.fare <= maxBudget }
        }

        fun bestLeg(u: Int, v: Int, maxBudget: Int?): LegSpec? =
            paretoLegs(u, v, maxBudget)
                .minWithOrNull(compareBy<LegSpec> { it.turns }.thenBy { it.fare }.thenBy { it.walkPx })

        private fun computeAllParetoLegs(u: Int, v: Int): List<LegSpec> {
            val key = (u.toLong() shl 32) or (v.toLong() and 0xFFFF_FFFFL)
            paretoCache[key]?.let { return it }

            val raw = mutableListOf<LegSpec>()
            val walkDist = walkFrom(u).dist[v]
            if (walkDist.isFinite()) {
                val c = calcCells(walkDist)
                raw.add(LegSpec(u, v, fare = 0, walkPx = walkDist, walkCells = c, carriageTurns = 0, turns = calcTurns(c, 0), chain = null))
            }

            if (hubNodes.isNotEmpty()) {
                val hCount = hubNodes.size
                for (entryH in 0 until hCount) {
                    val d1 = walkToHubDist[entryH][u]
                    if (!d1.isFinite()) continue
                    for (exitH in 0 until hCount) {
                        val d2 = walkFromHub[exitH].dist[v]
                        if (!d2.isFinite()) continue
                        val chains = hubChains[entryH][exitH]
                        for (i in 0 until chains.size) {
                            val ch = chains[i]
                            val w = d1 + ch.walkPx + d2
                            val c = calcCells(w)
                            raw.add(
                                LegSpec(
                                    fromNode = u,
                                    toNode = v,
                                    fare = ch.fare,
                                    walkPx = w,
                                    walkCells = c,
                                    carriageTurns = ch.carriageTurns,
                                    turns = calcTurns(c, ch.carriageTurns),
                                    chain = ch,
                                ),
                            )
                        }
                    }
                }
            }

            val pruned = pruneParetoLegs(raw)
            paretoCache[key] = pruned
            return pruned
        }

        private fun pruneParetoLegs(raw: List<LegSpec>): List<LegSpec> {
            if (raw.isEmpty()) return emptyList()
            val sorted = raw.sortedWith(compareBy<LegSpec> { it.fare }.thenBy { it.turns }.thenBy { it.walkPx })
            val out = mutableListOf<LegSpec>()
            var bestTurns = Int.MAX_VALUE
            var bestFareAtBest = Int.MAX_VALUE
            var bestWalk = Double.POSITIVE_INFINITY
            for (cand in sorted) {
                val strictlyFewerTurns = cand.turns < bestTurns
                val sameTurnsEqualFareShorterWalk = cand.turns == bestTurns &&
                    cand.fare == bestFareAtBest &&
                    cand.walkPx < bestWalk - EPS
                if (strictlyFewerTurns || sameTurnsEqualFareShorterWalk) {
                    out.add(cand)
                    bestTurns = cand.turns
                    bestFareAtBest = cand.fare
                    bestWalk = cand.walkPx
                }
            }
            return out
        }

        private data class FrontierState(
            val fare: Int,
            val turns: Int,
            val walkPx: Double,
            val legs: List<LegSpec>,
        )

        private fun evalTour(startNode: Int, orderedStops: List<CandidateNode>, budget: Int?): TourEval? {
            if (orderedStops.isEmpty()) return TourEval(0, 0, 0.0, emptyList())
            if (budget == null) {
                var u = startNode
                var totalTurns = 0
                var totalFare = 0
                var totalWalk = 0.0
                val legs = ArrayList<LegSpec>(orderedStops.size)
                for (stop in orderedStops) {
                    val best = bestLeg(u, stop.node, null) ?: return null
                    legs.add(best)
                    totalTurns += best.turns
                    totalFare += best.fare
                    totalWalk += best.walkPx
                    u = stop.node
                }
                return TourEval(totalTurns, totalFare, totalWalk, legs)
            }

            var frontier = listOf(FrontierState(0, 0, 0.0, emptyList()))
            var u = startNode
            for (stop in orderedStops) {
                val options = paretoLegs(u, stop.node, budget)
                if (options.isEmpty()) return null
                val nextMap = mutableMapOf<Int, FrontierState>()
                for (state in frontier) {
                    for (opt in options) {
                        val nf = state.fare + opt.fare
                        if (nf > budget) continue
                        val nt = state.turns + opt.turns
                        val nw = state.walkPx + opt.walkPx
                        val prev = nextMap[nf]
                        if (prev == null || nt < prev.turns || (nt == prev.turns && nw < prev.walkPx - EPS)) {
                            nextMap[nf] = FrontierState(nf, nt, nw, state.legs + opt)
                        }
                    }
                }
                if (nextMap.isEmpty()) return null
                val sorted = nextMap.values.sortedWith(compareBy<FrontierState> { it.fare }.thenBy { it.turns }.thenBy { it.walkPx })
                val pruned = mutableListOf<FrontierState>()
                var bestT = Int.MAX_VALUE
                for (s in sorted) {
                    if (s.turns < bestT) {
                        pruned.add(s)
                        bestT = s.turns
                    }
                }
                frontier = pruned
                u = stop.node
            }

            val winner = frontier.minWithOrNull(compareBy<FrontierState> { it.turns }.thenBy { it.fare }.thenBy { it.walkPx })
                ?: return null
            return TourEval(winner.turns, winner.fare, winner.walkPx, winner.legs)
        }

        fun solveCollection(
            startNode: Int,
            pointsById: Map<String, MapPoint>,
            targets: List<MapCollectionTarget>,
            budget: Int?,
        ): CollectionSolution {
            // Check each target reachability individually under budget
            val reachableTargetIndices = mutableListOf<Int>()
            val unreachableTitles = mutableListOf<String>()

            targets.forEachIndexed { tIdx, target ->
                val anyReachable = target.pinIds.any { pid ->
                    val node = pointsById[pid]?.node ?: return@any false
                    bestLeg(startNode, node, budget) != null
                }
                if (anyReachable) {
                    reachableTargetIndices.add(tIdx)
                } else {
                    unreachableTitles.add(target.title)
                }
            }

            if (reachableTargetIndices.isEmpty()) {
                return CollectionSolution(emptyList(), emptyList(), 0, 0, 0, unreachableTitles)
            }

            // Build node-grouped candidates covering reachable targets
            val reachableTargets = reachableTargetIndices.map { targets[it] }
            val candidatesByNode = linkedMapOf<Int, Pair<MapPoint, MutableList<Int>>>()
            reachableTargets.forEachIndexed { localIdx, target ->
                for (pid in target.pinIds) {
                    val pt = pointsById[pid] ?: continue
                    val node = pt.node ?: continue
                    if (bestLeg(startNode, node, budget) == null) continue
                    val entry = candidatesByNode.getOrPut(node) { pt to mutableListOf() }
                    if (localIdx !in entry.second) {
                        entry.second.add(localIdx)
                    }
                }
            }

            val canBitmaskExact = reachableTargets.size <= 7 && candidatesByNode.size <= 32
            val candidates = candidatesByNode.entries.mapIndexed { idx, (node, pair) ->
                val (pt, coverList) = pair
                var mask = 0
                if (canBitmaskExact) {
                    for (t in coverList) mask = mask or (1 shl t)
                }
                CandidateNode(
                    index = idx,
                    node = node,
                    repPinId = pt.id,
                    repTitle = pt.title,
                    coverMask = mask,
                    coveredTargetIndices = coverList.toList(),
                )
            }

            val solved = if (canBitmaskExact) {
                solveExactBitmask(startNode, reachableTargets, candidates, budget)
            } else {
                null
            } ?: solveHeuristic(startNode, reachableTargets, candidates, budget)

            return CollectionSolution(
                stops = solved.stops,
                legs = solved.legs,
                totalTurns = solved.totalTurns,
                totalFare = solved.totalFare,
                totalCells = solved.totalCells,
                missingTitles = unreachableTitles + solved.missingTitles,
            )
        }

        private data class DpPathLabel(
            val fare: Int,
            val turns: Int,
            val walkPx: Double,
            val prevMask: Int,
            val prevCand: Int,
            val prevLabelIdx: Int,
            val leg: LegSpec,
        )

        private fun solveExactBitmask(
            startNode: Int,
            targets: List<MapCollectionTarget>,
            candidates: List<CandidateNode>,
            budget: Int?,
        ): CollectionSolution? {
            val k = targets.size
            val cCount = candidates.size
            val fullMask = (1 shl k) - 1
            val dp = Array(fullMask + 1) { Array<MutableList<DpPathLabel>?>(cCount) { null } }

            fun addLabel(bucket: MutableList<DpPathLabel>, label: DpPathLabel): Boolean {
                for (ex in bucket) {
                    if (ex.fare <= label.fare &&
                        (ex.turns < label.turns || (ex.turns == label.turns && ex.walkPx <= label.walkPx + EPS))
                    ) {
                        return false
                    }
                }
                bucket.removeAll { ex ->
                    label.fare <= ex.fare &&
                        (label.turns < ex.turns || (label.turns == ex.turns && label.walkPx <= ex.walkPx + EPS))
                }
                if (bucket.size >= 32) return false
                bucket.add(label)
                return true
            }

            for (c in candidates) {
                for (leg in paretoLegs(startNode, c.node, budget)) {
                    val bucket = dp[c.coverMask][c.index] ?: mutableListOf<DpPathLabel>().also { dp[c.coverMask][c.index] = it }
                    addLabel(bucket, DpPathLabel(leg.fare, leg.turns, leg.walkPx, 0, -1, -1, leg))
                }
            }

            for (mask in 1 until fullMask) {
                if (isCancelled()) throw CancellationException()
                val row = dp[mask]
                for (lastIdx in 0 until cCount) {
                    val states = row[lastIdx] ?: continue
                    val u = candidates[lastIdx].node
                    for (nxtIdx in 0 until cCount) {
                        val nxtCand = candidates[nxtIdx]
                        if ((nxtCand.coverMask and mask.inv()) == 0) continue
                        val nxtMask = mask or nxtCand.coverMask
                        val hops = paretoLegs(u, nxtCand.node, budget)
                        if (hops.isEmpty()) continue
                        for (sIdx in 0 until states.size) {
                            val st = states[sIdx]
                            for (h in 0 until hops.size) {
                                val leg = hops[h]
                                val nf = st.fare + leg.fare
                                if (budget != null && nf > budget) continue
                                val bucket = dp[nxtMask][nxtIdx] ?: mutableListOf<DpPathLabel>().also { dp[nxtMask][nxtIdx] = it }
                                addLabel(
                                    bucket,
                                    DpPathLabel(
                                        fare = nf,
                                        turns = st.turns + leg.turns,
                                        walkPx = st.walkPx + leg.walkPx,
                                        prevMask = mask,
                                        prevCand = lastIdx,
                                        prevLabelIdx = sIdx,
                                        leg = leg,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            var bestLast = -1
            var bestLabelIdx = -1
            var bestLabel: DpPathLabel? = null
            for (cIdx in 0 until cCount) {
                val states = dp[fullMask][cIdx] ?: continue
                for (sIdx in 0 until states.size) {
                    val lbl = states[sIdx]
                    if (bestLabel == null ||
                        lbl.turns < bestLabel.turns ||
                        (lbl.turns == bestLabel.turns && lbl.fare < bestLabel.fare) ||
                        (lbl.turns == bestLabel.turns && lbl.fare == bestLabel.fare && lbl.walkPx < bestLabel.walkPx - EPS)
                    ) {
                        bestLabel = lbl
                        bestLast = cIdx
                        bestLabelIdx = sIdx
                    }
                }
            }
            if (bestLabel == null) return null

            // Backtrack stops & legs
            val revStops = mutableListOf<CandidateNode>()
            val revLegs = mutableListOf<LegSpec>()
            var curMask = fullMask
            var curCand = bestLast
            var curLIdx = bestLabelIdx
            while (curCand >= 0) {
                val lbl = dp[curMask][curCand]!![curLIdx]
                revStops.add(candidates[curCand])
                revLegs.add(lbl.leg)
                curMask = lbl.prevMask
                curCand = lbl.prevCand
                curLIdx = lbl.prevLabelIdx
            }
            revStops.reverse()
            revLegs.reverse()

            return materializeSolution(targets, revStops, revLegs, missingTitles = emptyList())
        }

        private fun solveHeuristic(
            startNode: Int,
            targets: List<MapCollectionTarget>,
            candidates: List<CandidateNode>,
            budget: Int?,
        ): CollectionSolution {
            val allTargetIndices = targets.indices.toSet()

            fun isBetter(a: TourEval, b: TourEval?): Boolean {
                if (b == null) return true
                if (a.totalTurns != b.totalTurns) return a.totalTurns < b.totalTurns
                if (a.totalFare != b.totalFare) return a.totalFare < b.totalFare
                return a.totalWalkPx < b.totalWalkPx - EPS
            }

            // Seed 1: Turn-efficiency greedy
            fun buildTurnEfficiencySeed(): List<CandidateNode> {
                val uncovered = allTargetIndices.toMutableSet()
                val tour = mutableListOf<CandidateNode>()
                var cursor = startNode
                var remBudget = budget
                while (uncovered.isNotEmpty()) {
                    if (isCancelled()) throw CancellationException()
                    var best: CandidateNode? = null
                    var bestScore = Double.NEGATIVE_INFINITY
                    var bestTurns = Int.MAX_VALUE
                    var bestFare = Int.MAX_VALUE
                    var bestWalk = Double.POSITIVE_INFINITY
                    for (c in candidates) {
                        val gain = c.coveredTargetIndices.count { it in uncovered }
                        if (gain == 0) continue
                        val leg = bestLeg(cursor, c.node, remBudget) ?: continue
                        val eff = gain.toDouble() / maxOf(leg.turns.toDouble(), 0.35)
                        val better = eff > bestScore + EPS ||
                            (kotlin.math.abs(eff - bestScore) <= EPS && (leg.turns < bestTurns ||
                                (leg.turns == bestTurns && (leg.fare < bestFare ||
                                    (leg.fare == bestFare && leg.walkPx < bestWalk - EPS)))))
                        if (better) {
                            best = c
                            bestScore = eff
                            bestTurns = leg.turns
                            bestFare = leg.fare
                            bestWalk = leg.walkPx
                        }
                    }
                    if (best == null) break
                    val chosenLeg = bestLeg(cursor, best.node, remBudget)!!
                    tour.add(best)
                    uncovered.removeAll(best.coveredTargetIndices)
                    cursor = best.node
                    if (remBudget != null) remBudget = (remBudget - chosenLeg.fare).coerceAtLeast(0)
                }
                return tour
            }

            // Seed 2: Cheapest-turn insertion (prioritizing constrained materials first)
            fun buildCheapestInsertionSeed(preferMultiCoverFirst: Boolean): List<CandidateNode> {
                val uncovered = allTargetIndices.toMutableSet()
                val tour = mutableListOf<CandidateNode>()
                val candsByTarget = targets.indices.map { tIdx -> candidates.filter { tIdx in it.coveredTargetIndices } }

                while (uncovered.isNotEmpty()) {
                    if (isCancelled()) throw CancellationException()
                    val pickedTarget = if (preferMultiCoverFirst && tour.isEmpty()) {
                        uncovered.maxByOrNull { t -> candsByTarget[t].maxOfOrNull { it.coveredTargetIndices.size } ?: 0 }!!
                    } else {
                        uncovered.minByOrNull { candsByTarget[it].size }!!
                    }
                    var bestCandidate: CandidateNode? = null
                    var bestPos = 0
                    var bestEval: TourEval? = null
                    for (cand in candsByTarget[pickedTarget]) {
                        for (pos in 0..tour.size) {
                            val trial = ArrayList<CandidateNode>(tour.size + 1).apply {
                                addAll(tour.subList(0, pos))
                                add(cand)
                                addAll(tour.subList(pos, tour.size))
                            }
                            val ev = evalTour(startNode, trial, budget) ?: continue
                            if (isBetter(ev, bestEval)) {
                                bestEval = ev
                                bestCandidate = cand
                                bestPos = pos
                            }
                        }
                    }
                    if (bestCandidate == null) break
                    tour.add(bestPos, bestCandidate)
                    uncovered.removeAll(bestCandidate.coveredTargetIndices)
                }
                return tour
            }

            // Refine tour via drop-redundant + substitute-candidate + relocate + 2-opt
            fun refine(seed: List<CandidateNode>): Pair<List<CandidateNode>, TourEval>? {
                if (seed.isEmpty()) return null
                val tour = seed.toMutableList()
                var currentEval = evalTour(startNode, tour, budget) ?: return null

                for (pass in 0 until 25) {
                    if (isCancelled()) throw CancellationException()
                    var improved = false

                    // 1. Remove redundant stops
                    for (i in tour.indices.reversed()) {
                        val candidateTour = tour.toMutableList().apply { removeAt(i) }
                        val covered = candidateTour.flatMapTo(mutableSetOf()) { it.coveredTargetIndices }
                        if (!covered.containsAll(allTargetIndices)) continue
                        val ev = evalTour(startNode, candidateTour, budget) ?: continue
                        val equalOrBetter = ev.totalTurns < currentEval.totalTurns ||
                            (ev.totalTurns == currentEval.totalTurns && ev.totalFare < currentEval.totalFare) ||
                            (ev.totalTurns == currentEval.totalTurns && ev.totalFare == currentEval.totalFare && ev.totalWalkPx <= currentEval.totalWalkPx + EPS)
                        if (equalOrBetter) {
                            tour.clear()
                            tour.addAll(candidateTour)
                            currentEval = ev
                            improved = true
                            break
                        }
                    }
                    if (improved) continue

                    // 2. Substitute candidate point covering all uniquely covered targets of stop i
                    subst@ for (i in tour.indices) {
                        val coveredElsewhere = mutableSetOf<Int>()
                        for (j in tour.indices) {
                            if (j != i) coveredElsewhere.addAll(tour[j].coveredTargetIndices)
                        }
                        val neededHere = allTargetIndices - coveredElsewhere
                        val without = tour.toMutableList().apply { removeAt(i) }
                        for (alt in candidates) {
                            if (alt.node == tour[i].node) continue
                            if (!alt.coveredTargetIndices.containsAll(neededHere)) continue
                            for (pos in 0..without.size) {
                                val trial = ArrayList<CandidateNode>(tour.size).apply {
                                    addAll(without.subList(0, pos))
                                    add(alt)
                                    addAll(without.subList(pos, without.size))
                                }
                                val ev = evalTour(startNode, trial, budget) ?: continue
                                if (isBetter(ev, currentEval)) {
                                    tour.clear()
                                    tour.addAll(trial)
                                    currentEval = ev
                                    improved = true
                                    break@subst
                                }
                            }
                        }
                    }
                    if (improved) continue

                    // 3. Relocate single stop
                    reloc@ for (i in tour.indices) {
                        val picked = tour[i]
                        val without = tour.toMutableList().apply { removeAt(i) }
                        for (pos in 0..without.size) {
                            if (pos == i) continue
                            val trial = ArrayList<CandidateNode>(tour.size).apply {
                                addAll(without.subList(0, pos))
                                add(picked)
                                addAll(without.subList(pos, without.size))
                            }
                            val ev = evalTour(startNode, trial, budget) ?: continue
                            if (isBetter(ev, currentEval)) {
                                tour.clear()
                                tour.addAll(trial)
                                currentEval = ev
                                improved = true
                                break@reloc
                            }
                        }
                    }
                    if (improved) continue

                    // 4. 2-opt reversal
                    twoOpt@ for (i in 0 until tour.size - 1) {
                        for (j in i + 1 until tour.size) {
                            val trial = ArrayList<CandidateNode>(tour.size).apply {
                                addAll(tour.subList(0, i))
                                addAll(tour.subList(i, j + 1).reversed())
                                addAll(tour.subList(j + 1, tour.size))
                            }
                            val ev = evalTour(startNode, trial, budget) ?: continue
                            if (isBetter(ev, currentEval)) {
                                tour.clear()
                                tour.addAll(trial)
                                currentEval = ev
                                improved = true
                                break@twoOpt
                            }
                        }
                    }
                    if (!improved) break
                }

                return tour to currentEval
            }

            val seeds = listOf(
                buildCheapestInsertionSeed(preferMultiCoverFirst = false),
                buildTurnEfficiencySeed(),
                buildCheapestInsertionSeed(preferMultiCoverFirst = true),
            )

            var bestFull: Pair<List<CandidateNode>, TourEval>? = null
            var bestPartial: Pair<List<CandidateNode>, TourEval>? = null
            var bestPartialCovered = -1

            for (seed in seeds) {
                val refined = refine(seed) ?: continue
                val coveredCount = refined.first.flatMapTo(mutableSetOf()) { it.coveredTargetIndices }.size
                if (coveredCount == allTargetIndices.size) {
                    if (bestFull == null || isBetter(refined.second, bestFull.second)) {
                        bestFull = refined
                    }
                } else if (coveredCount > bestPartialCovered ||
                    (coveredCount == bestPartialCovered && (bestPartial == null || isBetter(refined.second, bestPartial.second)))
                ) {
                    bestPartial = refined
                    bestPartialCovered = coveredCount
                }
            }

            val chosen = bestFull ?: bestPartial
                ?: return CollectionSolution(emptyList(), emptyList(), 0, 0, 0, targets.map { it.title })
            val coveredSet = chosen.first.flatMapTo(mutableSetOf()) { it.coveredTargetIndices }
            val missingTitles = targets.indices.filter { it !in coveredSet }.map { targets[it].title }
            return materializeSolution(targets, chosen.first, chosen.second.legs, missingTitles)
        }

        private fun materializeSolution(
            targets: List<MapCollectionTarget>,
            chosenStops: List<CandidateNode>,
            chosenLegs: List<LegSpec>,
            missingTitles: List<String>,
        ): CollectionSolution {
            val assigned = mutableSetOf<Int>()
            val stopChoices = chosenStops.map { cand ->
                val newlyCovered = cand.coveredTargetIndices.filter { assigned.add(it) }
                StopChoice(
                    node = cand.node,
                    pinId = cand.repPinId,
                    title = cand.repTitle,
                    materials = newlyCovered.map { targets[it].title },
                )
            }
            val totalTurns = chosenLegs.sumOf { it.turns }
            val totalFare = chosenLegs.sumOf { it.fare }
            val totalCells = chosenLegs.sumOf { it.walkCells }
            return CollectionSolution(stopChoices, chosenLegs, totalTurns, totalFare, totalCells, missingTitles)
        }

        private fun reconstructWalkPath(fromNode: Int, toNode: Int): List<Int> {
            if (fromNode == toNode) return listOf(fromNode)
            val tree = walkFrom(fromNode)
            val seg = mutableListOf<Int>()
            var cur = toNode
            while (cur >= 0) {
                seg.add(cur)
                if (cur == fromNode) break
                cur = tree.prev[cur]
            }
            seg.reverse()
            return if (seg.firstOrNull() == fromNode) seg else emptyList()
        }

        private fun reconstructSubLegs(spec: LegSpec): List<MapRouteLeg> {
            val rawLegs = mutableListOf<MapRouteLeg>()
            val chain = spec.chain
            if (chain == null) {
                val path = reconstructWalkPath(spec.fromNode, spec.toNode)
                if (path.size >= 2) {
                    rawLegs.add(MapRouteLeg(MapRouteLeg.Mode.WALK, path, walkFrom(spec.fromNode).dist[spec.toNode]))
                }
            } else {
                var cur = spec.fromNode
                val entryNode = hubNodes[chain.entryHub]
                if (cur != entryNode) {
                    val path = reconstructWalkPath(cur, entryNode)
                    if (path.size >= 2) {
                        rawLegs.add(MapRouteLeg(MapRouteLeg.Mode.WALK, path, walkFrom(cur).dist[entryNode]))
                    }
                    cur = entryNode
                }
                for (step in chain.steps) {
                    when (step) {
                        is HubStep.Walk -> {
                            val fn = hubNodes[step.fromHub]
                            val tn = hubNodes[step.toHub]
                            val path = reconstructWalkPath(fn, tn)
                            if (path.size >= 2) {
                                rawLegs.add(MapRouteLeg(MapRouteLeg.Mode.WALK, path, step.walkPx))
                            }
                            cur = tn
                        }
                        is HubStep.Ride -> {
                            rawLegs.add(
                                MapRouteLeg(
                                    mode = MapRouteLeg.Mode.STATION,
                                    nodes = listOf(step.edge.fromNode, step.edge.toNode),
                                    pixels = 0.0,
                                    fare = step.edge.fare,
                                    stationId = step.edge.stationId,
                                    fromTitle = step.edge.fromTitle,
                                    toTitle = step.edge.toTitle,
                                    advisoryNote = step.edge.advisoryNote,
                                    carriageTurns = step.turns,
                                ),
                            )
                            cur = step.edge.toNode
                        }
                    }
                }
                val exitNode = hubNodes[chain.exitHub]
                if (cur != spec.toNode) {
                    val path = reconstructWalkPath(exitNode, spec.toNode)
                    if (path.size >= 2) {
                        rawLegs.add(MapRouteLeg(MapRouteLeg.Mode.WALK, path, walkFromHub[chain.exitHub].dist[spec.toNode]))
                    }
                }
            }

            // Merge adjacent WALK segments if any
            if (rawLegs.size <= 1) return rawLegs
            val merged = mutableListOf<MapRouteLeg>()
            for (leg in rawLegs) {
                val prev = merged.lastOrNull()
                if (prev != null && prev.mode == MapRouteLeg.Mode.WALK && leg.mode == MapRouteLeg.Mode.WALK &&
                    prev.nodes.lastOrNull() == leg.nodes.firstOrNull()
                ) {
                    merged[merged.lastIndex] = prev.copy(
                        nodes = prev.nodes + leg.nodes.drop(1),
                        pixels = prev.pixels + leg.pixels,
                    )
                } else {
                    merged.add(leg)
                }
            }
            return merged
        }

        fun emptyItinerary(startNode: Int, startName: String, missing: List<String>): MapPlannedItinerary =
            MapPlannedItinerary(
                chapterId = chapter.id,
                startNode = startNode,
                startName = startName,
                pathNodes = listOf(startNode),
                legs = emptyList(),
                stops = emptyList(),
                totalPixels = 0.0,
                totalCells = 0,
                totalTurns = 0,
                totalHours = 0.0,
                totalFare = 0,
                missingMaterials = missing,
            )

        fun assembleItinerary(
            startNode: Int,
            startName: String,
            stops: List<StopChoice>,
            chosenLegs: List<LegSpec>,
            missing: List<String>,
            walkOnlyTurns: Int?,
            walkOnlyCells: Int?,
            unlimitedTurns: Int?,
            unlimitedFare: Int?,
        ): MapPlannedItinerary {
            val pathNodes = mutableListOf(startNode)
            val allLegs = mutableListOf<MapRouteLeg>()
            val resultStops = mutableListOf<MapCollectionStop>()
            var totalPixels = 0.0
            var totalCells = 0
            var totalTurns = 0
            var totalFare = 0
            var rideCount = 0

            stops.forEachIndexed { idx, stop ->
                val spec = chosenLegs[idx]
                val stopSubLegs = reconstructSubLegs(spec)
                allLegs.addAll(stopSubLegs)
                for (sub in stopSubLegs) {
                    if (sub.nodes.size >= 2) {
                        pathNodes.addAll(sub.nodes.drop(1))
                    }
                    if (sub.mode == MapRouteLeg.Mode.STATION) {
                        rideCount++
                    }
                }
                resultStops.add(
                    MapCollectionStop(
                        order = idx + 1,
                        pinId = stop.pinId,
                        title = stop.title,
                        node = stop.node,
                        legPixels = spec.walkPx,
                        cells = spec.walkCells,
                        turns = spec.turns,
                        fare = spec.fare,
                        coveredMaterials = stop.materials,
                        legs = stopSubLegs,
                    ),
                )
                totalPixels += spec.walkPx
                totalCells += spec.walkCells
                totalTurns += spec.turns
                totalFare += spec.fare
            }

            return MapPlannedItinerary(
                chapterId = chapter.id,
                startNode = startNode,
                startName = startName,
                pathNodes = pathNodes,
                legs = allLegs,
                stops = resultStops,
                totalPixels = totalPixels,
                totalCells = totalCells,
                totalTurns = totalTurns,
                totalHours = totalTurns * hoursPerTurn,
                totalFare = totalFare,
                missingMaterials = missing,
                walkOnlyTurns = walkOnlyTurns,
                walkOnlyCells = walkOnlyCells,
                carriageRideCount = rideCount,
                unlimitedCarriageTurns = unlimitedTurns,
                unlimitedCarriageFare = unlimitedFare,
            )
        }
    }
}
