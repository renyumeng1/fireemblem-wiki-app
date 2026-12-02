package com.fireemblem.companion.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import com.fireemblem.companion.content.ActorArtResolutionStatus
import com.fireemblem.companion.content.ActorPresentation
import com.fireemblem.companion.content.ActorRef
import com.fireemblem.companion.content.ConversationKey
import com.fireemblem.companion.content.DialogueMode
import com.fireemblem.companion.content.DialogueReaderEngine
import com.fireemblem.companion.content.DialogueReaderState
import com.fireemblem.companion.content.DialogueTurn
import com.fireemblem.companion.content.DialogueTurnKind
import com.fireemblem.companion.content.IllustratedTurnGroup
import com.fireemblem.companion.content.SavedReaderPosition
import com.fireemblem.companion.content.SupportRankConversation
import com.fireemblem.companion.content.VerifiedBranchSelection
import com.fireemblem.companion.ui.theme.tabularNumbers

internal data class DialogueEditionOption(
    val languageTag: String,
    val shortLabel: String,
    val languageLabel: String,
    val sourceTitle: String,
    val sourceUrl: String,
    val sourceRevision: String,
    val isMachineTranslated: Boolean = false,
    val provenanceNote: String? = null,
    val conversations: List<SupportRankConversation>,
)

internal object DialogueReaderPositionStore {
    private const val PREF_NAME = "dialogue_reader_positions_v2"
    private const val MAX_ENTRIES = 160

    fun read(context: Context, key: ConversationKey): SavedReaderPosition? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(slotKey(key), null) ?: return null
        val parts = raw.split('\t')
        if (parts.size < 3) return null
        val rev = parts[0]
        val mode = runCatching { DialogueMode.valueOf(parts[1]) }.getOrNull() ?: DialogueMode.SEQUENTIAL
        val turn = parts[2].toIntOrNull() ?: 0
        val branches = parts.getOrNull(3).orEmpty().split(';').mapNotNull { encoded ->
            val pair = encoded.split('=', limit = 2)
            val choiceIndex = pair.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val option = pair.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            choiceIndex to runCatching { URLDecoder.decode(option, StandardCharsets.UTF_8.name()) }.getOrDefault(option)
        }.toMap()
        return SavedReaderPosition(
            conversationKey = key.copy(sourceRevision = rev),
            mode = mode,
            turnIndex = turn,
            verifiedBranches = branches,
        )
    }

    fun write(context: Context, state: DialogueReaderState) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val encoded = listOf(
            state.conversationKey.sourceRevision.replace("\t", " "),
            state.mode.name,
            state.currentTurnIndex.toString(),
            state.verifiedBranchSelections.entries.joinToString(";") { (index, option) ->
                "$index=${URLEncoder.encode(option, StandardCharsets.UTF_8.name())}"
            },
        ).joinToString("\t")
        val key = slotKey(state.conversationKey)
        val editor = prefs.edit().putString(key, encoded)
        if (prefs.all.size > MAX_ENTRIES) {
            prefs.all.keys.take(prefs.all.size - MAX_ENTRIES).forEach { oldKey ->
                if (oldKey != key) editor.remove(oldKey)
            }
        }
        editor.apply()
    }

    private fun slotKey(key: ConversationKey): String =
        "${key.gameId}|${key.pairOrSourceId}|${key.rank}|${key.variant}|${key.sourceGroup}"
}

@Composable
internal fun UnifiedDialogueReader(
    gameId: String,
    pairOrSourceId: String,
    editions: List<DialogueEditionOption>,
    resolveActors: suspend (List<ActorRef>) -> Map<String, ActorPresentation>,
    modifier: Modifier = Modifier,
    variantKey: String = "",
    speakerVariants: Map<String, String> = emptyMap(),
    fallbackActorsBySpeaker: Map<String, ActorRef> = emptyMap(),
    confirmedPairParticipants: List<ActorRef> = emptyList(),
    initialRank: String? = null,
    initialLanguageTag: String? = null,
    initialMode: DialogueMode = DialogueMode.SEQUENTIAL,
    forceInitialMode: Boolean = false,
    showRankSelector: Boolean = true,
    turnTagPrefix: String = "support-dialogue-turn",
    choiceBadgeTagPrefix: String? = null,
    branchBadgeTagPrefix: String? = null,
    onRankChanged: ((String) -> Unit)? = null,
    onLanguageChanged: ((String) -> Unit)? = null,
    onRequestCollapse: (() -> Unit)? = null,
    testTagPrefix: String = "unified-dialogue",
) {
    if (editions.isEmpty()) return

    val context = LocalContext.current
    val palette = rememberGameDialoguePalette(gameId)
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }

    var selectedLangTag by rememberSaveable(gameId, pairOrSourceId, variantKey, initialLanguageTag, editions.size) {
        mutableStateOf(
            initialLanguageTag?.takeIf { tag -> editions.any { it.languageTag == tag } }
                ?: editions.first().languageTag,
        )
    }
    val activeEdition = editions.firstOrNull { it.languageTag == selectedLangTag } ?: editions.first()

    val availableRanks = remember(activeEdition) {
        activeEdition.conversations.map { it.rank }.distinct()
    }
    var selectedRank by rememberSaveable(gameId, pairOrSourceId, variantKey, initialRank) {
        mutableStateOf(
            initialRank?.takeIf { it in availableRanks }
                ?: availableRanks.firstOrNull()
                ?: "",
        )
    }
    if (selectedRank !in availableRanks && availableRanks.isNotEmpty()) {
        selectedRank = availableRanks.first()
    }

    val activeConversation = remember(activeEdition, selectedRank) {
        activeEdition.conversations.firstOrNull { it.rank == selectedRank }
            ?: activeEdition.conversations.firstOrNull()
    }

    fun buildKey(edition: DialogueEditionOption, rank: String, conv: SupportRankConversation? = null): ConversationKey = ConversationKey(
        gameId = gameId,
        pairOrSourceId = pairOrSourceId,
        rank = rank,
        variant = variantKey.ifBlank { conv?.variantLabel.orEmpty() },
        sourceGroup = edition.languageTag,
        sourceRevision = edition.sourceRevision,
    )

    fun projectLines(conv: SupportRankConversation?): List<DialogueTurn> = if (conv == null) {
        emptyList()
    } else {
        DialogueReaderEngine.projectSupportDialogueTurns(
            gameId = gameId,
            lines = conv.lines,
            fallbackActorsBySpeaker = fallbackActorsBySpeaker,
            speakerVariantsBySpeaker = speakerVariants,
        )
    }

    val currentKey = remember(activeEdition, selectedRank, activeConversation, gameId, pairOrSourceId, variantKey) {
        buildKey(activeEdition, selectedRank, activeConversation)
    }
    val currentTurns = remember(activeConversation, speakerVariants, fallbackActorsBySpeaker) {
        projectLines(activeConversation)
    }

    val conversationBaseKey = remember(currentKey) {
        "${currentKey.gameId}|${currentKey.pairOrSourceId}|${currentKey.rank}|${currentKey.variant}"
    }
    var readerState by remember(conversationBaseKey, initialMode, forceInitialMode) {
        val saved = DialogueReaderPositionStore.read(context, currentKey)
        mutableStateOf(
            DialogueReaderEngine.openConversation(
                key = currentKey,
                turns = currentTurns,
                savedPosition = saved,
                initialMode = initialMode,
                forceInitialMode = forceInitialMode,
            ),
        )
    }

    // Reconcile external language/revision changes without clobbering in-reader switchLanguage state.
    LaunchedEffect(currentKey.stableId, currentTurns) {
        if (readerState.conversationKey != currentKey) {
            readerState = if (
                readerState.conversationKey.gameId == currentKey.gameId &&
                readerState.conversationKey.pairOrSourceId == currentKey.pairOrSourceId &&
                readerState.conversationKey.rank == currentKey.rank &&
                readerState.conversationKey.variant == currentKey.variant &&
                readerState.conversationKey.sourceGroup != currentKey.sourceGroup
            ) {
                DialogueReaderEngine.switchLanguage(readerState, currentKey, currentTurns)
            } else {
                val saved = DialogueReaderPositionStore.read(context, currentKey)
                DialogueReaderEngine.openConversation(
                    key = currentKey,
                    turns = currentTurns,
                    savedPosition = saved,
                    initialMode = initialMode,
                    forceInitialMode = forceInitialMode,
                )
            }
        }
    }

    // Persist cursor lightweight position on changes
    LaunchedEffect(readerState) {
        DialogueReaderPositionStore.write(context, readerState)
    }

    // Batch resolve all unique actors referenced in this conversation + confirmed pair participants once on IO
    val refsToResolve = remember(currentTurns, confirmedPairParticipants, gameId) {
        val all = linkedMapOf<String, ActorRef>()
        confirmedPairParticipants.forEach { all.putIfAbsent(it.stableCacheKey, it) }
        protagonistChoiceActors(gameId).forEach { all.putIfAbsent(it.stableCacheKey, it) }
        DialogueReaderEngine.collectActorRefs(currentTurns).forEach { all.putIfAbsent(it.stableCacheKey, it) }
        all.values.toList()
    }
    val resolvedActors by produceState<Map<String, ActorPresentation>>(
        initialValue = emptyMap(),
        refsToResolve,
        currentKey.stableId,
    ) {
        value = if (refsToResolve.isEmpty()) emptyMap() else resolveActors(refsToResolve)
    }

    var showProvenanceDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().testTag(testTagPrefix),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Rank pills (when more than 1 rank exists in this conversation set and not handled externally)
        if (showRankSelector && availableRanks.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                availableRanks.forEach { rank ->
                    val isSel = rank == selectedRank
                    Surface(
                        onClick = {
                            if (rank != selectedRank) {
                                selectedRank = rank
                                onRankChanged?.invoke(rank)
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .semantics { selected = isSel }
                            .testTag("support-rank:$rank"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Box(Modifier.padding(horizontal = 13.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "$rank 级支援",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        // 2. Compact Top Reader Control Bar: Progress Counter + Mode Switcher + Language + Info
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    // Tapping progress counter switches straight to Illustrated Full-Text around current turn
                    Surface(
                        onClick = {
                            if (readerState.mode != DialogueMode.ILLUSTRATED_FULL_TEXT) {
                                readerState = DialogueReaderEngine.switchMode(readerState, DialogueMode.ILLUSTRATED_FULL_TEXT)
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("dialogue-progress-counter"),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "${readerState.progressOneBased} / ${readerState.progressTotal}",
                                style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    // Mode toggle pills
                    DialogueModeTogglePill(
                        label = "逐句演播",
                        icon = Icons.Outlined.PlayArrow,
                        selected = readerState.mode == DialogueMode.SEQUENTIAL,
                        testTag = "dialogue-mode:sequential",
                        onClick = { readerState = DialogueReaderEngine.switchMode(readerState, DialogueMode.SEQUENTIAL) },
                    )
                    DialogueModeTogglePill(
                        label = "图文全文",
                        icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
                        selected = readerState.mode == DialogueMode.ILLUSTRATED_FULL_TEXT,
                        testTag = "dialogue-mode:fulltext",
                        onClick = { readerState = DialogueReaderEngine.switchMode(readerState, DialogueMode.ILLUSTRATED_FULL_TEXT) },
                    )

                    // Language toggle pill when multiple languages exist
                    if (editions.size > 1) {
                        val nextIdx = (editions.indexOfFirst { it.languageTag == activeEdition.languageTag } + 1) % editions.size
                        val nextEd = editions[nextIdx]
                        Surface(
                            onClick = {
                                val nextConv = nextEd.conversations.firstOrNull { it.rank == selectedRank }
                                    ?: nextEd.conversations.firstOrNull()
                                val nextKey = buildKey(nextEd, nextConv?.rank ?: selectedRank, nextConv)
                                val nextTurns = projectLines(nextConv)
                                selectedLangTag = nextEd.languageTag
                                onLanguageChanged?.invoke(nextEd.languageTag)
                                if (nextConv != null && nextConv.rank != selectedRank) {
                                    selectedRank = nextConv.rank
                                    onRankChanged?.invoke(nextConv.rank)
                                }
                                readerState = DialogueReaderEngine.switchLanguage(readerState, nextKey, nextTurns)
                            },
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .semantics {
                                    contentDescription = "切换语言：当前${activeEdition.languageLabel}，点击切至${nextEd.languageLabel}"
                                }
                                .testTag("dialogue-lang-toggle"),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "${activeEdition.shortLabel} → ${nextEd.shortLabel}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    // Provenance info button (keeps hashes/URLs outside speech frames)
                    IconButton(
                        onClick = { showProvenanceDialog = true },
                        modifier = Modifier
                            .size(44.dp)
                            .semantics { contentDescription = "查看来源与版本说明" }
                            .testTag("dialogue-info-btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "来源与版本",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Linear reading progress bar
                val fraction = if (readerState.progressTotal > 0) {
                    readerState.progressOneBased.toFloat() / readerState.progressTotal.toFloat()
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }

        // Optional status/alignment notice banner
        readerState.statusNotice?.let { notice ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("dialogue-status-notice"),
            ) {
                Text(
                    text = notice,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        // 3. Body: Sequential Stage OR Illustrated Full-Text
        val nextRankTransition = remember(availableRanks, selectedRank) {
            DialogueReaderEngine.findNextSupportRank(availableRanks, selectedRank)
        }

        when (readerState.mode) {
            DialogueMode.SEQUENTIAL -> {
                SequentialDialogueStage(
                    gameId = gameId,
                    palette = palette,
                    state = readerState,
                    resolvedActors = resolvedActors,
                    confirmedPairParticipants = confirmedPairParticipants,
                    nextRankLabel = nextRankTransition?.label,
                    reduceMotion = reduceMotion,
                    turnTagPrefix = turnTagPrefix,
                    choiceBadgeTagPrefix = choiceBadgeTagPrefix,
                    branchBadgeTagPrefix = branchBadgeTagPrefix,
                    onPrevious = { readerState = DialogueReaderEngine.stepPrevious(readerState) },
                    onNext = { readerState = DialogueReaderEngine.stepNext(readerState) },
                    onSelectBranch = { choiceIndex, option ->
                        readerState = DialogueReaderEngine.selectVerifiedBranch(
                            readerState,
                            VerifiedBranchSelection(choiceIndex, option),
                        )
                    },
                    onJumpNextRank = {
                        nextRankTransition?.let { trans ->
                            selectedRank = trans.nextRank
                            onRankChanged?.invoke(trans.nextRank)
                        }
                    },
                    onOpenFullText = {
                        readerState = DialogueReaderEngine.switchMode(readerState, DialogueMode.ILLUSTRATED_FULL_TEXT)
                    },
                    onCollapse = onRequestCollapse,
                )
            }

            DialogueMode.ILLUSTRATED_FULL_TEXT -> {
                IllustratedFullTextColumn(
                    gameId = gameId,
                    palette = palette,
                    state = readerState,
                    resolvedActors = resolvedActors,
                    turnTagPrefix = turnTagPrefix,
                    choiceBadgeTagPrefix = choiceBadgeTagPrefix,
                    branchBadgeTagPrefix = branchBadgeTagPrefix,
                    onJumpToSequential = { turnIdx ->
                        readerState = DialogueReaderEngine.jumpToSequential(readerState, turnIdx)
                    },
                )
            }
        }
    }

    if (showProvenanceDialog) {
        AlertDialog(
            onDismissRequest = { showProvenanceDialog = false },
            title = { Text("对话来源与版本信息", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "当前版本：${activeEdition.languageLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    if (activeEdition.isMachineTranslated) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                "本译文附带机器翻译与术语词表校对 provenance，可随时通过顶部“${activeEdition.shortLabel}”按钮切换回原版对照。",
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                    activeEdition.provenanceNote?.takeIf { it.isNotBlank() }?.let { note ->
                        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "来源标题：${activeEdition.sourceTitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (activeEdition.sourceUrl.isNotBlank()) {
                        Text(
                            "来源地址：${activeEdition.sourceUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (activeEdition.sourceRevision.isNotBlank()) {
                        Text(
                            "修订标识：${activeEdition.sourceRevision}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showProvenanceDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("关闭") }
            },
        )
    }
}

@Composable
private fun DialogueModeTogglePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .semantics { this.selected = selected }
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SequentialDialogueStage(
    gameId: String,
    palette: GameDialoguePalette,
    state: DialogueReaderState,
    resolvedActors: Map<String, ActorPresentation>,
    confirmedPairParticipants: List<ActorRef>,
    nextRankLabel: String?,
    reduceMotion: Boolean,
    turnTagPrefix: String,
    choiceBadgeTagPrefix: String?,
    branchBadgeTagPrefix: String?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSelectBranch: (choiceTurnIndex: Int, option: String) -> Unit,
    onJumpNextRank: () -> Unit,
    onOpenFullText: () -> Unit,
    onCollapse: (() -> Unit)?,
) {
    val turn = state.currentTurn
    if (turn == null) {
        Text("暂无可显示的对白文本。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    val turnActorRef = turn.actorRef
    val speakerPresentation = turnActorRef?.let { resolvedActors[it.stableCacheKey] }
    val listenerRef = remember(turn, confirmedPairParticipants) {
        if (confirmedPairParticipants.size == 2 && isProtagonistChoiceTurn(turn)) {
            confirmedPairParticipants.firstOrNull {
                !it.displayName.contains("贝雷") &&
                    !it.displayName.contains("琉尔") &&
                    !it.displayName.contains("伊修玛尔")
            } ?: confirmedPairParticipants.last()
        } else if (confirmedPairParticipants.size == 2 && turn.kind == DialogueTurnKind.SPEECH && turnActorRef != null) {
            val activeKey = turnActorRef.canonicalId ?: turnActorRef.stableCacheKey
            val matchesA = (confirmedPairParticipants[0].canonicalId ?: confirmedPairParticipants[0].stableCacheKey) == activeKey
            val matchesB = (confirmedPairParticipants[1].canonicalId ?: confirmedPairParticipants[1].stableCacheKey) == activeKey
            when {
                matchesA -> confirmedPairParticipants[1]
                matchesB -> confirmedPairParticipants[0]
                else -> null
            }
        } else {
            null
        }
    }
    val listenerPresentation = listenerRef?.let { resolvedActors[it.stableCacheKey] }

    val activeVerifiedBranch = remember(state.verifiedBranches, turn.turnIndex) {
        state.verifiedBranches.firstOrNull { it.choiceTurnIndex == turn.turnIndex }
    }
    val selectedVerifiedOption = activeVerifiedBranch?.let { branch ->
        state.verifiedBranchSelections[branch.choiceTurnIndex]?.let { chosen ->
            branch.options.firstOrNull { it.option == chosen }
        }
    }
    val innerBadgeTag = when {
        activeVerifiedBranch != null && choiceBadgeTagPrefix != null -> "$choiceBadgeTagPrefix:${turn.turnIndex}"
        turn.kind == DialogueTurnKind.CHOICE && choiceBadgeTagPrefix != null -> "$choiceBadgeTagPrefix:${turn.turnIndex}"
        turn.kind == DialogueTurnKind.SPEECH && !turn.branchTag.isNullOrBlank() && branchBadgeTagPrefix != null -> "$branchBadgeTagPrefix:${turn.turnIndex}"
        else -> null
    }

    val badges = buildList {
        if (activeVerifiedBranch != null) {
            if (innerBadgeTag == null) {
                add(if (selectedVerifiedOption == null) "待选择" else "已选 ${selectedVerifiedOption.option}")
            }
        } else {
            if (turn.kind == DialogueTurnKind.CHOICE && innerBadgeTag == null) add("主角回应")
            if (turn.kind == DialogueTurnKind.NARRATION) add("旁白 / 场景提示")
            if (turn.kind == DialogueTurnKind.STAGE_DIRECTION && turn.speakerLabel != "剧情条件") add("条件分支")
            if (innerBadgeTag == null) {
                turn.branchOption?.takeIf { it.isNotBlank() }?.let { add("分支 $it") }
            }
            if (turn.branchPhase.equals("merge", ignoreCase = true)) add("路线汇合")
        }
        addAll(turn.badges)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 430.dp
            if (isWide) {
                // Expanded / Tablet Stage: Bust Portrait + Optional Dimmed Pair Anchor
                val speakerBlock: @Composable (DialogueTurn) -> Unit = { current ->
                    val pres = current.actorRef?.let { resolvedActors[it.stableCacheKey] }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        if (isProtagonistChoiceTurn(current)) {
                            StageProtagonistChoiceCard(
                                gameId = gameId,
                                resolvedActors = resolvedActors,
                                accentColor = palette.choiceAccent,
                                borderColor = palette.frameBorder,
                                containerColor = palette.frameSurface,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        } else if (current.kind == DialogueTurnKind.SPEECH) {
                            StageActorPortraitCard(
                                presentation = pres,
                                speakerName = current.speakerLabel,
                                subtitle = when (pres?.status) {
                                    ActorArtResolutionStatus.GENERIC_NPC -> "一般角色 / 无双人立绘"
                                    ActorArtResolutionStatus.LOW_RESOLUTION -> "紧凑原图适配"
                                    else -> "发言角色"
                                },
                                accentColor = palette.activeHighlightBorder,
                                borderColor = palette.frameBorder,
                                containerColor = palette.frameSurface,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        listenerPresentation?.let { lp ->
                            StageActorPortraitCard(
                                presentation = lp,
                                speakerName = lp.ref.displayName,
                                subtitle = "倾听搭档",
                                borderColor = palette.frameBorder,
                                containerColor = palette.frameAltSurface,
                                isDimmedListener = true,
                                modifier = Modifier.weight(1f, fill = false).testTag("dialogue-listener-anchor"),
                            )
                        }
                    }
                }
                if (reduceMotion) {
                    speakerBlock(turn)
                } else {
                    AnimatedContent(
                        targetState = turn,
                        contentKey = { it.turnIndex },
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "stage-actor-transition",
                    ) { animatedTurn ->
                        speakerBlock(animatedTurn)
                    }
                }
            } else {
                // Narrow / 360dp / Large-font compact header so text body never gets crushed
                if (isProtagonistChoiceTurn(turn)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.frameAltSurface,
                        border = BorderStroke(1.dp, palette.choiceAccent.copy(alpha = 0.65f)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProtagonistChoiceAvatarPair(
                                gameId = gameId,
                                resolvedActors = resolvedActors,
                                accentColor = palette.choiceAccent,
                                testTag = "stage-compact-protagonist-choice:${turn.turnIndex}",
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "你的选择 · 主角回应",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.choiceText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = protagonistChoiceDisplayNames(gameId),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                } else if (turn.kind == DialogueTurnKind.SPEECH) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.frameAltSurface,
                        border = BorderStroke(1.dp, palette.frameBorder.copy(alpha = 0.7f)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ActorAvatar(
                                presentation = speakerPresentation,
                                tier = ActorAvatarTier.MD,
                                sizeOverride = 60.dp,
                                borderColor = palette.activeHighlightBorder,
                                testTag = "stage-compact-avatar:${turn.turnIndex}",
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = turn.speakerLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = when (speakerPresentation?.status) {
                                    ActorArtResolutionStatus.GENERIC_NPC -> "路人 / 通用单位（无专属立绘）"
                                    ActorArtResolutionStatus.LOW_RESOLUTION -> "原图尺寸较小，已保持清晰框"
                                    else -> listenerRef?.let { "对话中 · 搭档：${it.displayName}" } ?: "当前发言"
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Interactive Dialogue Frame (drag/scroll/selection never advance; clean tap-without-drag advances)
        val scrollState = rememberScrollState(turn.turnIndex)
        LaunchedEffect(turn.turnIndex) {
            scrollState.scrollTo(0)
        }
        GameStyleDialogueFrame(
            palette = palette,
            speakerLabel = if (activeVerifiedBranch != null) "分支选择" else turn.speakerLabel,
            speakerSlot = 0,
            isChoice = turn.kind == DialogueTurnKind.CHOICE,
            isNarration = turn.kind == DialogueTurnKind.NARRATION || turn.kind == DialogueTurnKind.STAGE_DIRECTION,
            badges = badges,
            showAdvancePip = state.canGoNext,
            modifier = Modifier
                .testTag("dialogue-advance-surface")
                .pointerInput(turn.turnIndex, state.canGoNext) {
                    detectTapGestures(
                        onTap = {
                            if (state.canGoNext) onNext()
                        },
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (activeVerifiedBranch != null) 64.dp else 88.dp, max = 220.dp)
                    .verticalScroll(scrollState)
                    .testTag("$turnTagPrefix:${turn.turnIndex}"),
            ) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (innerBadgeTag != null) {
                            EditorialBadge(
                                text = when {
                                    activeVerifiedBranch != null -> if (selectedVerifiedOption == null) {
                                        "待选择"
                                    } else {
                                        "已选 ${selectedVerifiedOption.option}"
                                    }
                                    turn.kind == DialogueTurnKind.CHOICE -> "选项" + turn.branchOption?.let { " $it" }.orEmpty()
                                    !turn.branchOption.isNullOrBlank() -> "分支 ${turn.branchOption}"
                                    else -> "分支内容"
                                },
                                modifier = Modifier.testTag(innerBadgeTag),
                            )
                        }
                        if (activeVerifiedBranch != null) {
                            if (selectedVerifiedOption == null) {
                                Text(
                                    text = "请在下方选择回应，选定后将只播放对应分支。",
                                    style = gameDialogueBodyStyle(MaterialTheme.typography.bodyLarge),
                                    color = palette.choiceText,
                                )
                            } else {
                                val chosenPrompt = state.turns.getOrNull(selectedVerifiedOption.choiceTurnIndex)?.text.orEmpty()
                                Text(
                                    text = chosenPrompt,
                                    style = gameDialogueBodyStyle(MaterialTheme.typography.bodyLarge),
                                    color = palette.choiceText,
                                )
                                Text(
                                    text = "已选此回应，可点按「下一句」继续播放，或在下方重新选择。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                )
                            }
                        } else {
                            Text(
                                text = turn.text,
                                style = gameDialogueBodyStyle(MaterialTheme.typography.bodyLarge),
                                color = when (turn.kind) {
                                    DialogueTurnKind.CHOICE -> palette.choiceText
                                    DialogueTurnKind.NARRATION, DialogueTurnKind.STAGE_DIRECTION -> palette.narrationText
                                    DialogueTurnKind.SPEECH -> palette.textPrimary
                                },
                            )
                        }
                    }
                }
            }
        }

        activeVerifiedBranch?.let { branch ->
            Column(
                modifier = Modifier.fillMaxWidth().testTag("dialogue-choice-options:${branch.choiceTurnIndex}"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (selectedVerifiedOption == null) "请选择后续回应" else "可选回应（点击可切换路线）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.choiceText,
                )
                branch.options.forEach { option ->
                    val prompt = state.turns.getOrNull(option.choiceTurnIndex)?.text.orEmpty()
                    val selected = state.verifiedBranchSelections[branch.choiceTurnIndex] == option.option
                    OutlinedButton(
                        onClick = { onSelectBranch(branch.choiceTurnIndex, option.option) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .testTag("dialogue-choice-option:${branch.choiceTurnIndex}:${option.option}"),
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) palette.choiceAccent else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Text(prompt, modifier = Modifier.fillMaxWidth(), color = palette.choiceText)
                    }
                }
            }
        }

        // Bottom Controls Row (always >= 48.dp touch targets, wraps smoothly at 360dp / 1.3x font)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onPrevious,
                enabled = state.canGoPrevious,
                modifier = Modifier.heightIn(min = 48.dp).testTag("dialogue-prev-btn"),
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("上一句")
            }

            Button(
                onClick = onNext,
                enabled = state.canGoNext,
                modifier = Modifier.heightIn(min = 48.dp).testTag("dialogue-next-btn"),
            ) {
                Text(if (state.isAtFinalTurn) "已是末句" else "下一句")
                if (state.canGoNext) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            if (state.isAtFinalTurn && nextRankLabel != null) {
                Button(
                    onClick = onJumpNextRank,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("dialogue-next-rank-btn"),
                ) {
                    Text(nextRankLabel)
                }
            } else if (state.isAtFinalTurn) {
                OutlinedButton(
                    onClick = onOpenFullText,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("切至图文全览")
                }
            }

            if (onCollapse != null) {
                TextButton(
                    onClick = onCollapse,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("收起")
                }
            }
        }
    }
}

@Composable
private fun IllustratedFullTextColumn(
    gameId: String,
    palette: GameDialoguePalette,
    state: DialogueReaderState,
    resolvedActors: Map<String, ActorPresentation>,
    turnTagPrefix: String,
    choiceBadgeTagPrefix: String?,
    branchBadgeTagPrefix: String?,
    onJumpToSequential: (Int) -> Unit,
) {
    if (state.groups.isEmpty()) {
        Text("暂无可显示的对白文本。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    var expandedBranches by rememberSaveable(state.conversationKey.stableId) { mutableStateOf(emptyList<Int>()) }
    val bringIntoViewRequesters = remember(state.conversationKey.stableId, state.groups.size) {
        List(state.groups.size + state.verifiedBranches.size) { BringIntoViewRequester() }
    }
    val fullTextPath = remember(state.verifiedBranches, state.verifiedBranchSelections, state.turns) {
        DialogueReaderEngine.defaultFullTextPath(state).toSet()
    }
    val branchByChoice = remember(state.verifiedBranches) { state.verifiedBranches.associateBy { it.choiceTurnIndex } }
    val allBranchChoiceTurns = remember(state.verifiedBranches) {
        state.verifiedBranches.flatMap { it.choiceTurnIndices }.toSet()
    }

    LaunchedEffect(state.conversationKey.stableId, state.mode) {
        val targetGroup = state.currentGroupIndex.coerceIn(state.groups.indices)
        bringIntoViewRequesters.getOrNull(targetGroup)?.bringIntoView()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dialogue-fulltext-list"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.groups.forEach { group ->
            val requester = bringIntoViewRequesters.getOrNull(group.groupIndex)
            val branch = branchByChoice[group.firstTurnIndex]
            if (branch != null) {
                val chosenOption = state.verifiedBranchSelections[branch.choiceTurnIndex]
                    ?: branch.options.firstOrNull()?.option
                val expanded = branch.choiceTurnIndex in expandedBranches
                VerifiedBranchFullTextCard(
                    gameId = gameId,
                    palette = palette,
                    state = state,
                    branch = branch,
                    chosenOption = chosenOption,
                    expanded = expanded,
                    resolvedActors = resolvedActors,
                    turnTagPrefix = turnTagPrefix,
                    choiceBadgeTagPrefix = choiceBadgeTagPrefix,
                    branchBadgeTagPrefix = branchBadgeTagPrefix,
                    modifier = if (requester != null) Modifier.bringIntoViewRequester(requester) else Modifier,
                    onToggleExpanded = {
                        expandedBranches = if (expanded) expandedBranches - branch.choiceTurnIndex
                        else expandedBranches + branch.choiceTurnIndex
                    },
                    onJumpToSequential = onJumpToSequential,
                )
            } else if (
                group.kind != DialogueTurnKind.CHOICE &&
                group.turns.all { it.turnIndex in fullTextPath }
            ) {
                IllustratedGroupRow(
                    gameId = gameId,
                    palette = palette,
                    group = group,
                    activeTurnIndex = state.currentTurnIndex,
                    resolvedActors = resolvedActors,
                    turnTagPrefix = turnTagPrefix,
                    choiceBadgeTagPrefix = choiceBadgeTagPrefix,
                    branchBadgeTagPrefix = branchBadgeTagPrefix,
                    modifier = if (requester != null) Modifier.bringIntoViewRequester(requester) else Modifier,
                    onJumpToSequential = onJumpToSequential,
                )
            } else if (
                group.kind == DialogueTurnKind.CHOICE &&
                group.firstTurnIndex !in allBranchChoiceTurns && group.firstTurnIndex in fullTextPath
            ) {
                IllustratedGroupRow(
                    gameId = gameId,
                    palette = palette,
                    group = group,
                    activeTurnIndex = state.currentTurnIndex,
                    resolvedActors = resolvedActors,
                    turnTagPrefix = turnTagPrefix,
                    choiceBadgeTagPrefix = choiceBadgeTagPrefix,
                    branchBadgeTagPrefix = branchBadgeTagPrefix,
                    modifier = if (requester != null) Modifier.bringIntoViewRequester(requester) else Modifier,
                    onJumpToSequential = onJumpToSequential,
                )
            }
        }
    }
}

@Composable
private fun VerifiedBranchFullTextCard(
    gameId: String,
    palette: GameDialoguePalette,
    state: DialogueReaderState,
    branch: com.fireemblem.companion.content.VerifiedDialogueBranch,
    chosenOption: String?,
    expanded: Boolean,
    resolvedActors: Map<String, ActorPresentation>,
    turnTagPrefix: String,
    choiceBadgeTagPrefix: String?,
    branchBadgeTagPrefix: String?,
    modifier: Modifier,
    onToggleExpanded: () -> Unit,
    onJumpToSequential: (Int) -> Unit,
) {
    val selected = branch.options.firstOrNull { it.option == chosenOption } ?: branch.options.first()
    val selectedPrompt = state.turns.getOrNull(selected.choiceTurnIndex)
    val alternatives = branch.options.filterNot { it.option == selected.option }
    val isActiveChoice = state.currentTurnIndex in branch.choiceTurnIndices

    val headerAction: @Composable () -> Unit = {
        Surface(
            onClick = { onJumpToSequential(branch.choiceTurnIndex) },
            modifier = Modifier
                .heightIn(min = 36.dp)
                .testTag("dialogue-jump-turn:${branch.choiceTurnIndex}"),
            shape = RoundedCornerShape(100.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        ) {
            Row(
                Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("从此句演播", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(13.dp))
            }
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ProtagonistChoiceAvatarPair(
            gameId = gameId,
            resolvedActors = resolvedActors,
            accentColor = if (isActiveChoice) palette.choiceAccent else MaterialTheme.colorScheme.outlineVariant,
            testTag = "dialogue-choice-protagonist-avatar:${branch.choiceTurnIndex}",
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GameStyleDialogueFrame(
                palette = palette,
                speakerLabel = "分支选择",
                speakerSlot = -1,
                isChoice = true,
                isNarration = false,
                isActiveCursor = isActiveChoice,
                badges = listOf("当前阅读路线"),
                headerTrailingContent = headerAction,
                modifier = Modifier.testTag("dialogue-fulltext-branch:${branch.choiceTurnIndex}"),
            ) {
                val promptWrapperModifier = Modifier
                    .fillMaxWidth()
                    .let { m ->
                        if (turnTagPrefix != "support-dialogue-turn") {
                            m.testTag("$turnTagPrefix:${selected.choiceTurnIndex}")
                        } else {
                            m
                        }
                    }
                Column(modifier = promptWrapperModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (choiceBadgeTagPrefix != null) {
                        EditorialBadge(
                            text = "选项 ${selected.option}",
                            modifier = Modifier.testTag("$choiceBadgeTagPrefix:${selected.choiceTurnIndex}"),
                        )
                    }
                    Text(
                        selectedPrompt?.text.orEmpty(),
                        style = gameDialogueBodyStyle(MaterialTheme.typography.bodyMedium),
                        color = palette.choiceText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support-dialogue-turn:${selected.choiceTurnIndex}"),
                    )
                    Text(
                        "以下正文按此选项展开。",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
            }
            if (alternatives.isNotEmpty()) {
                OutlinedButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.heightIn(min = 48.dp)
                        .testTag("dialogue-alternate-branches:${branch.choiceTurnIndex}"),
                ) {
                    Text(if (expanded) "收起其他回应" else "查看其他回应（${alternatives.size}）")
                }
                if (expanded) {
                    alternatives.forEach { alternative ->
                        val prompt = state.turns.getOrNull(alternative.choiceTurnIndex)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("其他选择 · ${prompt?.text.orEmpty()}", style = MaterialTheme.typography.labelLarge,
                                    color = palette.choiceText, fontWeight = FontWeight.SemiBold)
                                state.groups.filter { group -> group.turns.any { it.turnIndex in alternative.replyTurnIndices } }
                                    .forEach { replyGroup ->
                                        IllustratedGroupRow(
                                            gameId = gameId,
                                            palette = palette,
                                            group = replyGroup,
                                            activeTurnIndex = state.currentTurnIndex,
                                            resolvedActors = resolvedActors,
                                            turnTagPrefix = turnTagPrefix,
                                            choiceBadgeTagPrefix = choiceBadgeTagPrefix,
                                            branchBadgeTagPrefix = branchBadgeTagPrefix,
                                            onJumpToSequential = onJumpToSequential,
                                        )
                                    }
                                val firstReply = alternative.replyTurnIndices.firstOrNull()
                                if (firstReply != null) {
                                    TextButton(
                                        onClick = { onJumpToSequential(firstReply) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                            .testTag("dialogue-play-alternate:${branch.choiceTurnIndex}:${alternative.option}"),
                                    ) { Text("从此回应演播 ▶") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IllustratedGroupRow(
    gameId: String,
    palette: GameDialoguePalette,
    group: IllustratedTurnGroup,
    activeTurnIndex: Int,
    resolvedActors: Map<String, ActorPresentation>,
    turnTagPrefix: String,
    choiceBadgeTagPrefix: String?,
    branchBadgeTagPrefix: String?,
    modifier: Modifier = Modifier,
    onJumpToSequential: (Int) -> Unit,
) {
    val isActiveGroup = group.turns.any { it.turnIndex == activeTurnIndex }
    val presentation = group.actorRef?.let { resolvedActors[it.stableCacheKey] }
    val isChoice = group.kind == DialogueTurnKind.CHOICE
    val isNarration = group.kind == DialogueTurnKind.NARRATION || group.kind == DialogueTurnKind.STAGE_DIRECTION
    val isProtagonistGroup = isChoice || group.speakerLabel == "主角" || group.speakerLabel == "玩家"

    val headerAction: @Composable () -> Unit = {
        Surface(
            onClick = { onJumpToSequential(group.firstTurnIndex) },
            modifier = Modifier
                .heightIn(min = 36.dp)
                .testTag("dialogue-jump-turn:${group.firstTurnIndex}"),
            shape = RoundedCornerShape(100.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        ) {
            Row(
                Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("从此句演播", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(13.dp))
            }
        }
    }

    val hasInnerChoiceBadge = isChoice && choiceBadgeTagPrefix != null
    val hasInnerBranchBadge = !isChoice && branchBadgeTagPrefix != null &&
        group.turns.any { it.kind == DialogueTurnKind.SPEECH && !it.branchTag.isNullOrBlank() }
    val badges = buildList {
        if (isChoice && !hasInnerChoiceBadge && group.speakerLabel != "选项") add("选项")
        if (group.kind == DialogueTurnKind.NARRATION && group.speakerLabel != "旁白") add("旁白")
        if (!hasInnerChoiceBadge && !hasInnerBranchBadge) {
            group.branchLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dialogue-fulltext-group:${group.groupIndex}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (isProtagonistGroup) {
            ProtagonistChoiceAvatarPair(
                gameId = gameId,
                resolvedActors = resolvedActors,
                accentColor = if (isActiveGroup) palette.choiceAccent else MaterialTheme.colorScheme.outlineVariant,
                testTag = "dialogue-choice-protagonist-avatar:${group.groupIndex}",
            )
        } else if (!isNarration) {
            ActorAvatar(
                presentation = presentation,
                tier = ActorAvatarTier.SM,
                borderColor = if (isActiveGroup) palette.activeHighlightBorder else MaterialTheme.colorScheme.outlineVariant,
                borderWidth = if (isActiveGroup) 1.5.dp else 1.dp,
                testTag = "dialogue-fulltext-avatar:${group.groupIndex}",
            )
        }
        GameStyleDialogueFrame(
            palette = palette,
            speakerLabel = group.speakerLabel,
            speakerSlot = group.speakerSlot,
            isChoice = isChoice,
            isNarration = isNarration,
            isActiveCursor = isActiveGroup,
            useAltSurface = !isChoice && !isNarration && (group.speakerSlot % 2 == 1),
            badges = badges,
            headerTrailingContent = headerAction,
            modifier = Modifier.weight(1f),
        ) {
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.turns.forEachIndexed { idx, turn ->
                        if (idx > 0) {
                            HorizontalDivider(color = palette.innerRuleColor.copy(alpha = 0.35f))
                        }
                        val badgeTag = when {
                            turn.kind == DialogueTurnKind.CHOICE && choiceBadgeTagPrefix != null -> "$choiceBadgeTagPrefix:${turn.turnIndex}"
                            turn.kind == DialogueTurnKind.SPEECH && !turn.branchTag.isNullOrBlank() && branchBadgeTagPrefix != null -> "$branchBadgeTagPrefix:${turn.turnIndex}"
                            else -> null
                        }
                        val turnWrapperModifier = Modifier
                            .fillMaxWidth()
                            .let { m -> if (turnTagPrefix != "support-dialogue-turn") m.testTag("$turnTagPrefix:${turn.turnIndex}") else m }
                        Column(
                            modifier = turnWrapperModifier,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (badgeTag != null) {
                                EditorialBadge(
                                    text = when {
                                        turn.kind == DialogueTurnKind.CHOICE -> "选项" + turn.branchOption?.let { " $it" }.orEmpty()
                                        !turn.branchOption.isNullOrBlank() -> "分支 ${turn.branchOption}"
                                        else -> "分支内容"
                                    },
                                    modifier = Modifier.testTag(badgeTag),
                                )
                            }
                            Text(
                                text = turn.text,
                                style = gameDialogueBodyStyle(MaterialTheme.typography.bodyMedium),
                                color = when (group.kind) {
                                    DialogueTurnKind.CHOICE -> palette.choiceText
                                    DialogueTurnKind.NARRATION, DialogueTurnKind.STAGE_DIRECTION -> palette.narrationText
                                    DialogueTurnKind.SPEECH -> palette.textPrimary
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("support-dialogue-turn:${turn.turnIndex}"),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun isProtagonistChoiceTurn(turn: DialogueTurn): Boolean =
    turn.kind == DialogueTurnKind.CHOICE || turn.speakerLabel == "主角" || turn.speakerLabel == "玩家"
