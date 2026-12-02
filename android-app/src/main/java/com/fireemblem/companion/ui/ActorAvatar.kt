package com.fireemblem.companion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.HowToVote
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fireemblem.companion.content.ActorArtResolutionStatus
import com.fireemblem.companion.content.ActorPresentation
import com.fireemblem.companion.content.ActorRef
import com.fireemblem.companion.content.ComparisonAssetOrigin

internal val ActorHeadBiasedAlignment: Alignment = BiasAlignment(0f, -0.65f)

internal enum class ActorAvatarTier(
    val sizeDp: Dp,
    val cornerDp: Dp,
    val decodeMaxSidePx: Int,
) {
    XS(24.dp, 6.dp, 72),
    SM(38.dp, 10.dp, 128),
    MD(50.dp, 12.dp, 168),
    STAGE(180.dp, 16.dp, 512),
}

@Composable
internal fun ActorAvatar(
    presentation: ActorPresentation?,
    tier: ActorAvatarTier,
    modifier: Modifier = Modifier,
    sizeOverride: Dp? = null,
    cornerRadiusOverride: Dp? = null,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
    testTag: String? = null,
) {
    val label = presentation?.ref?.displayName?.ifBlank { "角色" } ?: "角色"
    ActorAvatar(
        fullAssetPath = presentation?.fullAssetPath,
        displayName = label,
        tier = tier,
        modifier = modifier,
        sizeOverride = sizeOverride,
        cornerRadiusOverride = cornerRadiusOverride,
        borderColor = borderColor,
        borderWidth = borderWidth,
        isGenericNpc = presentation?.status == ActorArtResolutionStatus.GENERIC_NPC ||
            presentation?.ref?.isGenericNpc == true,
        sourceLowResHint = presentation?.isLowRes == true,
        testTag = testTag,
    )
}

@Composable
internal fun ActorAvatar(
    fullAssetPath: String?,
    displayName: String,
    tier: ActorAvatarTier,
    modifier: Modifier = Modifier,
    sizeOverride: Dp? = null,
    cornerRadiusOverride: Dp? = null,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
    isGenericNpc: Boolean = false,
    sourceLowResHint: Boolean = false,
    testTag: String? = null,
) {
    val context = LocalContext.current
    val resolvedPath = if (isGenericNpc) null else fullAssetPath?.trim()?.takeIf { it.isNotEmpty() }
    val size = sizeOverride ?: tier.sizeDp
    val corner = cornerRadiusOverride ?: tier.cornerDp
    val shape = RoundedCornerShape(corner)

    val loadResult by produceState<ActorBitmapLoadResult?>(
        initialValue = if (resolvedPath == null) ActorBitmapLoadResult(null) else null,
        resolvedPath,
        tier.decodeMaxSidePx,
        context,
    ) {
        value = if (resolvedPath == null) {
            ActorBitmapLoadResult(null)
        } else {
            ActorBitmapCache.load(context, resolvedPath, tier.decodeMaxSidePx)
        }
    }

    val appliedModifier = modifier
        .size(size)
        .let { if (testTag != null) it.testTag(testTag) else it }

    Surface(
        modifier = appliedModifier,
        shape = shape,
        color = if (isGenericNpc) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        val bitmap = loadResult?.bitmap
        val decodeFailed = resolvedPath != null && loadResult?.decodeUnavailable == true
        when {
            bitmap != null -> {
                val srcMin = minOf(loadResult?.sourceWidthPx ?: Int.MAX_VALUE, loadResult?.sourceHeightPx ?: Int.MAX_VALUE)
                val effectiveLowRes = sourceLowResHint || (srcMin in 1 until ActorPresentation.LOW_RES_THRESHOLD_PX)
                val cropScale = if (tier == ActorAvatarTier.STAGE && effectiveLowRes) ContentScale.Fit else ContentScale.Crop
                Image(
                    bitmap = bitmap,
                    contentDescription = displayName,
                    modifier = Modifier.fillMaxSize().clip(shape),
                    contentScale = cropScale,
                    alignment = ActorHeadBiasedAlignment,
                )
            }
            decodeFailed -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { this.contentDescription = "$displayName（图片暂不可用）" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BrokenImage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size((size * 0.50f).coerceAtLeast(12.dp)),
                    )
                }
            }
            isGenericNpc -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { this.contentDescription = "$displayName（通用角色）" },
                    contentAlignment = Alignment.Center,
                ) {
                    val monogram = displayName.trim().firstOrNull()?.toString()
                    if (monogram != null && size >= 28.dp) {
                        Text(
                            text = monogram,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size((size * 0.52f).coerceAtLeast(12.dp)),
                        )
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { this.contentDescription = "$displayName（暂无图片）" },
                    contentAlignment = Alignment.Center,
                ) {
                    val initial = displayName.trim().firstOrNull()?.toString()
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
                            modifier = Modifier.size((size * 0.52f).coerceAtLeast(12.dp)),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Large portrait Stage card used by the sequential dialogue reader.
 * Enforces the >= 200px clarity floor: portraits < 200px render cleanly in a framed portrait badge
 * with nameplate rather than stretching pixelated low-res pixels to fill the full Stage slot.
 */
@Composable
internal fun StageActorPortraitCard(
    presentation: ActorPresentation?,
    speakerName: String,
    subtitle: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    isDimmedListener: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolvedPath = if (presentation?.status == ActorArtResolutionStatus.GENERIC_NPC ||
        presentation?.ref?.isGenericNpc == true
    ) null else presentation?.fullAssetPath?.trim()?.takeIf { it.isNotEmpty() }

    val loadResult by produceState<ActorBitmapLoadResult?>(
        initialValue = if (resolvedPath == null) ActorBitmapLoadResult(null) else null,
        resolvedPath,
        context,
    ) {
        value = if (resolvedPath == null) {
            ActorBitmapLoadResult(null)
        } else {
            ActorBitmapCache.load(context, resolvedPath, ActorAvatarTier.STAGE.decodeMaxSidePx)
        }
    }

    val srcW = loadResult?.sourceWidthPx?.takeIf { it > 0 } ?: (presentation?.widthPx ?: 0)
    val srcH = loadResult?.sourceHeightPx?.takeIf { it > 0 } ?: (presentation?.heightPx ?: 0)
    val isLowRes = resolvedPath != null && (srcW <= 0 || srcH <= 0 || minOf(srcW, srcH) < ActorPresentation.LOW_RES_THRESHOLD_PX)
    val bitmap = loadResult?.bitmap
    val alpha = if (isDimmedListener) 0.56f else 1f
    val border = if (isDimmedListener) borderColor else accentColor.copy(alpha = 0.65f)

    Surface(
        modifier = modifier
            .widthIn(min = 120.dp, max = 220.dp)
            .testTag("stage-portrait:${presentation?.ref?.stableCacheKey ?: speakerName}"),
        shape = RoundedCornerShape(16.dp),
        color = containerColor.copy(alpha = if (isDimmedListener) 0.72f else 1f),
        border = BorderStroke(if (isDimmedListener) 1.dp else 1.5.dp, border),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                bitmap != null && !isLowRes -> {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "$speakerName 立绘",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 132.dp, max = 196.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop,
                        alignment = ActorHeadBiasedAlignment,
                        alpha = alpha,
                    )
                }
                bitmap != null && isLowRes -> {
                    Surface(
                        modifier = Modifier.size(92.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, borderColor),
                    ) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "$speakerName 立绘（小尺寸）",
                            modifier = Modifier.fillMaxSize().padding(4.dp).clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.Center,
                            alpha = alpha,
                        )
                    }
                    Text(
                        text = "原图尺寸较小 · 居中展示",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    ActorAvatar(
                        presentation = presentation,
                        tier = ActorAvatarTier.MD,
                        sizeOverride = 72.dp,
                        borderColor = border,
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = speakerName.ifBlank { "旁白 / 系统" },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

internal fun resolveComparisonAssetPath(rawPath: String?, origin: ComparisonAssetOrigin): String? {
    val clean = rawPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when (origin) {
        ComparisonAssetOrigin.WIKI_RELATIVE -> if (clean.startsWith("wiki/")) clean else "wiki/$clean"
        ComparisonAssetOrigin.FULL_ASSET_PATH -> clean
    }
}

/**
 * Uniform multi-actor badge for collections such as personal tier lists:
 * renders up to 3 overlapping XS participant avatars plus an explicit +N badge,
 * or falls back cleanly to a record-type icon when no participants exist.
 */
@Composable
internal fun MultiActorAvatarCluster(
    participants: List<ActorPresentation>,
    fallbackIcon: ImageVector,
    modifier: Modifier = Modifier,
    fallbackDescription: String = "多角色列表",
    testTag: String? = null,
) {
    val taggedModifier = modifier.let { m -> if (testTag != null) m.testTag(testTag) else m }
    if (participants.isEmpty()) {
        Surface(
            modifier = taggedModifier.size(34.dp),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = fallbackDescription,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        return
    }
    val preview = participants.take(3)
    val overflow = (participants.size - preview.size).coerceAtLeast(0)
    Row(
        modifier = taggedModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((-6).dp),
    ) {
        preview.forEachIndexed { idx, actor ->
            ActorAvatar(
                presentation = actor,
                tier = ActorAvatarTier.XS,
                borderColor = MaterialTheme.colorScheme.surface,
                borderWidth = 1.5.dp,
                modifier = Modifier.zIndex((preview.size - idx).toFloat()),
            )
        }
        if (overflow > 0) {
            Surface(
                modifier = Modifier.zIndex(0f).padding(start = 8.dp),
                shape = RoundedCornerShape(100.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.surface),
            ) {
                Text(
                    text = "+$overflow",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Canonical Male + Female protagonist actor references per game for player-choice attribution.
 */
internal fun protagonistChoiceActors(gameId: String): List<ActorRef> = when (gameId) {
    "three-houses" -> listOf(
        ActorRef(gameId = "three-houses", canonicalId = "actor:th:byleth-m", displayName = "贝雷特", variant = "male"),
        ActorRef(gameId = "three-houses", canonicalId = "actor:th:byleth-f", displayName = "贝雷丝", variant = "female"),
    )
    "engage" -> listOf(
        ActorRef(gameId = "engage", canonicalId = "characters:193219b9-b770-54d0-84b2-e6c19e6c0db7", displayName = "琉尔（男）"),
        ActorRef(gameId = "engage", canonicalId = "characters:63a33c75-ace0-59b1-9737-4fd3c0b8d3ee", displayName = "琉尔（女）"),
    )
    else -> listOf(
        ActorRef(gameId = "fortunes-weave", canonicalId = "actor:fw:eshmel-m", displayName = "伊修玛尔（男）", variant = "male"),
        ActorRef(gameId = "fortunes-weave", canonicalId = "actor:fw:eshmel-f", displayName = "伊修玛尔（女）", variant = "female"),
    )
}

internal fun protagonistChoiceDisplayNames(gameId: String): String = when (gameId) {
    "three-houses" -> "贝雷特 · 贝雷丝"
    "engage" -> "琉尔（男 · 女）"
    else -> "伊修玛尔（男 · 女）"
}

internal fun protagonistChoiceAssetFallback(gameId: String, index: Int): String? = when (gameId) {
    "three-houses" -> if (index == 0) "games/three-houses/assets/app/actor_th_byleth_m.webp"
    else "games/three-houses/assets/app/actor_th_byleth_f.webp"
    "fortunes-weave" -> if (index == 0) "wiki/buddy/assets/portraits/protagonist/grid/eshmel-male.webp"
    else "wiki/buddy/assets/portraits/protagonist/grid/eshmel-female.webp"
    else -> null
}

/**
 * Staggered Male + Female Protagonist Duo badge for player choices in full-text dialogue,
 * lecture/advice options, and bird responses. Top-left and bottom-right offset keeps both faces clear.
 */
@Composable
internal fun ProtagonistChoiceAvatarPair(
    gameId: String,
    resolvedActors: Map<String, ActorPresentation> = emptyMap(),
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.tertiary,
    testTag: String? = null,
) {
    val refs = protagonistChoiceActors(gameId)
    val tileSize = if (compact) 26.dp else 30.dp
    val boxW = if (compact) 42.dp else 48.dp
    val boxH = if (compact) 36.dp else 42.dp
    val firstRef = refs.getOrNull(0)
    val secondRef = refs.getOrNull(1)
    val firstPath = protagonistChoiceAssetFallback(gameId, 0)
        ?: firstRef?.let { resolvedActors[it.stableCacheKey]?.fullAssetPath }
    val secondPath = protagonistChoiceAssetFallback(gameId, 1)
        ?: secondRef?.let { resolvedActors[it.stableCacheKey]?.fullAssetPath }

    val rootMod = modifier
        .size(width = boxW, height = boxH)
        .let { if (testTag != null) it.testTag(testTag) else it }

    Box(modifier = rootMod) {
        if (firstPath != null) {
            ActorAvatar(
                fullAssetPath = firstPath,
                displayName = firstRef?.displayName ?: "主角（男）",
                tier = ActorAvatarTier.SM,
                sizeOverride = tileSize,
                cornerRadiusOverride = 9.dp,
                borderColor = accentColor,
                borderWidth = 1.5.dp,
                modifier = Modifier.align(Alignment.TopStart).zIndex(1f),
            )
        }
        if (secondPath != null) {
            ActorAvatar(
                fullAssetPath = secondPath,
                displayName = secondRef?.displayName ?: "主角（女）",
                tier = ActorAvatarTier.SM,
                sizeOverride = tileSize,
                cornerRadiusOverride = 9.dp,
                borderColor = MaterialTheme.colorScheme.surface,
                borderWidth = 2.dp,
                modifier = Modifier.align(Alignment.BottomEnd).zIndex(2f),
            )
        }
        if (firstPath == null && secondPath == null) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.HowToVote,
                        contentDescription = "主角选择",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }
    }
}

/**
 * Wide Stage portrait card displaying both Male & Female Protagonist busts side-by-side
 * whenever a sequential dialogue reaches a player choice turn.
 */
@Composable
internal fun StageProtagonistChoiceCard(
    gameId: String,
    resolvedActors: Map<String, ActorPresentation>,
    accentColor: Color = MaterialTheme.colorScheme.tertiary,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val refs = protagonistChoiceActors(gameId)
    val paths = List(2) { idx ->
        protagonistChoiceAssetFallback(gameId, idx)
            ?: refs.getOrNull(idx)?.let { resolvedActors[it.stableCacheKey]?.fullAssetPath }
    }
    val bitmaps by produceState<List<ActorBitmapLoadResult?>>(
        initialValue = listOf(null, null),
        paths[0],
        paths[1],
        context,
    ) {
        value = paths.map { p ->
            if (p == null) null else ActorBitmapCache.load(context, p, ActorAvatarTier.STAGE.decodeMaxSidePx)
        }
    }

    Surface(
        modifier = modifier
            .widthIn(min = 148.dp, max = 236.dp)
            .testTag("stage-portrait:protagonist-choice"),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.72f)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                listOf("男主", "女主").forEachIndexed { idx, tagLabel ->
                    val ref = refs.getOrNull(idx)
                    val loaded = bitmaps.getOrNull(idx)
                    val bmp = loaded?.bitmap
                    val srcMin = minOf(loaded?.sourceWidthPx ?: Int.MAX_VALUE, loaded?.sourceHeightPx ?: Int.MAX_VALUE)
                    val isLow = paths[idx] != null && srcMin in 1 until ActorPresentation.LOW_RES_THRESHOLD_PX
                    Surface(
                        modifier = Modifier.weight(1f).heightIn(min = 104.dp, max = 144.dp),
                        shape = RoundedCornerShape(11.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.65f)),
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = ref?.displayName ?: tagLabel,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)),
                                contentScale = if (isLow) ContentScale.Fit else ContentScale.Crop,
                                alignment = ActorHeadBiasedAlignment,
                            )
                        } else {
                            ActorAvatar(
                                fullAssetPath = paths[idx],
                                displayName = ref?.displayName ?: tagLabel,
                                tier = ActorAvatarTier.MD,
                                sizeOverride = 56.dp,
                            )
                        }
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "你的选择 · 主角回应",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = protagonistChoiceDisplayNames(gameId),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
