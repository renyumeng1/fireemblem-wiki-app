package com.fireemblem.companion.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fireemblem.companion.maps.MapAccessEvaluator
import com.fireemblem.companion.maps.CarriageUseMode
import com.fireemblem.companion.maps.MapAccessInput
import com.fireemblem.companion.maps.MapAccessResult
import com.fireemblem.companion.maps.MapChapter
import com.fireemblem.companion.maps.MapChapterBundle
import com.fireemblem.companion.maps.MapChapterJourneyRecord
import com.fireemblem.companion.maps.MapCityData
import com.fireemblem.companion.maps.MapCollectionPlanner
import com.fireemblem.companion.maps.MapCollectionTarget
import com.fireemblem.companion.maps.MapCommandRecord
import com.fireemblem.companion.maps.MapIconAssets
import com.fireemblem.companion.maps.MapIconSet
import com.fireemblem.companion.maps.MapImageExporter
import com.fireemblem.companion.maps.MapMaterialSummary
import com.fireemblem.companion.maps.MapPlaceRule
import com.fireemblem.companion.maps.MapPlannedItinerary
import com.fireemblem.companion.maps.MapPlanningOptions
import com.fireemblem.companion.maps.MapPoint
import com.fireemblem.companion.maps.MapPointBookmark
import com.fireemblem.companion.maps.MapPointDetail
import com.fireemblem.companion.maps.MapPointRichSummary
import com.fireemblem.companion.maps.MapPointType
import com.fireemblem.companion.maps.MapQuestRecord
import com.fireemblem.companion.maps.MapRect
import com.fireemblem.companion.maps.MapRepository
import com.fireemblem.companion.maps.MapStationEdge
import com.fireemblem.companion.maps.MapStationRecord
import com.fireemblem.companion.maps.SavedMapRouteRecord
import com.fireemblem.companion.personal.PersonalRevision
import com.fireemblem.companion.personal.PersonalSnapshot
import com.fireemblem.companion.personal.PersonalStore
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class WorldMapLaunchRequest(
    val chapterId: String? = null,
    val pointId: String? = null,
    val materialQuery: String? = null,
    val collectionMaterials: List<String> = emptyList(),
)

private data class LoadedMapEnvironment(
    val repository: MapRepository,
    val chapters: List<MapChapter>,
    val richTypes: List<MapPointType>,
    val typesById: Map<String, MapPointType>,
    val materials: List<MapMaterialSummary>,
    val placeRules: Map<String, MapPlaceRule>,
    val questsById: Map<String, MapQuestRecord>,
    val stations: List<MapStationRecord>,
    val commands: List<MapCommandRecord>,
    val cityData: MapCityData,
    val mapWidth: Double,
    val mapHeight: Double,
    val mapRect: MapRect,
    val terrain: ImageBitmap?,
    val icons: MapIconSet,
)

private data class PendingMapExport(
    val image: ImageBitmap,
    val env: LoadedMapEnvironment,
    val bundle: MapChapterBundle,
    val points: List<MapPoint>,
    val itinerary: MapPlannedItinerary?,
    val accessResult: MapAccessResult?,
    val visited: Set<String>,
    val showUnlinked: Boolean,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldMapScreen(
    onBack: () -> Unit,
    initialChapterId: String? = null,
    initialPointId: String? = null,
    initialMaterialQuery: String? = null,
    initialCollectionMaterials: List<String> = emptyList(),
    onOpenWikiEntry: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val personal = remember(context) { PersonalStore(context) }
    val profile = context.getSharedPreferences("personal-view", Context.MODE_PRIVATE)
        .getString("profile", "global") ?: "global"

    var retryNonce by remember { mutableIntStateOf(0) }
    var envState by remember { mutableStateOf<Result<LoadedMapEnvironment>?>(null) }
    var activeRepository by remember { mutableStateOf<MapRepository?>(null) }

    LaunchedEffect(retryNonce) {
        envState = runCatching {
            withContext(Dispatchers.IO) {
                val repo = MapRepository.open(context)
                val types = repo.richTypes()
                val icons = MapIconAssets.load(context, types)
                val terrainBmp = runCatching {
                    context.assets.open("world-map/terrain.webp").use(BitmapFactory::decodeStream)?.asImageBitmap()
                }.getOrNull()
                LoadedMapEnvironment(
                    repository = repo,
                    chapters = repo.chapters,
                    richTypes = types,
                    typesById = types.associateBy { it.id },
                    materials = repo.materials(),
                    placeRules = repo.placeRules(),
                    questsById = repo.questsMap(),
                    stations = repo.stations(),
                    commands = repo.commands(),
                    cityData = repo.cityData(),
                    mapWidth = repo.width,
                    mapHeight = repo.height,
                    mapRect = repo.rect,
                    terrain = terrainBmp,
                    icons = icons,
                )
            }
        }.also { result ->
            result.onSuccess {
                activeRepository?.close()
                activeRepository = it.repository
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeRepository?.close()
            activeRepository = null
        }
    }

    val env = envState?.getOrNull()

    // Personal snapshot state
    var personalSnapshot by remember { mutableStateOf(PersonalSnapshot(emptyList())) }
    LaunchedEffect(profile, personal) {
        personalSnapshot = withContext(Dispatchers.IO) { personal.snapshot() }
    }
    val personalHeads = remember(personalSnapshot) { personalSnapshot.heads() }
    val visitedPointIds = remember(personalHeads, profile) {
        personalHeads.values
            .mapNotNull { it.singleOrNull() }
            .filter { !it.deleted && it.kind == "progress" && it.payload["profileId"]?.jsonPrimitive?.content == profile }
            .mapNotNull { it.payload["pointId"]?.jsonPrimitive?.content }
            .toSet()
    }
    val bookmarksByPointId = remember(personalSnapshot, profile) {
        MapPointBookmark.readAll(personalSnapshot, profile)
    }
    val savedRoutesAll = remember(personalSnapshot, profile) {
        SavedMapRouteRecord.readAll(personalSnapshot, profile)
    }

    // Chapter, Filters, Search & View Controls
    var chapterId by rememberSaveable(initialChapterId) {
        mutableStateOf(initialChapterId?.takeIf { it.isNotBlank() } ?: "kai")
    }
    var phonePanel by rememberSaveable { mutableStateOf("map") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedType by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFacet by rememberSaveable { mutableStateOf<String?>(null) }
    var pinnedMaterialId by rememberSaveable { mutableStateOf<String?>(null) }
    var pinnedCycleIndex by rememberSaveable { mutableIntStateOf(0) }
    var fameLevel by rememberSaveable { mutableStateOf<Int?>(null) }
    var strictMode by rememberSaveable { mutableStateOf(false) }
    var showUnlinkedRoads by rememberSaveable { mutableStateOf(false) }
    var dimExplored by rememberSaveable { mutableStateOf(false) }
    var hideExplored by rememberSaveable { mutableStateOf(false) }

    // Route & Collection Planning State
    var plannerModeName by rememberSaveable { mutableStateOf(MapPlannerMode.POINT_TO_POINT.name) }
    val plannerMode = remember(plannerModeName) {
        runCatching { MapPlannerMode.valueOf(plannerModeName) }.getOrDefault(MapPlannerMode.POINT_TO_POINT)
    }
    var carriageModeName by rememberSaveable { mutableStateOf(CarriageUseMode.AUTO.name) }
    val carriageMode = remember(carriageModeName) {
        runCatching { CarriageUseMode.valueOf(carriageModeName) }.getOrDefault(CarriageUseMode.AUTO)
    }
    var goldBudget by rememberSaveable { mutableStateOf<Int?>(null) }
    var countCarriageCycleTurn by rememberSaveable { mutableStateOf(false) }
    var startPointId by rememberSaveable { mutableStateOf<String?>(null) }
    var endPointId by rememberSaveable { mutableStateOf<String?>(null) }
    var collectionMaterialIds by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }

    // Modals & Point Dialogs
    var selectedPointId by rememberSaveable(initialPointId) { mutableStateOf(initialPointId) }
    var showCityMinimap by rememberSaveable { mutableStateOf(false) }
    var showMaterialPicker by rememberSaveable { mutableStateOf(false) }
    var isFullscreenMap by rememberSaveable { mutableStateOf(false) }
    var mapZoom by rememberSaveable { mutableFloatStateOf(1f) }
    var mapPan by remember { mutableStateOf(Offset.Zero) }
    var progressBusy by remember { mutableStateOf(false) }
    var focusTrigger by remember { mutableStateOf<Pair<String, Offset>?>(null) }
    var pendingLaunchHandled by remember(initialChapterId, initialPointId, initialMaterialQuery, initialCollectionMaterials) {
        mutableStateOf(false)
    }

    // Export Launcher
    var pendingExport by remember { mutableStateOf<PendingMapExport?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val job = pendingExport
        pendingExport = null
        if (uri != null && job != null) {
            scope.launch {
                val ok = runCatching {
                    withContext(Dispatchers.IO) {
                        val bmp = MapImageExporter.render(
                            terrain = job.image.asAndroidBitmap(),
                            mapWidth = job.env.mapWidth,
                            mapHeight = job.env.mapHeight,
                            points = job.points,
                            graph = job.bundle.graph,
                            route = job.itinerary?.toMapRoute(),
                            visited = job.visited,
                            roadShapes = job.bundle.roadShapes,
                            roadCircles = job.bundle.roadCircles,
                            icons = job.env.icons.colorBitmaps,
                            mutedIcons = job.env.icons.mutedBitmaps,
                            itinerary = job.itinerary,
                            mutedShapeIds = job.accessResult?.mutedShapeIds.orEmpty(),
                            blockedPinIds = job.accessResult?.blockedPins.orEmpty(),
                            typesById = job.env.typesById,
                            showUnlinkedRoads = job.showUnlinked,
                        )
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                        }
                        bmp.recycle()
                    }
                }.isSuccess
                snackbarHostState.showSnackbar(if (ok) "高清地图 PNG 已导出" else "导出地图失败，请重试")
            }
        }
    }

    // Load active chapter bundle
    val chapterBundle by produceState<MapChapterBundle?>(initialValue = null, env, chapterId) {
        val e = env ?: return@produceState
        val validChapter = e.chapters.firstOrNull { it.id == chapterId }?.id ?: e.chapters.first().id
        if (validChapter != chapterId) chapterId = validChapter
        value = withContext(Dispatchers.IO) { e.repository.loadChapterBundle(validChapter) }
    }

    // Handle initial launch params (deep links from Wiki, CampaignGuide, RestorationGuide)
    LaunchedEffect(env, chapterBundle, pendingLaunchHandled) {
        val e = env ?: return@LaunchedEffect
        val bundle = chapterBundle ?: return@LaunchedEffect
        if (pendingLaunchHandled) return@LaunchedEffect
        pendingLaunchHandled = true

        if (initialMaterialQuery != null) {
            val mat = e.repository.findMaterialByTitleOrWikiId(initialMaterialQuery)
            if (mat != null) {
                pinnedMaterialId = mat.id
                val inCurrent = bundle.summaries.firstOrNull { mat.id in it.materialIds || it.point.id in mat.pinIds }
                if (inCurrent != null) {
                    focusTrigger = "launch-mat:${mat.id}" to Offset(inCurrent.point.position.x.toFloat(), inCurrent.point.position.y.toFloat())
                } else {
                    val otherChapter = withContext(Dispatchers.IO) {
                        e.chapters.firstOrNull { ch ->
                            e.repository.loadChapterBundle(ch.id).summaries.any { mat.id in it.materialIds || it.point.id in mat.pinIds }
                        }
                    }
                    if (otherChapter != null) chapterId = otherChapter.id
                }
            } else {
                searchQuery = initialMaterialQuery
            }
        }
        if (initialCollectionMaterials.isNotEmpty()) {
            val resolved = initialCollectionMaterials.mapNotNull { e.repository.findMaterialByTitleOrWikiId(it)?.id }.distinct()
            if (resolved.isNotEmpty()) {
                collectionMaterialIds = resolved
                plannerModeName = MapPlannerMode.COLLECTION.name
            }
        }
        if (!initialPointId.isNullOrBlank()) {
            val pt = bundle.summaries.firstOrNull { it.point.id == initialPointId }?.point
                ?: e.repository.findPointByPlaceOrTitle(bundle.chapter.id, initialPointId)
            if (pt != null) {
                selectedPointId = pt.id
                focusTrigger = "launch-pt:${pt.id}" to Offset(pt.position.x.toFloat(), pt.position.y.toFloat())
            }
        }
    }

    val journeyRecord = remember(personalSnapshot, profile, chapterId) {
        MapChapterJourneyRecord.read(personalSnapshot, profile, chapterId)
    }

    // Evaluate Map Access
    val accessResult by produceState<MapAccessResult?>(
        initialValue = null,
        env,
        chapterBundle,
        fameLevel,
        strictMode,
        visitedPointIds,
        journeyRecord,
    ) {
        val e = env ?: return@produceState
        val b = chapterBundle ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val journey = journeyRecord.toJourneyState(visitedPointIds)
            MapAccessEvaluator.evaluate(
                MapAccessInput(
                    chapter = b.chapter,
                    nodeCount = b.graph.nodes.size,
                    points = b.summaries.map { it.point },
                    placeKeysByPointId = b.placeKeysByPointId,
                    fameByPointId = b.fameByPointId,
                    placeRules = e.placeRules,
                    questsById = e.questsById,
                    roads = b.roadRules,
                    roadShapes = b.roadShapes,
                    stations = e.stations,
                    fameLimit = fameLevel,
                    tasksEnabled = true,
                    strictMode = strictMode,
                    journey = journey,
                ),
            )
        }
    }

    // Filtered visible points
    val visibleSummaries by produceState<List<MapPointRichSummary>>(
        initialValue = emptyList(),
        env,
        chapterBundle,
        searchQuery,
        selectedType,
        selectedFacet,
        pinnedMaterialId,
    ) {
        val e = env ?: return@produceState
        val b = chapterBundle ?: return@produceState
        value = withContext(Dispatchers.Default) {
            e.repository.richPoints(
                chapter = b.chapter.id,
                query = searchQuery,
                type = selectedType,
                facet = selectedFacet,
                materialId = pinnedMaterialId,
            )
        }
    }

    // Plan unified A->B OR Collection itinerary
    var plannedItinerary by remember { mutableStateOf<MapPlannedItinerary?>(null) }
    var routeError by remember { mutableStateOf<String?>(null) }

    val startPoint = remember(chapterBundle, startPointId) {
        chapterBundle?.summaries?.firstOrNull { it.point.id == startPointId }?.point
    }
    val endPoint = remember(chapterBundle, endPointId) {
        chapterBundle?.summaries?.firstOrNull { it.point.id == endPointId }?.point
    }
    val collectionTargets = remember(env, collectionMaterialIds) {
        val byId = env?.materials?.associateBy { it.id }.orEmpty()
        collectionMaterialIds.mapNotNull { byId[it] }
    }

    LaunchedEffect(
        env,
        chapterBundle,
        accessResult,
        plannerMode,
        carriageMode,
        goldBudget,
        countCarriageCycleTurn,
        startPoint,
        endPoint,
        collectionTargets,
        journeyRecord.confirmedDiscoveries,
        fameLevel,
    ) {
        val b = chapterBundle ?: return@LaunchedEffect
        val acc = accessResult
        val options = MapPlanningOptions(
            carriageMode = carriageMode,
            goldBudget = goldBudget,
            carriageTurnsPerRide = if (countCarriageCycleTurn) 1 else 0,
        )
        val stationEdges: List<MapStationEdge> = when (carriageMode) {
            CarriageUseMode.WALK_ONLY -> emptyList()
            CarriageUseMode.CONFIRMED_ONLY -> acc?.usableStationEdges.orEmpty()
            CarriageUseMode.AUTO -> acc?.expressStationEdges.orEmpty()
        }
        val fame = fameLevel ?: 99
        val disc = journeyRecord.confirmedDiscoveries

        if (plannerMode == MapPlannerMode.POINT_TO_POINT) {
            val s = startPoint
            val e = endPoint
            if (s == null || e == null) {
                plannedItinerary = null
                routeError = null
                return@LaunchedEffect
            }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    MapCollectionPlanner.planRoute(
                        chapter = b.chapter,
                        nodeCount = b.graph.nodes.size,
                        roads = b.roadRules,
                        startPoint = s,
                        endPoint = e,
                        access = acc,
                        stationEdges = stationEdges,
                        fame = fame,
                        discoveries = disc,
                        options = options,
                    )
                }
            }
            result.onSuccess { itin ->
                plannedItinerary = itin
                routeError = if (itin == null) "当前名声、通行限制或单向规则下无法从起点到达终点。" else null
            }.onFailure { err ->
                if (err is CancellationException) throw err
                plannedItinerary = null
                routeError = "规划失败：${err.message ?: "路网异常"}"
            }
        } else {
            if (collectionTargets.isEmpty()) {
                plannedItinerary = null
                routeError = null
                return@LaunchedEffect
            }
            val sNode = startPoint?.node ?: b.chapter.startNode
            val sTitle = startPoint?.title ?: "${b.chapter.title}出发点"
            val ptsById = b.summaries.associate { it.point.id to it.point }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    MapCollectionPlanner.planCollection(
                        chapter = b.chapter,
                        nodeCount = b.graph.nodes.size,
                        pointsById = ptsById,
                        roads = b.roadRules,
                        targets = collectionTargets.map { mat ->
                            val chPins = b.summaries
                                .filter { mat.id in it.materialIds || it.point.id in mat.pinIds }
                                .map { it.point.id }
                            MapCollectionTarget(mat.id, mat.title, chPins)
                        },
                        startNode = sNode,
                        startTitle = sTitle,
                        access = acc,
                        stationEdges = stationEdges,
                        fame = fame,
                        discoveries = disc,
                        options = options,
                    )
                }
            }
            result.onSuccess { itin ->
                plannedItinerary = itin
                routeError = if (itin.stops.isEmpty()) "所选素材在当前篇章暂无可通行采集点。" else null
            }.onFailure { err ->
                if (err is CancellationException) throw err
                plannedItinerary = null
                routeError = err.message ?: "采集路线计算失败"
            }
        }
    }

    // Selected point full ecology detail
    val selectedPointDetail by produceState<MapPointDetail?>(initialValue = null, env, chapterId, selectedPointId) {
        val e = env ?: return@produceState
        val pid = selectedPointId ?: run { value = null; return@produceState }
        value = withContext(Dispatchers.IO) { e.repository.pointDetail(chapterId, pid) }
    }

    // Mutation Helpers
    fun editPointVisited(point: MapPoint, targetVisited: Boolean) {
        val entity = UUID.nameUUIDFromBytes("map:$profile:${point.id}".toByteArray()).toString()
        val heads = personalHeads[entity].orEmpty().map(PersonalRevision::revisionId).toSet()
        scope.launch {
            progressBusy = true
            try {
                personalSnapshot = withContext(Dispatchers.IO) {
                    personal.edit(
                        entityId = entity,
                        kind = "progress",
                        payload = buildJsonObject {
                            put("profileId", profile)
                            put("pointId", point.id)
                            put("name", point.title)
                        },
                        deleted = !targetVisited,
                        expectedParents = heads,
                    )
                }
            } finally {
                progressBusy = false
            }
        }
    }

    fun updateJourney(transform: (MapChapterJourneyRecord) -> MapChapterJourneyRecord) {
        val next = transform(journeyRecord)
        val entity = MapChapterJourneyRecord.entityId(profile, chapterId)
        val heads = personalHeads[entity].orEmpty().map(PersonalRevision::revisionId).toSet()
        scope.launch {
            personalSnapshot = withContext(Dispatchers.IO) {
                personal.edit(entity, MapChapterJourneyRecord.KIND, next.payload(), deleted = false, expectedParents = heads)
            }
        }
    }

    fun saveBookmark(point: MapPoint, starred: Boolean, note: String) {
        val entity = MapPointBookmark.entityId(profile, point.id)
        val heads = personalHeads[entity].orEmpty().map(PersonalRevision::revisionId).toSet()
        val model = MapPointBookmark(profile, point.id, point.title, starred, note)
        val deleted = !starred && note.isBlank()
        scope.launch {
            personalSnapshot = withContext(Dispatchers.IO) {
                personal.edit(entity, MapPointBookmark.KIND, model.payload(), deleted = deleted, expectedParents = heads)
            }
            snackbarHostState.showSnackbar(if (deleted) "已清除地点标注" else "地点标注已保存")
        }
    }

    fun saveCurrentRoute() {
        val itin = plannedItinerary ?: return
        val b = chapterBundle ?: return
        val title = if (plannerMode == MapPlannerMode.POINT_TO_POINT && startPoint != null && endPoint != null) {
            "${startPoint.title} → ${endPoint.title}"
        } else {
            "采集：${collectionTargets.take(3).joinToString("、") { it.title }}"
        }
        val summary = "${itin.stops.size}站 · ${itin.totalCells}格 · ${itin.totalTurns}回合${if (itin.totalFare > 0) " · 马车${itin.totalFare}G" else ""}"
        val rec = SavedMapRouteRecord(
            entityId = UUID.randomUUID().toString(),
            profileId = profile,
            chapterId = b.chapter.id,
            title = title,
            startId = startPoint?.id ?: "",
            endId = endPoint?.id,
            materialIds = collectionMaterialIds,
            summary = summary,
            stationIds = journeyRecord.confirmedStationIds.toList(),
        )
        scope.launch {
            personalSnapshot = withContext(Dispatchers.IO) {
                personal.edit(rec.entityId, SavedMapRouteRecord.KIND, rec.payload(), deleted = false, expectedParents = emptySet())
            }
        }
    }

    fun deleteSavedRoute(saved: SavedMapRouteRecord) {
        val heads = personalHeads[saved.entityId].orEmpty().map(PersonalRevision::revisionId).toSet()
        scope.launch {
            personalSnapshot = withContext(Dispatchers.IO) {
                personal.edit(saved.entityId, SavedMapRouteRecord.KIND, saved.payload(), deleted = true, expectedParents = heads)
            }
        }
    }

    fun batchTogglePoints(pointsToToggle: List<MapPoint>, markVisited: Boolean, undoMessage: String) {
        if (pointsToToggle.isEmpty()) return
        val edits = pointsToToggle.map { pt ->
            val entity = UUID.nameUUIDFromBytes("map:$profile:${pt.id}".toByteArray()).toString()
            val heads = personalHeads[entity].orEmpty().map(PersonalRevision::revisionId).toSet()
            PersonalStore.BatchEdit(
                entityId = entity,
                kind = "progress",
                payload = buildJsonObject {
                    put("profileId", profile)
                    put("pointId", pt.id)
                    put("name", pt.title)
                },
                deleted = !markVisited,
                expectedParents = heads,
            )
        }
        scope.launch {
            val after = withContext(Dispatchers.IO) { personal.editBatch(edits) }
            personalSnapshot = after
            val res = snackbarHostState.showSnackbar(
                message = undoMessage,
                actionLabel = "撤销",
                duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) {
                val undoHeads = after.heads()
                val revertEdits = pointsToToggle.map { pt ->
                    val entity = UUID.nameUUIDFromBytes("map:$profile:${pt.id}".toByteArray()).toString()
                    val heads = undoHeads[entity].orEmpty().map(PersonalRevision::revisionId).toSet()
                    PersonalStore.BatchEdit(
                        entityId = entity,
                        kind = "progress",
                        payload = buildJsonObject {
                            put("profileId", profile)
                            put("pointId", pt.id)
                            put("name", pt.title)
                        },
                        deleted = markVisited,
                        expectedParents = heads,
                    )
                }
                personalSnapshot = withContext(Dispatchers.IO) { personal.editBatch(revertEdits) }
            }
        }
    }

    fun launchExport() {
        val e = env ?: return
        val b = chapterBundle ?: return
        val terrain = e.terrain ?: return
        pendingExport = PendingMapExport(
            image = terrain,
            env = e,
            bundle = b,
            points = visibleSummaries.map { it.point },
            itinerary = plannedItinerary,
            accessResult = accessResult,
            visited = visitedPointIds,
            showUnlinked = showUnlinkedRoads,
        )
        exportLauncher.launch("火纹地图-${b.chapter.title}.png")
    }

    val listState: LazyListState = rememberReadingListState(
        key = "world-map:$profile:$chapterId:$phonePanel:$searchQuery:$selectedType:$selectedFacet",
        ready = env != null && chapterBundle != null,
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { scaffoldPadding ->
        if (envState?.isFailure == true) {
            Box(Modifier.fillMaxSize().padding(scaffoldPadding).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("离线地图资料加载失败：${envState?.exceptionOrNull()?.message ?: "未知错误"}")
                    Button(onClick = { retryNonce++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("重试加载")
                    }
                    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("返回攻略")
                    }
                }
            }
            return@Scaffold
        }

        val bundle = chapterBundle?.takeIf { it.chapter.id == chapterId }
        if (env == null || bundle == null) {
            Box(Modifier.fillMaxSize().padding(scaffoldPadding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("正在准备世界地图与图鉴路网…")
                }
            }
            return@Scaffold
        }
        val allChapterPoints = bundle.summaries
        val pinnedMatObj = remember(env, pinnedMaterialId) { env.materials.firstOrNull { it.id == pinnedMaterialId } }
        val pinnedSourcesInChapter = remember(bundle, pinnedMatObj) {
            if (pinnedMatObj == null) emptyList()
            else bundle.summaries.filter { it.point.id in pinnedMatObj.pinIds || pinnedMatObj.id in it.materialIds }
        }
        val visitedInChapterCount = remember(allChapterPoints, visitedPointIds) {
            allChapterPoints.count { it.point.id in visitedPointIds }
        }
        val visibleUnvisitedPoints = remember(visibleSummaries, visitedPointIds) {
            visibleSummaries.filter { it.point.id !in visitedPointIds }.map { it.point }
        }
        val savedRoutesForChapter = remember(savedRoutesAll, bundle) {
            savedRoutesAll.filter { it.chapterId == bundle.chapter.id }
        }

        val searchBox: @Composable () -> Unit = {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("搜索地点、任务或物品") },
                singleLine = true,
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            onClick = { searchQuery = "" },
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "清除搜索")
                        }
                    } else {
                        IconButton(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            onClick = { searchQuery = "" },
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "清除搜索")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        val filterSection: @Composable () -> Unit = {
            MapFilterSection(
                types = env.richTypes,
                selectedType = selectedType,
                selectedFacet = selectedFacet,
                pinnedMaterial = pinnedMatObj,
                pinnedSourceCount = pinnedSourcesInChapter.size,
                icons = env.icons,
                onSelectType = { selectedType = it },
                onSelectFacet = { selectedFacet = it },
                onCyclePinnedSource = {
                    if (pinnedSourcesInChapter.isNotEmpty()) {
                        val idx = pinnedCycleIndex % pinnedSourcesInChapter.size
                        val pt = pinnedSourcesInChapter[idx].point
                        pinnedCycleIndex = idx + 1
                        focusTrigger = "pin-cycle:${pt.id}:$idx" to Offset(pt.position.x.toFloat(), pt.position.y.toFloat())
                    }
                },
                onAddPinnedToCollection = {
                    pinnedMatObj?.let { mat ->
                        if (mat.id !in collectionMaterialIds) {
                            collectionMaterialIds = collectionMaterialIds + mat.id
                        }
                        plannerModeName = MapPlannerMode.COLLECTION.name
                    }
                },
                onClearPin = { pinnedMaterialId = null },
                onOpenMaterialPicker = { showMaterialPicker = true },
                onOpenCityMinimap = { showCityMinimap = true },
            )
        }

        val plannerCard: @Composable () -> Unit = {
            MapUnifiedRoutePlannerCard(
                chapter = bundle.chapter,
                points = allChapterPoints,
                accessResult = accessResult,
                plannerMode = plannerMode,
                carriageMode = carriageMode,
                goldBudget = goldBudget,
                countCarriageCycleTurn = countCarriageCycleTurn,
                startPoint = startPoint,
                endPoint = endPoint,
                collectionTargets = collectionTargets,
                allMaterials = env.materials,
                itinerary = plannedItinerary,
                routeError = routeError,
                savedRoutes = savedRoutesForChapter,
                onChangeMode = { plannerModeName = it.name },
                onChangeCarriageMode = { carriageModeName = it.name },
                onChangeGoldBudget = { goldBudget = it },
                onToggleCarriageCycleTurn = { countCarriageCycleTurn = it },
                onSelectStart = {
                    startPointId = it.id
                    focusTrigger = "start:${it.id}" to Offset(it.position.x.toFloat(), it.position.y.toFloat())
                },
                onSelectEnd = {
                    endPointId = it.id
                    focusTrigger = "end:${it.id}" to Offset(it.position.x.toFloat(), it.position.y.toFloat())
                },
                onSwapEndpoints = {
                    val s = startPointId
                    startPointId = endPointId
                    endPointId = s
                },
                onClearRoute = {
                    startPointId = null
                    endPointId = null
                    plannedItinerary = null
                    routeError = null
                },
                onSaveRoute = { saveCurrentRoute() },
                onToggleCollectionMaterial = { mat ->
                    collectionMaterialIds = if (mat.id in collectionMaterialIds) {
                        collectionMaterialIds - mat.id
                    } else {
                        collectionMaterialIds + mat.id
                    }
                },
                onClearCollectionMaterials = { collectionMaterialIds = emptyList() },
                onOpenMaterialPicker = { showMaterialPicker = true },
                onJumpToStop = { stop ->
                    val pt = allChapterPoints.firstOrNull { it.point.id == stop.pinId }?.point
                    if (pt != null) {
                        selectedPointId = pt.id
                        focusTrigger = "stop:${pt.id}" to Offset(pt.position.x.toFloat(), pt.position.y.toFloat())
                    }
                },
                onLoadSavedRoute = { saved ->
                    if (saved.materialIds.isNotEmpty()) {
                        collectionMaterialIds = saved.materialIds
                        startPointId = saved.startId.takeIf { it.isNotBlank() }
                        plannerModeName = MapPlannerMode.COLLECTION.name
                    } else {
                        startPointId = saved.startId.takeIf { it.isNotBlank() }
                        endPointId = saved.endId
                        plannerModeName = MapPlannerMode.POINT_TO_POINT.name
                    }
                },
                onDeleteSavedRoute = { deleteSavedRoute(it) },
            )
        }

        val markerToolsBar: @Composable () -> Unit = {
            MapMarkerAndAccessBar(
                chapter = bundle.chapter,
                fameLevel = fameLevel,
                strictMode = strictMode,
                showUnlinkedRoads = showUnlinkedRoads,
                dimExplored = dimExplored,
                hideExplored = hideExplored,
                visitedCount = visitedInChapterCount,
                totalCount = allChapterPoints.size,
                visibleUnvisitedCount = visibleUnvisitedPoints.size,
                onSelectFame = { fameLevel = it },
                onToggleStrictMode = { strictMode = it },
                onToggleUnlinkedRoads = { showUnlinkedRoads = it },
                onToggleDimExplored = { dimExplored = it },
                onToggleHideExplored = { hideExplored = it },
                onBatchMarkVisibleVisited = {
                    batchTogglePoints(visibleUnvisitedPoints, true, "已标记 ${visibleUnvisitedPoints.size} 处可见点为已探索")
                },
                onResetChapterVisited = {
                    val markedInChapter = allChapterPoints.filter { it.point.id in visitedPointIds }.map { it.point }
                    batchTogglePoints(markedInChapter, false, "已重置「${bundle.chapter.title}」探索标记")
                },
                onExportImage = { launchExport() },
            )
        }

        val canvasBlock: @Composable (Dp, Boolean) -> Unit = { h, fullscreen ->
            WorldMapCanvasCard(
                terrain = env.terrain,
                mapWidth = env.mapWidth,
                mapHeight = env.mapHeight,
                mapRect = env.mapRect,
                graph = bundle.graph,
                roadShapes = bundle.roadShapes,
                roadCircles = bundle.roadCircles,
                visiblePoints = visibleSummaries,
                typesById = env.typesById,
                icons = env.icons,
                accessResult = accessResult,
                itinerary = plannedItinerary,
                visitedPointIds = visitedPointIds,
                bookmarkedPointIds = bookmarksByPointId.keys,
                selectedPointId = selectedPointId,
                startPointId = startPointId,
                endPointId = endPointId,
                pinnedMaterialId = pinnedMaterialId,
                pinnedMaterialTitle = pinnedMatObj?.title,
                showUnlinkedRoads = showUnlinkedRoads,
                dimExplored = dimExplored,
                hideExplored = hideExplored,
                hasActiveFilterOrSearch = searchQuery.isNotBlank() || selectedType != null || selectedFacet != null,
                focusTrigger = focusTrigger,
                canvasHeight = h,
                isFullscreen = fullscreen,
                showChrome = !fullscreen,
                zoomLevel = mapZoom,
                onZoomLevelChange = { mapZoom = it },
                panOffset = mapPan,
                onPanOffsetChange = { mapPan = it },
                onToggleFullscreen = { isFullscreenMap = !isFullscreenMap },
                onSelectPoint = { item -> selectedPointId = item.point.id },
            )
        }

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(scaffoldPadding),
        ) {
            val isExpanded = maxWidth >= 840.dp
            val phoneCanvasH = (maxHeight * 0.44f).coerceIn(300.dp, 500.dp)

            if (isExpanded) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WorldMapExpandedHeaderRow(
                        chapters = env.chapters,
                        activeChapterId = bundle.chapter.id,
                        visitedCount = visitedInChapterCount,
                        totalCount = allChapterPoints.size,
                        onBack = onBack,
                        onOpenFullscreen = { isFullscreenMap = true },
                        onSelectChapter = { next ->
                            chapterId = next
                            startPointId = null
                            endPointId = null
                            selectedPointId = null
                            mapZoom = 1f
                            mapPan = Offset.Zero
                        },
                    )
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(modifier = Modifier.weight(0.68f).fillMaxHeight()) {
                            canvasBlock(Dp.Unspecified, false)
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(0.32f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            item { filterSection() }
                            item { plannerCard() }
                            item { markerToolsBar() }
                            item { searchBox() }
                            item {
                                Text(
                                    "地点列表（${visibleSummaries.size}）",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            items(visibleSummaries, key = { it.point.id }) { item ->
                                MapPointRichCard(
                                    summary = item,
                                    icons = env.icons,
                                    isVisited = item.point.id in visitedPointIds,
                                    isBlocked = item.point.id in accessResult?.blockedPins.orEmpty(),
                                    isAttention = item.point.id in accessResult?.attentionPins.orEmpty(),
                                    bookmark = bookmarksByPointId[item.point.id],
                                    onClick = {
                                        selectedPointId = item.point.id
                                        focusTrigger = "list:${item.point.id}" to Offset(item.point.position.x.toFloat(), item.point.position.y.toFloat())
                                    },
                                )
                            }
                        }
                    }
                }
            } else {
                // Single LazyColumn owns scrolling on phone layout for unambiguous ScrollToNode behavior
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        WorldMapHeaderRow(
                            chapters = env.chapters,
                            activeChapterId = bundle.chapter.id,
                            visitedCount = visitedInChapterCount,
                            totalCount = allChapterPoints.size,
                            onBack = onBack,
                            onSelectChapter = { next ->
                                chapterId = next
                                startPointId = null
                                endPointId = null
                                selectedPointId = null
                                mapZoom = 1f
                                mapPan = Offset.Zero
                            },
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = phonePanel == "map",
                                    onClick = { phonePanel = "map" },
                                    label = { Text("地图与路线") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                                FilterChip(
                                    selected = phonePanel == "search",
                                    onClick = { phonePanel = "search" },
                                    label = { Text("地点搜索") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                            OutlinedButton(
                                modifier = Modifier.heightIn(min = 48.dp),
                                onClick = { isFullscreenMap = true },
                            ) {
                                Icon(Icons.Outlined.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("全屏显示")
                            }
                        }
                    }
                    if (phonePanel == "map") {
                        item { canvasBlock(phoneCanvasH, false) }
                    }
                    item { filterSection() }
                    item { searchBox() }
                    if (phonePanel == "map") {
                        item { plannerCard() }
                    }
                    item { markerToolsBar() }
                    item {
                        Text(
                            "地点列表（${visibleSummaries.size}）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    items(visibleSummaries, key = { it.point.id }) { item ->
                        MapPointRichCard(
                            summary = item,
                            icons = env.icons,
                            isVisited = item.point.id in visitedPointIds,
                            isBlocked = item.point.id in accessResult?.blockedPins.orEmpty(),
                            isAttention = item.point.id in accessResult?.attentionPins.orEmpty(),
                            bookmark = bookmarksByPointId[item.point.id],
                            onClick = {
                                selectedPointId = item.point.id
                                focusTrigger = "list:${item.point.id}" to Offset(item.point.position.x.toFloat(), item.point.position.y.toFloat())
                            },
                        )
                    }
                }
            }
        }
    }

    val renderModalDialogs: @Composable () -> Unit = {
        val activeDetail = selectedPointDetail
        if (activeDetail != null && env != null) {
            val pt = activeDetail.summary.point
            WorldMapPointDialog(
                detail = activeDetail,
                icons = env.icons,
                accessResult = accessResult,
                isVisited = pt.id in visitedPointIds,
                progressBusy = progressBusy,
                bookmark = bookmarksByPointId[pt.id],
                confirmedStations = journeyRecord.confirmedStationIds,
                passageConfirmed = activeDetail.summary.placeKey in journeyRecord.passageOverrides,
                pinnedMaterialId = pinnedMaterialId,
                onToggleVisited = { editPointVisited(pt, pt.id !in visitedPointIds) },
                onTogglePassageConfirm = { confirmed ->
                    val pk = activeDetail.summary.placeKey
                    updateJourney { j ->
                        val next = if (confirmed) j.passageOverrides + pk else j.passageOverrides - pk
                        j.copy(passageOverrides = next)
                    }
                },
                onToggleStationConfirm = { stId, confirmed ->
                    updateJourney { j ->
                        val next = if (confirmed) j.confirmedStationIds + stId else j.confirmedStationIds - stId
                        j.copy(confirmedStationIds = next)
                    }
                },
                onSaveBookmark = { starred, note -> saveBookmark(pt, starred, note) },
                onSetAsStart = { p -> startPointId = p.id; plannerModeName = MapPlannerMode.POINT_TO_POINT.name },
                onSetAsEnd = { p -> endPointId = p.id; plannerModeName = MapPlannerMode.POINT_TO_POINT.name },
                onPinMaterial = { mat ->
                    pinnedMaterialId = if (pinnedMaterialId == mat.id) null else mat.id
                    pinnedCycleIndex = 0
                    selectedPointId = null
                },
                onAddMaterialToCollection = { mat ->
                    if (mat.id !in collectionMaterialIds) collectionMaterialIds = collectionMaterialIds + mat.id
                    plannerModeName = MapPlannerMode.COLLECTION.name
                    scope.launch { snackbarHostState.showSnackbar("已加入采集清单：${mat.title}") }
                },
                onJumpToPointId = { targetId ->
                    val targetPt = chapterBundle?.summaries?.firstOrNull { it.point.id == targetId }?.point
                    if (targetPt != null) {
                        selectedPointId = targetPt.id
                        focusTrigger = "jump:${targetPt.id}" to Offset(targetPt.position.x.toFloat(), targetPt.position.y.toFloat())
                    }
                },
                onOpenCityMinimap = { showCityMinimap = true },
                onOpenWikiEntry = onOpenWikiEntry,
                onDismiss = { selectedPointId = null },
            )
        }

        if (showCityMinimap && env != null) {
            WorldMapCityDialog(
                cityData = env.cityData,
                onDismiss = { showCityMinimap = false },
            )
        }

        if (showMaterialPicker && env != null && chapterBundle != null) {
            val chPins = remember(chapterBundle) { chapterBundle!!.summaries.mapTo(mutableSetOf()) { it.point.id } }
            MapMaterialPickerDialog(
                materials = env.materials,
                chapterPinIds = chPins,
                selectedCollectionIds = collectionMaterialIds.toSet(),
                onPinMaterial = { mat ->
                    pinnedMaterialId = mat.id
                    pinnedCycleIndex = 0
                    val firstPt = chapterBundle!!.summaries.firstOrNull { it.point.id in mat.pinIds }?.point
                    if (firstPt != null) {
                        focusTrigger = "pick-mat:${mat.id}" to Offset(firstPt.position.x.toFloat(), firstPt.position.y.toFloat())
                    }
                },
                onToggleCollectionMaterial = { mat ->
                    collectionMaterialIds = if (mat.id in collectionMaterialIds) {
                        collectionMaterialIds - mat.id
                    } else {
                        collectionMaterialIds + mat.id
                    }
                    plannerModeName = MapPlannerMode.COLLECTION.name
                },
                onDismiss = { showMaterialPicker = false },
            )
        }
    }

    val fullscreenEnv = env
    val fullscreenBundle = chapterBundle
    if (isFullscreenMap && fullscreenEnv != null && fullscreenBundle != null) {
        val activeEnv = fullscreenEnv
        val activeBundle = fullscreenBundle
        val activePinnedMat = remember(activeEnv, pinnedMaterialId) { activeEnv.materials.firstOrNull { it.id == pinnedMaterialId } }
        val activePinnedSources = remember(activeBundle, activePinnedMat) {
            if (activePinnedMat == null) emptyList()
            else activeBundle.summaries.filter { it.point.id in activePinnedMat.pinIds || activePinnedMat.id in it.materialIds }
        }
        val activeVisitedCount = remember(activeBundle, visitedPointIds) {
            activeBundle.summaries.count { it.point.id in visitedPointIds }
        }

        Dialog(
            onDismissRequest = { isFullscreenMap = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            BackHandler { isFullscreenMap = false }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF0A1D2E),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val wideFullscreenHud = maxWidth >= 840.dp
                    val compactZoomLabel = maxWidth < 480.dp

                    WorldMapCanvasCard(
                        terrain = activeEnv.terrain,
                        mapWidth = activeEnv.mapWidth,
                        mapHeight = activeEnv.mapHeight,
                        mapRect = activeEnv.mapRect,
                        graph = activeBundle.graph,
                        roadShapes = activeBundle.roadShapes,
                        roadCircles = activeBundle.roadCircles,
                        visiblePoints = visibleSummaries,
                        typesById = activeEnv.typesById,
                        icons = activeEnv.icons,
                        accessResult = accessResult,
                        itinerary = plannedItinerary,
                        visitedPointIds = visitedPointIds,
                        bookmarkedPointIds = bookmarksByPointId.keys,
                        selectedPointId = selectedPointId,
                        startPointId = startPointId,
                        endPointId = endPointId,
                        pinnedMaterialId = pinnedMaterialId,
                        pinnedMaterialTitle = activePinnedMat?.title,
                        showUnlinkedRoads = showUnlinkedRoads,
                        dimExplored = dimExplored,
                        hideExplored = hideExplored,
                        hasActiveFilterOrSearch = searchQuery.isNotBlank() || selectedType != null || selectedFacet != null,
                        focusTrigger = focusTrigger,
                        canvasHeight = Dp.Unspecified,
                        isFullscreen = true,
                        showChrome = false,
                        zoomLevel = mapZoom,
                        onZoomLevelChange = { mapZoom = it },
                        panOffset = mapPan,
                        onPanOffsetChange = { mapPan = it },
                        onToggleFullscreen = { isFullscreenMap = false },
                        onSelectPoint = { item -> selectedPointId = item.point.id },
                        modifier = Modifier.fillMaxSize(),
                    )

                    val chapterChipsRow: @Composable () -> Unit = {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            activeEnv.chapters.forEach { ch ->
                                val active = ch.id == activeBundle.chapter.id
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        chapterId = ch.id
                                        startPointId = null
                                        endPointId = null
                                        selectedPointId = null
                                        mapZoom = 1f
                                        mapPan = Offset.Zero
                                    },
                                    label = { Text(ch.title, maxLines = 1) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    }

                    val fullscreenToolsCard: @Composable () -> Unit = {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(14.dp),
                            shadowElevation = 4.dp,
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (compactZoomLabel) {
                                        String.format("%.1fx", mapZoom)
                                    } else {
                                        "${String.format("%.1fx", mapZoom)} · $activeVisitedCount/${activeBundle.summaries.size}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = if (compactZoomLabel) 6.dp else 8.dp),
                                )
                                IconButton(
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    onClick = {
                                        val next = (mapZoom / 1.35f).coerceIn(1f, 8f)
                                        val ratio = if (mapZoom > 0f) next / mapZoom else 1f
                                        mapPan = if (next <= 1.01f) Offset.Zero else mapPan * ratio
                                        mapZoom = next
                                    },
                                ) {
                                    Icon(Icons.Outlined.Remove, contentDescription = "缩小地图")
                                }
                                IconButton(
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    onClick = {
                                        val next = (mapZoom * 1.35f).coerceIn(1f, 8f)
                                        val ratio = if (mapZoom > 0f) next / mapZoom else 1f
                                        mapPan *= ratio
                                        mapZoom = next
                                    },
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = "放大地图")
                                }
                                IconButton(
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    onClick = {
                                        mapZoom = 1f
                                        mapPan = Offset.Zero
                                    },
                                ) {
                                    Icon(Icons.Outlined.CenterFocusStrong, contentDescription = "重置地图位置和缩放")
                                }
                                IconButton(
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    onClick = { showMaterialPicker = true },
                                ) {
                                    Icon(Icons.Outlined.PushPin, contentDescription = "全屏找素材")
                                }
                                IconButton(
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    onClick = { showCityMinimap = true },
                                ) {
                                    Icon(Icons.Outlined.Map, contentDescription = "全屏王都内图")
                                }
                            }
                        }
                    }

                    // Floating Top HUD (wraps cleanly into two compact pills below 840dp so chapter chips stay visible)
                    if (wideFullscreenHud) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .safeDrawingPadding()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(14.dp),
                                shadowElevation = 4.dp,
                                modifier = Modifier.weight(1f, fill = false),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    TextButton(
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        onClick = { isFullscreenMap = false },
                                    ) {
                                        Icon(Icons.Outlined.FullscreenExit, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("退出全屏")
                                    }
                                    chapterChipsRow()
                                }
                            }

                            Spacer(Modifier.size(8.dp))
                            fullscreenToolsCard()
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .safeDrawingPadding()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                    shape = RoundedCornerShape(14.dp),
                                    shadowElevation = 4.dp,
                                ) {
                                    TextButton(
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        onClick = { isFullscreenMap = false },
                                    ) {
                                        Icon(Icons.Outlined.FullscreenExit, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("退出全屏", maxLines = 1)
                                    }
                                }
                                Spacer(Modifier.size(6.dp))
                                Box(modifier = Modifier.weight(1f, fill = false)) {
                                    fullscreenToolsCard()
                                }
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(14.dp),
                                shadowElevation = 4.dp,
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                                    chapterChipsRow()
                                }
                            }
                        }
                    }

                    // Floating Bottom Route / Material PIN HUD
                    val itin = plannedItinerary
                    if (activePinnedMat != null || (itin != null && itin.stops.isNotEmpty())) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(16.dp),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .safeDrawingPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .widthIn(max = 720.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (activePinnedMat != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            "定位：${activePinnedMat.title}（${activePinnedSources.size}处）",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (activePinnedSources.isNotEmpty()) {
                                            TextButton(
                                                modifier = Modifier.heightIn(min = 48.dp),
                                                onClick = {
                                                    val idx = pinnedCycleIndex % activePinnedSources.size
                                                    val pt = activePinnedSources[idx].point
                                                    pinnedCycleIndex = idx + 1
                                                    focusTrigger = "fs-cycle:${pt.id}:$idx" to Offset(pt.position.x.toFloat(), pt.position.y.toFloat())
                                                },
                                            ) {
                                                Text("下一个产地")
                                            }
                                        }
                                        TextButton(
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            onClick = { pinnedMaterialId = null },
                                        ) {
                                            Text("清除")
                                        }
                                    }
                                }
                                if (itin != null && itin.stops.isNotEmpty()) {
                                    val fareSuffix = if (itin.totalFare > 0) " · 马车 ${itin.carriageRideCount}趟 ${itin.totalFare}G" else ""
                                    val savedTurns = itin.walkOnlyTurns?.let { it - itin.totalTurns }?.takeIf { it > 0 }
                                    val savedSuffix = savedTurns?.let { " · 较纯步行省 ${it}回合" }.orEmpty()
                                    Text(
                                        text = "规划路线：${itin.stops.size}站 · ${itin.totalCells}格 · ${itin.totalTurns}回合$fareSuffix$savedSuffix",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFF0F766E),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    renderModalDialogs()
                }
            }
        }
    } else {
        renderModalDialogs()
    }
}

@Composable
private fun WorldMapExpandedHeaderRow(
    chapters: List<MapChapter>,
    activeChapterId: String,
    visitedCount: Int,
    totalCount: Int,
    onBack: () -> Unit,
    onOpenFullscreen: () -> Unit,
    onSelectChapter: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("返回攻略")
        }
        Text("世界地图", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            chapters.forEach { chapter ->
                val isSelected = chapter.id == activeChapterId
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { onSelectChapter(chapter.id) },
                        ),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = chapter.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        Text(
            "已探索 $visitedCount/$totalCount",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        OutlinedButton(
            modifier = Modifier.heightIn(min = 48.dp),
            onClick = onOpenFullscreen,
        ) {
            Icon(Icons.Outlined.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(4.dp))
            Text("全屏显示")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorldMapHeaderRow(
    chapters: List<MapChapter>,
    activeChapterId: String,
    visitedCount: Int,
    totalCount: Int,
    onBack: () -> Unit,
    onSelectChapter: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("返回攻略")
            }
            Text("世界地图", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "已探索 $visitedCount/$totalCount",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        LinearProgressIndicator(
            progress = { if (totalCount == 0) 0f else visitedCount.toFloat() / totalCount.toFloat() },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chapters.forEach { chapter ->
                val isSelected = chapter.id == activeChapterId
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { onSelectChapter(chapter.id) },
                        ),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = chapter.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
