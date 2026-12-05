package com.fireemblem.companion.maps

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.text.Normalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class MapChapterBundle(
    val chapter: MapChapter,
    val graph: MapGraph,
    val summaries: List<MapPointRichSummary>,
    val roadShapes: List<MapRoadShape>,
    val roadCircles: List<MapRoadCircle>,
    val roadRules: List<MapRoadRule>,
    val placeKeysByPointId: Map<String, String>,
    val fameByPointId: Map<String, Int>,
)

class MapRepository private constructor(private val database: SQLiteDatabase) : AutoCloseable {
    val width: Double = metadata("width").toDouble()
    val height: Double = metadata("height").toDouble()
    val terrainSha256: String = metadata("terrain_sha256")
    val rect: MapRect = run {
        val rx = optionalMetadata("rect_x")?.toDoubleOrNull() ?: 0.0
        val ry = optionalMetadata("rect_y")?.toDoubleOrNull() ?: 0.0
        val rw = optionalMetadata("rect_w")?.toDoubleOrNull() ?: width
        val rh = optionalMetadata("rect_h")?.toDoubleOrNull() ?: height
        MapRect(rx, ry, rw, rh)
    }
    val cityImageAsset: String = optionalMetadata("city_image").orEmpty().ifBlank { "interiors/capital.webp" }
    val cityWidth: Double = optionalMetadata("city_width")?.toDoubleOrNull() ?: 4096.0
    val cityHeight: Double = optionalMetadata("city_height")?.toDoubleOrNull() ?: 4096.0
    val wikiContentVersion: String? = optionalMetadata("wiki_content_version")

    val chapters: List<MapChapter> = database.rawQuery(
        "SELECT id,title,start_node,cell_px,cells_per_turn,hours_per_turn FROM chapters ORDER BY rowid",
        null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    MapChapter(
                        id = cursor.getString(0),
                        title = cursor.getString(1),
                        startNode = cursor.getInt(2),
                        cellPixels = cursor.getDouble(3),
                        cellsPerTurn = cursor.getDouble(4),
                        hoursPerTurn = cursor.getDouble(5),
                    ),
                )
            }
        }
    }

    private val cachedRichTypes: List<MapPointType> by lazy { loadRichTypes() }
    private val cachedMaterials: List<MapMaterialSummary> by lazy { loadMaterials() }
    private val cachedPlaceRules: Map<String, MapPlaceRule> by lazy { loadPlaceRules() }
    private val cachedQuests: List<MapQuestRecord> by lazy { loadQuests() }
    private val cachedStations: List<MapStationRecord> by lazy { loadStations() }
    private val cachedCommands: List<MapCommandRecord> by lazy { loadCommands() }
    private val cachedStoryOpenings: List<MapStoryOpeningRecord> by lazy { loadStoryOpenings() }
    private val cachedForces: List<MapForceRecord> by lazy { loadForces() }
    private val cachedCityPoints: List<MapCityPoint> by lazy { loadCityPoints() }
    private val chapterBundleCache = HashMap<String, MapChapterBundle>()

    fun types(): List<Pair<String, String>> = richTypes().map { it.id to it.title }

    fun richTypes(): List<MapPointType> = cachedRichTypes

    fun materials(): List<MapMaterialSummary> = cachedMaterials

    fun placeRules(): Map<String, MapPlaceRule> = cachedPlaceRules

    fun questsMap(): Map<String, MapQuestRecord> = cachedQuests.associateBy { it.id }

    fun stations(): List<MapStationRecord> = cachedStations

    fun commands(): List<MapCommandRecord> = cachedCommands

    fun storyOpenings(): List<MapStoryOpeningRecord> = cachedStoryOpenings

    fun cityData(): MapCityData = MapCityData(cityImageAsset, cityWidth, cityHeight, cachedCityPoints)

    fun points(chapter: String, query: String = "", type: String? = null): List<MapPoint> =
        richPoints(chapter = chapter, query = query, type = type).map { it.point }

    fun richPoints(
        chapter: String,
        query: String = "",
        type: String? = null,
        facet: String? = null,
        materialId: String? = null,
    ): List<MapPointRichSummary> {
        val bundle = loadChapterBundle(chapter)
        val normQuery = normalizeSearch(query)
        return bundle.summaries.filter { item ->
            (type == null || item.point.type == type) &&
                (facet == null || facet in item.facets) &&
                (materialId == null || materialId in item.materialIds) &&
                (normQuery.isBlank() || matchesQuery(item, normQuery))
        }
    }

    @Synchronized
    fun loadChapterBundle(chapterId: String): MapChapterBundle {
        chapterBundleCache[chapterId]?.let { return it }
        val chapter = chapters.first { it.id == chapterId }
        val graph = graph(chapterId)

        // Load road shapes, road circles, and road rules with shape_id
        val shapes = database.rawQuery(
            "SELECT id,kind,path_d,required_fame,linked,visible,display_direction,review_status,review_note,boundary_places_json,discovery_any_json " +
                "FROM road_shapes WHERE chapter=? ORDER BY id",
            arrayOf(chapterId),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        MapRoadShape(
                            id = c.getInt(0),
                            kind = c.getString(1),
                            pathD = c.getString(2),
                            requiredFame = c.getInt(3),
                            linked = c.getInt(4) == 1,
                            visible = c.getInt(5) == 1,
                            displayDirection = c.getInt(6),
                            reviewStatus = c.getString(7),
                            reviewNote = c.getString(8),
                            boundaryPlaces = parseStringList(c.getString(9)),
                            discoveryAny = parseStringList(c.getString(10)),
                        ),
                    )
                }
            }
        }

        val circles = database.rawQuery(
            "SELECT node_id,x,y,r FROM road_circles WHERE chapter=? ORDER BY node_id",
            arrayOf(chapterId),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(MapRoadCircle(c.getInt(0), c.getDouble(1), c.getDouble(2), c.getDouble(3)))
                }
            }
        }

        val discoveriesByEdge = loadEdgeDiscoveries(chapterId)
        val roadRules = database.rawQuery(
            "SELECT id,start_node,end_node,distance,need,directed,shape_id FROM edges WHERE chapter=? ORDER BY id",
            arrayOf(chapterId),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val eid = c.getInt(0)
                    add(
                        MapRoadRule(
                            edgeIndex = eid,
                            from = c.getInt(1),
                            to = c.getInt(2),
                            distance = c.getDouble(3),
                            requiredFame = c.getInt(4),
                            directed = c.getInt(5) == 1,
                            shapeId = c.getInt(6),
                            discoveryAny = discoveriesByEdge[eid].orEmpty(),
                        ),
                    )
                }
            }
        }

        // Load chapter points
        data class RawPointRow(
            val point: MapPoint,
            val placeKey: String,
            val supplementDesc: String,
            val fameNeed: Int?,
            val hasCityMap: Boolean,
            val chestItems: List<String>,
            val chestCount: Int?,
            val chestNote: String,
        )

        val rawPoints = database.rawQuery(
            "SELECT p.id,p.chapter,p.title,p.type,t.title,p.description,p.quests,p.x,p.y,p.node,p.native_name," +
                "p.place_key,p.supplement_description,p.fame_need,p.has_city_map,p.chest_items_json,p.chest_count,p.chest_note " +
                "FROM points p JOIN point_types t ON t.id=p.type WHERE p.chapter=? ORDER BY p.title,p.id",
            arrayOf(chapterId),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val point = MapPoint(
                        id = c.getString(0),
                        chapter = c.getString(1),
                        title = c.getString(2),
                        type = c.getString(3),
                        typeTitle = c.getString(4),
                        description = c.getString(5),
                        quests = c.getString(6),
                        position = MapCoordinate(c.getDouble(7), c.getDouble(8)),
                        node = if (c.isNull(9)) null else c.getInt(9),
                        nativeName = c.getString(10),
                    )
                    add(
                        RawPointRow(
                            point = point,
                            placeKey = c.getString(11),
                            supplementDesc = c.getString(12),
                            fameNeed = if (c.isNull(13)) null else c.getInt(13),
                            hasCityMap = c.getInt(14) == 1,
                            chestItems = parseStringList(c.getString(15)),
                            chestCount = if (c.isNull(16)) null else c.getInt(16),
                            chestNote = c.getString(17),
                        ),
                    )
                }
            }
        }

        // Batch-load materials attached to points in this chapter
        val matsByPoint = mutableMapOf<String, MutableList<Pair<String, MapMaterialSummary>>>()
        val matLookup = cachedMaterials.associateBy { it.id }
        database.rawQuery(
            "SELECT pm.point_id, pm.material_id FROM point_materials pm JOIN points p ON p.id=pm.point_id WHERE p.chapter=?",
            arrayOf(chapterId),
        ).use { c ->
            while (c.moveToNext()) {
                val pid = c.getString(0)
                val mid = c.getString(1)
                val mat = matLookup[mid] ?: continue
                matsByPoint.getOrPut(pid) { mutableListOf() }.add(mid to mat)
            }
        }

        // Batch-load place_exploration_items counts/flags/top items
        data class ExplStats(var count: Int = 0, var rare: Boolean = false, var first: Boolean = false, var cond: Boolean = false, val names: MutableList<String> = mutableListOf(), val icons: MutableList<String> = mutableListOf(), val matIds: MutableSet<String> = mutableSetOf())
        val explByPlace = mutableMapOf<String, ExplStats>()
        database.rawQuery(
            "SELECT place_key,item_name,weight,is_rare,is_first,conditions_json,material_id,wiki_image_asset FROM place_exploration_items ORDER BY weight DESC,id",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val st = explByPlace.getOrPut(c.getString(0)) { ExplStats() }
                st.count++
                if (c.getInt(3) == 1) st.rare = true
                if (c.getInt(4) == 1) st.first = true
                if (parseStringList(c.getString(5)).isNotEmpty()) st.cond = true
                val name = c.getString(1)
                if (name.isNotBlank() && name !in st.names && st.names.size < 4) st.names.add(name)
                val img = c.getString(7)
                if (!img.isNullOrBlank() && img !in st.icons && st.icons.size < 4) st.icons.add(img)
                val mid = c.getString(6)
                if (!mid.isNullOrBlank()) st.matIds.add(mid)
            }
        }

        // Batch-load place_facilities summary facets
        data class FacStats(var weapons: Boolean = false, var items: Boolean = false, var market: Boolean = false, var forge: Boolean = false, var inn: Boolean = false, var restoration: Boolean = false, var animals: Boolean = false)
        val facByPlace = mutableMapOf<String, FacStats>()
        database.rawQuery("SELECT place_key,kind,rows_json FROM place_facilities", null).use { c ->
            while (c.moveToNext()) {
                val pKey = c.getString(0)
                val kind = c.getString(1)
                val rows = parseFacilityRows(c.getString(2))
                val st = facByPlace.getOrPut(pKey) { FacStats() }
                when (kind) {
                    "restoration" -> st.restoration = true
                    "animals" -> st.animals = true
                    "shops" -> {
                        for (row in rows) {
                            when (row.label) {
                                "设施" -> row.values.forEach { v ->
                                    when {
                                        v.text.contains("武器") -> st.weapons = true
                                        v.text.contains("道具") -> st.items = true
                                        v.text.contains("市场") -> st.market = true
                                    }
                                }
                                "锻造标记" -> if (row.values.any { (it.text.toIntOrNull() ?: 0) > 0 }) st.forge = true
                                "住宿金额原值" -> if (row.values.any { (it.text.toIntOrNull() ?: 0) > 0 }) st.inn = true
                            }
                        }
                    }
                }
            }
        }

        // Dungeon, recruitment counts
        val dungeonCounts = mutableMapOf<String, Int>()
        database.rawQuery("SELECT place_key,COUNT(*) FROM place_dungeons GROUP BY place_key", null).use { c ->
            while (c.moveToNext()) dungeonCounts[c.getString(0)] = c.getInt(1)
        }
        val recruitCounts = mutableMapOf<String, Int>()
        database.rawQuery("SELECT place_key,COUNT(*) FROM place_recruitment GROUP BY place_key", null).use { c ->
            while (c.moveToNext()) recruitCounts[c.getString(0)] = c.getInt(1)
        }

        // Stations per place
        val stationCounts = mutableMapOf<String, Int>()
        cachedStations.forEach { st ->
            stationCounts[st.fromPlace] = (stationCounts[st.fromPlace] ?: 0) + 1
            stationCounts[st.toPlace] = (stationCounts[st.toPlace] ?: 0) + 1
        }

        // Story openings per place
        val storyPlaces = mutableSetOf<String>()
        cachedStoryOpenings.filter { it.chapter == null || it.chapter == chapterId }.forEach { ev ->
            storyPlaces.addAll(ev.places)
        }

        // Quests per place (for this chapter or global)
        val questCountsByPlace = mutableMapOf<String, Int>()
        cachedQuests.filter { it.chapter == null || it.chapter == chapterId }.forEach { q ->
            q.places.forEach { pKey -> questCountsByPlace[pKey] = (questCountsByPlace[pKey] ?: 0) + 1 }
        }

        // Forces per place
        val forcePlaces = mutableSetOf<String>()
        cachedForces.forEach { f ->
            if (f.startPlace.isNotBlank()) forcePlaces.add(f.startPlace)
            forcePlaces.addAll(f.path)
        }

        val summaries = rawPoints.map { row ->
            val pt = row.point
            val pKey = row.placeKey
            val pointMats = matsByPoint[pt.id].orEmpty()
            val expl = explByPlace[pKey]
            val fac = facByPlace[pKey]
            val rule = cachedPlaceRules[pKey]
            val dCount = dungeonCounts[pKey] ?: 0
            val rCount = recruitCounts[pKey] ?: 0
            val sCount = stationCounts[pKey] ?: 0
            val qCount = questCountsByPlace[pKey] ?: if (pt.quests.isNotBlank()) 1 else 0

            val facets = buildSet {
                if (fac?.weapons == true) add("weapons")
                if (fac?.items == true) add("items")
                if (fac?.market == true) add("market")
                if (fac?.forge == true) add("forge")
                if (fac?.inn == true) add("inn")
                if (sCount > 0 || pt.type == "駅") add("station")
                if (pKey in storyPlaces) add("story")
                if (qCount > 0 || pt.quests.isNotBlank()) add("quest")
                if (fac?.restoration == true) add("restoration")
                if (pt.type == "関所" || row.fameNeed != null || rule != null && (rule.kaiForbidden || !rule.kaiQuest.isNullOrBlank() || rule.flags.isNotEmpty() || rule.gateFlags.isNotEmpty() || !rule.forceFlag.isNullOrBlank() || rule.forbidden)) add("gate")
                val unlocks = rule?.unlocks.orEmpty()
                if (unlocks.any { it.kind == "到达" || it.kind == "限定到达" }) add("arrival")
                if (unlocks.any { it.kind == "探索" }) add("exploreUnlock")
                if (unlocks.any { it.kind == "迷宫踏破" }) add("dungeonUnlock")
                if (expl?.rare == true) add("rare")
                if (expl?.first == true) add("first")
                if (expl?.cond == true) add("conditional")
                if (fac?.animals == true || pt.type in ANIMAL_TYPES) add("animal")
                if (dCount > 0) add("dungeonPools")
                if (rCount > 0) add("recruitment")
                if (row.hasCityMap) add("city")
                if (pKey in forcePlaces) add("forces")
            }

            val matTitles = (pointMats.map { it.second.title } + expl?.names.orEmpty()).distinct()
            val matIcons = (pointMats.mapNotNull { it.second.wikiImageAsset } + expl?.icons.orEmpty()).distinct()
            val matIds = (pointMats.map { it.first } + expl?.matIds.orEmpty()).distinct()

            MapPointRichSummary(
                point = pt,
                placeKey = pKey,
                fameNeed = row.fameNeed,
                hasCityMap = row.hasCityMap,
                chestCount = row.chestCount,
                chestNote = row.chestNote,
                chestItems = row.chestItems,
                supplementDescription = row.supplementDesc,
                primaryMaterials = matTitles,
                primaryMaterialIcons = matIcons,
                materialIds = matIds,
                facets = facets,
                questCount = qCount,
                explorationCount = expl?.count ?: 0,
                dungeonCount = dCount,
                recruitmentCount = rCount,
                stationCount = sCount,
            )
        }

        val placeKeysByPointId = rawPoints.associate { it.point.id to it.placeKey }
        val fameByPointId = rawPoints.mapNotNull { row -> row.fameNeed?.let { row.point.id to it } }.toMap()

        val bundle = MapChapterBundle(
            chapter = chapter,
            graph = graph,
            summaries = summaries,
            roadShapes = shapes,
            roadCircles = circles,
            roadRules = roadRules,
            placeKeysByPointId = placeKeysByPointId,
            fameByPointId = fameByPointId,
        )
        chapterBundleCache[chapterId] = bundle
        return bundle
    }

    fun pointDetail(chapterId: String, pointId: String): MapPointDetail? {
        val bundle = loadChapterBundle(chapterId)
        val summary = bundle.summaries.firstOrNull { it.point.id == pointId } ?: return null
        val pKey = summary.placeKey
        val matById = cachedMaterials.associateBy { it.id }
        val materials = summary.materialIds.mapNotNull { matById[it] }

        val explorationItems = if (pKey.isBlank()) emptyList() else {
            database.rawQuery(
                "SELECT group_id,item_id,item_name,weight,is_rare,is_first,conditions_json,material_id,wiki_entry_id,wiki_image_asset " +
                    "FROM place_exploration_items WHERE place_key=? ORDER BY weight DESC,id",
                arrayOf(pKey),
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            MapExplorationCandidate(
                                groupId = c.getString(0),
                                itemId = c.getString(1),
                                itemName = c.getString(2),
                                weight = c.getInt(3),
                                isRare = c.getInt(4) == 1,
                                isFirst = c.getInt(5) == 1,
                                conditions = parseStringList(c.getString(6)),
                                materialId = c.getString(7),
                                wikiEntryId = c.getString(8),
                                wikiImageAsset = c.getString(9),
                            ),
                        )
                    }
                }
            }
        }

        val facilities = if (pKey.isBlank()) emptyList() else {
            database.rawQuery(
                "SELECT kind,title,rows_json,note FROM place_facilities WHERE place_key=? ORDER BY id",
                arrayOf(pKey),
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            MapFacilityEntry(
                                kind = c.getString(0),
                                title = c.getString(1),
                                rows = parseFacilityRows(c.getString(2)),
                                note = c.getString(3),
                            ),
                        )
                    }
                }
            }
        }

        val dungeonItems = if (pKey.isBlank()) emptyList() else {
            database.rawQuery(
                "SELECT dungeon_config,pool_index,item_id,item_name,count,weight,conditions_json,wiki_entry_id,wiki_image_asset " +
                    "FROM place_dungeons WHERE place_key=? ORDER BY pool_index,weight DESC,id",
                arrayOf(pKey),
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            MapDungeonPoolItem(
                                dungeonConfig = c.getString(0),
                                poolIndex = c.getInt(1),
                                itemId = c.getString(2),
                                itemName = c.getString(3),
                                count = c.getInt(4),
                                weight = c.getInt(5),
                                conditions = parseStringList(c.getString(6)),
                                wikiEntryId = c.getString(7),
                                wikiImageAsset = c.getString(8),
                            ),
                        )
                    }
                }
            }
        }

        val chests = if (pKey.isBlank()) emptyList() else {
            database.rawQuery(
                "SELECT chest_id,items_json,item_ids_json,conditions_json FROM place_chests WHERE place_key=? ORDER BY id",
                arrayOf(pKey),
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            MapChestRecord(
                                chestId = c.getString(0),
                                items = parseStringList(c.getString(1)),
                                itemIds = parseStringList(c.getString(2)),
                                conditions = parseStringList(c.getString(3)),
                            ),
                        )
                    }
                }
            }
        }

        val recruitment = if (pKey.isBlank()) emptyList() else {
            database.rawQuery(
                "SELECT stage,legion_id,legion_name,grade,suppressed_by_json,wiki_entry_id FROM place_recruitment WHERE place_key=? ORDER BY stage,id",
                arrayOf(pKey),
            ).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            MapRecruitmentRecord(
                                stage = c.getInt(0),
                                legionId = c.getString(1),
                                legionName = c.getString(2),
                                grade = c.getString(3),
                                suppressedBy = parseStringList(c.getString(4)),
                                wikiEntryId = c.getString(5),
                            ),
                        )
                    }
                }
            }
        }

        val forces = if (pKey.isBlank()) emptyList() else {
            cachedForces.filter { it.startPlace == pKey || pKey in it.path }
        }
        val quests = if (pKey.isBlank()) emptyList() else {
            cachedQuests.filter { (it.chapter == null || it.chapter == chapterId) && pKey in it.places }
        }
        val openings = if (pKey.isBlank()) emptyList() else {
            cachedStoryOpenings.filter { (it.chapter == null || it.chapter == chapterId) && pKey in it.places }
        }

        val pointByPlace = bundle.summaries.mapNotNull { s ->
            s.placeKey.takeIf { it.isNotBlank() }?.let { it to s.point }
        }.toMap()
        val stations = cachedStations.filter { it.fromPlace == pKey || it.toPlace == pKey }.map { st ->
            st.copy(
                fromPointId = pointByPlace[st.fromPlace]?.id ?: st.fromPointId,
                toPointId = pointByPlace[st.toPlace]?.id ?: st.toPointId,
                fromTitle = pointByPlace[st.fromPlace]?.title ?: st.fromTitle ?: st.fromPlace,
                toTitle = pointByPlace[st.toPlace]?.title ?: st.toTitle ?: st.toPlace,
            )
        }

        val rule = cachedPlaceRules[pKey]?.let { r ->
            r.copy(unlocks = r.unlocks.map { u -> u.copy(linkedPointId = pointByPlace[u.fromPlace]?.id) })
        }

        val wikiLinks = database.rawQuery(
            "SELECT wiki_entry_id,chapter,point_id,relation_kind,detail FROM wiki_link_index WHERE point_id=?",
            arrayOf(pointId),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(MapWikiLinkEntry(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4)))
                }
            }
        }

        return MapPointDetail(
            summary = summary,
            materials = materials,
            explorationItems = explorationItems,
            facilities = facilities,
            dungeonItems = dungeonItems,
            chests = chests,
            recruitment = recruitment,
            forces = forces,
            quests = quests,
            storyOpenings = openings,
            stations = stations,
            rule = rule,
            wikiLinks = wikiLinks,
        )
    }

    fun findWikiLinks(wikiEntryId: String): List<MapWikiLinkEntry> {
        if (wikiEntryId.isBlank()) return emptyList()
        return database.rawQuery(
            "SELECT wiki_entry_id,chapter,point_id,relation_kind,detail FROM wiki_link_index WHERE wiki_entry_id=? ORDER BY chapter,relation_kind",
            arrayOf(wikiEntryId),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(MapWikiLinkEntry(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4)))
                }
            }
        }
    }

    fun findMaterialByTitleOrWikiId(titleOrId: String): MapMaterialSummary? {
        val norm = normalizeSearch(titleOrId)
        return cachedMaterials.firstOrNull {
            it.wikiEntryId == titleOrId || it.id == titleOrId || normalizeSearch(it.title) == norm
        }
    }

    fun findPointByPlaceOrTitle(chapterId: String, nameOrPlaceKey: String): MapPoint? {
        val norm = normalizeSearch(nameOrPlaceKey)
        val bundle = loadChapterBundle(chapterId)
        return bundle.summaries.firstOrNull {
            it.placeKey == nameOrPlaceKey ||
                normalizeSearch(it.point.title) == norm ||
                normalizeSearch(it.point.nativeName) == norm ||
                normalizeSearch(cachedPlaceRules[it.placeKey]?.displayName.orEmpty()) == norm
        }?.point
    }

    fun graph(chapterId: String): MapGraph {
        val chapter = chapters.first { it.id == chapterId }
        val nodes = database.rawQuery("SELECT x,y FROM nodes WHERE chapter=? ORDER BY id", arrayOf(chapterId)).use { cursor ->
            buildList { while (cursor.moveToNext()) add(MapCoordinate(cursor.getDouble(0), cursor.getDouble(1))) }
        }
        val discoveries = loadEdgeDiscoveries(chapterId)
        val roads = database.rawQuery(
            "SELECT id,start_node,end_node,distance,need,directed FROM edges WHERE chapter=? ORDER BY id",
            arrayOf(chapterId),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        MapRoad(
                            from = cursor.getInt(1),
                            to = cursor.getInt(2),
                            distance = cursor.getDouble(3),
                            requiredFame = cursor.getInt(4),
                            directed = cursor.getInt(5) == 1,
                            discoveryAny = discoveries[cursor.getInt(0)].orEmpty(),
                        ),
                    )
                }
            }
        }
        return MapGraph(chapter, nodes, roads)
    }

    private fun loadEdgeDiscoveries(chapterId: String): Map<Int, Set<String>> =
        database.rawQuery("SELECT edge_id,place FROM edge_discoveries WHERE chapter=?", arrayOf(chapterId)).use { cursor ->
            buildMap<Int, MutableSet<String>> {
                while (cursor.moveToNext()) {
                    getOrPut(cursor.getInt(0)) { mutableSetOf() }.add(cursor.getString(1))
                }
            }
        }

    private fun loadRichTypes(): List<MapPointType> =
        database.rawQuery(
            "SELECT id,title,color,icon,group_title,sort_order FROM point_types ORDER BY sort_order,id",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(MapPointType(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getInt(5)))
                }
            }
        }

    private fun loadMaterials(): List<MapMaterialSummary> {
        val pinsByMat = mutableMapOf<String, MutableList<String>>()
        database.rawQuery("SELECT material_id,point_id FROM point_materials", null).use { c ->
            while (c.moveToNext()) {
                pinsByMat.getOrPut(c.getString(0)) { mutableListOf() }.add(c.getString(1))
            }
        }
        return database.rawQuery(
            "SELECT id,title,category,effect,wiki_entry_id,wiki_image_asset FROM materials ORDER BY category,title",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    add(
                        MapMaterialSummary(
                            id = id,
                            title = c.getString(1),
                            category = c.getString(2),
                            effect = c.getString(3),
                            wikiEntryId = c.getString(4),
                            wikiImageAsset = c.getString(5),
                            pinIds = pinsByMat[id].orEmpty(),
                        ),
                    )
                }
            }
        }
    }

    private fun loadPlaceRules(): Map<String, MapPlaceRule> {
        val unlocksByPlace = mutableMapOf<String, MutableList<MapUnlockLink>>()
        database.rawQuery("SELECT place_key,from_place,display_name,kind FROM place_unlocks ORDER BY id", null).use { c ->
            while (c.moveToNext()) {
                unlocksByPlace.getOrPut(c.getString(0)) { mutableListOf() }
                    .add(MapUnlockLink(c.getString(1), c.getString(2), c.getString(3), null))
            }
        }
        return database.rawQuery(
            "SELECT place_key,display_name,kai_quest,kai_forbidden,forbidden,flags_json,gate_flags_json,gate_flag_groups_json,force_flag FROM place_rules",
            null,
        ).use { c ->
            buildMap {
                while (c.moveToNext()) {
                    val key = c.getString(0)
                    put(
                        key,
                        MapPlaceRule(
                            placeKey = key,
                            displayName = c.getString(1),
                            kaiQuest = c.getString(2),
                            kaiForbidden = c.getInt(3) == 1,
                            forbidden = c.getInt(4) == 1,
                            flags = parseStringList(c.getString(5)),
                            gateFlags = parseStringList(c.getString(6)),
                            gateFlagGroups = parseNestedStringList(c.getString(7)),
                            forceFlag = c.getString(8),
                            unlocks = unlocksByPlace[key].orEmpty(),
                        ),
                    )
                }
            }
        }
    }

    private fun loadQuests(): List<MapQuestRecord> =
        database.rawQuery(
            "SELECT id,name,description,goal,chapter,route_value,start_part,end_part,fame,rewards_json,gold,renown,wiki_entry_id,places_json FROM quests ORDER BY start_part,start_chapter,id",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        MapQuestRecord(
                            id = c.getString(0),
                            name = c.getString(1),
                            description = c.getString(2),
                            goal = c.getString(3),
                            chapter = c.getString(4),
                            routeValue = c.getInt(5),
                            startPart = c.getInt(6),
                            endPart = c.getInt(7),
                            fame = c.getInt(8),
                            rewards = parseStringList(c.getString(9)),
                            gold = c.getInt(10),
                            renown = c.getInt(11),
                            wikiEntryId = c.getString(12),
                            places = parseStringList(c.getString(13)),
                        ),
                    )
                }
            }
        }

    private fun loadStations(): List<MapStationRecord> =
        database.rawQuery(
            "SELECT id,from_place,to_place,via_json,fare,cycle,kai_forbidden,flags_json,quest_id FROM stations ORDER BY id",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        MapStationRecord(
                            id = c.getString(0),
                            fromPlace = c.getString(1),
                            toPlace = c.getString(2),
                            fromPointId = null,
                            toPointId = null,
                            fromTitle = null,
                            toTitle = null,
                            via = parseStringList(c.getString(3)),
                            fare = c.getInt(4),
                            cycle = c.getInt(5),
                            kaiForbidden = c.getInt(6) == 1,
                            flags = parseStringList(c.getString(7)),
                            questId = c.getString(8),
                        ),
                    )
                }
            }
        }

    private fun loadCommands(): List<MapCommandRecord> =
        database.rawQuery(
            "SELECT id,name,title_zh,character_id,turns,types_json,fame_json,quantities_json,salvation_quantity FROM place_commands ORDER BY id",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        MapCommandRecord(
                            id = c.getString(0),
                            name = c.getString(1),
                            titleZh = c.getString(2),
                            characterId = c.getString(3),
                            turns = c.getInt(4),
                            types = parseIntList(c.getString(5)),
                            fame = parseIntList(c.getString(6)),
                            quantities = parseIntList(c.getString(7)),
                            salvationQuantity = c.getInt(8),
                        ),
                    )
                }
            }
        }

    private fun loadStoryOpenings(): List<MapStoryOpeningRecord> =
        database.rawQuery(
            "SELECT id,chapter,timeline,kind,places_json,names_json,is_range,condition_count,section_flag_count FROM story_openings ORDER BY id",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        MapStoryOpeningRecord(
                            id = c.getString(0),
                            chapter = c.getString(1),
                            timeline = c.getString(2),
                            kind = c.getString(3),
                            places = parseStringList(c.getString(4)),
                            names = parseStringList(c.getString(5)),
                            isRange = c.getInt(6) == 1,
                            conditionCount = c.getInt(7),
                            sectionFlagCount = c.getInt(8),
                        ),
                    )
                }
            }
        }

    private fun loadForces(): List<MapForceRecord> =
        database.rawQuery(
            "SELECT id,scope,name,quest_id,start_place,path_json,morning_json,night_json FROM place_forces ORDER BY id",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        MapForceRecord(
                            id = c.getString(0),
                            scope = c.getString(1),
                            name = c.getString(2),
                            questId = c.getString(3),
                            startPlace = c.getString(4),
                            path = parseStringList(c.getString(5)),
                            morning = parseStringList(c.getString(6)),
                            night = parseStringList(c.getString(7)),
                        ),
                    )
                }
            }
        }

    private fun loadCityPoints(): List<MapCityPoint> =
        database.rawQuery(
            "SELECT id,name,locator,x,y,world_x,world_y,world_z FROM city_points ORDER BY id",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        MapCityPoint(
                            id = c.getInt(0),
                            name = c.getString(1),
                            locator = c.getString(2),
                            x = c.getDouble(3),
                            y = c.getDouble(4),
                            worldX = c.getDouble(5),
                            worldY = c.getDouble(6),
                            worldZ = c.getDouble(7),
                        ),
                    )
                }
            }
        }

    private fun matchesQuery(item: MapPointRichSummary, normQuery: String): Boolean {
        val pt = item.point
        if (normalizeSearch(pt.title).contains(normQuery)) return true
        if (normalizeSearch(pt.nativeName).contains(normQuery)) return true
        if (normalizeSearch(pt.typeTitle).contains(normQuery)) return true
        if (normalizeSearch(pt.description).contains(normQuery)) return true
        if (normalizeSearch(item.supplementDescription).contains(normQuery)) return true
        if (normalizeSearch(pt.quests).contains(normQuery)) return true
        if (item.primaryMaterials.any { normalizeSearch(it).contains(normQuery) }) return true
        if (item.chestItems.any { normalizeSearch(it).contains(normQuery) }) return true
        return false
    }

    private fun normalizeSearch(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase().replace(WHITESPACE_REGEX, " ").trim()

    private fun metadata(key: String): String =
        optionalMetadata(key) ?: error("地图元数据缺少：$key")

    private fun optionalMetadata(key: String): String? =
        database.rawQuery("SELECT value FROM metadata WHERE key=?", arrayOf(key)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private fun parseStringList(raw: String?): List<String> = runCatching {
        if (raw.isNullOrBlank()) return emptyList()
        Json.parseToJsonElement(raw).jsonArray.mapNotNull { el ->
            when (el) {
                is JsonObject -> el["name"]?.jsonPrimitive?.content ?: el.toString()
                else -> el.jsonPrimitive.content
            }.takeIf { it.isNotBlank() }
        }
    }.getOrDefault(emptyList())

    private fun parseNestedStringList(raw: String?): List<List<String>> = runCatching {
        if (raw.isNullOrBlank()) return emptyList()
        Json.parseToJsonElement(raw).jsonArray.map { inner ->
            inner.jsonArray.map { it.jsonPrimitive.content }
        }
    }.getOrDefault(emptyList())

    private fun parseIntList(raw: String?): List<Int> = runCatching {
        if (raw.isNullOrBlank()) return emptyList()
        Json.parseToJsonElement(raw).jsonArray.mapNotNull { it.jsonPrimitive.content.toIntOrNull() }
    }.getOrDefault(emptyList())

    private fun parseFacilityRows(raw: String?): List<MapFacilityRow> = runCatching {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = Json.parseToJsonElement(raw).jsonArray
        arr.map { el ->
            val obj = el.jsonObject
            val label = obj["label"]?.jsonPrimitive?.content.orEmpty()
            val vals = (obj["values"] as? JsonArray)?.map { vEl ->
                val vObj = vEl.jsonObject
                MapFacilityValue(
                    text = vObj["text"]?.jsonPrimitive?.content.orEmpty(),
                    isMaterial = vObj["material"]?.jsonPrimitive?.booleanOrNull == true,
                    nativeId = vObj["nativeId"]?.jsonPrimitive?.content,
                    placeId = vObj["placeId"]?.jsonPrimitive?.content,
                )
            }.orEmpty()
            MapFacilityRow(label, vals)
        }
    }.getOrDefault(emptyList())

    override fun close() = database.close()

    companion object {
        private val ANIMAL_TYPES = setOf("馬", "オルニウス", "ペガサス", "ドラゴン")
        private val WHITESPACE_REGEX = Regex("\\s+")

        @Synchronized
        fun open(context: Context): MapRepository {
            val hash = context.assets.open("world-map/maps.sha256").bufferedReader().use { it.readText().trim() }
            check(Regex("[0-9a-f]{64}").matches(hash))
            val root = File(context.noBackupFilesDir, "map-databases").apply { mkdirs() }
            val targetName = "maps-$hash.db"
            val target = File(root, targetName)
            fun digest(file: File): String {
                val checksum = MessageDigest.getInstance("SHA-256")
                file.inputStream().use { input ->
                    val buffer = ByteArray(65536)
                    var count = input.read(buffer)
                    while (count >= 0) {
                        checksum.update(buffer, 0, count)
                        count = input.read(buffer)
                    }
                }
                return checksum.digest().joinToString("") { "%02x".format(it) }
            }
            if (!target.isFile || digest(target) != hash) {
                val staged = File.createTempFile("stage-", ".db", root)
                try {
                    context.assets.open("world-map/maps.db").use { input ->
                        FileOutputStream(staged).use { input.copyTo(it); it.fd.sync() }
                    }
                    check(digest(staged) == hash) { "地图资料校验失败" }
                    validate(staged).close()
                    Files.move(staged.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                    root.listFiles()?.filter { it.name.startsWith("maps-") && it.name.endsWith(".db") && it.name != targetName }?.forEach {
                        it.delete()
                    }
                } finally {
                    staged.delete()
                }
            }
            val database = validate(target)
            return try {
                MapRepository(database)
            } catch (error: Exception) {
                database.close()
                throw error
            }
        }

        private fun validate(file: File): SQLiteDatabase {
            val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                check(database.version == 2) { "Unsupported map schema version: ${database.version}" }
                database.rawQuery("PRAGMA application_id", null).use {
                    check(it.moveToFirst() && it.getInt(0) == 0x46454D50)
                }
                database.rawQuery("PRAGMA quick_check", null).use {
                    check(it.moveToFirst() && it.getString(0) == "ok")
                }
                database.rawQuery("PRAGMA foreign_key_check", null).use {
                    check(!it.moveToFirst())
                }
                return database
            } catch (error: Exception) {
                database.close()
                throw error
            }
        }
    }
}
