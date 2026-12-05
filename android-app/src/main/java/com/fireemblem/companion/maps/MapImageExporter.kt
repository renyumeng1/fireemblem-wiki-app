package com.fireemblem.companion.maps

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.min

object MapImageExporter {
    fun render(
        terrain: Bitmap,
        mapWidth: Double,
        mapHeight: Double,
        points: List<MapPoint>,
        graph: MapGraph,
        route: MapRoute?,
        visited: Set<String>,
        roadShapes: List<MapRoadShape> = emptyList(),
        roadCircles: List<MapRoadCircle> = emptyList(),
        icons: Map<String, Bitmap> = emptyMap(),
        mutedIcons: Map<String, Bitmap> = emptyMap(),
        itinerary: MapPlannedItinerary? = null,
        mutedShapeIds: Set<Int> = emptySet(),
        blockedPinIds: Set<String> = emptySet(),
        typesById: Map<String, MapPointType> = emptyMap(),
        showUnlinkedRoads: Boolean = false,
    ): Bitmap {
        val result = terrain.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        val scale = min(result.width / mapWidth, result.height / mapHeight).toFloat()
        fun x(coordinate: Double): Float = (coordinate * result.width / mapWidth).toFloat()
        fun y(coordinate: Double): Float = (coordinate * result.height / mapHeight).toFloat()

        if (roadShapes.isNotEmpty()) {
            drawBezierRoads(canvas, roadShapes, roadCircles, mutedShapeIds, showUnlinkedRoads, result.width / mapWidth.toFloat(), result.height / mapHeight.toFloat(), scale)
        } else {
            drawFallbackRoads(canvas, graph, mapWidth, mapHeight, scale)
        }

        // Draw route / itinerary
        val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ROUTE_COLOR
            strokeWidth = ROUTE_WIDTH * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }
        val routeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            strokeWidth = (ROUTE_WIDTH + 3.5f) * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }
        val stationPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = STATION_ROUTE_COLOR
            strokeWidth = ROUTE_WIDTH * scale
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(12f * scale, 8f * scale), 0f)
        }

        if (itinerary != null && itinerary.legs.isNotEmpty()) {
            for (leg in itinerary.legs) {
                val p = android.graphics.Path()
                leg.nodes.forEachIndexed { index, node ->
                    val coord = graph.nodes[node]
                    if (index == 0) p.moveTo(x(coord.x), y(coord.y)) else p.lineTo(x(coord.x), y(coord.y))
                }
                if (leg.mode == MapRouteLeg.Mode.STATION) {
                    canvas.drawPath(p, routeBorder)
                    canvas.drawPath(p, stationPaint)
                } else {
                    canvas.drawPath(p, routeBorder)
                    canvas.drawPath(p, routePaint)
                }
            }
        } else if (route != null && route.nodes.size >= 2) {
            val p = android.graphics.Path()
            route.nodes.forEachIndexed { index, node ->
                val coord = graph.nodes[node]
                if (index == 0) p.moveTo(x(coord.x), y(coord.y)) else p.lineTo(x(coord.x), y(coord.y))
            }
            canvas.drawPath(p, routeBorder)
            canvas.drawPath(p, routePaint)
        }

        // Draw points using authentic icons when provided, with circle fallback for unit tests
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 11f * scale
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val stopByPin = itinerary?.stops?.associateBy { it.pinId }.orEmpty()

        points.forEach { point ->
            val cx = x(point.position.x)
            val cy = y(point.position.y)
            val isVisited = point.id in visited
            val isBlocked = point.id in blockedPinIds
            val iconBmp = if (isBlocked) mutedIcons[point.type] ?: icons[point.type] else icons[point.type]

            if (iconBmp != null) {
                val halfSize = when (point.type) {
                    "拠点" -> 16f
                    "準拠点", "関所", "ダンジョン", "神殿" -> 13f
                    else -> 10.5f
                } * scale
                val dst = RectF(cx - halfSize, cy - halfSize, cx + halfSize, cy + halfSize)
                canvas.drawBitmap(iconBmp, null, dst, null)
                if (isVisited) {
                    val checkR = 5.5f * scale
                    val bx = cx + halfSize * 0.72f
                    val by = cy - halfSize * 0.72f
                    badgePaint.color = EXPLORED_COLOR
                    canvas.drawCircle(bx, by, checkR, badgePaint)
                    badgePaint.color = android.graphics.Color.WHITE
                    canvas.drawCircle(bx, by, checkR * 0.45f, badgePaint)
                }
            } else {
                val r = (if (isVisited) 6f else 4f) * scale
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    val hex = typesById[point.type]?.colorHex
                    color = when {
                        isVisited -> EXPLORED_COLOR
                        hex != null -> runCatching { android.graphics.Color.parseColor(hex) }.getOrDefault(LOCATION_COLOR)
                        else -> LOCATION_COLOR
                    }
                }
                canvas.drawCircle(cx, cy, r, dot)
            }

            val stop = stopByPin[point.id]
            if (stop != null) {
                val pillR = 8f * scale
                badgePaint.color = STOP_BADGE_COLOR
                canvas.drawCircle(cx, cy - 16f * scale, pillR, badgePaint)
                canvas.drawText(stop.order.toString(), cx, cy - 12.5f * scale, textPaint)
            }
        }
        return result
    }

    fun renderRoadLayer(terrain: Bitmap, mapWidth: Double, mapHeight: Double, graph: MapGraph): Bitmap {
        val roads = Bitmap.createBitmap(terrain.width, terrain.height, Bitmap.Config.ARGB_8888)
        drawFallbackRoads(Canvas(roads), graph, mapWidth, mapHeight, min(terrain.width / mapWidth, terrain.height / mapHeight).toFloat())
        return roads
    }

    private fun drawBezierRoads(
        canvas: Canvas,
        shapes: List<MapRoadShape>,
        circles: List<MapRoadCircle>,
        mutedShapeIds: Set<Int>,
        showUnlinked: Boolean,
        sx: Float,
        sy: Float,
        scale: Float,
    ) {
        val activeHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ROAD_HALO_COLOR
            strokeWidth = 3.8f * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }
        val activeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ROAD_COLOR
            strokeWidth = 2.1f * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }
        val mutedStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ROAD_MUTED_COLOR
            strokeWidth = 1.6f * scale
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val unlinkedStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ROAD_UNLINKED_COLOR
            strokeWidth = 1.4f * scale
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(6f * scale, 5f * scale), 0f)
        }
        val circleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
        val circleBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ROAD_COLOR
            strokeWidth = 1.2f * scale
            style = Paint.Style.STROKE
        }

        for (shp in shapes) {
            if (!shp.linked) {
                if (!showUnlinked) continue
                val p = MapPathGeometry.toAndroidPath(SvgPathParser.parse(shp.pathD), sx, sy)
                canvas.drawPath(p, unlinkedStroke)
                continue
            }
            if (!shp.visible) continue
            val cmds = SvgPathParser.parse(shp.pathD)
            val p = MapPathGeometry.toAndroidPath(cmds, sx, sy)
            if (shp.id in mutedShapeIds) {
                canvas.drawPath(p, mutedStroke)
            } else {
                canvas.drawPath(p, activeHalo)
                canvas.drawPath(p, activeStroke)
            }
        }
        for (c in circles) {
            val cx = c.x.toFloat() * sx
            val cy = c.y.toFloat() * sy
            val r = (c.radius.toFloat() * 0.42f * scale).coerceIn(1.6f * scale, 4f * scale)
            canvas.drawCircle(cx, cy, r, circleFill)
            canvas.drawCircle(cx, cy, r, circleBorder)
        }
    }

    private fun drawFallbackRoads(canvas: Canvas, graph: MapGraph, mapWidth: Double, mapHeight: Double, scale: Float) {
        fun x(coordinate: Double) = (coordinate * canvas.width / mapWidth).toFloat()
        fun y(coordinate: Double) = (coordinate * canvas.height / mapHeight).toFloat()
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ROAD_HALO_COLOR
            strokeWidth = (ROAD_WIDTH + ROAD_HALO_WIDTH) * scale
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ROAD_COLOR
            strokeWidth = ROAD_WIDTH * scale
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        graph.roads.forEach { road ->
            val from = graph.nodes[road.from]
            val to = graph.nodes[road.to]
            canvas.drawLine(x(from.x), y(from.y), x(to.x), y(to.y), halo)
        }
        graph.roads.forEach { road ->
            val from = graph.nodes[road.from]
            val to = graph.nodes[road.to]
            canvas.drawLine(x(from.x), y(from.y), x(to.x), y(to.y), stroke)
        }
    }

    private const val ROAD_WIDTH = 2.6f
    private const val ROAD_HALO_WIDTH = 2.2f
    private const val ROUTE_WIDTH = 5.2f
    private val ROAD_COLOR = android.graphics.Color.argb(188, 62, 74, 92)
    private val ROAD_HALO_COLOR = android.graphics.Color.argb(190, 250, 246, 236)
    private val ROAD_MUTED_COLOR = android.graphics.Color.argb(95, 118, 126, 140)
    private val ROAD_UNLINKED_COLOR = android.graphics.Color.argb(135, 136, 98, 72)
    private val ROUTE_COLOR = android.graphics.Color.rgb(179, 78, 53)
    private val STATION_ROUTE_COLOR = android.graphics.Color.parseColor("#1D6F72")
    private val EXPLORED_COLOR = android.graphics.Color.rgb(56, 120, 88)
    private val LOCATION_COLOR = android.graphics.Color.rgb(179, 78, 53)
    private val STOP_BADGE_COLOR = android.graphics.Color.parseColor("#9A3412")
}
