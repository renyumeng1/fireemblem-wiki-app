package com.fireemblem.companion.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fireemblem.companion.content.ComparisonAssetOrigin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Standardized compact avatar tiers extracted for v0.3.4 comparison headers, sticky bars,
 * phone anchors and pickers, ready for v0.3.5 backing resolver/cache upgrades.
 */
internal enum class AvatarSizeTier(
    val sizeDp: Dp,
    val cornerDp: Dp,
) {
    MINI(20.dp, 6.dp),
    STICKY(26.dp, 8.dp),
    PICKER(40.dp, 10.dp),
    HEADER(48.dp, 12.dp),
}

private val HeadBiasedCropAlignment: Alignment = BiasAlignment(0f, -0.65f)

private data class AvatarTileLoadState(
    val fullPath: String?,
    val bitmap: ImageBitmap?,
    val loaded: Boolean,
)

@Composable
internal fun CharacterAvatarTile(
    assetPath: String?,
    assetOrigin: ComparisonAssetOrigin,
    contentDescription: String,
    tier: AvatarSizeTier,
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
    fallbackInitial: String? = null,
) {
    CharacterAvatarTile(
        assetPath = assetPath,
        assetOrigin = assetOrigin,
        contentDescription = contentDescription,
        size = tier.sizeDp,
        modifier = modifier,
        cornerRadius = tier.cornerDp,
        borderColor = borderColor,
        borderWidth = borderWidth,
        fallbackInitial = fallbackInitial,
    )
}

@Composable
internal fun CharacterAvatarTile(
    assetPath: String?,
    assetOrigin: ComparisonAssetOrigin,
    contentDescription: String,
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
    fallbackInitial: String? = null,
) {
    val context = LocalContext.current
    val resolvedFullPath = assetPath?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
        when (assetOrigin) {
            ComparisonAssetOrigin.WIKI_RELATIVE -> if (raw.startsWith("wiki/")) raw else "wiki/$raw"
            ComparisonAssetOrigin.FULL_ASSET_PATH -> raw
        }
    }

    val loadState by produceState(
        initialValue = AvatarTileLoadState(resolvedFullPath, null, resolvedFullPath == null),
        resolvedFullPath,
        context,
    ) {
        if (resolvedFullPath == null) {
            value = AvatarTileLoadState(null, null, loaded = true)
            return@produceState
        }
        val decoded = withContext(Dispatchers.IO) {
            try {
                context.assets.open(resolvedFullPath).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        value = AvatarTileLoadState(resolvedFullPath, decoded, loaded = true)
    }

    val current = loadState.takeIf { it.fullPath == resolvedFullPath }
    val bitmap = current?.bitmap
    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        when {
            bitmap != null -> {
                Image(
                    bitmap = bitmap,
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize().clip(shape),
                    contentScale = ContentScale.Crop,
                    alignment = HeadBiasedCropAlignment,
                )
            }
            resolvedFullPath != null && current?.loaded == true -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { this.contentDescription = "$contentDescription（图片暂不可用）" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BrokenImage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size((size * 0.52f).coerceAtLeast(12.dp)),
                    )
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { this.contentDescription = contentDescription },
                    contentAlignment = Alignment.Center,
                ) {
                    val initial = fallbackInitial?.trim()?.firstOrNull()?.toString()
                    if (initial != null && size >= 28.dp) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size((size * 0.55f).coerceAtLeast(12.dp)),
                        )
                    }
                }
            }
        }
    }
}
