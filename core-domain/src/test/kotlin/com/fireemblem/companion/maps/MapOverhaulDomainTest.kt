package com.fireemblem.companion.maps

import com.fireemblem.companion.personal.PersonalSnapshot
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapOverhaulDomainTest {
    private fun sampleChapter(id: String = "kai") = MapChapter(
        id = id,
        title = "凯伊篇",
        startNode = 0,
        cellPixels = 10.0,
        cellsPerTurn = 3.0,
        hoursPerTurn = 6.0,
    )

    private fun pt(id: String, node: Int?, type: String = "野菜", nativeName: String = id) = MapPoint(
        id = id,
        chapter = "kai",
        title = id,
        type = type,
        typeTitle = type,
        description = "",
        quests = "",
        position = MapCoordinate(node?.toDouble() ?: 0.0, 0.0),
        node = node,
        nativeName = nativeName,
    )

    @Test
    fun parsesSvgPathsIncludingCubicAndQuadAndRelativeCommands() {
        val cmds = SvgPathParser.parse("M10.5 20 C11 21 12 22 13 23 l5 0 Q20 25 22 30 Z")
        assertEquals(5, cmds.size)
        assertEquals(SvgPathCommand.MoveTo(10.5f, 20f), cmds[0])
        assertEquals(SvgPathCommand.CubicTo(11f, 21f, 12f, 22f, 13f, 23f), cmds[1])
        assertEquals(SvgPathCommand.LineTo(18f, 23f), cmds[2])
        assertEquals(SvgPathCommand.QuadTo(20f, 25f, 22f, 30f), cmds[3])
        assertEquals(SvgPathCommand.Close, cmds[4])
    }

    @Test
    fun accessEvaluatorHandlesFameKaiForbiddenDiscoveryQuestAndStations() {
        val points = listOf(
            pt("kai|start", 0, "拠点", "Place_Start"),
            pt("kai|gate", 1, "関所", "Place_Gate"),
            pt("kai|blocked", 2, "関所", "Place_KaiBan"),
            pt("kai|quest_stop", 3, "ダンジョン", "Place_Quest"),
            pt("kai|island", 4, "神殿", "Place_Island"),
            pt("kai|unlinked", null, "道具", "Place_Float"),
        )
        val rules = mapOf(
            "Place_KaiBan" to MapPlaceRule("Place_KaiBan", "禁行関", null, true, false, emptyList(), emptyList(), emptyList(), null, emptyList()),
            "Place_Quest" to MapPlaceRule("Place_Quest", "任务窟", "Q_1", false, false, emptyList(), emptyList(), emptyList(), null, emptyList()),
            "Place_Island" to MapPlaceRule("Place_Island", "隐岛", null, false, false, emptyList(), emptyList(), emptyList(), null, emptyList()),
        )
        val roads = listOf(
            MapRoadRule(0, 0, 1, 10.0, requiredFame = 0, directed = false, shapeId = 10),
            MapRoadRule(1, 0, 2, 10.0, requiredFame = 0, directed = false, shapeId = 11),
            MapRoadRule(2, 1, 3, 15.0, requiredFame = 0, directed = false, shapeId = 12, discoveryAny = setOf("Place_Bridge")),
        )
        val shapes = listOf(
            MapRoadShape(10, "path", "M0 0 C1 1 2 2 3 3", 0, linked = true, visible = true, displayDirection = 0, reviewStatus = "", reviewNote = "", boundaryPlaces = emptyList(), discoveryAny = emptyList()),
            MapRoadShape(12, "path", "M3 3 C4 4 5 5 6 6", 0, linked = true, visible = true, displayDirection = 0, reviewStatus = "", reviewNote = "", boundaryPlaces = listOf("Place_Quest"), discoveryAny = listOf("Place_Bridge")),
        )
        val station = MapStationRecord("S1", "Place_Start", "Place_Island", "kai|start", "kai|island", "起", "岛", emptyList(), 500, 2, false, emptyList(), null)

        val restricted = MapAccessEvaluator.evaluate(
            MapAccessInput(
                chapter = sampleChapter("kai"),
                nodeCount = 5,
                points = points,
                fameByPointId = mapOf("kai|gate" to 3),
                placeRules = rules,
                questsById = mapOf("Q_1" to MapQuestRecord("Q_1", "前置委托", "", "", "kai", 1, 1, 1, 1, emptyList(), 0, 0, null, emptyList())),
                roads = roads,
                roadShapes = shapes,
                stations = listOf(station),
                fameLimit = 1,
                tasksEnabled = true,
                strictMode = true,
                journey = MapJourneyState("kai", fame = 1),
            ),
        )

        assertTrue("kai|gate" in restricted.directBlockedPins)
        assertTrue("kai|blocked" in restricted.blockedPins)
        assertTrue("kai|quest_stop" in restricted.blockedPins)
        assertTrue("kai|island" in restricted.blockedPins)
        assertTrue("kai|unlinked" in restricted.unknownPins)
        assertTrue(12 in restricted.mutedShapeIds)
        assertFalse(restricted.stationAvailability.single().isAvailable)

        // Unlock fame, discovery, quest, passage override and station confirmation
        val unlocked = MapAccessEvaluator.evaluate(
            MapAccessInput(
                chapter = sampleChapter("kai"),
                nodeCount = 5,
                points = points,
                fameByPointId = mapOf("kai|gate" to 3),
                placeRules = rules,
                questsById = mapOf("Q_1" to MapQuestRecord("Q_1", "前置委托", "", "", "kai", 1, 1, 1, 1, emptyList(), 0, 0, null, emptyList())),
                roads = roads,
                roadShapes = shapes,
                stations = listOf(station),
                fameLimit = 5,
                tasksEnabled = true,
                strictMode = true,
                journey = MapJourneyState(
                    chapterId = "kai",
                    fame = 5,
                    confirmedDiscoveries = setOf("Place_Bridge"),
                    completedQuestIds = setOf("Q_1"),
                    confirmedStationIds = setOf("S1"),
                ),
            ),
        )

        assertFalse("kai|gate" in unlocked.blockedPins)
        assertTrue("kai|blocked" in unlocked.blockedPins)
        assertFalse("kai|quest_stop" in unlocked.blockedPins)
        assertFalse("kai|island" in unlocked.blockedPins)
        assertTrue(unlocked.stationAvailability.single().isAvailable)
        assertEquals(1, unlocked.usableStationEdges.size)
    }

    @Test
    fun collectionPlannerCombinesStationsAndReportsMissingMaterialsAndRuns2Opt() {
        val points = listOf(
            pt("kai|start", 0, "拠点"),
            pt("kai|near", 1, "野菜"),
            pt("kai|mid", 2, "魚"),
            pt("kai|far", 3, "鉱石"),
            pt("kai|island", 4, "道具"),
            pt("kai|float", null, "道具"),
        ).associateBy { it.id }

        // Graph: 0 -> 1 (10), 1 -> 2 (10), 2 -> 3 (10); station 0 -> 4 (fare 400)
        val roads = listOf(
            MapRoadRule(0, 0, 1, 10.0, 0, directed = false, shapeId = 0),
            MapRoadRule(1, 1, 2, 10.0, 0, directed = false, shapeId = 1),
            MapRoadRule(2, 2, 3, 20.0, 0, directed = false, shapeId = 2),
        )
        val stationEdges = listOf(MapStationEdge("S_ISLAND", 0, 4, 400, "起点", "孤岛"))
        val targets = listOf(
            MapCollectionTarget("m1", "麦子", listOf("kai|near", "kai|mid")),
            MapCollectionTarget("m2", "鲈鱼", listOf("kai|mid")),
            MapCollectionTarget("m3", "秘银", listOf("kai|island")),
            MapCollectionTarget("m4", "幻之物", listOf("kai|float")),
        )

        val itinerary = MapCollectionPlanner.planCollection(
            chapter = sampleChapter(),
            nodeCount = 5,
            pointsById = points,
            roads = roads,
            targets = targets,
            startNode = 0,
            startTitle = "起点",
            stationEdges = stationEdges,
        )

        assertEquals(listOf("幻之物"), itinerary.missingMaterials)
        assertEquals(400, itinerary.totalFare)
        assertTrue(itinerary.stops.isNotEmpty())
        assertTrue(itinerary.legs.any { it.mode == MapRouteLeg.Mode.STATION && it.fare == 400 })
        assertTrue(itinerary.stops.flatMap { it.coveredMaterials }.containsAll(listOf("麦子", "鲈鱼", "秘银")))

        // Verify A->B route through station works too
        val direct = MapCollectionPlanner.planRoute(
            chapter = sampleChapter(),
            nodeCount = 5,
            roads = roads,
            startPoint = points.getValue("kai|start"),
            endPoint = points.getValue("kai|island"),
            stationEdges = stationEdges,
        )
        assertNotNull(direct)
        assertEquals(400, direct!!.totalFare)
        assertNull(
            MapCollectionPlanner.planRoute(
                chapter = sampleChapter(),
                nodeCount = 5,
                roads = roads,
                startPoint = points.getValue("kai|start"),
                endPoint = points.getValue("kai|float"),
            ),
        )
    }

    @Test
    fun personalCodecsRoundTripAndIsolateByProfile() {
        val dev = UUID.randomUUID().toString()
        val bookmark = MapPointBookmark("p1", "kai|start", "起点", starred = true, note = "买回复药")
        val journey = MapChapterJourneyRecord("p1", "kai", fame = 4, setOf("Place_Bridge"), setOf("Place_KaiBan"), setOf("Q1"), setOf("S1"))
        val route = SavedMapRouteRecord(UUID.randomUUID().toString(), "p1", "kai", "日常采集", "kai|start", null, listOf("m1", "m2"), "2轮 12小时", listOf("S1"))

        var snap = PersonalSnapshot(emptyList())
        snap = snap.edit(MapPointBookmark.entityId("p1", "kai|start"), MapPointBookmark.KIND, dev, bookmark.payload())
        snap = snap.edit(MapChapterJourneyRecord.entityId("p1", "kai"), MapChapterJourneyRecord.KIND, dev, journey.payload())
        snap = snap.edit(route.entityId, SavedMapRouteRecord.KIND, dev, route.payload())

        val decodedSnap = PersonalSnapshot.decode(snap.encode())
        val bmMap = MapPointBookmark.readAll(decodedSnap, "p1")
        assertEquals(bookmark, bmMap["kai|start"])
        assertTrue(MapPointBookmark.readAll(decodedSnap, "p2").isEmpty())

        val readJourney = MapChapterJourneyRecord.read(decodedSnap, "p1", "kai")
        assertEquals(4, readJourney.fame)
        assertEquals(setOf("S1"), readJourney.confirmedStationIds)

        val readRoutes = SavedMapRouteRecord.readAll(decodedSnap, "p1")
        assertEquals(1, readRoutes.size)
        assertEquals(listOf("m1", "m2"), readRoutes.single().materialIds)
    }

    @Test
    fun expressCarriageModeOptimizesMinimumTurnsWithinGoldBudget() {
        // chapter: cellPixels=10, cellsPerTurn=3 -> 30 px per turn
        // Walk path: 0 -> 1 (60px, 2t) -> 2 (30px, 1t) -> 3 (120px, 4t) -> 4 (30px, 1t)
        // Station S1: 0 -> 2 (fare 200G, saves 1 turn vs walking 60+30=90px->3t vs 60->2t? wait 0->1->2 saves 2t vs 0->2; better test:)
        // Better distinct test:
        // Start=0. Target A only at node 1 (far=90px, 3t walk) OR node 3?
        // Let's build explicit 2-hop budget competition:
        // Walk: 0 --(60px = 2t)--> 1 [Mat A]; 1 --(150px = 5t)--> 2 [Mat B]
        // Station S1: 0 -> 1 (fare 200G, direct 0 walk turns, saves 2 turns!)
        // Station S2: 1 -> 2 (fare 300G, direct 0 walk turns, saves 5 turns!)
        val points = listOf(
            pt("kai|s", 0, "拠点"),
            pt("kai|a", 1, "野菜"),
            pt("kai|b", 2, "鉱石"),
        ).associateBy { it.id }
        val roads = listOf(
            MapRoadRule(0, 0, 1, 60.0, 0, directed = false, shapeId = 0),
            MapRoadRule(1, 1, 2, 150.0, 0, directed = false, shapeId = 1),
        )
        val stationEdges = listOf(
            MapStationEdge("S_SHORT", 0, 1, 200, "起点", "甲"),
            MapStationEdge("S_LONG", 1, 2, 300, "甲", "乙"),
        )
        val targets = listOf(
            MapCollectionTarget("mA", "甲矿", listOf("kai|a")),
            MapCollectionTarget("mB", "乙矿", listOf("kai|b")),
        )

        // With 300G budget: skip S_SHORT (200G), spend 300G on S_LONG -> 2 turns + 0 turns = 2 turns (vs walk 7 turns!)
        val budget300 = MapCollectionPlanner.planCollection(
            chapter = sampleChapter(),
            nodeCount = 3,
            pointsById = points,
            roads = roads,
            targets = targets,
            startNode = 0,
            startTitle = "起点",
            stationEdges = stationEdges,
            options = MapPlanningOptions(CarriageUseMode.AUTO, goldBudget = 300),
        )
        assertEquals(2, budget300.totalTurns)
        assertEquals(300, budget300.totalFare)
        assertEquals(1, budget300.carriageRideCount)
        assertEquals(7, budget300.walkOnlyTurns)
        assertEquals(0, budget300.unlimitedCarriageTurns)
        assertEquals(500, budget300.unlimitedCarriageFare)

        // With 100G budget: cannot afford any carriage -> 7 turns walk
        val budget100 = MapCollectionPlanner.planCollection(
            chapter = sampleChapter(),
            nodeCount = 3,
            pointsById = points,
            roads = roads,
            targets = targets,
            startNode = 0,
            startTitle = "起点",
            stationEdges = stationEdges,
            options = MapPlanningOptions(CarriageUseMode.AUTO, goldBudget = 100),
        )
        assertEquals(7, budget100.totalTurns)
        assertEquals(0, budget100.totalFare)
        assertEquals(0, budget100.carriageRideCount)

        // With cycle turns enabled (+1 turn per ride): S_SHORT saves 1 turn (2 -> 1), S_LONG saves 4 turns (5 -> 1)
        val cycleCounted = MapCollectionPlanner.planCollection(
            chapter = sampleChapter(),
            nodeCount = 3,
            pointsById = points,
            roads = roads,
            targets = targets,
            startNode = 0,
            startTitle = "起点",
            stationEdges = stationEdges,
            options = MapPlanningOptions(CarriageUseMode.AUTO, goldBudget = null, carriageTurnsPerRide = 1),
        )
        assertEquals(2, cycleCounted.totalTurns)
        assertEquals(500, cycleCounted.totalFare)
    }

    @Test
    fun turnPlannerSwitchesCandidateSpotAndSkipsUnnecessaryFareOnSameTurnWalk() {
        // Material A is available at:
        // - node 1 (reachable via 2 turns walk from start, nowhere near B)
        // - node 4 (right next to station destination 3: 10px = 1 turn)
        // Material B is also near node 4 (node 5, 10px from 4 -> combined with 3->4->5!).
        // Also node 6 is 10px (1 turn) from 0, with a redundant 100G station 0->6 (0 px) that yields same 1 turn? No, 0px=0t < 1t.
        // Instead test 20px (1 turn walk) + station 0->6 (fare 100) + carriageTurnsPerRide=1 (1 turn): must pick 0G walk!
        val points = listOf(
            pt("kai|start", 0, "拠点"),
            pt("kai|far_solo", 1, "野菜"),
            pt("kai|st_in", 2, "駅"),
            pt("kai|st_out", 3, "駅"),
            pt("kai|hub_a", 4, "野菜"),
            pt("kai|hub_b", 5, "鉱石"),
            pt("kai|near", 6, "魚"),
        ).associateBy { it.id }

        val roads = listOf(
            MapRoadRule(0, 0, 1, 60.0, 0, directed = false, shapeId = 0),    // 2 turns
            MapRoadRule(1, 0, 2, 10.0, 0, directed = false, shapeId = 1),    // to station (1 cell)
            MapRoadRule(2, 3, 4, 10.0, 0, directed = false, shapeId = 2),    // 1 cell after station
            MapRoadRule(3, 4, 5, 10.0, 0, directed = false, shapeId = 3),    // +1 turn to hub_b
            MapRoadRule(4, 1, 4, 240.0, 0, directed = false, shapeId = 4),   // 8 turns long walk
            MapRoadRule(5, 0, 6, 20.0, 0, directed = false, shapeId = 5),    // 2 cells = 1 turn walk
        )
        val stationEdges = listOf(
            MapStationEdge("S_HUB", 2, 3, 250, "东站", "西站"),
            MapStationEdge("S_WASTE", 0, 6, 100, "起点", "近点", cycle = 1),
        )

        // Direct A->B to node 6 when cycle turn = 1: walk = 1 turn 0G beats carriage = 1 turn 100G!
        val directNear = MapCollectionPlanner.planRoute(
            chapter = sampleChapter(),
            nodeCount = 7,
            roads = roads,
            startPoint = points.getValue("kai|start"),
            endPoint = points.getValue("kai|near"),
            stationEdges = stationEdges,
            options = MapPlanningOptions(CarriageUseMode.AUTO, carriageTurnsPerRide = 1),
        )!!
        assertEquals(1, directNear.totalTurns)
        assertEquals(0, directNear.totalFare)

        // Collection for [Mat A (node 1 or 4), Mat B (node 5)]: must choose hub_a(4) via carriage + hub_b(5) = 2 turns instead of visiting far_solo(1)!
        val collection = MapCollectionPlanner.planCollection(
            chapter = sampleChapter(),
            nodeCount = 7,
            pointsById = points,
            roads = roads,
            targets = listOf(
                MapCollectionTarget("mA", "麦子", listOf("kai|far_solo", "kai|hub_a")),
                MapCollectionTarget("mB", "矿石", listOf("kai|hub_b")),
            ),
            startNode = 0,
            startTitle = "起点",
            stationEdges = stationEdges,
        )
        assertEquals(2, collection.totalTurns)
        assertEquals(250, collection.totalFare)
        assertEquals(listOf("kai|hub_a", "kai|hub_b"), collection.stops.map { it.pinId })
    }

    @Test
    fun accessEvaluatorExpressEdgesRespectHardBlocksWhileEnablingUnconfirmedStations() {
        val points = listOf(
            pt("kai|start", 0, "駅", "S_Start"),
            pt("kai|ok", 1, "駅", "S_Ok"),
            pt("kai|ban", 2, "駅", "S_Ban"),
        )
        val roads = listOf(
            MapRoadRule(0, 0, 1, 150.0, 0, directed = false, shapeId = 0),
            MapRoadRule(1, 0, 2, 150.0, 0, directed = false, shapeId = 1),
        )
        val stations = listOf(
            MapStationRecord("S_Q", "S_Start", "S_Ok", "kai|start", "kai|ok", "起", "可", emptyList(), 200, 1, false, emptyList(), "Q_UN"),
            MapStationRecord("S_KAI_BAN", "S_Start", "S_Ban", "kai|start", "kai|ban", "起", "禁", emptyList(), 300, 1, true, emptyList(), null),
        )
        val acc = MapAccessEvaluator.evaluate(
            MapAccessInput(
                chapter = sampleChapter("kai"),
                nodeCount = 3,
                points = points,
                questsById = mapOf("Q_UN" to MapQuestRecord("Q_UN", "挡路的东西", "", "", "kai", 1, 1, 1, 1, emptyList(), 0, 0, null, emptyList())),
                roads = roads,
                stations = stations,
                strictMode = false,
                journey = MapJourneyState("kai"),
            ),
        )
        assertTrue(acc.usableStationEdges.isEmpty())
        assertEquals(1, acc.expressStationEdges.size)
        assertEquals("S_Q", acc.expressStationEdges.single().stationId)
        assertTrue(acc.expressStationEdges.single().advisoryNote?.contains("挡路的东西") == true)

        // Heuristic multi-target (> 7 materials) test with budget constraint
        val manyPoints = (0..10).map { idx -> pt("kai|p$idx", idx, "野菜") }.associateBy { it.id }
        val manyRoads = (0 until 10).map { idx -> MapRoadRule(idx, idx, idx + 1, 30.0, 0, directed = false, shapeId = idx) }
        val manyTargets = (1..8).map { idx -> MapCollectionTarget("t$idx", "素$idx", listOf("kai|p$idx")) }
        val manySol = MapCollectionPlanner.planCollection(
            chapter = sampleChapter(),
            nodeCount = 11,
            pointsById = manyPoints,
            roads = manyRoads,
            targets = manyTargets,
            startNode = 0,
            startTitle = "起",
            stationEdges = listOf(MapStationEdge("S_JUMP", 0, 8, 200, "起", "末")),
            options = MapPlanningOptions(CarriageUseMode.AUTO, goldBudget = 200),
        )
        assertTrue(manySol.stops.flatMap { it.coveredMaterials }.size == 8)
        assertEquals(200, manySol.totalFare)
        assertTrue((manySol.walkOnlyTurns ?: Int.MAX_VALUE) > manySol.totalTurns)
    }
}
