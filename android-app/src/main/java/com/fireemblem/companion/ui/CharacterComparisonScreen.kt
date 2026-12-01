package com.fireemblem.companion.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fireemblem.companion.content.CharacterComparisonProfile
import com.fireemblem.companion.content.CharacterComparisonProjection
import com.fireemblem.companion.content.CharacterComparisonProjector
import com.fireemblem.companion.content.ComparisonActorHeader
import com.fireemblem.companion.content.ComparisonAssetOrigin
import com.fireemblem.companion.content.ComparisonDifferenceOverview
import com.fireemblem.companion.content.ComparisonGroupTotalRow
import com.fireemblem.companion.content.ComparisonMetricCell
import com.fireemblem.companion.content.ComparisonMetricGroup
import com.fireemblem.companion.content.ComparisonMetricRow
import com.fireemblem.companion.content.ComparisonOverviewItem
import com.fireemblem.companion.content.ComparisonOverviewItemStatus
import com.fireemblem.companion.content.ComparisonPickerCandidate
import com.fireemblem.companion.content.ComparisonPickerPage
import com.fireemblem.companion.content.ComparisonPinnedTraits
import com.fireemblem.companion.content.ComparisonSelection
import com.fireemblem.companion.content.ComparisonSelectionEvent
import com.fireemblem.companion.content.ComparisonSkillCoverage
import com.fireemblem.companion.content.ComparisonSkillMembership
import com.fireemblem.companion.content.ComparisonSkillProjection
import com.fireemblem.companion.content.ComparisonSkillRow
import com.fireemblem.companion.content.ComparisonSkillTrackGroup
import com.fireemblem.companion.content.ComparisonValueAvailability
import com.fireemblem.companion.content.CompanionGame
import com.fireemblem.companion.content.GamePackRepository
import com.fireemblem.companion.content.SkillProficiency
import com.fireemblem.companion.content.WikiRepository
import com.fireemblem.companion.content.loadComparisonPickerPage
import com.fireemblem.companion.content.loadFortunesWeaveComparisonProfile
import com.fireemblem.companion.content.loadGamePackComparisonProfile
import com.fireemblem.companion.content.loadPersonalTierBadges
import com.fireemblem.companion.ui.theme.tabularNumbers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class ComparisonSectionTab(val key: String, val label: String) {
    STATS("stats", "属性"),
    TRAITS("traits", "特技与资质"),
    SKILLS("skills", "可学技能");

    companion object {
        fun fromKey(key: String?): ComparisonSectionTab =
            entries.firstOrNull { it.key == key } ?: STATS
    }
}

/**
 * Compact saveable comparison state scoped to one game. Repositories and full payloads stay outside saved state.
 */
internal data class CharacterComparisonDraft(
    val orderedIds: List<String> = emptyList(),
    val baselineId: String? = null,
    val isOpen: Boolean = false,
    val activeGroupKey: String = ComparisonMetricGroup.INITIAL.key,
    val focusedKeysByGroup: Map<String, List<String>> = emptyMap(),
    val differencesOnly: Boolean = false,
    val hideUniversalSkills: Boolean = false,
    val skillQuery: String = "",
    val activeTabKey: String = ComparisonSectionTab.STATS.key,
    val selectedSkillTrackKey: String? = null,
    val showSharedSkills: Boolean = false,
) {
    fun toSelection(gameId: String): ComparisonSelection =
        ComparisonSelection.fromRaw(gameId = gameId, orderedIds = orderedIds, baselineId = baselineId)

    fun withSelection(selection: ComparisonSelection, open: Boolean = isOpen): CharacterComparisonDraft =
        copy(
            orderedIds = selection.orderedIds,
            baselineId = selection.baselineId,
            isOpen = open,
        )

    fun activeGroup(): ComparisonMetricGroup = ComparisonMetricGroup.fromKey(activeGroupKey)

    fun activeTab(): ComparisonSectionTab = ComparisonSectionTab.fromKey(activeTabKey)

    fun focusedGroupsAsEnums(): Map<ComparisonMetricGroup, List<String>> = buildMap {
        focusedKeysByGroup.forEach { (groupKey, keys) ->
            val group = ComparisonMetricGroup.entries.firstOrNull { it.key == groupKey } ?: return@forEach
            if (keys.isNotEmpty()) put(group, keys)
        }
    }

    fun toggleFocus(group: ComparisonMetricGroup, encodedKey: String): Pair<CharacterComparisonDraft, Boolean> {
        val current = focusedKeysByGroup[group.key].orEmpty()
        return if (encodedKey in current) {
            val nextList = current.filterNot { it == encodedKey }
            val nextMap = if (nextList.isEmpty()) focusedKeysByGroup - group.key else focusedKeysByGroup + (group.key to nextList)
            copy(focusedKeysByGroup = nextMap) to true
        } else if (current.size >= ComparisonSelection.MAX_FOCUSED_METRICS_PER_GROUP) {
            this to false
        } else {
            val nextMap = focusedKeysByGroup + (group.key to (current + encodedKey))
            copy(focusedKeysByGroup = nextMap) to true
        }
    }

    fun clearFocus(group: ComparisonMetricGroup): CharacterComparisonDraft =
        copy(focusedKeysByGroup = focusedKeysByGroup - group.key)
}

private fun encodeDraft(draft: CharacterComparisonDraft): List<String> {
    val focusedEncoded = draft.focusedKeysByGroup.entries.joinToString(";;") { (g, keys) ->
        "$g::${keys.joinToString(",")}"
    }
    return listOf(
        draft.orderedIds.joinToString(","),
        draft.baselineId.orEmpty(),
        draft.isOpen.toString(),
        draft.activeGroupKey,
        focusedEncoded,
        draft.differencesOnly.toString(),
        draft.hideUniversalSkills.toString(),
        draft.skillQuery,
        draft.activeTabKey,
        draft.selectedSkillTrackKey.orEmpty(),
        draft.showSharedSkills.toString(),
    )
}

private fun decodeDraft(raw: List<*>): CharacterComparisonDraft {
    if (raw.size < 8) return CharacterComparisonDraft()
    val ids = (raw[0] as? String).orEmpty().split(',').filter { it.isNotBlank() }.distinct()
    val base = (raw[1] as? String)?.takeIf { it.isNotBlank() && it in ids } ?: ids.firstOrNull()
    val isOpen = (raw[2] as? String)?.toBooleanStrictOrNull() ?: false
    val groupKey = (raw[3] as? String)?.takeIf { it.isNotBlank() } ?: ComparisonMetricGroup.INITIAL.key
    val focusedRaw = (raw[4] as? String).orEmpty()
    val focusedMap = buildMap<String, List<String>> {
        if (focusedRaw.isNotBlank()) {
            focusedRaw.split(";;").forEach { entry ->
                val idx = entry.indexOf("::")
                if (idx > 0) {
                    val gKey = entry.substring(0, idx)
                    val keys = entry.substring(idx + 2).split(',').filter { it.isNotBlank() }.take(3)
                    if (keys.isNotEmpty()) put(gKey, keys)
                }
            }
        }
    }
    val diffOnly = (raw[5] as? String)?.toBooleanStrictOrNull() ?: false
    val hideUniv = (raw[6] as? String)?.toBooleanStrictOrNull() ?: false
    val query = (raw[7] as? String).orEmpty()
    val tabKey = (raw.getOrNull(8) as? String)?.takeIf { it.isNotBlank() } ?: ComparisonSectionTab.STATS.key
    val trackKey = (raw.getOrNull(9) as? String)?.takeIf { it.isNotBlank() }
    val showShared = (raw.getOrNull(10) as? String)?.toBooleanStrictOrNull() ?: false
    return CharacterComparisonDraft(
        orderedIds = ids,
        baselineId = base,
        isOpen = isOpen,
        activeGroupKey = groupKey,
        focusedKeysByGroup = focusedMap,
        differencesOnly = diffOnly,
        hideUniversalSkills = hideUniv,
        skillQuery = query,
        activeTabKey = tabKey,
        selectedSkillTrackKey = trackKey,
        showSharedSkills = showShared,
    )
}

internal val characterComparisonDraftSaver = listSaver<CharacterComparisonDraft, String>(
    save = { draft -> encodeDraft(draft) },
    restore = { saved -> decodeDraft(saved) },
)

internal val characterComparisonMapSaver = mapSaver<Map<String, CharacterComparisonDraft>>(
    save = { map -> map.mapValues { ArrayList(encodeDraft(it.value)) } },
    restore = { saved ->
        saved.mapValues { (_, v) -> decodeDraft(v as? List<*> ?: emptyList<String>()) }
    },
)

/**
 * Shared selected-character strip displayed across all three games whenever >= 1 character is selected.
 */
@Composable
internal fun CharacterComparisonSelectionBar(
    game: CompanionGame,
    draft: CharacterComparisonDraft,
    wikiRepository: WikiRepository? = null,
    gamePackRepository: GamePackRepository? = null,
    onOpenComparison: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ids = draft.orderedIds
    if (ids.isEmpty()) return

    val previewIds = remember(ids) { ids.take(4) }
    val revision = wikiRepository?.catalog?.sourceRevision ?: gamePackRepository?.catalog?.contentVersion.orEmpty()
    val summaries by produceState<List<ComparisonPickerCandidate>>(emptyList(), game.id, previewIds, revision, wikiRepository, gamePackRepository) {
        value = withContext(Dispatchers.IO) {
            previewIds.map { id ->
                when (game) {
                    CompanionGame.FORTUNES_WEAVE -> {
                        val entry = wikiRepository?.entry(id)
                        ComparisonPickerCandidate(
                            entryId = id,
                            title = entry?.title ?: id.substringAfter(':'),
                            subtitle = "",
                            imageAsset = entry?.imageAsset,
                            assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
                        )
                    }
                    CompanionGame.THREE_HOUSES, CompanionGame.ENGAGE -> {
                        val detail = gamePackRepository?.entry(id)
                        ComparisonPickerCandidate(
                            entryId = id,
                            title = detail?.summary?.title ?: id.substringAfter(':'),
                            subtitle = "",
                            imageAsset = detail?.summary?.imageAsset,
                            assetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
                        )
                    }
                }
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("character-comparison-strip"),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (summaries.isNotEmpty()) {
                    summaries.forEach { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CharacterAvatarTile(
                                assetPath = item.imageAsset,
                                assetOrigin = item.assetOrigin,
                                contentDescription = item.title,
                                tier = AvatarSizeTier.MINI,
                                fallbackInitial = item.title,
                            )
                            if (ids.size <= 2) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 72.dp),
                                )
                            }
                        }
                    }
                    if (ids.size > 4) {
                        Text(
                            "+${ids.size - 4}",
                            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text(
                    "已选 ${ids.size} 人",
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            TextButton(
                onClick = onOpenComparison,
                modifier = Modifier.heightIn(min = 48.dp).testTag("character-comparison-strip-open"),
            ) {
                Text(if (ids.size == 1) "添加第 2 人对比" else "查看对比")
            }
            TextButton(
                onClick = onClear,
                modifier = Modifier.heightIn(min = 48.dp).testTag("character-comparison-strip-clear"),
            ) {
                Text("清空")
            }
        }
    }
}

private data class ComparisonLoadRequest(
    val gameId: String,
    val orderedIds: List<String>,
    val contentRevision: String,
    val retryToken: Int,
)

private sealed interface ComparisonLoadState {
    val request: ComparisonLoadRequest
    data class Loading(override val request: ComparisonLoadRequest) : ComparisonLoadState
    data class Ready(
        override val request: ComparisonLoadRequest,
        val profiles: List<CharacterComparisonProfile>,
    ) : ComparisonLoadState
    data class Failed(override val request: ComparisonLoadRequest) : ComparisonLoadState
}

private const val TABLET_BREAKPOINT_DP = 520
private const val TRACK_FILTER_ALL = "__all__"

/**
 * Clean 3-tab tactical ledger comparison screen supporting any N >= 2 same-game characters.
 */
@Composable
internal fun CharacterComparisonScreen(
    game: CompanionGame,
    draft: CharacterComparisonDraft,
    onDraftChange: (CharacterComparisonDraft) -> Unit,
    onClose: () -> Unit,
    onOpenEntry: (String) -> Unit,
    wikiRepository: WikiRepository? = null,
    gamePackRepository: GamePackRepository? = null,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val selection = remember(game.id, draft.orderedIds, draft.baselineId) {
        draft.toSelection(game.id)
    }
    val contentRevision = wikiRepository?.catalog?.sourceRevision
        ?: gamePackRepository?.catalog?.contentVersion.orEmpty()

    var retryToken by rememberSaveable(game.id) { mutableIntStateOf(0) }
    var pickerOpen by rememberSaveable(game.id) { mutableStateOf(selection.orderedIds.size < 2) }
    var noticeMessage by remember { mutableStateOf<String?>(null) }
    var highlightedMetricKey by remember { mutableStateOf<String?>(null) }
    var secondaryExpanded by rememberSaveable(game.id, selection.orderedIds.joinToString(",")) { mutableStateOf(false) }

    LaunchedEffect(highlightedMetricKey) {
        if (highlightedMetricKey != null) {
            delay(1600)
            highlightedMetricKey = null
        }
    }

    val request = ComparisonLoadRequest(
        gameId = game.id,
        orderedIds = selection.orderedIds,
        contentRevision = contentRevision,
        retryToken = retryToken,
    )

    val loadState by produceState<ComparisonLoadState>(ComparisonLoadState.Loading(request), request, wikiRepository, gamePackRepository, context) {
        if (request.orderedIds.isEmpty()) {
            value = ComparisonLoadState.Ready(request, emptyList())
            return@produceState
        }
        value = ComparisonLoadState.Loading(request)
        value = try {
            val profiles = withContext(Dispatchers.IO) {
                val tierBadges = loadPersonalTierBadges(context, game.id, request.orderedIds)
                request.orderedIds.map { entryId ->
                    val tier = tierBadges[entryId]
                    when (game) {
                        CompanionGame.FORTUNES_WEAVE -> {
                            val repo = requireNotNull(wikiRepository) { "WikiRepository missing" }
                            loadFortunesWeaveComparisonProfile(repo, entryId, tier)
                        }
                        CompanionGame.THREE_HOUSES, CompanionGame.ENGAGE -> {
                            val repo = requireNotNull(gamePackRepository) { "GamePackRepository missing" }
                            loadGamePackComparisonProfile(game, repo, entryId, tier)
                        }
                    }
                }
            }
            ComparisonLoadState.Ready(request, profiles)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ComparisonLoadState.Failed(request)
        }
    }

    val currentLoad = loadState.takeIf { it.request == request } ?: ComparisonLoadState.Loading(request)
    val activeTab = draft.activeTab()
    val listState = rememberReadingListState(
        key = "char-compare:${game.id}:${activeTab.key}:${selection.orderedIds.joinToString(",")}:${draft.activeGroupKey}",
        ready = currentLoad is ComparisonLoadState.Ready,
    )
    val tableHScroll = rememberScrollState()

    val projection: CharacterComparisonProjection? = remember(currentLoad, draft, game.id) {
        val ready = currentLoad as? ComparisonLoadState.Ready ?: return@remember null
        if (ready.profiles.size < 2) return@remember null
        CharacterComparisonProjector.project(
            gameId = game.id,
            selection = selection,
            profiles = ready.profiles,
            requestedGroup = draft.activeGroup(),
            focusedKeysByGroup = draft.focusedGroupsAsEnums(),
            differencesOnly = draft.differencesOnly,
            hideUniversalSkills = draft.hideUniversalSkills,
            skillQuery = draft.skillQuery,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("character-comparison-screen"),
    ) {
        // Slim top navigation & add/clear bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compactTop = maxWidth < 460.dp
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (compactTop) 4.dp else 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compactTop) 2.dp else 8.dp),
                ) {
                    if (compactTop) {
                        TextButton(
                            onClick = onClose,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("comparison-close"),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("返回", maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("comparison-close"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("返回", maxLines = 1)
                        }
                    }
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compactTop) 4.dp else 6.dp),
                    ) {
                        Text(
                            "角色对比",
                            style = if (compactTop) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() },
                            maxLines = 1,
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(100.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                Modifier.padding(horizontal = if (compactTop) 5.dp else 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                GameEmblemIcon(game = game, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    game.shortTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (compactTop) {
                        IconButton(
                            onClick = { pickerOpen = true },
                            modifier = Modifier.testTag("comparison-add-actor"),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "添加对比角色", tint = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { pickerOpen = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("comparison-add-actor"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("添加")
                        }
                    }
                    if (selection.orderedIds.isNotEmpty()) {
                        if (compactTop) {
                            IconButton(
                                onClick = {
                                    val cleared = selection.clear().selection
                                    onDraftChange(draft.withSelection(cleared, open = true))
                                    noticeMessage = null
                                },
                                modifier = Modifier.testTag("comparison-clear"),
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "清空对比", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    val cleared = selection.clear().selection
                                    onDraftChange(draft.withSelection(cleared, open = true))
                                    noticeMessage = null
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("comparison-clear"),
                            ) {
                                Text("清空")
                            }
                        }
                    }
                }
            }
        }

        noticeMessage?.let { msg ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.weight(1f))
                    TextButton(onClick = { noticeMessage = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("知道了")
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val isTablet = maxWidth >= TABLET_BREAKPOINT_DP.dp
            val contentWidth = maxWidth.coerceAtMost(960.dp)

            when (currentLoad) {
                is ComparisonLoadState.Loading -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
                        LoadingPackage()
                    }
                }
                is ComparisonLoadState.Failed -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
                        FailedPackage("暂时无法读取角色对比资料，请重试。") { retryToken++ }
                    }
                }
                is ComparisonLoadState.Ready -> {
                    if (currentLoad.profiles.size < 2 || projection == null) {
                        ComparisonInsufficientRosterPane(
                            game = game,
                            profiles = currentLoad.profiles,
                            baselineId = selection.baselineId,
                            onPickActor = { pickerOpen = true },
                            onRemoveActor = { targetId ->
                                onDraftChange(draft.withSelection(selection.remove(targetId).selection))
                            },
                            onOpenDetail = onOpenEntry,
                        )
                    } else {
                        val labelColWidth = when (activeTab) {
                            ComparisonSectionTab.STATS, ComparisonSectionTab.TRAITS -> if (isTablet) 104.dp else 94.dp
                            ComparisonSectionTab.SKILLS -> if (isTablet) 164.dp else 118.dp
                        }
                        val minActorColWidth = when (activeTab) {
                            ComparisonSectionTab.STATS -> if (isTablet) 108.dp else 102.dp
                            ComparisonSectionTab.TRAITS -> if (isTablet) 144.dp else 120.dp
                            ComparisonSectionTab.SKILLS -> if (isTablet) 90.dp else 80.dp
                        }
                        val availableActorsWidth = (contentWidth - labelColWidth).coerceAtLeast(140.dp)
                        val actorColWidth = maxOf(
                            minActorColWidth,
                            availableActorsWidth / projection.actors.size.coerceAtLeast(1),
                        )
                        val needsHorizontalScroll = (projection.actors.size * minActorColWidth.value) > availableActorsWidth.value

                        Column(
                            Modifier
                                .fillMaxSize()
                                .wrapContentWidth(Alignment.CenterHorizontally)
                                .width(contentWidth),
                        ) {
                            // Clean 3-tab selector bar
                            ComparisonSectionTabBar(
                                activeTab = activeTab,
                                onSelectTab = { nextTab ->
                                    onDraftChange(draft.copy(activeTabKey = nextTab.key))
                                },
                            )

                            // Pinned N-actor synchronized column header
                            ComparisonPinnedActorBar(
                                actors = projection.actors,
                                showInitialContext = activeTab == ComparisonSectionTab.STATS &&
                                    projection.activeGroup == ComparisonMetricGroup.INITIAL,
                                isTablet = isTablet,
                                labelColWidth = labelColWidth,
                                actorColWidth = actorColWidth,
                                needsHorizontalScroll = needsHorizontalScroll,
                                tableHScroll = tableHScroll,
                                onSelectBaseline = { id ->
                                    val nextSel = selection.setBaseline(id).selection
                                    onDraftChange(draft.withSelection(nextSel))
                                },
                                onOpenDetail = onOpenEntry,
                                onRemoveActor = { id ->
                                    val nextSel = selection.remove(id).selection
                                    onDraftChange(draft.withSelection(nextSel))
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            when (activeTab) {
                                ComparisonSectionTab.STATS -> {
                                    ComparisonStatsTabBody(
                                        projection = projection,
                                        draft = draft,
                                        isTablet = isTablet,
                                        labelColWidth = labelColWidth,
                                        actorColWidth = actorColWidth,
                                        tableHScroll = tableHScroll,
                                        listState = listState,
                                        highlightedMetricKey = highlightedMetricKey,
                                        onDraftChange = onDraftChange,
                                        onJumpToMetric = { encodedKey ->
                                            val rowInVisible = projection.visibleMetricRows.indexOfFirst { it.encodedKey == encodedKey }
                                            val resolvedIndex = if (rowInVisible >= 0) {
                                                rowInVisible
                                            } else {
                                                if (draft.differencesOnly) {
                                                    onDraftChange(draft.copy(differencesOnly = false))
                                                }
                                                projection.metricRows.indexOfFirst { it.encodedKey == encodedKey }
                                            }
                                            if (resolvedIndex >= 0) {
                                                highlightedMetricKey = encodedKey
                                                coroutineScope.launch {
                                                    listState.animateScrollToItem(resolvedIndex)
                                                }
                                            }
                                        },
                                        onFocusLimit = {
                                            noticeMessage = "每个属性组最多固定 3 项关注属性，请先取消一项再星标。"
                                        },
                                    )
                                }

                                ComparisonSectionTab.TRAITS -> {
                                    ComparisonTraitsTabBody(
                                        projection = projection,
                                        pinnedTraits = projection.pinnedTraits,
                                        isTablet = isTablet,
                                        labelColWidth = labelColWidth,
                                        actorColWidth = actorColWidth,
                                        tableHScroll = tableHScroll,
                                        secondaryExpanded = secondaryExpanded,
                                        onToggleSecondary = { secondaryExpanded = !secondaryExpanded },
                                        onOpenEntry = onOpenEntry,
                                    )
                                }

                                ComparisonSectionTab.SKILLS -> {
                                    ComparisonSkillsTabBody(
                                        game = game,
                                        actors = projection.actors,
                                        projection = projection.skillComparison,
                                        draft = draft,
                                        labelColWidth = labelColWidth,
                                        actorColWidth = actorColWidth,
                                        tableHScroll = tableHScroll,
                                        onDraftChange = onDraftChange,
                                        onOpenEntry = onOpenEntry,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pickerOpen) {
        CharacterComparisonPickerDialog(
            game = game,
            selectedIds = selection.orderedIds,
            wikiRepository = wikiRepository,
            gamePackRepository = gamePackRepository,
            onDismiss = { pickerOpen = false },
            onToggleCandidate = { candidateId ->
                if (candidateId in selection.orderedIds) {
                    val nextSel = selection.remove(candidateId).selection
                    onDraftChange(draft.withSelection(nextSel, open = true))
                    noticeMessage = null
                } else {
                    val mutation = selection.add(game.id, candidateId)
                    when (mutation.event) {
                        ComparisonSelectionEvent.ADDED -> {
                            onDraftChange(draft.withSelection(mutation.selection, open = true))
                            noticeMessage = null
                        }
                        ComparisonSelectionEvent.ALREADY_SELECTED -> {
                            noticeMessage = "该角色已在对比名单中。"
                        }
                        else -> Unit
                    }
                }
            },
        )
    }
}

@Composable
private fun ComparisonInsufficientRosterPane(
    game: CompanionGame,
    profiles: List<CharacterComparisonProfile>,
    baselineId: String?,
    onPickActor: () -> Unit,
    onRemoveActor: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (profiles.isNotEmpty()) {
            profiles.forEach { profile ->
                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CharacterAvatarTile(
                            assetPath = profile.imageAsset,
                            assetOrigin = profile.assetOrigin,
                            contentDescription = profile.title,
                            tier = AvatarSizeTier.PICKER,
                            fallbackInitial = profile.title,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(profile.title, style = MaterialTheme.typography.titleMedium)
                            if (profile.ref.entryId == baselineId) {
                                Text("当前基准", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                        if (profile.available) {
                            TextButton(onClick = { onOpenDetail(profile.ref.entryId) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("详情")
                            }
                        }
                        TextButton(onClick = { onRemoveActor(profile.ref.entryId) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("移除")
                        }
                    }
                }
            }
        }

        EditorialCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    if (profiles.isEmpty()) "选择至少 2 名《${game.shortTitle}》角色开始对比"
                    else "已选 1 名角色，再添加 1 名即可开始并排对比",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Button(
                    onClick = onPickActor,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("comparison-empty-add"),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (profiles.isEmpty()) "选择角色加入对比" else "添加对比角色")
                }
            }
        }
    }
}

@Composable
private fun ComparisonSectionTabBar(
    activeTab: ComparisonSectionTab,
    onSelectTab: (ComparisonSectionTab) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            Row(Modifier.fillMaxWidth()) {
                ComparisonSectionTab.entries.forEach { tab ->
                    val isSelected = tab == activeTab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { onSelectTab(tab) }
                            .semantics { selected = isSelected }
                            .testTag("comparison-tab:${tab.key}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            Modifier.weight(1f, fill = false).padding(vertical = 11.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxWidth(0.55f)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent),
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun ComparisonPinnedActorBar(
    actors: List<ComparisonActorHeader>,
    showInitialContext: Boolean,
    isTablet: Boolean,
    labelColWidth: Dp,
    actorColWidth: Dp,
    needsHorizontalScroll: Boolean,
    tableHScroll: ScrollState,
    onSelectBaseline: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onRemoveActor: (String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("comparison-sticky-header"),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .width(labelColWidth)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    "共 ${actors.size} 人",
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    if (needsHorizontalScroll) "← 横滑 →" else "点头像切基准",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            var initialTagPlaced = false
            Row(Modifier.weight(1f).horizontalScroll(tableHScroll)) {
                actors.forEach { actor ->
                    val colBg = if (actor.isBaseline) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.24f)
                    } else {
                        Color.Transparent
                    }
                    val conciseContext = if (showInitialContext && actor.initialContextFacts.isNotEmpty()) {
                        actor.initialContextFacts
                            .filter { it.first != "所属" && it.first != "所属势力" }
                            .ifEmpty { actor.initialContextFacts }
                            .take(2)
                            .joinToString("·") { (k, v) ->
                                when {
                                    k.contains("初始等级") -> "Lv.$v"
                                    k.contains("内置等级") -> "内置$v"
                                    k.contains("移动力") -> "移$v"
                                    else -> v
                                }
                            }
                    } else {
                        ""
                    }
                    val attachContextTag = showInitialContext && conciseContext.isNotBlank() && !initialTagPlaced
                    if (attachContextTag) initialTagPlaced = true

                    Column(
                        modifier = Modifier
                            .width(actorColWidth)
                            .background(colBg),
                    ) {
                        // Top baseline indicator bar
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(
                                    if (actor.isBaseline) MaterialTheme.colorScheme.secondary
                                    else Color.Transparent,
                                ),
                        )
                        // Baseline selection tap zone cleanly separated from 详情 / 移除 actions
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSelectBaseline(actor.entryId) }
                                .semantics {
                                    selected = actor.isBaseline
                                    stateDescription = if (actor.isBaseline) "当前基准角色" else "可设为基准角色"
                                }
                                .testTag("comparison-actor-card:${actor.entryId}")
                                .padding(horizontal = if (isTablet) 6.dp else 4.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                CharacterAvatarTile(
                                    assetPath = actor.imageAsset,
                                    assetOrigin = actor.assetOrigin,
                                    contentDescription = actor.title,
                                    size = if (isTablet) 38.dp else 32.dp,
                                    cornerRadius = 9.dp,
                                    borderColor = if (actor.isBaseline) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                                    fallbackInitial = actor.title,
                                )
                                if (actor.isBaseline) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondary,
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Text(
                                            "基准",
                                            Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                } else {
                                    actor.personalTierBadge?.let { tier ->
                                        Text(
                                            tier,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            Text(
                                actor.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )

                            if (conciseContext.isNotBlank()) {
                                Text(
                                    conciseContext,
                                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = if (attachContextTag) Modifier.testTag("comparison-initial-context") else Modifier,
                                )
                            } else if (!actor.available) {
                                Text(
                                    "已移除/不可用",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                )
                            }
                        }

                        // Separate compact action footer for 详情 & ×
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (isTablet) 6.dp else 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (actor.available) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(role = Role.Button) { onOpenDetail(actor.entryId) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("comparison-actor-detail:${actor.entryId}"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "详情",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) { onRemoveActor(actor.entryId) }
                                    .testTag("comparison-actor-remove:${actor.entryId}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "移除 ${actor.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonStatsTabBody(
    projection: CharacterComparisonProjection,
    draft: CharacterComparisonDraft,
    isTablet: Boolean,
    labelColWidth: Dp,
    actorColWidth: Dp,
    tableHScroll: ScrollState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    highlightedMetricKey: String?,
    onDraftChange: (CharacterComparisonDraft) -> Unit,
    onJumpToMetric: (String) -> Unit,
    onFocusLimit: () -> Unit,
) {
    val actorsById = remember(projection.actors) { projection.actors.associateBy { it.entryId } }
    Column(Modifier.fillMaxSize()) {
        // Compact control bar: metric group tabs + diff-only toggle
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTablet) 12.dp else 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                projection.groupTabs.forEach { tab ->
                    val isSelected = tab.group == projection.activeGroup
                    val shortLabel = when (tab.group) {
                        ComparisonMetricGroup.INITIAL -> if (isTablet) "初始属性" else "初始"
                        ComparisonMetricGroup.PERSONAL_GROWTH -> if (isTablet) "个人成长" else "成长"
                        ComparisonMetricGroup.CAP_MODIFIER -> if (tab.isAvailable) (if (isTablet) "上限修正" else "上限") else "上限·未录"
                    }
                    Surface(
                        onClick = { onDraftChange(draft.copy(activeGroupKey = tab.group.key)) },
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .semantics {
                                selected = isSelected
                                if (!tab.isAvailable) stateDescription = "未收录"
                            }
                            .testTag("comparison-group-tab:${tab.group.key}"),
                        shape = RoundedCornerShape(100.dp),
                        color = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            !tab.isAvailable -> MaterialTheme.colorScheme.surfaceContainerLow
                            else -> MaterialTheme.colorScheme.surface
                        },
                        contentColor = when {
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            !tab.isAvailable -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                !tab.isAvailable -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Box(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                            Text(
                                shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            FilterChip(
                selected = draft.differencesOnly,
                onClick = { onDraftChange(draft.copy(differencesOnly = !draft.differencesOnly)) },
                label = { Text("只看差异", maxLines = 1) },
                modifier = Modifier.heightIn(min = 38.dp).testTag("comparison-differences-only"),
            )
        }

        // Avatar-backed compact overview strip
        ComparisonAvatarOverviewStrip(
            overview = projection.overview,
            actorsById = actorsById,
            horizontalPad = if (isTablet) 12.dp else 8.dp,
            onClearFocus = { onDraftChange(draft.clearFocus(projection.activeGroup)) },
            onJumpToMetric = onJumpToMetric,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("comparison-lazy-list"),
        ) {
            if (projection.activeGroupUnavailableReason != null) {
                item(key = "group-unavailable") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .testTag("comparison-group-unavailable"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "${projection.activeGroup.label}：未收录",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                projection.activeGroupUnavailableReason.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                if (projection.visibleMetricRows.isEmpty()) {
                    item(key = "metric-empty-diff") {
                        Text(
                            if (draft.differencesOnly) "当前分组所有已收录属性完全相同，可关闭“只看差异”查看全部。"
                            else "当前分组暂无可对比属性。",
                            Modifier.fillMaxWidth().padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(
                        items = projection.visibleMetricRows,
                        key = { "metric:${it.encodedKey}" },
                    ) { row ->
                        ComparisonLedgerMetricRow(
                            row = row,
                            isTablet = isTablet,
                            labelColWidth = labelColWidth,
                            actorColWidth = actorColWidth,
                            tableHScroll = tableHScroll,
                            highlighted = highlightedMetricKey == row.encodedKey,
                            onToggleFocus = {
                                val (nextDraft, accepted) = draft.toggleFocus(projection.activeGroup, row.encodedKey)
                                if (accepted) onDraftChange(nextDraft) else onFocusLimit()
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    }
                }

                projection.groupTotalRow?.let { totalRow ->
                    item(key = "group-total:${totalRow.group.key}") {
                        ComparisonLedgerTotalRow(
                            totalRow = totalRow,
                            isTablet = isTablet,
                            labelColWidth = labelColWidth,
                            actorColWidth = actorColWidth,
                            tableHScroll = tableHScroll,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            item(key = "scope-footer") {
                Text(
                    projection.activeGroup.scopeNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isTablet) 12.dp else 8.dp, vertical = 10.dp)
                        .testTag("comparison-group-scope"),
                )
            }
        }
    }
}

@Composable
private fun ComparisonAvatarOverviewStrip(
    overview: ComparisonDifferenceOverview,
    actorsById: Map<String, ComparisonActorHeader>,
    horizontalPad: Dp,
    onClearFocus: () -> Unit,
    onJumpToMetric: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 6.dp)
            .testTag("comparison-overview-card"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (overview.hasExplicitFocus) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "重点关注（${overview.items.size}/3）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = onClearFocus,
                    modifier = Modifier.heightIn(min = 36.dp).testTag("comparison-clear-focus"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text("清除关注", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (overview.items.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                overview.items.forEach { item ->
                    ComparisonAvatarOverviewChip(
                        item = item,
                        actorsById = actorsById,
                        onClick = { onJumpToMetric(item.encodedKey) },
                    )
                }
            }
        } else {
            Text(
                overview.emptyMessage ?: "当前分组无差异项",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("comparison-overview-empty"),
            )
        }
    }
}

@Composable
private fun ComparisonAvatarOverviewChip(
    item: ComparisonOverviewItem,
    actorsById: Map<String, ComparisonActorHeader>,
    onClick: () -> Unit,
) {
    val bg = when (item.status) {
        ComparisonOverviewItemStatus.DIFFERING -> MaterialTheme.colorScheme.surfaceContainerLow
        ComparisonOverviewItemStatus.ALL_EQUAL,
        ComparisonOverviewItemStatus.INCOMPLETE -> MaterialTheme.colorScheme.surfaceContainer
    }
    val border = when (item.status) {
        ComparisonOverviewItemStatus.DIFFERING -> MaterialTheme.colorScheme.outlineVariant
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("comparison-overview-item:${item.encodedKey}"),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            val leaders = item.leaderActorIds.mapNotNull { actorsById[it] }
            when {
                leaders.size == 1 -> {
                    val leader = leaders.first()
                    CharacterAvatarTile(
                        assetPath = leader.imageAsset,
                        assetOrigin = leader.assetOrigin,
                        contentDescription = leader.title,
                        size = 30.dp,
                        cornerRadius = 8.dp,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        fallbackInitial = leader.title,
                    )
                }
                leaders.size >= 2 -> {
                    Box(Modifier.width(38.dp).height(30.dp), contentAlignment = Alignment.CenterStart) {
                        val first = leaders[0]
                        val second = leaders[1]
                        CharacterAvatarTile(
                            assetPath = first.imageAsset,
                            assetOrigin = first.assetOrigin,
                            contentDescription = first.title,
                            size = 24.dp,
                            cornerRadius = 7.dp,
                            borderColor = MaterialTheme.colorScheme.surface,
                            fallbackInitial = first.title,
                        )
                        Box(Modifier.offset(x = 14.dp)) {
                            CharacterAvatarTile(
                                assetPath = second.imageAsset,
                                assetOrigin = second.assetOrigin,
                                contentDescription = second.title,
                                size = 24.dp,
                                cornerRadius = 7.dp,
                                borderColor = MaterialTheme.colorScheme.surface,
                                fallbackInitial = second.title,
                            )
                        }
                    }
                }
                else -> {
                    Surface(
                        Modifier.size(28.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                if (item.status == ComparisonOverviewItemStatus.ALL_EQUAL) "=" else "—",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    item.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                val valueLine = buildString {
                    item.leaderValueText?.let { append(it) }
                    val cleanDelta = item.deltaText?.replace(" 个百分点", "pt")
                    if (!cleanDelta.isNullOrBlank()) {
                        if (isNotEmpty()) append(" ")
                        append(cleanDelta)
                    }
                }.ifBlank { item.summaryText }
                Text(
                    valueLine,
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    fontWeight = FontWeight.SemiBold,
                    color = if (item.status == ComparisonOverviewItemStatus.DIFFERING) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ComparisonLedgerMetricRow(
    row: ComparisonMetricRow,
    isTablet: Boolean,
    labelColWidth: Dp,
    actorColWidth: Dp,
    tableHScroll: ScrollState,
    highlighted: Boolean,
    onToggleFocus: () -> Unit,
) {
    val targetBg = when {
        highlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        row.isAllEqual -> MaterialTheme.colorScheme.surfaceContainerLowest
        else -> MaterialTheme.colorScheme.surface
    }
    val rowBg by animateColorAsState(targetValue = targetBg, label = "ledgerRowBg")
    val rowAlpha = if (row.isAllEqual && !highlighted) 0.68f else 1f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .alpha(rowAlpha)
            .testTag("comparison-metric-row:${row.encodedKey}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Fixed left stat label + star focus button
        Row(
            Modifier
                .width(labelColWidth)
                .padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onToggleFocus)
                    .testTag("comparison-focus:${row.encodedKey}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (row.isFocused) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (row.isFocused) "取消关注${row.label}" else "关注${row.label}",
                    tint = if (row.isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                row.label,
                style = if (isTablet) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelLarge,
                fontWeight = if (row.hasDifference) FontWeight.SemiBold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Synced N-actor cells
        Row(Modifier.weight(1f).horizontalScroll(tableHScroll)) {
            row.cells.forEach { cell ->
                ComparisonLedgerMetricCell(
                    cell = cell,
                    hasDifference = row.hasDifference,
                    hasIncompleteExtrema = row.hasIncompleteExtrema,
                    isTablet = isTablet,
                    width = actorColWidth,
                )
            }
        }
    }
}

@Composable
private fun ComparisonLedgerMetricCell(
    cell: ComparisonMetricCell,
    hasDifference: Boolean,
    hasIncompleteExtrema: Boolean,
    isTablet: Boolean,
    width: Dp,
) {
    val isLeader = (cell.isRowMax || cell.isRowTiedMax) && hasDifference
    val colBg = if (cell.isBaseline) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.16f)
    } else {
        Color.Transparent
    }
    Column(
        Modifier
            .width(width)
            .background(colBg)
            .padding(horizontal = if (isTablet) 8.dp else 5.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (cell.availability != ComparisonValueAvailability.KNOWN) {
            Text(
                cell.rawText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(if (isTablet) 4.dp else 3.dp),
            ) {
                Text(
                    cell.rawText,
                    style = if (isTablet) MaterialTheme.typography.titleSmall.tabularNumbers() else MaterialTheme.typography.labelLarge.tabularNumbers(),
                    fontWeight = if (isLeader || cell.isBaseline) FontWeight.Bold else FontWeight.Medium,
                    color = if (isLeader) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                val shortDelta = cell.formattedDelta?.replace(" 个百分点", "pt")
                if (!shortDelta.isNullOrBlank()) {
                    Text(
                        shortDelta,
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = deltaInkColor(cell.deltaFromBaseline),
                        fontWeight = if (cell.deltaFromBaseline != null && cell.deltaFromBaseline != 0.0) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Normal
                        },
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (isLeader) {
                    val crownLabel = when {
                        cell.isRowTiedMax -> "并列"
                        hasIncompleteExtrema -> "已录最高"
                        else -> "最高"
                    }
                    Text(
                        crownLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            val ratio = cell.relativeRatio ?: 0f
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                if (ratio > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(ratio)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(100.dp))
                            .background(
                                if (isLeader) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComparisonLedgerTotalRow(
    totalRow: ComparisonGroupTotalRow,
    isTablet: Boolean,
    labelColWidth: Dp,
    actorColWidth: Dp,
    tableHScroll: ScrollState,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .testTag("comparison-group-total"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .width(labelColWidth)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                "合计",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (totalRow.group == ComparisonMetricGroup.PERSONAL_GROWTH) "个人" else "基础",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.weight(1f).horizontalScroll(tableHScroll)) {
            totalRow.cells.forEach { cell ->
                ComparisonLedgerMetricCell(
                    cell = cell,
                    hasDifference = totalRow.hasDifference,
                    hasIncompleteExtrema = totalRow.hasIncompleteExtrema,
                    isTablet = isTablet,
                    width = actorColWidth,
                )
            }
        }
    }
}

@Composable
private fun ComparisonTraitsTabBody(
    projection: CharacterComparisonProjection,
    pinnedTraits: ComparisonPinnedTraits,
    isTablet: Boolean,
    labelColWidth: Dp,
    actorColWidth: Dp,
    tableHScroll: ScrollState,
    secondaryExpanded: Boolean,
    onToggleSecondary: () -> Unit,
    onOpenEntry: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("comparison-lazy-list"),
    ) {
        val hasTraits = pinnedTraits.actorTraits.any { it.traits.isNotEmpty() }
        if (hasTraits) {
            item(key = "traits-personal-header") {
                Text(
                    "个人特技与纹章",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(horizontal = if (isTablet) 12.dp else 8.dp, vertical = 8.dp)
                        .semantics { heading() }
                        .testTag("comparison-pinned-traits"),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item(key = "traits-personal-row") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(
                        "固有特性",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .width(labelColWidth)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    )
                    Row(Modifier.weight(1f).horizontalScroll(tableHScroll)) {
                        val traitsByActor = pinnedTraits.actorTraits.associateBy { it.actorId }
                        projection.actors.forEach { actor ->
                            val actorTrait = traitsByActor[actor.entryId]
                            val colBg = if (actor.isBaseline) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.14f)
                            } else Color.Transparent
                            Column(
                                Modifier
                                    .width(actorColWidth)
                                    .background(colBg)
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val items = actorTrait?.traits.orEmpty()
                                if (items.isEmpty()) {
                                    Text("未收录", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    items.forEach { trait ->
                                        ComparisonTraitEntryView(trait, onOpenEntry)
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        if (pinnedTraits.weaponProficiencyRows.isNotEmpty()) {
            item(key = "traits-prof-header") {
                Text(
                    "武器资质与才能绽放",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(horizontal = if (isTablet) 12.dp else 8.dp, vertical = 8.dp)
                        .let { if (!hasTraits) it.testTag("comparison-pinned-traits") else it },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            items(
                items = pinnedTraits.weaponProficiencyRows,
                key = { "prof:${it.trackKey}" },
            ) { profRow ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier
                            .width(labelColWidth)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            painter = painterResource(skillTrackDrawable(profRow.trackKey.ifBlank { profRow.trackLabel })),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            profRow.trackLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(Modifier.weight(1f).horizontalScroll(tableHScroll)) {
                        projection.actors.forEach { actor ->
                            val prof = profRow.byActorId[actor.entryId]
                            val colBg = when {
                                actor.isBaseline -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.14f)
                                else -> Color.Transparent
                            }
                            val text = when {
                                prof == null -> "—"
                                else -> buildString {
                                    if (prof.initialRank != "—" && prof.initialRank.isNotBlank()) {
                                        append(prof.initialRank)
                                    }
                                    val tag = when (prof.proficiency) {
                                        SkillProficiency.STRENGTH -> "↑"
                                        SkillProficiency.WEAKNESS -> "↓"
                                        SkillProficiency.BUDDING -> "★"
                                        SkillProficiency.NEUTRAL -> ""
                                    }
                                    if (tag.isNotEmpty()) {
                                        if (isNotEmpty()) append(" ")
                                        append(tag)
                                    }
                                    prof.buddingSkillName?.let { b ->
                                        append(" $b")
                                    }
                                    if (isEmpty()) append("普通")
                                }
                            }
                            Box(
                                Modifier
                                    .width(actorColWidth)
                                    .background(colBg)
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                val badgeColor = when (prof?.proficiency) {
                                    SkillProficiency.STRENGTH -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    SkillProficiency.BUDDING -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                    else -> Color.Transparent
                                }
                                val textColor = when (prof?.proficiency) {
                                    SkillProficiency.STRENGTH -> MaterialTheme.colorScheme.onPrimaryContainer
                                    SkillProficiency.BUDDING -> MaterialTheme.colorScheme.onSecondaryContainer
                                    SkillProficiency.WEAKNESS -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                    else -> if (prof == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
                                }
                                if (badgeColor != Color.Transparent) {
                                    Surface(color = badgeColor, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text,
                                            Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                            color = textColor,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                } else {
                                    Text(
                                        text,
                                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                        color = textColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            }
        }

        if (projection.actors.any { it.secondaryFacts.isNotEmpty() }) {
            item(key = "secondary-facts") {
                Box(Modifier.padding(horizontal = if (isTablet) 12.dp else 8.dp, vertical = 12.dp)) {
                    CollapsibleEditorialCard(
                        title = "背景与次要资料",
                        subtitle = "加入条件、可用路线与初始武装等参考信息",
                        expanded = secondaryExpanded,
                        onToggle = onToggleSecondary,
                        headerTag = "comparison-secondary-toggle",
                    ) {
                        projection.actors.forEach { actor ->
                            if (actor.secondaryFacts.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        actor.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    actor.secondaryFacts.forEach { (label, value) ->
                                        Text(
                                            "$label：$value",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
}

@Composable
private fun ComparisonTraitEntryView(
    trait: com.fireemblem.companion.content.ComparisonPersonalTrait,
    onOpenEntry: (String) -> Unit,
) {
    val clickable = trait.targetEntryId != null
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (clickable) {
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable { trait.targetEntryId?.let(onOpenEntry) }
                } else Modifier,
            )
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            trait.imageAsset?.let { path ->
                ComparisonAssetIcon(
                    assetPath = path,
                    assetOrigin = trait.assetOrigin,
                    description = "${trait.name}图标",
                    size = 18.dp,
                )
            }
            Text(
                trait.name,
                style = MaterialTheme.typography.labelMedium,
                color = if (clickable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trait.description?.let { desc ->
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ComparisonSkillsTabBody(
    game: CompanionGame,
    actors: List<ComparisonActorHeader>,
    projection: ComparisonSkillProjection,
    draft: CharacterComparisonDraft,
    labelColWidth: Dp,
    actorColWidth: Dp,
    tableHScroll: ScrollState,
    onDraftChange: (CharacterComparisonDraft) -> Unit,
    onOpenEntry: (String) -> Unit,
) {
    val universalLabel = if (game == CompanionGame.ENGAGE) "纹章士" else "通用"
    val diffOnly = !draft.showSharedSkills

    // Combine tracks into unified filtered list per mode (diffOnly or all)
    val trackBuckets = remember(projection, diffOnly) {
        val diffByKey = projection.differenceGroups.associateBy { it.trackKey }
        val sharedByKey = projection.sharedIdenticalGroups.associateBy { it.trackKey }
        val orderedKeys = linkedSetOf<String>()
        projection.differenceGroups.forEach { orderedKeys += it.trackKey }
        if (!diffOnly) {
            projection.sharedIdenticalGroups.forEach { orderedKeys += it.trackKey }
        }
        orderedKeys.mapNotNull { key ->
            val diffRows = diffByKey[key]?.rows.orEmpty()
            val sharedRows = if (!diffOnly) sharedByKey[key]?.rows.orEmpty() else emptyList()
            val combined = diffRows + sharedRows
            if (combined.isEmpty()) null
            else {
                val label = diffByKey[key]?.trackLabel ?: sharedByKey[key]?.trackLabel ?: key
                ComparisonSkillTrackGroup(key, label, combined)
            }
        }
    }

    val totalCount = remember(trackBuckets) { trackBuckets.sumOf { it.rows.size } }
    val resolvedTrackKey = remember(trackBuckets, draft.selectedSkillTrackKey, draft.skillQuery, totalCount) {
        when {
            draft.skillQuery.isNotBlank() -> TRACK_FILTER_ALL
            draft.selectedSkillTrackKey == TRACK_FILTER_ALL -> TRACK_FILTER_ALL
            draft.selectedSkillTrackKey != null && trackBuckets.any { it.trackKey == draft.selectedSkillTrackKey } ->
                draft.selectedSkillTrackKey
            trackBuckets.size > 1 && totalCount > 24 -> trackBuckets.first().trackKey
            else -> TRACK_FILTER_ALL
        }
    }
    val visibleGroups = remember(trackBuckets, resolvedTrackKey) {
        if (resolvedTrackKey == TRACK_FILTER_ALL) trackBuckets
        else trackBuckets.filter { it.trackKey == resolvedTrackKey }
    }

    Column(
        Modifier
            .fillMaxSize()
            .testTag("comparison-skills-section"),
    ) {
        if (projection.hasIncompleteCoverage) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("comparison-skill-incomplete-notice"),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    "注意：${projection.incompleteActorNames.joinToString("、")} 暂未收录可学技能资料，不做“独有”判断。",
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }

        // Compact search + filter toggles
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (projection.totalRecordedCount > 0) {
                OutlinedTextField(
                    value = draft.skillQuery,
                    onValueChange = { onDraftChange(draft.copy(skillQuery = it)) },
                    modifier = Modifier.fillMaxWidth().testTag("comparison-skill-search"),
                    placeholder = { Text("搜索技能名称或条件…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (draft.skillQuery.isNotEmpty()) {
                            TextButton(onClick = { onDraftChange(draft.copy(skillQuery = "")) }) { Text("清空") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = diffOnly,
                    onClick = { onDraftChange(draft.copy(showSharedSkills = !draft.showSharedSkills)) },
                    label = { Text("只看差异", maxLines = 1) },
                    modifier = Modifier.heightIn(min = 38.dp).testTag("comparison-skill-diff-only"),
                )
                if (projection.hasUniversalSkills || draft.hideUniversalSkills) {
                    FilterChip(
                        selected = draft.hideUniversalSkills,
                        onClick = { onDraftChange(draft.copy(hideUniversalSkills = !draft.hideUniversalSkills)) },
                        label = { Text("隐藏$universalLabel", maxLines = 1) },
                        modifier = Modifier.heightIn(min = 38.dp).testTag("comparison-hide-universal"),
                    )
                }
                if (trackBuckets.size > 1 && draft.skillQuery.isBlank()) {
                    trackBuckets.forEach { bucket ->
                        val active = resolvedTrackKey == bucket.trackKey
                        Surface(
                            onClick = { onDraftChange(draft.copy(selectedSkillTrackKey = bucket.trackKey)) },
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .semantics { selected = active }
                                .testTag("comparison-skill-track:${bucket.trackKey}"),
                            shape = RoundedCornerShape(100.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Box(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    "${bucket.trackLabel} ${bucket.rows.size}",
                                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    val allActive = resolvedTrackKey == TRACK_FILTER_ALL
                    Surface(
                        onClick = { onDraftChange(draft.copy(selectedSkillTrackKey = TRACK_FILTER_ALL)) },
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .semantics { selected = allActive }
                            .testTag("comparison-skill-track:$TRACK_FILTER_ALL"),
                        shape = RoundedCornerShape(100.dp),
                        color = if (allActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        contentColor = if (allActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            1.dp,
                            if (allActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Box(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "全部 $totalCount",
                                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (visibleGroups.isEmpty()) {
            Text(
                when {
                    projection.totalRecordedCount == 0 -> "当前对比角色均暂未收录可学技能列表。"
                    draft.skillQuery.isNotBlank() -> "没有匹配“${draft.skillQuery}”的可学技能。"
                    diffOnly -> "当前筛选下可学技能完全相同，可关闭“只看差异”查看共有技能。"
                    else -> "暂无可显示的可学技能。"
                },
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("comparison-lazy-list"),
            ) {
                visibleGroups.forEach { group ->
                    if (visibleGroups.size > 1) {
                        item(key = "skill-group-header:${group.trackKey}") {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    painter = painterResource(skillTrackDrawable(group.trackKey.ifBlank { group.trackLabel })),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    "${group.trackLabel}（${group.rows.size}）",
                                    style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    items(
                        items = group.rows,
                        key = { "skill-matrix:${group.trackKey}:${it.identityKey}" },
                    ) { row ->
                        ComparisonSkillMatrixRow(
                            row = row,
                            actors = actors,
                            actorCoverage = projection.actorSkillCoverage,
                            labelColWidth = labelColWidth,
                            actorColWidth = actorColWidth,
                            tableHScroll = tableHScroll,
                            onOpenEntry = onOpenEntry,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonSkillMatrixRow(
    row: ComparisonSkillRow,
    actors: List<ComparisonActorHeader>,
    actorCoverage: Map<String, ComparisonSkillCoverage>,
    labelColWidth: Dp,
    actorColWidth: Dp,
    tableHScroll: ScrollState,
    onOpenEntry: (String) -> Unit,
) {
    val clickable = row.exactTargetId != null
    val ownershipByActor = remember(row.ownerships) { row.ownerships.associateBy { it.actorId } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("comparison-skill-row:${row.identityKey}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Fixed left skill name & icon (tappable to open skill detail)
        Row(
            Modifier
                .width(labelColWidth)
                .heightIn(min = 46.dp)
                .then(
                    if (clickable) {
                        Modifier.clickable { row.exactTargetId?.let(onOpenEntry) }
                    } else Modifier,
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val skillIcon = row.imageAsset
            if (skillIcon != null) {
                ComparisonAssetIcon(
                    assetPath = skillIcon,
                    assetOrigin = row.assetOrigin,
                    description = "${row.name}图标",
                    size = 20.dp,
                )
            } else {
                Icon(
                    painter = painterResource(skillTrackDrawable(row.trackKey.ifBlank { row.trackLabel })),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                row.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (row.membership != ComparisonSkillMembership.ALL_SAME_REQUIREMENT) FontWeight.SemiBold else FontWeight.Normal,
                color = if (clickable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Aligned N-actor ownership matrix cells
        Row(Modifier.weight(1f).horizontalScroll(tableHScroll)) {
            actors.forEach { actor ->
                val own = ownershipByActor[actor.entryId]
                val coverage = actorCoverage[actor.entryId] ?: ComparisonSkillCoverage.RECORDED
                val colBg = if (actor.isBaseline) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.14f)
                } else Color.Transparent

                Box(
                    Modifier
                        .width(actorColWidth)
                        .heightIn(min = 46.dp)
                        .background(colBg)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        own != null -> {
                            val cellLabel = buildList {
                                if (own.requirement.isNotBlank()) add(own.requirement)
                                own.range?.takeIf { it.isNotBlank() }?.let { add("射程$it") }
                            }.joinToString("·").ifBlank { "✓" }

                            val highlightBg = when (row.membership) {
                                ComparisonSkillMembership.UNIQUE_TO_ONE,
                                ComparisonSkillMembership.ALL_DIFFERING_REQUIREMENTS ->
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                ComparisonSkillMembership.SUBSET_SHARED ->
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            }
                            val textColor = when (row.membership) {
                                ComparisonSkillMembership.UNIQUE_TO_ONE,
                                ComparisonSkillMembership.ALL_DIFFERING_REQUIREMENTS ->
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                ComparisonSkillMembership.SUBSET_SHARED ->
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                color = highlightBg,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    cellLabel,
                                    Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                    color = textColor,
                                    fontWeight = if (row.membership != ComparisonSkillMembership.ALL_SAME_REQUIREMENT) FontWeight.SemiBold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        coverage == ComparisonSkillCoverage.UNKNOWN -> {
                            Text(
                                "未录",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        else -> {
                            Text(
                                "—",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun deltaInkColor(delta: Double?): Color = when {
    delta == null -> MaterialTheme.colorScheme.onSurfaceVariant
    delta > 0 -> MaterialTheme.colorScheme.primary
    delta < 0 -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun ComparisonAssetIcon(
    assetPath: String,
    assetOrigin: ComparisonAssetOrigin,
    description: String,
    size: Dp,
) {
    when (assetOrigin) {
        ComparisonAssetOrigin.WIKI_RELATIVE -> {
            WikiImage(path = assetPath, description = description, modifier = Modifier.size(size), crop = false)
        }
        ComparisonAssetOrigin.FULL_ASSET_PATH -> {
            GamePackAssetImage(assetPath = assetPath, contentDescription = description, modifier = Modifier.size(size))
        }
    }
}

@Composable
internal fun CharacterComparisonPickerDialog(
    game: CompanionGame,
    selectedIds: List<String>,
    wikiRepository: WikiRepository?,
    gamePackRepository: GamePackRepository?,
    onDismiss: () -> Unit,
    onToggleCandidate: (String) -> Unit,
) {
    val hostDensity = LocalDensity.current
    var query by rememberSaveable(game.id) { mutableStateOf("") }
    var pageOffset by rememberSaveable(game.id, query) { mutableIntStateOf(0) }
    val pageSize = 30
    val rev = wikiRepository?.catalog?.sourceRevision ?: gamePackRepository?.catalog?.contentVersion.orEmpty()

    val pageState by produceState<ComparisonPickerPage?>(null, game.id, query, pageOffset, rev, wikiRepository, gamePackRepository) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                loadComparisonPickerPage(
                    game = game,
                    wikiRepository = wikiRepository,
                    gamePackRepository = gamePackRepository,
                    query = query,
                    offset = pageOffset,
                    limit = pageSize,
                )
            }.getOrNull()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalDensity provides hostDensity) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 600.dp)
                    .heightIn(max = 640.dp)
                    .testTag("comparison-picker-dialog"),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "选择对比角色（已选 ${selectedIds.size} 人）",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                "仅支持同一作品（《${game.shortTitle}》）角色，可连续多选",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = "关闭选人器")
                        }
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            pageOffset = 0
                        },
                        modifier = Modifier.fillMaxWidth().testTag("comparison-picker-search"),
                        placeholder = { Text("搜索角色名称…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                TextButton(onClick = { query = ""; pageOffset = 0 }) { Text("清空") }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )

                    val page = pageState
                    if (page == null) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (page.items.isEmpty()) {
                        Text(
                            "没有找到匹配的《${game.shortTitle}》角色。",
                            Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(page.items, key = { it.entryId }) { item ->
                                val alreadyAdded = item.entryId in selectedIds
                                Surface(
                                    onClick = { onToggleCandidate(item.entryId) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("comparison-picker-item:${item.entryId}"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (alreadyAdded) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (alreadyAdded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        CharacterAvatarTile(
                                            assetPath = item.imageAsset,
                                            assetOrigin = item.assetOrigin,
                                            contentDescription = item.title,
                                            tier = AvatarSizeTier.PICKER,
                                            fallbackInitial = item.title,
                                        )
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                item.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            if (item.subtitle.isNotBlank()) {
                                                Text(
                                                    item.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (alreadyAdded) {
                                            EditorialBadge(
                                                text = "已加入",
                                                containerColor = MaterialTheme.colorScheme.secondary,
                                                contentColor = MaterialTheme.colorScheme.onSecondary,
                                            )
                                        } else {
                                            Text(
                                                "加入",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (page.hasPrevious || page.hasNext) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = { pageOffset = (pageOffset - pageSize).coerceAtLeast(0) },
                                        enabled = page.hasPrevious,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("上一页")
                                    }
                                    Text(
                                        "${page.totalMatches} 人",
                                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    TextButton(
                                        onClick = { pageOffset += pageSize },
                                        enabled = page.hasNext,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("下一页")
                                    }
                                }
                            } else {
                                Text(
                                    "共 ${page.totalMatches} 名角色",
                                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("comparison-picker-done"),
                            ) {
                                Text("完成")
                            }
                        }
                    }
                }
            }
        }
    }
}
