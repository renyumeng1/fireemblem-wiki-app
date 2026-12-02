package com.fireemblem.companion.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fireemblem.companion.content.ComparisonAssetOrigin

/**
 * Standardized compact avatar tiers extracted for v0.3.4 comparison headers, sticky bars,
 * phone anchors and pickers; delegates to [ActorAvatar] and [ActorBitmapCache].
 */
internal enum class AvatarSizeTier(
    val sizeDp: Dp,
    val cornerDp: Dp,
    val delegateTier: ActorAvatarTier,
) {
    MINI(20.dp, 6.dp, ActorAvatarTier.XS),
    STICKY(26.dp, 8.dp, ActorAvatarTier.XS),
    PICKER(40.dp, 10.dp, ActorAvatarTier.SM),
    HEADER(48.dp, 12.dp, ActorAvatarTier.MD),
}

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
    val resolvedFullPath = resolveComparisonAssetPath(assetPath, assetOrigin)
    ActorAvatar(
        fullAssetPath = resolvedFullPath,
        displayName = fallbackInitial?.takeIf { it.isNotBlank() } ?: contentDescription,
        tier = tier.delegateTier,
        modifier = modifier,
        sizeOverride = tier.sizeDp,
        cornerRadiusOverride = tier.cornerDp,
        borderColor = borderColor,
        borderWidth = borderWidth,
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
    val delegateTier = when {
        size <= 28.dp -> ActorAvatarTier.XS
        size <= 44.dp -> ActorAvatarTier.SM
        else -> ActorAvatarTier.MD
    }
    val resolvedFullPath = resolveComparisonAssetPath(assetPath, assetOrigin)
    ActorAvatar(
        fullAssetPath = resolvedFullPath,
        displayName = fallbackInitial?.takeIf { it.isNotBlank() } ?: contentDescription,
        tier = delegateTier,
        modifier = modifier,
        sizeOverride = size,
        cornerRadiusOverride = cornerRadius,
        borderColor = borderColor,
        borderWidth = borderWidth,
    )
}
