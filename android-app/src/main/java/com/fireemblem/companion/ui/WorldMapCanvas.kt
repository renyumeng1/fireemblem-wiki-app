package com.fireemblem.companion.ui

import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fireemblem.companion.maps.MapAccessResult
import com.fireemblem.companion.maps.MapGraph
import com.fireemblem.companion.maps.MapIconSet
import com.fireemblem.companion.maps.MapPathGeometry
import com.fireemblem.companion.maps.MapPlannedItinerary
import com.fireemblem.companion.maps.MapPointRichSummary
import com.fireemblem.companion.maps.MapPointType
import com.fireemblem.companion.maps.MapRect
import com.fireemblem.companion.maps.MapRoadCircle
import com.fireemblem.companion.maps.MapRoadShape
import com.fireemblem.companion.maps.MapRouteLeg
import com.fireemblem.companion.maps.SvgPathCommand
import com.fireemblem.companion.maps.SvgPathParser
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

const val MAP_CANVAS_CONTENT_DESCRIPTION = "世界地图，已显示游戏道路，可拖动缩放，地点也可从下方列表选择"

private data class ParsedRoadShape(
    val shape: MapRoadShape,
    val commands: List<SvgPathCommand>,
    val arrow: MapPathGeometry.ArrowMarker?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldMapCanvasCard(
    terrain: ImageBitmap?,
    mapWidth: Double,
    mapHeight: Double,
    mapRect: MapRect,
    graph: MapGraph,
    roadShapes: List<MapRoadShape>,
    roadCircles: List<MapRoadCircle>,
    visiblePoints: List<MapPointRichSummary>,
    typesById: Map<String, MapPointType>,
    icons: MapIconSet?,
    accessResult: MapAccessResult?,
    itinerary: MapPlannedItinerary?,
    visitedPointIds: Set<String>,
    bookmarkedPointIds: Set<String>,
    selectedPointId: String?,
    startPointId: String?,
    endPointId: String?,
    pinnedMaterialId: String?,
    pinnedMaterialTitle: String?,
    showUnlinkedRoads: Boolean,
    dimExplored: Boolean,
    hideExplored: Boolean,
    hasActiveFilterOrSearch: Boolean,
    focusTrigger: Pair<String, Offset>?,
    canvasHeight: Dp = Dp.Unspecified,
    isFullscreen: Boolean = false,
    showChrome: Boolean = !isFullscreen,
    zoomLevel: Float? = null,
    onZoomLevelChange: ((Float) -> Unit)? = null,
    panOffset: Offset? = null,
    onPanOffsetChange: ((Offset) -> Unit)? = null,
    onToggleFullscreen: (() -> Unit)? = null,
    onSelectPoint: (MapPointRichSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val parsedShapes = remember(roadShapes) {
        roadShapes.map { shp ->
            val cmds = SvgPathParser.parse(shp.pathD)
            val arrow = if (shp.displayDirection != 0) MapPathGeometry.midpointArrow(cmds, shp.displayDirection) else null
            ParsedRoadShape(shp, cmds, arrow)
        }
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var internalZoom by remember { mutableFloatStateOf(1f) }
    var internalPan by remember { mutableStateOf(Offset.Zero) }
    val userZoom = zoomLevel ?: internalZoom
    val userPan = panOffset ?: internalPan
    fun setZoomAndPan(nextZoom: Float, nextPan: Offset) {
        if (onZoomLevelChange != null) onZoomLevelChange(nextZoom) else internalZoom = nextZoom
        if (onPanOffsetChange != null) onPanOffsetChange(nextPan) else internalPan = nextPan
    }
    var lastFocusKey by remember { mutableStateOf<String?>(null) }

    // Base projection fits mapRect cleanly into the canvas container
    val safeRectW = mapRect.width.takeIf { it > 100.0 } ?: mapWidth
    val safeRectH = mapRect.height.takeIf { it > 100.0 } ?: mapHeight
    val vw = viewportSize.width.toFloat().coerceAtLeast(1f)
    val vh = viewportSize.height.toFloat().coerceAtLeast(1f)
    val baseFit = min(vw / safeRectW.toFloat(), vh / safeRectH.toFloat())
    val rectCenterX = (mapRect.x + safeRectW * 0.5).toFloat()
    val rectCenterY = (mapRect.y + safeRectH * 0.5).toFloat()

    // Focus camera smoothly when caller requests centering a specific map coordinate
    if (focusTrigger != null && focusTrigger.first != lastFocusKey && viewportSize.width > 0) {
        lastFocusKey = focusTrigger.first
        val targetZoom = userZoom.coerceAtLeast(2.6f)
        val scale = baseFit * targetZoom
        setZoomAndPan(
            targetZoom,
            Offset(
                (rectCenterX - focusTrigger.second.x) * scale,
                (rectCenterY - focusTrigger.second.y) * scale,
            ),
        )
    }

    val totalScale = baseFit * userZoom
    fun mapToScreen(mx: Float, my: Float): Offset = Offset(
        vw * 0.5f + userPan.x + (mx - rectCenterX) * totalScale,
        vh * 0.5f + userPan.y + (my - rectCenterY) * totalScale,
    )

    fun screenToMap(sx: Float, sy: Float): Offset = Offset(
        rectCenterX + (sx - vw * 0.5f - userPan.x) / totalScale,
        rectCenterY + (sy - vh * 0.5f - userPan.y) / totalScale,
    )

    fun clampPan(rawPan: Offset, zoom: Float): Offset {
        val sc = baseFit * zoom
        val maxX = (mapWidth.toFloat() * sc * 0.55f).coerceAtLeast(80f)
        val maxY = (mapHeight.toFloat() * sc * 0.55f).coerceAtLeast(80f)
        return Offset(rawPan.x.coerceIn(-maxX, maxX), rawPan.y.coerceIn(-maxY, maxY))
    }

    val latestZoom by rememberUpdatedState(userZoom)
    val latestPan by rememberUpdatedState(userPan)
    val latestSetZoomAndPan by rememberUpdatedState(::setZoomAndPan)
    val latestClampPan by rememberUpdatedState(::clampPan)

    val displayPoints = remember(visiblePoints, visitedPointIds, hideExplored, selectedPointId, startPointId, endPointId, itinerary, userZoom, hasActiveFilterOrSearch, pinnedMaterialId, accessResult) {
        val stopIds = itinerary?.stops?.mapTo(mutableSetOf()) { it.pinId }.orEmpty()
        val blockedSet = accessResult?.blockedPins.orEmpty()
        visiblePoints.filter { item ->
            val pid = item.point.id
            val isSpecial = pid == selectedPointId || pid == startPointId || pid == endPointId || pid in stopIds
            if (hideExplored && pid in visitedPointIds && !isSpecial) return@filter false
            // Tiered zoom density: keep low zoom clean with major landmarks; reveal gates/resources cleanly when zooming or filtering
            if (userZoom < 1.45f && !hasActiveFilterOrSearch && pinnedMaterialId == null && !isSpecial) {
                item.point.type in OVERVIEW_LANDMARK_TYPES || pid in bookmarkedPointIds || (item.fameNeed != null && pid in blockedSet)
            } else {
                true
            }
        }
    }

    val stopByPin = remember(itinerary) {
        itinerary?.stops?.associateBy { it.pinId }.orEmpty()
    }

    val labelTextPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
            textAlign = android.graphics.Paint.Align.LEFT
        }
    }
    val labelBgPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
        }
    }
    val subTextPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#FDE68A")
            typeface = Typeface.DEFAULT_BOLD
            textAlign = android.graphics.Paint.Align.LEFT
        }
    }

    val fillsContainer = canvasHeight == Dp.Unspecified
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .let { if (fillsContainer) it.fillMaxHeight() else it },
        shape = if (isFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp),
        color = if (isFullscreen) Color(0xFF0A1D2E) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (isFullscreen) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = if (fillsContainer) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            if (showChrome) {
                // Zoom + fullscreen + legend bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (pinnedMaterialTitle != null) {
                            "定位：$pinnedMaterialTitle · ${String.format("%.1fx", userZoom)}"
                        } else {
                            "缩放 ${String.format("%.1fx", userZoom)} · 双指/点选"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 6.dp).weight(1f),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            onClick = {
                                val next = (userZoom / 1.35f).coerceIn(1f, 8f)
                                val ratio = next / userZoom
                                setZoomAndPan(next, clampPan(userPan * ratio, next))
                            },
                        ) {
                            Icon(Icons.Outlined.Remove, contentDescription = "缩小地图")
                        }
                        IconButton(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            onClick = {
                                val next = (userZoom * 1.35f).coerceIn(1f, 8f)
                                val ratio = next / userZoom
                                setZoomAndPan(next, clampPan(userPan * ratio, next))
                            },
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "放大地图")
                        }
                        IconButton(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            onClick = { setZoomAndPan(1f, Offset.Zero) },
                        ) {
                            Icon(Icons.Outlined.CenterFocusStrong, contentDescription = "重置地图位置和缩放")
                        }
                        if (onToggleFullscreen != null) {
                            IconButton(
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                onClick = onToggleFullscreen,
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                                    contentDescription = if (isFullscreen) "退出全屏" else "全屏查看地图",
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (fillsContainer) it.weight(1f) else it.height(canvasHeight) }
                    .clipToBounds()
                    .background(Color(0xFF0A1D2E))
                    .onSizeChanged { newSize ->
                        viewportSize = newSize
                    }
                    .semantics { contentDescription = MAP_CANVAS_CONTENT_DESCRIPTION }
                    .pointerInput(viewportSize) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val curZoom = latestZoom
                            val curPan = latestPan
                            val newZoom = (curZoom * zoom).coerceIn(1f, 8f)
                            val zoomFactor = newZoom / curZoom
                            val centeredCentroid = centroid - Offset(vw * 0.5f, vh * 0.5f)
                            val nextPan = (curPan - centeredCentroid) * zoomFactor + centeredCentroid + pan
                            latestSetZoomAndPan(newZoom, latestClampPan(nextPan, newZoom))
                        }
                    }
                    .pointerInput(displayPoints, userZoom, userPan, viewportSize) {
                        detectTapGestures { tap ->
                            val mapPt = screenToMap(tap.x, tap.y)
                            val hitRadiusMap = 24.dp.toPx() / totalScale.coerceAtLeast(0.1f)
                            var nearest: MapPointRichSummary? = null
                            var bestDist = hitRadiusMap
                            for (item in displayPoints) {
                                val px = item.point.position.x.toFloat()
                                val py = item.point.position.y.toFloat()
                                val d = hypot(px - mapPt.x, py - mapPt.y)
                                if (d <= bestDist) {
                                    bestDist = d
                                    nearest = item
                                }
                            }
                            if (nearest != null) {
                                onSelectPoint(nearest)
                            }
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (terrain != null) {
                        val tl = mapToScreen(0f, 0f)
                        val br = mapToScreen(mapWidth.toFloat(), mapHeight.toFloat())
                        drawImage(
                            image = terrain,
                            dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                            dstSize = IntSize((br.x - tl.x).roundToInt().coerceAtLeast(1), (br.y - tl.y).roundToInt().coerceAtLeast(1)),
                        )
                    }

                    // 1. Road Bezier Shapes & Junctions
                    val mutedShapeIds = accessResult?.mutedShapeIds.orEmpty()
                    val origin = mapToScreen(0f, 0f)
                    if (parsedShapes.isNotEmpty()) {
                        drawShapeLayer(
                            parsedShapes = parsedShapes,
                            circles = roadCircles,
                            mutedShapeIds = mutedShapeIds,
                            showUnlinked = showUnlinkedRoads,
                            origin = origin,
                            scale = totalScale,
                            density = density,
                            zoom = userZoom,
                        )
                    } else {
                        // Safe geometric fallback
                        graph.roads.forEach { road ->
                            val a = graph.nodes[road.from]
                            val b = graph.nodes[road.to]
                            drawLine(
                                color = Color(0xCC3E4A5C),
                                start = mapToScreen(a.x.toFloat(), a.y.toFloat()),
                                end = mapToScreen(b.x.toFloat(), b.y.toFloat()),
                                strokeWidth = 2.dp.toPx(),
                            )
                        }
                    }

                    // 2. Active Planned Itinerary or Direct Route
                    if (itinerary != null && itinerary.legs.isNotEmpty()) {
                        for (leg in itinerary.legs) {
                            if (leg.nodes.size < 2) continue
                            val legPath = Path()
                            leg.nodes.forEachIndexed { i, nIdx ->
                                val c = graph.nodes[nIdx]
                                val sc = mapToScreen(c.x.toFloat(), c.y.toFloat())
                                if (i == 0) legPath.moveTo(sc.x, sc.y) else legPath.lineTo(sc.x, sc.y)
                            }
                            drawPath(
                                path = legPath,
                                color = Color.White,
                                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                            if (leg.mode == MapRouteLeg.Mode.STATION) {
                                drawPath(
                                    path = legPath,
                                    color = Color(0xFF1D6F72),
                                    style = Stroke(
                                        width = 3.5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                                    ),
                                )
                            } else {
                                drawPath(
                                    path = legPath,
                                    color = Color(0xFFB34E35),
                                    style = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                            }
                        }
                    }

                    // 3. Points (real 18 game icons + non-color status badges + collision-free labels & gathering summary badges)
                    val blockedPins = accessResult?.blockedPins.orEmpty()
                    val attentionPins = accessResult?.attentionPins.orEmpty()
                    val placedBoxes = mutableListOf<Rect>()

                    val orderedForDraw = displayPoints.sortedBy { item ->
                        val pid = item.point.id
                        when {
                            pid == selectedPointId || pid == startPointId || pid == endPointId || pid in stopByPin -> 3
                            item.point.type in MAJOR_TYPES -> 2
                            else -> 1
                        }
                    }

                    for (item in orderedForDraw) {
                        val pt = item.point
                        val center = mapToScreen(pt.position.x.toFloat(), pt.position.y.toFloat())
                        if (center.x < -60f || center.y < -60f || center.x > size.width + 60f || center.y > size.height + 60f) continue

                        val isSelected = pt.id == selectedPointId
                        val isVisited = pt.id in visitedPointIds
                        val isBlocked = pt.id in blockedPins
                        val isAttention = pt.id in attentionPins
                        val isPinnedMatch = pinnedMaterialId != null && pinnedMaterialId in item.materialIds
                        val isEndpoint = pt.id == startPointId || pt.id == endPointId
                        val stopInfo = stopByPin[pt.id]

                        val zoomFactor = sqrt(userZoom.coerceIn(1f, 4f))
                        val baseIconDp = when {
                            isSelected || isEndpoint || isPinnedMatch || stopInfo != null -> 20f
                            pt.type == "拠点" -> 16f
                            pt.type == "準拠点" || pt.type == "神殿" || pt.type == "砦" -> 12.5f
                            pt.type in MAJOR_TYPES -> 10.5f
                            else -> 9.5f
                        }
                        val iconPx = (baseIconDp * (0.85f + 0.35f * (zoomFactor - 1f))).dp.toPx().roundToInt()
                        val iconAlpha = when {
                            isSelected || isPinnedMatch || stopInfo != null || isEndpoint -> 1f
                            dimExplored && isVisited -> 0.42f
                            isBlocked -> 0.72f
                            else -> 0.98f
                        }

                        // Highlight halo ring for selected / PIN / endpoints
                        if (isSelected || isPinnedMatch || isEndpoint || stopInfo != null) {
                            val ringColor = when {
                                isPinnedMatch -> Color(0xFFF59E0B)
                                pt.id == startPointId -> Color(0xFF15803D)
                                pt.id == endPointId -> Color(0xFFB34E35)
                                stopInfo != null -> Color(0xFF9A3412)
                                else -> Color(0xFF2563EB)
                            }
                            drawCircle(color = Color.White, radius = iconPx * 0.62f, center = center)
                            drawCircle(color = ringColor, radius = iconPx * 0.56f, center = center, style = Stroke(width = 2.6.dp.toPx()))
                        }

                        val bmp = if (isBlocked) icons?.mutedImages?.get(pt.type) ?: icons?.colorImages?.get(pt.type)
                        else icons?.colorImages?.get(pt.type)

                        if (bmp != null) {
                            drawImage(
                                image = bmp,
                                dstOffset = IntOffset((center.x - iconPx / 2f).roundToInt(), (center.y - iconPx / 2f).roundToInt()),
                                dstSize = IntSize(iconPx, iconPx),
                                alpha = iconAlpha,
                            )
                        } else {
                            val typeHex = typesById[pt.type]?.colorHex
                            val dotColor = parseComposeColor(typeHex, Color(0xFFB34E35))
                            drawCircle(color = Color.White, radius = iconPx * 0.42f, center = center, alpha = iconAlpha)
                            drawCircle(color = dotColor, radius = iconPx * 0.34f, center = center, alpha = iconAlpha)
                        }

                        // Reserve icon box so text labels don't sit on top of icon glyphs
                        val half = iconPx * 0.5f
                        placedBoxes.add(Rect(center.x - half, center.y - half, center.x + half, center.y + half))

                        // Non-color proportional status corner badges: visited ✓ / blocked 🔒 / attention !
                        val cornerR = (iconPx * 0.16f).coerceIn(2.2.dp.toPx(), 4.2.dp.toPx())
                        if (isVisited) {
                            val bc = Offset(center.x + half * 0.78f, center.y - half * 0.78f)
                            drawCircle(Color.White, radius = cornerR + 1.dp.toPx(), center = bc)
                            drawCircle(Color(0xFF2E7D32), radius = cornerR, center = bc)
                        } else if (isBlocked) {
                            val bc = Offset(center.x + half * 0.78f, center.y - half * 0.78f)
                            drawCircle(Color(0xFF1F2937), radius = cornerR + 0.8.dp.toPx(), center = bc)
                            drawCircle(Color(0xFFEF4444), radius = cornerR, center = bc, style = Stroke(width = 1.1.dp.toPx()))
                        } else if (isAttention) {
                            val bc = Offset(center.x + half * 0.78f, center.y - half * 0.78f)
                            drawCircle(Color.White, radius = cornerR + 0.6.dp.toPx(), center = bc)
                            drawCircle(Color(0xFFD97706), radius = cornerR, center = bc)
                        }

                        if (stopInfo != null || isEndpoint) {
                            val tag = when {
                                stopInfo != null -> stopInfo.order.toString()
                                pt.id == startPointId -> "起"
                                else -> "终"
                            }
                            labelTextPaint.textSize = 10.sp.toPx()
                            val w = labelTextPaint.measureText(tag) + 10.dp.toPx()
                            val h = 16.dp.toPx()
                            val px = center.x - w * 0.5f
                            val py = center.y - half - h - 2.dp.toPx()
                            labelBgPaint.color = when {
                                pt.id == startPointId -> android.graphics.Color.parseColor("#15803D")
                                pt.id == endPointId -> android.graphics.Color.parseColor("#B34E35")
                                else -> android.graphics.Color.parseColor("#9A3412")
                            }
                            drawContext.canvas.nativeCanvas.drawRoundRect(
                                px, py, px + w, py + h, 8f, 8f, labelBgPaint,
                            )
                            labelTextPaint.textAlign = android.graphics.Paint.Align.CENTER
                            drawContext.canvas.nativeCanvas.drawText(tag, center.x, py + h * 0.74f, labelTextPaint)
                            labelTextPaint.textAlign = android.graphics.Paint.Align.LEFT
                        }
                    }

                    // 4. Carriage express badges & Collision-avoided location labels + compact gathering badges
                    for (leg in itinerary?.legs.orEmpty()) {
                        if (leg.mode != MapRouteLeg.Mode.STATION || leg.nodes.size < 2) continue
                        val a = graph.nodes.getOrNull(leg.nodes.first()) ?: continue
                        val b = graph.nodes.getOrNull(leg.nodes.last()) ?: continue
                        val pa = mapToScreen(a.x.toFloat(), a.y.toFloat())
                        val pb = mapToScreen(b.x.toFloat(), b.y.toFloat())
                        val mid = Offset((pa.x + pb.x) * 0.5f, (pa.y + pb.y) * 0.5f)
                        if (mid.x < 0f || mid.y < 0f || mid.x > size.width || mid.y > size.height) continue
                        val tag = "马车 ${leg.fare}G"
                        labelTextPaint.textSize = 9.5f.sp.toPx()
                        val pad = 5.dp.toPx()
                        val w = labelTextPaint.measureText(tag) + pad * 2f
                        val h = 15.dp.toPx()
                        val box = Rect(mid.x - w * 0.5f, mid.y - h * 0.5f, mid.x + w * 0.5f, mid.y + h * 0.5f)
                        if (placedBoxes.none { it.overlaps(box) }) {
                            placedBoxes.add(box)
                            labelBgPaint.color = android.graphics.Color.argb(236, 15, 118, 110)
                            drawContext.canvas.nativeCanvas.drawRoundRect(box.left, box.top, box.right, box.bottom, 7.dp.toPx(), 7.dp.toPx(), labelBgPaint)
                            labelTextPaint.textAlign = android.graphics.Paint.Align.CENTER
                            drawContext.canvas.nativeCanvas.drawText(tag, mid.x, box.top + h * 0.74f, labelTextPaint)
                            labelTextPaint.textAlign = android.graphics.Paint.Align.LEFT
                        }
                    }

                    val showGatherPills = userZoom >= 2.5f || pinnedMaterialId != null || hasActiveFilterOrSearch
                    val labelCandidates = orderedForDraw.asReversed()
                    labelTextPaint.textSize = 10.5f.sp.toPx()
                    subTextPaint.textSize = 9.2f.sp.toPx()

                    for (item in labelCandidates) {
                        val pt = item.point
                        val pid = pt.id
                        val isPriority = pid == selectedPointId || pid == startPointId || pid == endPointId || pid in stopByPin || (pinnedMaterialId != null && pinnedMaterialId in item.materialIds)
                        val shouldTryLabel = isPriority || pt.type == "拠点" || userZoom >= 1.9f || (hasActiveFilterOrSearch && userZoom >= 1.2f)
                        if (!shouldTryLabel) continue

                        val center = mapToScreen(pt.position.x.toFloat(), pt.position.y.toFloat())
                        if (center.x < 0f || center.y < 0f || center.x > size.width || center.y > size.height) continue

                        val gatherLine = if (showGatherPills && item.primaryMaterials.isNotEmpty()) {
                            if (pinnedMaterialTitle != null && pinnedMaterialId in item.materialIds) {
                                "★ $pinnedMaterialTitle"
                            } else {
                                item.primaryMaterials.take(2).joinToString(" · ")
                            }
                        } else {
                            ""
                        }

                        val titleText = pt.title
                        val titleW = labelTextPaint.measureText(titleText)
                        val subW = if (gatherLine.isNotEmpty()) subTextPaint.measureText(gatherLine) else 0f
                        val padH = 6.dp.toPx()
                        val padV = 3.dp.toPx()
                        val boxW = maxOf(titleW, subW) + padH * 2f
                        val lineH = 13.dp.toPx()
                        val boxH = if (gatherLine.isNotEmpty()) lineH * 2f + padV else lineH + padV

                        val candidateBox = Rect(
                            left = center.x + 14.dp.toPx(),
                            top = center.y - boxH * 0.5f,
                            right = center.x + 14.dp.toPx() + boxW,
                            bottom = center.y + boxH * 0.5f,
                        )
                        val overlaps = !isPriority && placedBoxes.any { it.overlaps(candidateBox) }
                        if (overlaps || candidateBox.right > size.width + 20f) continue

                        placedBoxes.add(candidateBox)
                        labelBgPaint.color = if (isPriority) {
                            android.graphics.Color.argb(232, 31, 41, 55)
                        } else {
                            android.graphics.Color.argb(198, 24, 30, 41)
                        }
                        drawContext.canvas.nativeCanvas.drawRoundRect(
                            candidateBox.left,
                            candidateBox.top,
                            candidateBox.right,
                            candidateBox.bottom,
                            8.dp.toPx(),
                            8.dp.toPx(),
                            labelBgPaint,
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            titleText,
                            candidateBox.left + padH,
                            candidateBox.top + lineH * 0.85f,
                            labelTextPaint,
                        )
                        if (gatherLine.isNotEmpty()) {
                            drawContext.canvas.nativeCanvas.drawText(
                                gatherLine,
                                candidateBox.left + padH,
                                candidateBox.top + lineH * 1.78f,
                                subTextPaint,
                            )
                        }
                    }
                }
            }

            if (showChrome) {
                // Compact bottom map status strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "显示 ${displayPoints.size}/${visiblePoints.size} 个匹配地标",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = when {
                            (itinerary?.carriageRideCount ?: 0) > 0 -> "实线步行 · 青色虚线马车速行"
                            userZoom < 1.8f && !hasActiveFilterOrSearch && pinnedMaterialId == null -> "放大至 2.5x 可直接在图上显示采集素材"
                            else -> "已开启详细素材与图标视图"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawShapeLayer(
    parsedShapes: List<ParsedRoadShape>,
    circles: List<MapRoadCircle>,
    mutedShapeIds: Set<Int>,
    showUnlinked: Boolean,
    origin: Offset,
    scale: Float,
    density: Float,
    zoom: Float,
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f * density, 5f * density), 0f)
    val haloWidth = (2.8f + zoom * 0.4f) * density
    val roadWidth = (1.5f + zoom * 0.25f) * density
    val arrowSize = (4.5f + zoom * 0.5f) * density

    drawContext.canvas.save()
    drawContext.canvas.translate(origin.x, origin.y)

    for (parsed in parsedShapes) {
        val shp = parsed.shape
        if (!shp.linked) {
            if (!showUnlinked) continue
            val path = MapPathGeometry.toComposePath(parsed.commands, scale, scale)
            drawPath(
                path = path,
                color = Color(0x99886248),
                style = Stroke(width = 1.2f * density, cap = StrokeCap.Round, pathEffect = dash),
            )
            continue
        }
        if (!shp.visible) continue
        val path = MapPathGeometry.toComposePath(parsed.commands, scale, scale)
        if (shp.id in mutedShapeIds) {
            drawPath(
                path = path,
                color = Color(0x66767E8C),
                style = Stroke(width = roadWidth * 0.8f, cap = StrokeCap.Round),
            )
        } else {
            drawPath(
                path = path,
                color = Color(0xC2FAF6EC),
                style = Stroke(width = haloWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = path,
                color = Color(0xBF3E4A5C),
                style = Stroke(width = roadWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val arrow = parsed.arrow
            if (arrow != null && zoom >= 1.35f) {
                val pts = MapPathGeometry.chevronPoints(arrow.x * scale, arrow.y * scale, arrow.angleRad, arrowSize)
                val ap = Path().apply {
                    moveTo(pts[0], pts[1])
                    lineTo(pts[2], pts[3])
                    lineTo(pts[4], pts[5])
                }
                drawPath(ap, Color(0xFF1F2937), style = Stroke(width = 1.5f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }

    if (zoom >= 2.0f) {
        for (c in circles) {
            val cx = c.x.toFloat() * scale
            val cy = c.y.toFloat() * scale
            val r = (c.radius.toFloat() * scale * 0.36f).coerceIn(1.5f * density, 3.8f * density)
            drawCircle(color = Color.White, radius = r, center = Offset(cx, cy))
            drawCircle(color = Color(0xFF3E4A5C), radius = r, center = Offset(cx, cy), style = Stroke(width = 1.0f * density))
        }
    }

    drawContext.canvas.restore()
}

private fun parseComposeColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

private val OVERVIEW_LANDMARK_TYPES = setOf("拠点", "準拠点", "神殿", "砦", "駅", "ダンジョン")
private val MAJOR_TYPES = setOf("拠点", "準拠点", "関所", "ダンジョン", "神殿", "駅", "砦")
