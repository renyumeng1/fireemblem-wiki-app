package com.fireemblem.companion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fireemblem.companion.content.ActorPresentation
import com.fireemblem.companion.content.ActorRef
import com.fireemblem.companion.content.DialogueMode
import com.fireemblem.companion.content.GamePackRepository
import com.fireemblem.companion.content.GamePackSocialPartner
import com.fireemblem.companion.content.SupportBonusVector
import com.fireemblem.companion.content.SupportDialogueCondition
import com.fireemblem.companion.content.SupportGuideData
import com.fireemblem.companion.content.SupportPairDetail
import com.fireemblem.companion.content.SupportPairSummary
import com.fireemblem.companion.content.SupportPersonSummary
import com.fireemblem.companion.content.SupportDialogueTranscript
import com.fireemblem.companion.content.WikiRepository
import com.fireemblem.companion.ui.theme.tabularNumbers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class FwSupportDialogPayload(
    val guide: SupportGuideData?,
    val detail: SupportPairDetail?,
    val transcripts: List<SupportDialogueTranscript>,
)

private data class SupportDialogLoad<T>(
    val key: String,
    val payload: T? = null,
    val failed: Boolean = false,
)

@Composable
private fun SupportTranscriptPanel(
    gameId: String,
    transcripts: List<SupportDialogueTranscript>,
    requestKey: String,
    confirmedPairParticipants: List<ActorRef>,
    resolveActors: suspend (List<ActorRef>) -> Map<String, ActorPresentation>,
) {
    val available = transcripts.filter { transcript ->
        transcript.conversations.any { it.lines.isNotEmpty() }
    }.distinctBy { it.languageTag }.sortedBy { transcript ->
        when (transcript.languageTag.lowercase().replace('_', '-')) {
            "zh-cn" -> 0
            "zh-hans" -> 1
            else -> if (transcript.languageTag.startsWith("zh", ignoreCase = true)) 2 else 3
        }
    }
    var selectedLanguage by rememberSaveable(requestKey) {
        mutableStateOf(available.firstOrNull()?.languageTag.orEmpty())
    }
    val transcript = available.firstOrNull { it.languageTag == selectedLanguage } ?: available.firstOrNull()
    if (transcript == null) {
        Text(
            "当前资料暂未收录这组角色的支援对话。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("support-transcript-missing"),
        )
        return
    }
    val conversations = transcript.conversations.filter { it.lines.isNotEmpty() }
    fun conversationKey(index: Int): String {
        val conversation = conversations[index]
        return conversation.rank + ":" + conversation.variantLabel.orEmpty() +
            ":" + conversation.sourceGroup.orEmpty()
    }
    var selectedConversation by rememberSaveable(requestKey) {
        mutableStateOf(conversationKey(0))
    }
    val activeIndex = conversations.indices.firstOrNull { conversationKey(it) == selectedConversation }
        ?: conversations.indices.firstOrNull { conversations[it].rank == selectedConversation.substringBefore(':') }
        ?: 0
    val active = conversations[activeIndex]
    var textExpanded by rememberSaveable(requestKey) {
        mutableStateOf(true)
    }
    var openModeName by rememberSaveable(requestKey) {
        mutableStateOf(DialogueMode.SEQUENTIAL.name)
    }
    var forceOpenMode by rememberSaveable(requestKey) {
        mutableStateOf(false)
    }
    val openMode = runCatching { DialogueMode.valueOf(openModeName) }
        .getOrDefault(DialogueMode.SEQUENTIAL)
    val uriHandler = LocalUriHandler.current

    val editions = remember(available) {
        available.map { t ->
            val shortLbl = when {
                t.languageTag.startsWith("zh", ignoreCase = true) -> "中"
                t.languageTag.startsWith("ja", ignoreCase = true) -> "日"
                t.languageTag.startsWith("en", ignoreCase = true) -> "英"
                else -> t.languageTag.uppercase()
            }
            DialogueEditionOption(
                languageTag = t.languageTag,
                shortLabel = shortLbl,
                languageLabel = t.languageLabel,
                sourceTitle = t.sourceTitle,
                sourceUrl = t.sourceUrl,
                sourceRevision = t.sourceRevision,
                isMachineTranslated = t.translation != null,
                provenanceNote = t.translation?.let { tr ->
                    "译文提供：${tr.providerName}（源语言 ${tr.sourceLanguageTag}）"
                },
                conversations = t.conversations,
            )
        }
    }

    Column(
        Modifier.fillMaxWidth().testTag("support-transcript-card"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("支援对话", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary)
            EditorialBadge(text = active.lines.size.toString() + " 句")
        }
        Text(
            "对话语言：" + transcript.languageLabel + transcript.translation?.let {
                "（" + it.providerName + "）"
            }.orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (available.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                available.forEach { language ->
                    FilterChip(
                        selected = language.languageTag == transcript.languageTag,
                        onClick = { selectedLanguage = language.languageTag },
                        label = { Text(language.languageLabel) },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("support-transcript-language:" + language.languageTag),
                    )
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            conversations.forEachIndexed { index, conversation ->
                val variant = conversation.variantLabel?.takeIf { it.isNotBlank() }
                FilterChip(
                    selected = index == activeIndex,
                    onClick = {
                        selectedConversation = conversationKey(index)
                        openModeName = DialogueMode.SEQUENTIAL.name
                        forceOpenMode = false
                        textExpanded = true
                    },
                    label = { Text(conversation.rank + (variant?.let { " · " + it } ?: "级")) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("support-transcript-rank:" + index),
                )
            }
        }
        if (transcript.sourceUrl.isNotBlank()) {
            TextButton(
                onClick = { uriHandler.openUri(transcript.sourceUrl) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("support-transcript-source"),
            ) { Text("文本来源：" + transcript.sourceTitle, style = MaterialTheme.typography.labelSmall) }
        } else {
            Text("文本来源：" + transcript.sourceTitle, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    if (textExpanded) {
                        textExpanded = false
                    } else {
                        openModeName = DialogueMode.ILLUSTRATED_FULL_TEXT.name
                        forceOpenMode = true
                        textExpanded = true
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
                    .testTag("support-transcript-toggle")
                    .semantics { stateDescription = if (textExpanded) "已展开" else "已收起" },
            ) { Text(if (textExpanded) "收起对话" else "展开对话") }

            if (!textExpanded) {
                Button(
                    onClick = {
                        openModeName = DialogueMode.SEQUENTIAL.name
                        forceOpenMode = true
                        textExpanded = true
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("support-open-sequential"),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("剧场演播")
                }
            }
        }
        if (textExpanded) {
            UnifiedDialogueReader(
                gameId = gameId,
                pairOrSourceId = requestKey,
                editions = editions,
                resolveActors = resolveActors,
                variantKey = active.variantLabel.orEmpty(),
                confirmedPairParticipants = confirmedPairParticipants,
                initialRank = active.rank,
                initialLanguageTag = transcript.languageTag,
                initialMode = openMode,
                forceInitialMode = forceOpenMode,
                showRankSelector = false,
                turnTagPrefix = "support-transcript-turn",
                choiceBadgeTagPrefix = "support-transcript-choice",
                branchBadgeTagPrefix = "support-transcript-branch",
                onRankChanged = { newRank ->
                    val nextIdx = conversations.indexOfFirst { it.rank == newRank }
                    if (nextIdx >= 0) selectedConversation = conversationKey(nextIdx)
                },
                onLanguageChanged = { newTag -> selectedLanguage = newTag },
                onRequestCollapse = { textExpanded = false },
                testTagPrefix = "support-unified-reader",
            )
        }
    }
}

@Composable
internal fun FortunesWeaveSupportPairDialog(
    repository: WikiRepository,
    pair: SupportPairSummary,
    currentCharacterEntryId: String,
    onOpenCharacter: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val partner: SupportPersonSummary = if (
        pair.first.wikiCharacterId == currentCharacterEntryId
    ) pair.second else pair.first
    val self: SupportPersonSummary = if (partner == pair.second) pair.first else pair.second

    var retryToken by rememberSaveable(pair.pairId) { mutableIntStateOf(0) }
    val loaded by produceState<SupportDialogLoad<FwSupportDialogPayload>?>(null, repository, pair.pairId, retryToken) {
        value = null
        value = try {
            val result = withContext(Dispatchers.IO) {
                FwSupportDialogPayload(
                    guide = repository.supportGuide(),
                    detail = repository.supportPair(pair.pairId),
                    transcripts = repository.supportDialogueForPair(pair.pairId),
                )
            }
            SupportDialogLoad(key = pair.pairId, payload = result)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            SupportDialogLoad<FwSupportDialogPayload>(key = pair.pairId, failed = true)
        }
    }
    val state = loaded?.takeIf { it.key == pair.pairId }
    val payload = state?.payload
    var supportLevel by rememberSaveable(pair.pairId) { mutableIntStateOf(pair.initialLevel.coerceIn(1, 5)) }
    var secondaryExpanded by rememberSaveable(pair.pairId) { mutableStateOf(false) }
    val applicationDensity = LocalDensity.current
    val hostContext = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalDensity provides applicationDensity, LocalContext provides hostContext) {
        Surface(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("wiki-support-pair-dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${self.displayName} × ${partner.displayName}",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.semantics { heading() },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "支援对话与组合资料",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭支援详情")
                    }
                }

                // Pair portraits card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SupportDialogPersonTile(self, Modifier.weight(1f))
                        Text(
                            "↔",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        SupportDialogPersonTile(partner, Modifier.weight(1f))
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state == null) {
                        Text(
                            "正在读取支援详情…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (state.failed) {
                        Text("支援详情读取失败，请重试。", style = MaterialTheme.typography.bodyMedium)
                        TextButton(
                            onClick = { retryToken++ },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("support-detail-retry"),
                        ) { Text("重试") }
                    } else if (payload?.detail == null || payload.guide == null) {
                        Text(
                            "当前资料尚未收录这组支援详情。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val detail = payload.detail
                        val guide = payload.guide
                        val pairParticipants = remember(self, partner) {
                            listOf(
                                ActorRef(
                                    gameId = "fortunes-weave",
                                    canonicalId = self.wikiCharacterId,
                                    displayName = self.displayName,
                                ),
                                ActorRef(
                                    gameId = "fortunes-weave",
                                    canonicalId = partner.wikiCharacterId,
                                    displayName = partner.displayName,
                                ),
                            )
                        }

                        SupportTranscriptPanel(
                            gameId = "fortunes-weave",
                            transcripts = payload.transcripts,
                            requestKey = pair.pairId,
                            confirmedPairParticipants = pairParticipants,
                            resolveActors = { refs ->
                                withContext(Dispatchers.IO) { repository.resolveActors(refs) }
                            },
                        )
                        CollapsibleEditorialCard(
                            title = "支援加成与解锁条件",
                            expanded = secondaryExpanded,
                            onToggle = { secondaryExpanded = !secondaryExpanded },
                            headerTag = "support-secondary-details",
                        ) {
                            // 1. Combination & threshold info
                            val nonZeroBonuses = guide.statNames.mapIndexedNotNull { idx, name ->
                                val v = detail.combinationBonus[idx]
                                if (v != 0) name to v else null
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "组合战斗加成",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        EditorialBadge(text = "初始支援 Lv.${detail.summary.initialLevel}")
                                    }
                                    if (nonZeroBonuses.isEmpty()) {
                                        Text(
                                            "此组合无额外专属组合加成（仍享有常规职业支援等级补正）。",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        SupportCompactBonusGrid(guide.statNames, detail.combinationBonus)
                                    }

                                    // Quick support level threshold preview
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        (1..5).forEach { lvl ->
                                            FilterChip(
                                                selected = supportLevel == lvl,
                                                onClick = { supportLevel = lvl },
                                                label = { Text("${lvl}级") },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        "支援 ${supportLevel} 级需累积支援值 ${guide.supportThresholds.getOrElse(supportLevel - 1) { 0 }}",
                                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            // 2. Dialogue unlock conditions
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "支援对话解锁条件",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    EditorialBadge(text = "${detail.dialogues.size} 条")
                                }
                                if (detail.dialogues.isEmpty()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            "来源暂未收录该组合的支援对话条件。",
                                            Modifier.padding(12.dp),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                } else {
                                    detail.dialogues.forEach { dialogue ->
                                        SupportConditionCompactCard(dialogue)
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("关闭")
                    }
                    partner.wikiCharacterId?.let { targetId ->
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenCharacter(targetId)
                            },
                            modifier = Modifier
                                .weight(2f)
                                .heightIn(min = 48.dp)
                                .testTag("support-dialog-open-partner"),
                        ) {
                            Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("查看${partner.displayName}详情 ›")
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SupportDialogPersonTile(person: SupportPersonSummary, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val assetPath = person.imageAsset?.let { path ->
            if (path.startsWith("wiki/")) path else "wiki/$path"
        }
        ActorAvatar(
            fullAssetPath = assetPath,
            displayName = person.displayName,
            tier = ActorAvatarTier.MD,
            sizeOverride = 44.dp,
            cornerRadiusOverride = 11.dp,
        )
        Text(
            person.displayName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SupportCompactBonusGrid(statNames: List<String>, vector: SupportBonusVector) {
    val highPal = statTierPalette(com.fireemblem.companion.content.StatRatingTier.HIGH)
    val lowPal = statTierPalette(com.fireemblem.companion.content.StatRatingTier.LOW)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        statNames.chunked(3).forEachIndexed { rowIdx, names ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                names.forEachIndexed { colIdx, statName ->
                    val value = vector[rowIdx * 3 + colIdx]
                    val bg = when {
                        value > 0 -> highPal.container
                        value < 0 -> lowPal.container
                        else -> MaterialTheme.colorScheme.surface
                    }
                    val fg = when {
                        value > 0 -> highPal.content
                        value < 0 -> lowPal.content
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        color = bg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(statName, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (value > 0) "+$value" else value.toString(),
                                style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                                fontWeight = FontWeight.Bold,
                                color = fg,
                            )
                        }
                    }
                }
                repeat(3 - names.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SupportConditionCompactCard(dialogue: SupportDialogueCondition) {
    val highPal = statTierPalette(com.fireemblem.companion.content.StatRatingTier.HIGH)
    val startStr = when {
        dialogue.startPart == 0 && dialogue.startChapter == 0 -> "无限制"
        dialogue.startChapter == 0 -> "第${dialogue.startPart}部开始"
        else -> "第${dialogue.startPart}部·第${dialogue.startChapter}章"
    }
    val endStr = when {
        dialogue.endPart == 0 && dialogue.endChapter == 0 -> "无截止"
        dialogue.endChapter == 0 -> "第${dialogue.endPart}部结束"
        else -> "第${dialogue.endPart}部·第${dialogue.endChapter}章"
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorialBadge(
                    text = "${dialogue.rank.label} 支援",
                    containerColor = highPal.container,
                    contentColor = highPal.content,
                )
                Text(
                    "支援 ${dialogue.rank.minimumSupportLevel} 级起 · $startStr 至 $endStr",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "路线编号 ${dialogue.routeId}（尚待核对）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (dialogue.anyJoined.isNotEmpty()) {
                Text("至少一人加入：${dialogue.anyJoined.joinToString("、")}", style = MaterialTheme.typography.bodySmall)
            }
            dialogue.conditions.forEach { cond ->
                Text("• $cond", style = MaterialTheme.typography.bodySmall)
            }
            if (dialogue.pendingConditions > 0) {
                Text(
                    "另有 ${dialogue.pendingConditions} 项条件尚待确认",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (dialogue.datePending) {
                Text(
                    "日期限制尚待确认",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class EngageSupportDialogPayload(
    val selfTiers: List<Pair<String, String>>,
    val partnerTiers: List<Pair<String, String>>,
    val transcripts: List<SupportDialogueTranscript>,
)

@Composable
internal fun EngageSupportPairDialog(
    repository: GamePackRepository,
    selfName: String,
    selfEntryId: String,
    selfPortraitAsset: String?,
    partner: GamePackSocialPartner,
    selfFallbackNote: String?,
    onOpenCharacter: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val requestKey = "$selfEntryId:${partner.targetEntryId ?: partner.name}"
    var retryToken by rememberSaveable(requestKey) { mutableIntStateOf(0) }
    val loaded by produceState<SupportDialogLoad<EngageSupportDialogPayload>?>(null, repository, requestKey, retryToken) {
        value = null
        value = try {
            val result = withContext(Dispatchers.IO) {
                EngageSupportDialogPayload(
                    selfTiers = repository.supportTiersForCharacter(selfName, selfEntryId),
                    partnerTiers = repository.supportTiersForCharacter(partner.name, partner.targetEntryId),
                    transcripts = partner.targetEntryId?.let {
                        repository.supportDialogueForCharacters(selfEntryId, it)
                    }.orEmpty(),
                )
            }
            SupportDialogLoad(key = requestKey, payload = result)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            SupportDialogLoad<EngageSupportDialogPayload>(key = requestKey, failed = true)
        }
    }
    val state = loaded?.takeIf { it.key == requestKey }
    val payload = state?.payload
    var secondaryExpanded by rememberSaveable(requestKey) { mutableStateOf(false) }
    val applicationDensity = LocalDensity.current
    val hostContext = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalDensity provides applicationDensity, LocalContext provides hostContext) {
        Surface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("engage-support-pair-dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "$selfName × ${partner.name}",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.semantics { heading() },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "支援对话与双方加成",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭支援详情")
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActorAvatar(
                                fullAssetPath = selfPortraitAsset,
                                displayName = selfName,
                                tier = ActorAvatarTier.MD,
                                sizeOverride = 44.dp,
                                cornerRadiusOverride = 11.dp,
                            )
                            Text(selfName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("↔", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActorAvatar(
                                fullAssetPath = partner.imageAsset,
                                displayName = partner.name,
                                tier = ActorAvatarTier.MD,
                                sizeOverride = 44.dp,
                                cornerRadiusOverride = 11.dp,
                            )
                            Text(partner.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state == null) {
                        Text("正在读取支援资料…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (state.failed) {
                        Text("支援资料读取失败，请重试。", style = MaterialTheme.typography.bodyMedium)
                        TextButton(
                            onClick = { retryToken++ },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("support-detail-retry"),
                        ) { Text("重试") }
                    } else if (payload != null) {
                        val engageParticipants = remember(selfEntryId, selfName, partner) {
                            listOf(
                                ActorRef(gameId = "engage", canonicalId = selfEntryId, displayName = selfName),
                                ActorRef(gameId = "engage", canonicalId = partner.targetEntryId, displayName = partner.name),
                            )
                        }
                        SupportTranscriptPanel(
                            gameId = "engage",
                            transcripts = payload.transcripts,
                            requestKey = requestKey,
                            confirmedPairParticipants = engageParticipants,
                            resolveActors = { refs ->
                                withContext(Dispatchers.IO) { repository.resolveActors(refs) }
                            },
                        )
                        CollapsibleEditorialCard(
                            title = "双方支援加成",
                            expanded = secondaryExpanded,
                            onToggle = { secondaryExpanded = !secondaryExpanded },
                            headerTag = "support-secondary-details",
                        ) {
                            EngageSupportTierCard(
                                title = "${partner.name} 提供给 $selfName",
                                tiers = payload.partnerTiers,
                                emptyNote = "离线库暂未单独收录 ${partner.name} 的支援加成档位。",
                            )
                            EngageSupportTierCard(
                                title = "$selfName 提供给 ${partner.name}",
                                tiers = payload.selfTiers,
                                emptyNote = selfFallbackNote?.takeIf(String::isNotBlank)
                                    ?: "离线库暂未单独收录 $selfName 的支援加成档位。",
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("关闭")
                    }
                    partner.targetEntryId?.let { targetId ->
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenCharacter(targetId)
                            },
                            modifier = Modifier
                                .weight(2f)
                                .heightIn(min = 48.dp)
                                .testTag("support-dialog-open-partner"),
                        ) {
                            Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("查看${partner.name}详情 ›")
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun EngageSupportTierCard(
    title: String,
    tiers: List<Pair<String, String>>,
    emptyNote: String,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            if (tiers.isEmpty()) {
                Text(emptyNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                tiers.forEach { (rank, bonus) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EditorialBadge(
                            text = "${rank}级",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(bonus, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
