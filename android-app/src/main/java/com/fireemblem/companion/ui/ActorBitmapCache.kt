package com.fireemblem.companion.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class CachedActorBitmap(
    val bitmap: ImageBitmap,
    val sourceWidthPx: Int,
    val sourceHeightPx: Int,
)

internal data class ActorBitmapLoadResult(
    val bitmap: ImageBitmap?,
    val sourceWidthPx: Int = 0,
    val sourceHeightPx: Int = 0,
    val decodeUnavailable: Boolean = false,
)

/**
 * Process-scoped size-aware bounded LRU bitmap cache for actor avatars and Stage busts.
 * Cache key includes both [assetPath] and [targetMaxSidePx] so compact thumbnails never force
 * full-res decoding and cannot collide with high-resolution Stage bitmaps.
 */
internal object ActorBitmapCache {
    private val maxCacheKiB: Int = (
        (Runtime.getRuntime().maxMemory() / 10L)
            .coerceIn(8L * 1024L * 1024L, 24L * 1024L * 1024L) / 1024L
        ).toInt()

    private val lock = Any()

    private val cache = object : LruCache<String, Pair<CachedActorBitmap, Int>>(maxCacheKiB) {
        override fun sizeOf(key: String, value: Pair<CachedActorBitmap, Int>): Int = value.second.coerceAtLeast(1)
    }

    internal suspend fun load(
        context: Context,
        assetPath: String,
        targetMaxSidePx: Int,
    ): ActorBitmapLoadResult {
        val cleanPath = assetPath.trim()
        if (cleanPath.isEmpty()) return ActorBitmapLoadResult(bitmap = null)
        val clampedTarget = targetMaxSidePx.coerceIn(48, 768)
        val key = "$cleanPath|$clampedTarget"
        synchronized(lock) {
            cache.get(key)?.first?.let { hit ->
                return ActorBitmapLoadResult(
                    bitmap = hit.bitmap,
                    sourceWidthPx = hit.sourceWidthPx,
                    sourceHeightPx = hit.sourceHeightPx,
                    decodeUnavailable = false,
                )
            }
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                appContext.assets.open(cleanPath).use { input ->
                    BitmapFactory.decodeStream(input, null, bounds)
                }
                val srcW = bounds.outWidth
                val srcH = bounds.outHeight
                if (srcW <= 0 || srcH <= 0) {
                    return@runCatching ActorBitmapLoadResult(bitmap = null, decodeUnavailable = true)
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = computeInSampleSize(srcW, srcH, clampedTarget)
                }
                val decoded = appContext.assets.open(cleanPath).use { input ->
                    BitmapFactory.decodeStream(input, null, decodeOpts)
                } ?: return@runCatching ActorBitmapLoadResult(
                    bitmap = null,
                    sourceWidthPx = srcW,
                    sourceHeightPx = srcH,
                    decodeUnavailable = true,
                )
                val sizeKiB = (decoded.allocationByteCount / 1024).coerceAtLeast(1)
                val imageBitmap = decoded.asImageBitmap()
                val entry = CachedActorBitmap(imageBitmap, srcW, srcH)
                synchronized(lock) {
                    cache.put(key, entry to sizeKiB)
                }
                ActorBitmapLoadResult(
                    bitmap = imageBitmap,
                    sourceWidthPx = srcW,
                    sourceHeightPx = srcH,
                    decodeUnavailable = false,
                )
            }.getOrElse { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (error is IOException || error is OutOfMemoryError || error is IllegalArgumentException) {
                    ActorBitmapLoadResult(bitmap = null, decodeUnavailable = true)
                } else {
                    ActorBitmapLoadResult(bitmap = null, decodeUnavailable = true)
                }
            }
        }
    }

    internal fun clearForTests() {
        synchronized(lock) { cache.evictAll() }
    }

    internal fun computeInSampleSize(widthPx: Int, heightPx: Int, targetMaxSidePx: Int): Int {
        val longest = maxOf(widthPx, heightPx)
        var sample = 1
        while (longest / (sample * 2) >= targetMaxSidePx) {
            sample *= 2
        }
        return sample
    }
}
