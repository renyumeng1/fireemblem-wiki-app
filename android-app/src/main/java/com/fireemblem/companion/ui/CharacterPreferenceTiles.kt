package com.fireemblem.companion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal data class CharacterPreferenceTileItem(
    val key: String,
    val name: String,
    val assetPath: String?,
    val targetEntryId: String?,
)

@Composable
internal fun CharacterPreferenceGroup(
    title: String,
    items: List<CharacterPreferenceTileItem>,
    accent: Color,
    tagPrefix: String,
    onOpenEntry: (String) -> Unit,
) {
    if (items.isEmpty()) return
    val showArtwork = items.any { !it.assetPath.isNullOrBlank() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title + "（" + items.size + "）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (!showArtwork) {
                Text("图片暂缺", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(tagPrefix + ":artwork-unavailable"))
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().testTag(tagPrefix + ":grid")) {
            val spacing = 8.dp
            val minimumTileWidth = 144.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val columns = ((maxWidth + spacing) / (minimumTileWidth + spacing))
                .toInt().coerceIn(1, 4)
            Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                items.chunked(columns).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                    ) {
                        row.forEach { item ->
                            key(item.key) {
                                CharacterPreferenceTile(
                                    item = item,
                                    tagPrefix = tagPrefix,
                                    onOpenEntry = onOpenEntry,
                                    showArtwork = showArtwork,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterPreferenceTile(
    item: CharacterPreferenceTileItem,
    tagPrefix: String,
    onOpenEntry: (String) -> Unit,
    showArtwork: Boolean,
    modifier: Modifier = Modifier,
) {
    val tileModifier = modifier.heightIn(min = if (showArtwork) 72.dp else 52.dp)
        .testTag(tagPrefix + ":item:" + item.key)
    val body: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showArtwork) Surface(
                modifier = Modifier.size(40.dp).testTag(tagPrefix + ":art:" + item.key),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box(Modifier.padding(3.dp), contentAlignment = Alignment.Center) {
                    val placeholder: @Composable () -> Unit = {
                        Box(
                            Modifier.fillMaxWidth().semantics { contentDescription = item.name + "暂无图片" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("暂无图", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val assetPath = item.assetPath?.takeIf { it.isNotBlank() }
                    if (assetPath == null) placeholder()
                    else GamePackAssetImageOrFallback(
                        assetPath = assetPath,
                        contentDescription = item.name + "图标",
                        modifier = Modifier.size(34.dp),
                        fallback = placeholder,
                    )
                }
            }
            Text(
                item.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                minLines = if (showArtwork) 2 else 1,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    val shape = RoundedCornerShape(12.dp)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    val targetId = item.targetEntryId
    if (targetId != null) {
        Surface(
            onClick = { onOpenEntry(targetId) },
            modifier = tileModifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = border,
        ) { body() }
    } else {
        Surface(
            modifier = tileModifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = border,
        ) { body() }
    }
}
