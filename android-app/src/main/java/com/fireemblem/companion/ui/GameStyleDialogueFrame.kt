package com.fireemblem.companion.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fireemblem.companion.content.ActorPresentation
import com.fireemblem.companion.content.ActorRef
import com.fireemblem.companion.content.CharacterReactionQuote
import com.fireemblem.companion.content.ReactionQuoteKind

internal data class GameDialoguePalette(
    val gameId: String,
    val isDark: Boolean,
    val frameSurface: Color,
    val frameAltSurface: Color,
    val frameBorder: Color,
    val innerRuleColor: Color,
    val activeHighlightBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val advancePipColor: Color,
    val advancePipGlyph: String,
    val choiceSurface: Color,
    val choiceBorder: Color,
    val choiceText: Color,
    val narrationSurface: Color,
    val narrationBorder: Color,
    val narrationText: Color,
    val speakerPlaqueColors: List<Color>,
    val speakerPlaqueTextColor: Color,
    val speakerBorders: List<Color>,
) {
    val choiceAccent: Color get() = choiceBorder
}

@Composable
internal fun rememberGameDialoguePalette(gameId: String): GameDialoguePalette {
    val backgroundLuminance = MaterialTheme.colorScheme.background.luminance()
    val isDark = backgroundLuminance < 0.35f
    return remember(gameId, isDark) {
        dialoguePaletteFor(gameId, isDark)
    }
}

internal fun dialoguePaletteFor(gameId: String, isDark: Boolean): GameDialoguePalette = when (gameId) {
    "three-houses" -> if (!isDark) {
        GameDialoguePalette(
            gameId = gameId,
            isDark = false,
            frameSurface = Color(0xFFF6EFE0),
            frameAltSurface = Color(0xFFEFE5CF),
            frameBorder = Color(0xFFA88440),
            innerRuleColor = Color(0xFFCCB072),
            activeHighlightBorder = Color(0xFF8C3B2B),
            textPrimary = Color(0xFF231C18),
            textSecondary = Color(0xFF625444),
            advancePipColor = Color(0xFFA67C2E),
            advancePipGlyph = "◆",
            choiceSurface = Color(0xFFEFE2D2),
            choiceBorder = Color(0xFF9E5A36),
            choiceText = Color(0xFF4F2414),
            narrationSurface = Color(0xFFECE5D5),
            narrationBorder = Color(0xFFB3A486),
            narrationText = Color(0xFF52483A),
            speakerPlaqueColors = listOf(Color(0xFF33283A), Color(0xFF4F3828), Color(0xFF2A3D3E)),
            speakerPlaqueTextColor = Color(0xFFF8F0DC),
            speakerBorders = listOf(Color(0xFFA88440), Color(0xFF9C6944), Color(0xFF6B857B)),
        )
    } else {
        GameDialoguePalette(
            gameId = gameId,
            isDark = true,
            frameSurface = Color(0xFF211B24),
            frameAltSurface = Color(0xFF2B2330),
            frameBorder = Color(0xFF8F723B),
            innerRuleColor = Color(0xFF5D4B2B),
            activeHighlightBorder = Color(0xFFD6B25E),
            textPrimary = Color(0xFFF3EBDD),
            textSecondary = Color(0xFFC2B7A3),
            advancePipColor = Color(0xFFD6B25E),
            advancePipGlyph = "◆",
            choiceSurface = Color(0xFF362823),
            choiceBorder = Color(0xFFC9835B),
            choiceText = Color(0xFFFFDEC9),
            narrationSurface = Color(0xFF262229),
            narrationBorder = Color(0xFF59505F),
            narrationText = Color(0xFFC7BECC),
            speakerPlaqueColors = listOf(Color(0xFF463550), Color(0xFF563E2E), Color(0xFF2F4748)),
            speakerPlaqueTextColor = Color(0xFFF5EBD2),
            speakerBorders = listOf(Color(0xFFAD8A46), Color(0xFFB57C56), Color(0xFF72988F)),
        )
    }

    "engage" -> if (!isDark) {
        GameDialoguePalette(
            gameId = gameId,
            isDark = false,
            frameSurface = Color(0xFFF5F8FD),
            frameAltSurface = Color(0xFFEAF1FA),
            frameBorder = Color(0xFFC29B53),
            innerRuleColor = Color(0xFF7FA3D4),
            activeHighlightBorder = Color(0xFF1E5496),
            textPrimary = Color(0xFF152236),
            textSecondary = Color(0xFF4B5E78),
            advancePipColor = Color(0xFFB58632),
            advancePipGlyph = "▸",
            choiceSurface = Color(0xFFE3ECFA),
            choiceBorder = Color(0xFF2A62A8),
            choiceText = Color(0xFF143663),
            narrationSurface = Color(0xFFE9EFF7),
            narrationBorder = Color(0xFF93A8C4),
            narrationText = Color(0xFF3E4F66),
            speakerPlaqueColors = listOf(Color(0xFF1F4E8C), Color(0xFF8C3658), Color(0xFF2A6968)),
            speakerPlaqueTextColor = Color(0xFFFFFFFF),
            speakerBorders = listOf(Color(0xFFC29B53), Color(0xFFA85774), Color(0xFF4D8A89)),
        )
    } else {
        GameDialoguePalette(
            gameId = gameId,
            isDark = true,
            frameSurface = Color(0xFF172030),
            frameAltSurface = Color(0xFF1F2A3E),
            frameBorder = Color(0xFFA8894B),
            innerRuleColor = Color(0xFF3E6191),
            activeHighlightBorder = Color(0xFF7EB0EB),
            textPrimary = Color(0xFFF2F6FD),
            textSecondary = Color(0xFFB4C3D9),
            advancePipColor = Color(0xFFE0BA6E),
            advancePipGlyph = "▸",
            choiceSurface = Color(0xFF203552),
            choiceBorder = Color(0xFF6B9FDF),
            choiceText = Color(0xFFDCEBFF),
            narrationSurface = Color(0xFF1B2331),
            narrationBorder = Color(0xFF4A5B75),
            narrationText = Color(0xFFB9C6D9),
            speakerPlaqueColors = listOf(Color(0xFF285999), Color(0xFF7A3854), Color(0xFF2B6B6A)),
            speakerPlaqueTextColor = Color(0xFFF5F8FF),
            speakerBorders = listOf(Color(0xFFC2A05A), Color(0xFFB86988), Color(0xFF62A3A2)),
        )
    }

    else -> if (!isDark) {
        GameDialoguePalette(
            gameId = "fortunes-weave",
            isDark = false,
            frameSurface = Color(0xFFF8F3EA),
            frameAltSurface = Color(0xFFEFE7D9),
            frameBorder = Color(0xFFB56E4B),
            innerRuleColor = Color(0xFFD5BBA6),
            activeHighlightBorder = Color(0xFFB85A3A),
            textPrimary = Color(0xFF1E1B18),
            textSecondary = Color(0xFF5D5349),
            advancePipColor = Color(0xFFB85A3A),
            advancePipGlyph = "◆",
            choiceSurface = Color(0xFFF5E2D6),
            choiceBorder = Color(0xFFB85A3A),
            choiceText = Color(0xFF5C2816),
            narrationSurface = Color(0xFFEDE7DC),
            narrationBorder = Color(0xFFB5A999),
            narrationText = Color(0xFF4D463E),
            speakerPlaqueColors = listOf(Color(0xFF292638), Color(0xFF703B2A), Color(0xFF354F52)),
            speakerPlaqueTextColor = Color(0xFFFAF3E4),
            speakerBorders = listOf(Color(0xFFB56E4B), Color(0xFF8C5A46), Color(0xFF5E7E82)),
        )
    } else {
        GameDialoguePalette(
            gameId = "fortunes-weave",
            isDark = true,
            frameSurface = Color(0xFF1E1D26),
            frameAltSurface = Color(0xFF272533),
            frameBorder = Color(0xFF9C694C),
            innerRuleColor = Color(0xFF4E475C),
            activeHighlightBorder = Color(0xFFD97757),
            textPrimary = Color(0xFFFAF4EA),
            textSecondary = Color(0xFFC2B9AE),
            advancePipColor = Color(0xFFD97757),
            advancePipGlyph = "◆",
            choiceSurface = Color(0xFF3A251D),
            choiceBorder = Color(0xFFD97757),
            choiceText = Color(0xFFFFDBD0),
            narrationSurface = Color(0xFF23222B),
            narrationBorder = Color(0xFF4E4C5E),
            narrationText = Color(0xFFC3BFCE),
            speakerPlaqueColors = listOf(Color(0xFF37334B), Color(0xFF5C3527), Color(0xFF304B4F)),
            speakerPlaqueTextColor = Color(0xFFFAF3E4),
            speakerBorders = listOf(Color(0xFFC9835B), Color(0xFF9E705D), Color(0xFF6B999E)),
        )
    }
}

internal fun gameDialogueBodyStyle(base: TextStyle): TextStyle = base.copy(
    fontSize = 15.5.sp,
    lineHeight = 25.sp,
)

internal fun isReduceMotionEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}

@Composable
internal fun GameStyleDialogueFrame(
    palette: GameDialoguePalette,
    speakerLabel: String,
    modifier: Modifier = Modifier,
    speakerSlot: Int = 0,
    isChoice: Boolean = false,
    isNarration: Boolean = false,
    isActiveCursor: Boolean = false,
    useAltSurface: Boolean = false,
    badges: List<String> = emptyList(),
    headerTrailingContent: (@Composable () -> Unit)? = null,
    showAdvancePip: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val safeSlot = speakerSlot.coerceAtLeast(0)
    val surfaceColor = when {
        isChoice -> palette.choiceSurface
        isNarration -> palette.narrationSurface
        useAltSurface -> palette.frameAltSurface
        else -> palette.frameSurface
    }
    val outerBorderColor = when {
        isActiveCursor -> palette.activeHighlightBorder
        isChoice -> palette.choiceBorder
        isNarration -> palette.narrationBorder
        else -> palette.speakerBorders[safeSlot % palette.speakerBorders.size]
    }
    val outerBorderWidth = if (isActiveCursor) 2.dp else 1.25.dp

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = surfaceColor,
        border = BorderStroke(outerBorderWidth, outerBorderColor),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(3.dp),
            shape = RoundedCornerShape(13.dp),
            color = Color.Transparent,
            border = BorderStroke(0.75.dp, palette.innerRuleColor.copy(alpha = 0.55f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (speakerLabel.isNotBlank() || badges.isNotEmpty() || headerTrailingContent != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (speakerLabel.isNotBlank()) {
                                val plaqueColor = when {
                                    isChoice -> palette.choiceBorder
                                    isNarration -> palette.narrationBorder
                                    else -> palette.speakerPlaqueColors[safeSlot % palette.speakerPlaqueColors.size]
                                }
                                val plaqueTextColor = when {
                                    isChoice -> Color.White
                                    isNarration -> Color.White
                                    else -> palette.speakerPlaqueTextColor
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = plaqueColor,
                                    contentColor = plaqueTextColor,
                                ) {
                                    Text(
                                        text = speakerLabel,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            badges.forEach { badge ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = palette.frameAltSurface,
                                    border = BorderStroke(1.dp, palette.innerRuleColor.copy(alpha = 0.65f)),
                                ) {
                                    Text(
                                        text = badge,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (headerTrailingContent != null) {
                            Spacer(Modifier.width(8.dp))
                            headerTrailingContent()
                        }
                    }
                }
                content()
                if (showAdvancePip) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "点按继续 ${palette.advancePipGlyph}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.advancePipColor,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Unified showcase card for verified Dining, Gift, Cooking & Lost-Item character reaction quotes
 * across Fortune's Weave, Three Houses and Engage.
 * Renders authentic speech frames with original ActorAvatar tiles and never invents absent quotes.
 */
@Composable
internal fun ActorQuoteShowcaseCard(
    gameId: String,
    quotes: List<CharacterReactionQuote>,
    resolveActors: suspend (List<ActorRef>) -> Map<String, ActorPresentation>,
    modifier: Modifier = Modifier,
    title: String = "角色餐桌与赠礼台词",
    allowedKinds: Set<ReactionQuoteKind>? = null,
    testTagPrefix: String = "actor-quotes",
    collapsible: Boolean = true,
    expanded: Boolean? = null,
    onToggle: (() -> Unit)? = null,
    defaultExpanded: Boolean = true,
    previewLimit: Int = 4,
) {
    val visibleQuotes = remember(quotes, allowedKinds) {
        if (allowedKinds == null) quotes else quotes.filter { it.kind in allowedKinds }
    }
    if (visibleQuotes.isEmpty()) return

    val context = LocalContext.current
    val palette = rememberGameDialoguePalette(gameId)
    val actorKey = visibleQuotes.firstOrNull()?.actorEntryId ?: visibleQuotes.firstOrNull()?.actorName.orEmpty()
    var internalExpanded by rememberSaveable(gameId, actorKey, testTagPrefix) {
        mutableStateOf(defaultExpanded)
    }
    val isExpanded = expanded ?: internalExpanded
    val toggleCard: () -> Unit = {
        if (onToggle != null) onToggle() else internalExpanded = !internalExpanded
    }
    var showAllQuotes by rememberSaveable(gameId, actorKey, testTagPrefix) {
        mutableStateOf(false)
    }

    val availableLanguages = remember(visibleQuotes) {
        visibleQuotes.map { it.languageTag }
            .distinct()
            .sortedWith(compareBy(::quoteLanguageRank, { it }))
    }
    var selectedLangIndex by rememberSaveable(gameId, actorKey, availableLanguages.joinToString(",")) {
        mutableIntStateOf(0)
    }
    val activeLangTag = availableLanguages.getOrElse(selectedLangIndex) { availableLanguages.first() }
    val langScopedQuotes = remember(visibleQuotes, activeLangTag) {
        visibleQuotes.filter { it.languageTag == activeLangTag }
    }
    val availableKinds = remember(langScopedQuotes) {
        langScopedQuotes.map { it.kind }.distinct()
    }
    var selectedKindIndex by rememberSaveable(gameId, actorKey, availableKinds.size) {
        mutableIntStateOf(0)
    }
    val activeKind = availableKinds.getOrElse(selectedKindIndex) { availableKinds.first() }
    var search by rememberSaveable(gameId, actorKey) { mutableStateOf("") }

    val kindFiltered = remember(langScopedQuotes, activeKind, search) {
        val q = search.trim()
        langScopedQuotes.filter { item ->
            item.kind == activeKind && (
                q.isEmpty() ||
                    item.label.contains(q, ignoreCase = true) ||
                    (item.partnerName?.contains(q, ignoreCase = true) == true) ||
                    item.lines.any {
                        it.text.contains(q, ignoreCase = true) ||
                            it.speakerName.contains(q, ignoreCase = true)
                    }
                )
        }
    }
    val canTruncate = search.isBlank() && previewLimit > 0 && kindFiltered.size > previewLimit
    val displayedQuotes = if (!canTruncate || showAllQuotes) kindFiltered else kindFiltered.take(previewLimit)

    val actorRefs = remember(displayedQuotes, gameId) {
        val seen = linkedMapOf<String, ActorRef>()
        displayedQuotes.forEach { quote ->
            quote.lines.forEach { line ->
                val ref = ActorRef(
                    gameId = gameId,
                    canonicalId = line.speakerActorId ?: quote.actorEntryId,
                    displayName = line.speakerName.ifBlank { quote.actorName },
                    isGenericNpc = line.isGenericSpeaker,
                )
                seen.putIfAbsent(ref.stableCacheKey, ref)
            }
        }
        seen.values.toList()
    }
    val resolvedActors by produceState<Map<String, ActorPresentation>>(
        initialValue = emptyMap(),
        actorRefs,
        context,
    ) {
        value = if (actorRefs.isEmpty()) emptyMap() else resolveActors(actorRefs)
    }

    EditorialCard(modifier = modifier.fillMaxWidth().testTag(testTagPrefix)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    val firstProv = kindFiltered.firstOrNull()?.sourceTitle ?: langScopedQuotes.firstOrNull()?.sourceTitle
                    if (!firstProv.isNullOrBlank()) {
                        Text(
                            "实录来源：$firstProv",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isExpanded && availableLanguages.size > 1) {
                        val nextIdx = (selectedLangIndex + 1) % availableLanguages.size
                        val nextTag = availableLanguages[nextIdx]
                        Surface(
                            onClick = { selectedLangIndex = nextIdx },
                            modifier = Modifier.heightIn(min = 36.dp).testTag("$testTagPrefix-lang-toggle"),
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Box(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${reactionLanguageShort(activeLangTag)} → ${reactionLanguageShort(nextTag)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    EditorialBadge(text = "${kindFiltered.size} 条")
                    if (collapsible) {
                        Surface(
                            onClick = toggleCard,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("$testTagPrefix-toggle"),
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Transparent,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    if (isExpanded) "收起 ▲" else "展开 ▼",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !collapsible || isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (availableKinds.size > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            availableKinds.forEachIndexed { idx, kind ->
                                val selected = idx == selectedKindIndex
                                Surface(
                                    onClick = { selectedKindIndex = idx },
                                    modifier = Modifier.heightIn(min = 44.dp).testTag("$testTagPrefix-kind:${kind.name.lowercase()}"),
                                    shape = RoundedCornerShape(100.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = when (kind) {
                                                ReactionQuoteKind.DINING, ReactionQuoteKind.COOKING -> Icons.Outlined.Restaurant
                                                ReactionQuoteKind.DINING_PAIR -> Icons.Outlined.Forum
                                                ReactionQuoteKind.GIFT -> Icons.Outlined.CardGiftcard
                                                ReactionQuoteKind.LOST_ITEM -> Icons.Outlined.AutoAwesome
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            reactionKindLabel(kind),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (langScopedQuotes.count { it.kind == activeKind } > 4) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            placeholder = { Text("筛选档位、搭档或台词内容…") },
                        )
                    }

                    if (displayedQuotes.isEmpty()) {
                        Text(
                            "当前筛选条件下暂无匹配台词。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            displayedQuotes.forEachIndexed { qIdx, quote ->
                        val badges = buildList {
                            add(quote.label)
                            quote.partnerName?.takeIf { it.isNotBlank() }?.let { add("搭档：$it") }
                        }
                        if (quote.lines.size <= 1) {
                            val line = quote.lines.firstOrNull()
                            if (line != null) {
                                val ref = ActorRef(
                                    gameId = gameId,
                                    canonicalId = line.speakerActorId ?: quote.actorEntryId,
                                    displayName = line.speakerName.ifBlank { quote.actorName },
                                    isGenericNpc = line.isGenericSpeaker,
                                )
                                val pres = resolvedActors[ref.stableCacheKey]
                                Row(
                                    modifier = Modifier.fillMaxWidth().testTag("$testTagPrefix-item:$qIdx"),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    ActorAvatar(
                                        presentation = pres,
                                        tier = ActorAvatarTier.SM,
                                        testTag = "$testTagPrefix-avatar:$qIdx",
                                    )
                                    GameStyleDialogueFrame(
                                        palette = palette,
                                        speakerLabel = line.speakerName.ifBlank { quote.actorName },
                                        speakerSlot = 0,
                                        useAltSurface = qIdx % 2 == 1,
                                        badges = badges,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = line.text,
                                            style = gameDialogueBodyStyle(MaterialTheme.typography.bodyMedium),
                                            color = palette.textPrimary,
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth().testTag("$testTagPrefix-item:$qIdx"),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            quote.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        quote.partnerName?.let { pName ->
                                            EditorialBadge(text = "共餐搭档 · $pName")
                                        }
                                    }
                                    val speakerSlotMap = remember(quote.quoteId) {
                                        quote.lines.map { it.speakerName }.distinct().withIndex().associate { it.value to it.index }
                                    }
                                    quote.lines.forEachIndexed { lIdx, line ->
                                        val ref = ActorRef(
                                            gameId = gameId,
                                            canonicalId = line.speakerActorId ?: quote.actorEntryId,
                                            displayName = line.speakerName.ifBlank { quote.actorName },
                                            isGenericNpc = line.isGenericSpeaker,
                                        )
                                        val pres = resolvedActors[ref.stableCacheKey]
                                        val slot = speakerSlotMap[line.speakerName] ?: (lIdx % 2)
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            ActorAvatar(
                                                presentation = pres,
                                                tier = ActorAvatarTier.SM,
                                                testTag = "$testTagPrefix-pair-avatar:$qIdx:$lIdx",
                                            )
                                            GameStyleDialogueFrame(
                                                palette = palette,
                                                speakerLabel = line.speakerName,
                                                speakerSlot = slot,
                                                useAltSurface = slot % 2 == 1,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(
                                                    text = line.text,
                                                    style = gameDialogueBodyStyle(MaterialTheme.typography.bodyMedium),
                                                    color = palette.textPrimary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                        }
                    }
                    if (canTruncate) {
                        TextButton(
                            onClick = { showAllQuotes = !showAllQuotes },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("$testTagPrefix-show-all"),
                        ) {
                            Text(if (showAllQuotes) "收起至前 $previewLimit 条" else "展开全部 ${kindFiltered.size} 条台词")
                        }
                    }
                }
            }
        }
    }
}

private fun quoteLanguageRank(tag: String): Int = when {
    tag.startsWith("zh", ignoreCase = true) -> 0
    tag.startsWith("ja", ignoreCase = true) -> 1
    tag.startsWith("en", ignoreCase = true) -> 2
    else -> 3
}

private fun reactionLanguageShort(tag: String): String = when {
    tag.startsWith("zh", ignoreCase = true) -> "中"
    tag.startsWith("ja", ignoreCase = true) -> "日"
    tag.startsWith("en", ignoreCase = true) -> "EN"
    else -> tag.uppercase()
}

internal fun reactionKindLabel(kind: ReactionQuoteKind): String = when (kind) {
    ReactionQuoteKind.DINING -> "食堂料理台词"
    ReactionQuoteKind.DINING_PAIR -> "搭档特殊对话"
    ReactionQuoteKind.GIFT -> "送礼反应台词"
    ReactionQuoteKind.LOST_ITEM -> "失物归还台词"
    ReactionQuoteKind.COOKING -> "联合下厨台词"
}
