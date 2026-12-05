package com.fireemblem.companion.maps

data class MapJourneyState(
    val chapterId: String,
    val fame: Int = 99,
    val visitedPointIds: Set<String> = emptySet(),
    val confirmedDiscoveries: Set<String> = emptySet(),
    val passageOverrides: Set<String> = emptySet(),
    val completedQuestIds: Set<String> = emptySet(),
    val confirmedStationIds: Set<String> = emptySet(),
)

data class MapAccessInput(
    val chapter: MapChapter,
    val nodeCount: Int,
    val points: List<MapPoint>,
    val placeKeysByPointId: Map<String, String> = emptyMap(),
    val fameByPointId: Map<String, Int> = emptyMap(),
    val placeRules: Map<String, MapPlaceRule> = emptyMap(),
    val questsById: Map<String, MapQuestRecord> = emptyMap(),
    val roads: List<MapRoadRule> = emptyList(),
    val roadShapes: List<MapRoadShape> = emptyList(),
    val stations: List<MapStationRecord> = emptyList(),
    val fameLimit: Int? = 99,
    val tasksEnabled: Boolean = true,
    val strictMode: Boolean = false,
    val journey: MapJourneyState = MapJourneyState(chapter.id),
)

data class MapStationEdge(
    val stationId: String,
    val fromNode: Int,
    val toNode: Int,
    val fare: Int,
    val fromTitle: String,
    val toTitle: String,
    val cycle: Int = 1,
    val advisoryNote: String? = null,
    val isConfirmed: Boolean = true,
)

data class MapStationAvailability(
    val station: MapStationRecord,
    val fromPoint: MapPoint,
    val toPoint: MapPoint,
    val reasons: List<String>,
) {
    val isAvailable: Boolean get() = reasons.isEmpty()
}

data class MapAccessResult(
    val blockedPins: Set<String>,
    val directBlockedPins: Set<String>,
    val attentionPins: Set<String>,
    val unknownPins: Set<String>,
    val blockedNodes: Set<Int>,
    val blockedEdgeIndices: Set<Int>,
    val reachableNodes: Set<Int>,
    val mutedShapeIds: Set<Int>,
    val reasonsByPinId: Map<String, List<String>>,
    val stationAvailability: List<MapStationAvailability>,
    val usableStationEdges: List<MapStationEdge>,
    val expressStationEdges: List<MapStationEdge> = usableStationEdges,
)

object MapAccessEvaluator {
    fun evaluate(input: MapAccessInput): MapAccessResult {
        val blockedPins = mutableSetOf<String>()
        val attentionPins = mutableSetOf<String>()
        val unknownPins = mutableSetOf<String>()
        val blockedNodes = mutableSetOf<Int>()
        val reasons = mutableMapOf<String, MutableList<String>>()
        val pointsByPlace = input.points.mapNotNull { pt ->
            val pKey = input.placeKeysByPointId[pt.id]?.takeIf { it.isNotBlank() } ?: pt.nativeName.takeIf { it.isNotBlank() }
            if (pKey != null) pKey to pt else null
        }.toMap()

        fun addReason(pinId: String, reason: String) {
            val list = reasons.getOrPut(pinId) { mutableListOf() }
            if (reason !in list) list.add(reason)
        }

        // 1. Per-pin access evaluation (fame, kaiForbidden, kaiQuest, generic flags)
        for (pin in input.points) {
            val placeKey = input.placeKeysByPointId[pin.id]?.takeIf { it.isNotBlank() } ?: pin.nativeName
            val rule = input.placeRules[placeKey]
            val fameNeed = input.fameByPointId[pin.id]
            val passageConfirmed = placeKey in input.journey.passageOverrides

            if (input.fameLimit != null && input.chapter.id != "salvation") {
                if (fameNeed == null && pin.type == "関所") {
                    unknownPins.add(pin.id)
                    addReason(pin.id, "名声或剧情条件尚未确认")
                } else if (pin.type == "関所" && fameNeed != null && fameNeed > input.fameLimit) {
                    blockedPins.add(pin.id)
                    addReason(pin.id, "需名声 $fameNeed 级（当前 ${input.fameLimit} 级）")
                }
            }

            if (input.chapter.id == "kai" && rule?.kaiForbidden == true && !passageConfirmed) {
                blockedPins.add(pin.id)
                attentionPins.add(pin.id)
                addReason(pin.id, "凯伊篇禁行，名声提升不会解除")
            }

            if (input.tasksEnabled && rule != null && !passageConfirmed) {
                if (input.chapter.id == "kai" && !rule.kaiQuest.isNullOrBlank() && rule.kaiQuest !in input.journey.completedQuestIds) {
                    attentionPins.add(pin.id)
                    if (input.strictMode) {
                        blockedPins.add(pin.id)
                    }
                    val qTitle = input.questsById[rule.kaiQuest]?.name ?: rule.kaiQuest
                    addReason(pin.id, "需完成「$qTitle」")
                }
                if (rule.flags.isNotEmpty() || rule.gateFlags.isNotEmpty() || !rule.forceFlag.isNullOrBlank() || rule.forbidden) {
                    attentionPins.add(pin.id)
                    unknownPins.add(pin.id)
                    addReason(pin.id, "另有剧情标志或特殊通行条件，组合关系待核对")
                }
            }

            if (pin.id in blockedPins) {
                pin.node?.let { blockedNodes.add(it) }
            }
        }

        // 2. Shape-level discovery gates & boundary place attention
        val mutedShapes = mutableSetOf<Int>()
        for (shape in input.roadShapes) {
            if (!shape.linked || !shape.visible) {
                mutedShapes.add(shape.id)
                continue
            }
            if (shape.discoveryAny.isNotEmpty() && shape.discoveryAny.none { it in input.journey.confirmedDiscoveries }) {
                mutedShapes.add(shape.id)
                for (bPlace in shape.boundaryPlaces) {
                    val boundaryPin = pointsByPlace[bPlace] ?: continue
                    attentionPins.add(boundaryPin.id)
                    unknownPins.add(boundaryPin.id)
                    val labels = shape.discoveryAny.map { key -> input.placeRules[key]?.displayName ?: key }
                    addReason(boundaryPin.id, "相连探索道路尚未确认开通：${labels.joinToString(" / ")}")
                }
            }
        }

        // 3. Edge blocking rules (discoveryAny, fameNeed, blocked nodes)
        val blockedEdges = mutableSetOf<Int>()
        val edgesTouchingBlockedShape = input.roads.filter { it.from in blockedNodes || it.to in blockedNodes }.mapTo(mutableSetOf()) { it.shapeId }
        for ((idx, road) in input.roads.withIndex()) {
            val discoveryBlocked = road.discoveryAny.isNotEmpty() && road.discoveryAny.none { it in input.journey.confirmedDiscoveries }
            val fameBlocked = input.chapter.id != "salvation" &&
                input.fameLimit != null &&
                road.requiredFame > input.fameLimit &&
                road.shapeId !in edgesTouchingBlockedShape
            val nodeBlocked = road.from in blockedNodes || road.to in blockedNodes
            if (discoveryBlocked || fameBlocked || nodeBlocked) {
                blockedEdges.add(idx)
            }
            if (discoveryBlocked && road.shapeId >= 0) {
                mutedShapes.add(road.shapeId)
            }
        }

        // 4. Station availability evaluation
        val directBlockedPins = blockedPins.toSet()
        val stationAvailability = mutableListOf<MapStationAvailability>()
        val usableStations = mutableListOf<MapStationEdge>()
        val expressStations = mutableListOf<MapStationEdge>()
        for (st in input.stations) {
            val fromPt = (st.fromPointId?.let { id -> input.points.firstOrNull { it.id == id } }) ?: pointsByPlace[st.fromPlace]
            val toPt = (st.toPointId?.let { id -> input.points.firstOrNull { it.id == id } }) ?: pointsByPlace[st.toPlace]
            if (fromPt == null || toPt == null) continue
            val hardBlocked = fromPt.id in directBlockedPins ||
                toPt.id in directBlockedPins ||
                (input.chapter.id == "kai" && st.kaiForbidden)
            val questIncomplete = input.chapter.id == "kai" &&
                !st.questId.isNullOrBlank() &&
                st.questId !in input.journey.completedQuestIds
            val stationConfirmed = st.id in input.journey.confirmedStationIds

            val stReasons = mutableListOf<String>()
            if (fromPt.id in directBlockedPins || toPt.id in directBlockedPins) {
                stReasons.add("起讫站受当前通行条件限制")
            }
            if (input.chapter.id == "kai" && st.kaiForbidden) {
                stReasons.add("凯伊篇禁用")
            }
            if (questIncomplete) {
                val qTitle = input.questsById[st.questId]?.name ?: st.questId
                stReasons.add("关联任务尚未登记完成：$qTitle")
            }
            if (!stationConfirmed) {
                stReasons.add("尚未确认本篇班次可用")
            }
            stationAvailability.add(MapStationAvailability(st, fromPt, toPt, stReasons))

            val fNode = fromPt.node
            val tNode = toPt.node
            if (fNode == null || tNode == null || fNode in blockedNodes || tNode in blockedNodes) continue

            if (stReasons.isEmpty()) {
                val edge = MapStationEdge(st.id, fNode, tNode, st.fare, fromPt.title, toPt.title, cycle = st.cycle, isConfirmed = true)
                usableStations.add(edge)
                expressStations.add(edge)
            } else if (!hardBlocked && !input.strictMode) {
                val note = when {
                    questIncomplete -> "需完成「${input.questsById[st.questId]?.name ?: st.questId}」"
                    !stationConfirmed -> "建议确认本篇共乘班次已开放"
                    else -> null
                }
                expressStations.add(
                    MapStationEdge(
                        stationId = st.id,
                        fromNode = fNode,
                        toNode = tNode,
                        fare = st.fare,
                        fromTitle = fromPt.title,
                        toTitle = toPt.title,
                        cycle = st.cycle,
                        advisoryNote = note,
                        isConfirmed = stationConfirmed,
                    ),
                )
            }
        }

        // 5. BFS reachability constrained vs baseline
        val constrainedReachable = computeReachable(input.nodeCount, input.chapter.startNode, input.roads, blockedEdges, blockedNodes, usableStations)
        val baselineReachable = computeReachable(input.nodeCount, input.chapter.startNode, input.roads, emptySet(), emptySet(), usableStations)

        for (pin in input.points) {
            val node = pin.node
            if (node == null) {
                unknownPins.add(pin.id)
                addReason(pin.id, "地点尚未关联已校对道路，不能自动规划")
                continue
            }
            if (node !in baselineReachable) {
                blockedPins.add(pin.id)
                unknownPins.add(pin.id)
                addReason(pin.id, "从当前起点未找到已校对的有向路径")
            } else if (node !in constrainedReachable && pin.id !in blockedPins) {
                blockedPins.add(pin.id)
                addReason(pin.id, "从起点出发的路径受当前名声、任务或单向通行限制")
            }
        }

        // 6. Mute unreached or blocked shapes
        for ((idx, road) in input.roads.withIndex()) {
            val shapeId = road.shapeId
            if (shapeId < 0) continue
            val isMuted = if (input.strictMode) {
                (road.from !in constrainedReachable && road.from !in blockedNodes) ||
                    (road.to !in constrainedReachable && road.to !in blockedNodes) ||
                    (input.chapter.id != "salvation" && input.fameLimit != null && road.requiredFame > input.fameLimit && shapeId !in edgesTouchingBlockedShape)
            } else {
                idx in blockedEdges ||
                    (road.from in baselineReachable && road.from !in constrainedReachable) ||
                    (road.to in baselineReachable && road.to !in constrainedReachable)
            }
            if (isMuted) {
                mutedShapes.add(shapeId)
            }
        }

        return MapAccessResult(
            blockedPins = blockedPins,
            directBlockedPins = directBlockedPins,
            attentionPins = attentionPins,
            unknownPins = unknownPins,
            blockedNodes = blockedNodes,
            blockedEdgeIndices = blockedEdges,
            reachableNodes = constrainedReachable,
            mutedShapeIds = mutedShapes,
            reasonsByPinId = reasons,
            stationAvailability = stationAvailability,
            usableStationEdges = usableStations,
            expressStationEdges = expressStations,
        )
    }

    private fun computeReachable(
        nodeCount: Int,
        startNode: Int,
        roads: List<MapRoadRule>,
        blockedEdges: Set<Int>,
        blockedNodes: Set<Int>,
        stationEdges: List<MapStationEdge>,
    ): Set<Int> {
        if (nodeCount <= 0 || startNode !in 0 until nodeCount || startNode in blockedNodes) return emptySet()
        val adj = Array(nodeCount) { mutableListOf<Int>() }
        for ((idx, road) in roads.withIndex()) {
            if (idx in blockedEdges || road.from in blockedNodes || road.to in blockedNodes) continue
            if (road.from !in 0 until nodeCount || road.to !in 0 until nodeCount) continue
            adj[road.from].add(road.to)
            if (!road.directed) adj[road.to].add(road.from)
        }
        for (st in stationEdges) {
            if (st.fromNode in 0 until nodeCount && st.toNode in 0 until nodeCount &&
                st.fromNode !in blockedNodes && st.toNode !in blockedNodes
            ) {
                adj[st.fromNode].add(st.toNode)
            }
        }
        val visited = HashSet<Int>()
        val queue = ArrayDeque<Int>()
        visited.add(startNode)
        queue.addLast(startNode)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (nxt in adj[cur]) {
                if (visited.add(nxt)) queue.addLast(nxt)
            }
        }
        return visited
    }
}
