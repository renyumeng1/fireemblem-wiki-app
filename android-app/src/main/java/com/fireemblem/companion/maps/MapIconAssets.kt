package com.fireemblem.companion.maps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class MapIconSet(
    val colorBitmaps: Map<String, Bitmap>,
    val mutedBitmaps: Map<String, Bitmap>,
    val colorImages: Map<String, ImageBitmap>,
    val mutedImages: Map<String, ImageBitmap>,
)

object MapIconAssets {
    fun load(context: Context, types: List<MapPointType>): MapIconSet {
        val colorBitmaps = HashMap<String, Bitmap>(types.size)
        val mutedBitmaps = HashMap<String, Bitmap>(types.size)
        val colorImages = HashMap<String, ImageBitmap>(types.size)
        val mutedImages = HashMap<String, ImageBitmap>(types.size)

        val grayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.18f) })
            alpha = 190
        }

        for (t in types) {
            val rel = t.iconAsset.trimStart('/')
            if (rel.isBlank()) continue
            val bitmap = runCatching {
                context.assets.open("world-map/$rel").use(BitmapFactory::decodeStream)
            }.getOrNull() ?: continue
            colorBitmaps[t.id] = bitmap
            colorImages[t.id] = bitmap.asImageBitmap()

            val muted = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            Canvas(muted).drawBitmap(bitmap, 0f, 0f, grayPaint)
            mutedBitmaps[t.id] = muted
            mutedImages[t.id] = muted.asImageBitmap()
        }
        return MapIconSet(colorBitmaps, mutedBitmaps, colorImages, mutedImages)
    }

    fun loadAssetBitmap(context: Context, assetPath: String?): Bitmap? {
        if (assetPath.isNullOrBlank()) return null
        val cleaned = assetPath.trimStart('/')
        val candidates = listOf(
            cleaned,
            "wiki/$cleaned",
        )
        for (candidate in candidates) {
            val bmp = runCatching {
                context.assets.open(candidate).use(BitmapFactory::decodeStream)
            }.getOrNull()
            if (bmp != null) return bmp
        }
        return null
    }
}

object MapPathGeometry {
    data class ArrowMarker(
        val x: Float,
        val y: Float,
        val angleRad: Float,
    )

    fun toComposePath(commands: List<SvgPathCommand>, scaleX: Float, scaleY: Float): Path {
        val path = Path()
        for (cmd in commands) {
            when (cmd) {
                is SvgPathCommand.MoveTo -> path.moveTo(cmd.x * scaleX, cmd.y * scaleY)
                is SvgPathCommand.LineTo -> path.lineTo(cmd.x * scaleX, cmd.y * scaleY)
                is SvgPathCommand.CubicTo -> path.cubicTo(
                    cmd.x1 * scaleX, cmd.y1 * scaleY,
                    cmd.x2 * scaleX, cmd.y2 * scaleY,
                    cmd.x3 * scaleX, cmd.y3 * scaleY,
                )
                is SvgPathCommand.QuadTo -> path.quadraticTo(
                    cmd.x1 * scaleX, cmd.y1 * scaleY,
                    cmd.x2 * scaleX, cmd.y2 * scaleY,
                )
                SvgPathCommand.Close -> path.close()
            }
        }
        return path
    }

    fun toAndroidPath(commands: List<SvgPathCommand>, scaleX: Float, scaleY: Float): android.graphics.Path {
        val path = android.graphics.Path()
        for (cmd in commands) {
            when (cmd) {
                is SvgPathCommand.MoveTo -> path.moveTo(cmd.x * scaleX, cmd.y * scaleY)
                is SvgPathCommand.LineTo -> path.lineTo(cmd.x * scaleX, cmd.y * scaleY)
                is SvgPathCommand.CubicTo -> path.cubicTo(
                    cmd.x1 * scaleX, cmd.y1 * scaleY,
                    cmd.x2 * scaleX, cmd.y2 * scaleY,
                    cmd.x3 * scaleX, cmd.y3 * scaleY,
                )
                is SvgPathCommand.QuadTo -> path.quadTo(
                    cmd.x1 * scaleX, cmd.y1 * scaleY,
                    cmd.x2 * scaleX, cmd.y2 * scaleY,
                )
                SvgPathCommand.Close -> path.close()
            }
        }
        return path
    }

    fun midpointArrow(commands: List<SvgPathCommand>, direction: Int): ArrowMarker? {
        if (direction == 0 || commands.isEmpty()) return null
        val samples = samplePoints(commands)
        if (samples.size < 2) return null
        val midIdx = (samples.size / 2).coerceIn(1, samples.lastIndex)
        val p0 = samples[midIdx - 1]
        val p1 = samples[midIdx]
        val dx = if (direction >= 0) p1.first - p0.first else p0.first - p1.first
        val dy = if (direction >= 0) p1.second - p0.second else p0.second - p1.second
        if (sqrt(dx * dx + dy * dy) < 1e-3f) return null
        val angle = atan2(dy.toDouble(), dx.toDouble()).toFloat()
        return ArrowMarker((p0.first + p1.first) * 0.5f, (p0.second + p1.second) * 0.5f, angle)
    }

    private fun samplePoints(commands: List<SvgPathCommand>): List<Pair<Float, Float>> {
        val out = mutableListOf<Pair<Float, Float>>()
        var cx = 0f
        var cy = 0f
        for (cmd in commands) {
            when (cmd) {
                is SvgPathCommand.MoveTo -> {
                    cx = cmd.x; cy = cmd.y
                    out.add(cx to cy)
                }
                is SvgPathCommand.LineTo -> {
                    out.add((cx + cmd.x) * 0.5f to (cy + cmd.y) * 0.5f)
                    cx = cmd.x; cy = cmd.y
                    out.add(cx to cy)
                }
                is SvgPathCommand.CubicTo -> {
                    for (t in listOf(0.25f, 0.5f, 0.75f, 1.0f)) {
                        val u = 1f - t
                        val x = u * u * u * cx + 3f * u * u * t * cmd.x1 + 3f * u * t * t * cmd.x2 + t * t * t * cmd.x3
                        val y = u * u * u * cy + 3f * u * u * t * cmd.y1 + 3f * u * t * t * cmd.y2 + t * t * t * cmd.y3
                        out.add(x to y)
                    }
                    cx = cmd.x3; cy = cmd.y3
                }
                is SvgPathCommand.QuadTo -> {
                    for (t in listOf(0.5f, 1.0f)) {
                        val u = 1f - t
                        val x = u * u * cx + 2f * u * t * cmd.x1 + t * t * cmd.x2
                        val y = u * u * cy + 2f * u * t * cmd.y1 + t * t * cmd.y2
                        out.add(x to y)
                    }
                    cx = cmd.x2; cy = cmd.y2
                }
                SvgPathCommand.Close -> Unit
            }
        }
        return out
    }

    fun chevronPoints(x: Float, y: Float, angleRad: Float, size: Float): FloatArray {
        val backAngle = PI.toFloat() * 0.78f
        val x1 = x + cos(angleRad + backAngle) * size
        val y1 = y + sin(angleRad + backAngle) * size
        val x2 = x + cos(angleRad - backAngle) * size
        val y2 = y + sin(angleRad - backAngle) * size
        return floatArrayOf(x1, y1, x, y, x2, y2)
    }
}
