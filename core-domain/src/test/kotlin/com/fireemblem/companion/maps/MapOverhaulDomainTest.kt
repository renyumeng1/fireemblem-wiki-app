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
}
