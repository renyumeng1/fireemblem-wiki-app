package com.fireemblem.companion.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MilitaryTech
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fireemblem.companion.content.ActorPresentation
import com.fireemblem.companion.content.ActorRef
import com.fireemblem.companion.content.CharacterDetailLayoutEngine
import com.fireemblem.companion.content.CharacterReactionQuote
import com.fireemblem.companion.content.CompanionGame
import com.fireemblem.companion.content.DialogueMode
import com.fireemblem.companion.content.ComparisonSelectionEvent
import com.fireemblem.companion.content.GamePackRelation
import com.fireemblem.companion.content.GamePackAdviceQuestion
import com.fireemblem.companion.content.GamePackCategory
import com.fireemblem.companion.content.GamePackCharacterWikiData
import com.fireemblem.companion.content.GamePackDetailField
import com.fireemblem.companion.content.GamePackDetailSection
import com.fireemblem.companion.content.GamePackEntryDetail
import com.fireemblem.companion.content.GamePackEntrySummary
import com.fireemblem.companion.content.GamePackFilterOption
import com.fireemblem.companion.content.GamePackLectureQuestion
import com.fireemblem.companion.content.GamePackLostItem
import com.fireemblem.companion.content.GamePackPage
import com.fireemblem.companion.content.GamePackPageRequest
import com.fireemblem.companion.content.GamePackPreferenceItem
import com.fireemblem.companion.content.GamePackRepository
import com.fireemblem.companion.content.GamePackSocialPartner
import com.fireemblem.companion.content.GamePackTeaPartyGuide
import com.fireemblem.companion.content.GameStatBenchmarks
import com.fireemblem.companion.content.StatMetricKind
import com.fireemblem.companion.content.StatRatingTier
import com.fireemblem.companion.content.SupportRankConversation
import com.fireemblem.companion.content.parseStatNumeric
import com.fireemblem.companion.ui.theme.tabularNumbers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal sealed interface GamePackLibraryState {
    data object Idle : GamePackLibraryState
    data object Loading : GamePackLibraryState
    data class Ready(val gameId: String, val repository: GamePackRepository) : GamePackLibraryState
    data class Failed(val message: String) : GamePackLibraryState
}

@Composable
internal fun GamePackHomeScreen(
    game: CompanionGame,
    onSelectGame: (CompanionGame) -> Unit,
    packState: GamePackLibraryState,
    query: String,
    onQueryChange: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenAtlas: () -> Unit,
    onOpenGuides: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onSearch: (String) -> Unit,
    onOpenEntry: ((String) -> Unit)? = null,
    onOpenAgent: (() -> Unit)? = null,
    topBanner: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val packRepo = (packState as? GamePackLibraryState.Ready)?.repository
    Column(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Spacer(Modifier.height(6.dp)) }
            item { GameSwitcherBar(activeGame = game, onSelectGame = onSelectGame) }
            if (topBanner != null) {
                item { topBanner() }
            }
            item { GamePackHero(game = game, packState = packState, onOpenAtlas = onOpenAtlas) }
            item {
                FuzzySearchBox(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = "模糊搜${game.shortTitle}角色、职业、特技、关卡…",
                    suggestionsProvider = { q -> packRepo?.suggest(q, limit = 7).orEmpty() },
                    onSelectSuggestion = { item ->
                        if (onOpenEntry != null) {
                            onQueryChange("")
                            onOpenEntry(item.id)
                        } else {
                            onSearch(item.title)
                        }
                    },
                    onSubmitSearch = { q -> onSearch(q) },
                    modifier = Modifier.fillMaxWidth(),
                    fieldTestTag = "game-pack-search",
                    suggestionKey = packRepo?.catalog?.gameId,
                    shapeRadiusDp = 18,
                )
            }
            if (onOpenAgent != null) {
                item {
                    EditorialCard(
                        onClick = onOpenAgent,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth().testTag("game-pack-home-agent"),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("战策参谋", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "跨作检索${game.shortTitle}及系列图鉴，并支持乱数转职与跳过规划",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text("进入 ›", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            when (packState) {
                GamePackLibraryState.Idle, GamePackLibraryState.Loading -> item { LoadingPackage() }
                is GamePackLibraryState.Failed -> item { FailedPackage(packState.message, onRetry) }
                is GamePackLibraryState.Ready -> {
                    val catalog = packState.repository.catalog
                    item {
                        EditorialSectionHeader(
                            title = "${game.shortTitle} 专题入口",
                            subtitle = "SQLite 只读索引资料 · 支持按学级/地区与分类快速查阅",
                            actionLabel = "攻略分类",
                            onAction = onOpenGuides,
                        )
                    }
                    item {
                        val featuredIds = featuredCategoryIdsFor(game)
                        val featured = featuredIds.mapNotNull { id ->
                            catalog.categories.firstOrNull { it.id == id }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            featured.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    pair.forEach { cat ->
                                        GamePackCategoryTile(cat, Modifier.weight(1f)) { onOpenCategory(cat.id) }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    item {
                        EditorialSectionHeader(
                            title = "全部分类目录",
                            subtitle = "共 ${catalog.categories.size} 类",
                            actionLabel = "全部",
                            onAction = onOpenAtlas,
                        )
                    }
                    items(catalog.categories.chunked(2), key = { it.first().id }) { rowCats ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowCats.forEach { cat ->
                                GamePackCategoryTile(cat, Modifier.weight(1f), tagPrefix = "game-pack-all-cat") { onOpenCategory(cat.id) }
                            }
                            if (rowCats.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun GamePackHero(
    game: CompanionGame,
    packState: GamePackLibraryState,
    onOpenAtlas: () -> Unit,
) {
    val summaryText = when (packState) {
        GamePackLibraryState.Idle, GamePackLibraryState.Loading -> "正在验证本地 SQLite 索引库…"
        is GamePackLibraryState.Failed -> "离线资料包暂不可用"
        is GamePackLibraryState.Ready -> {
            val cats = packState.repository.catalog.categories
            "${cats.size} 类索引 · ${cats.sumOf(GamePackCategory::recordCount)} 条资料"
        }
    }
    Surface(
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth().testTag("game-pack-hero:${game.id}"),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "FIRE EMBLEM · 离线索引库",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )
                Text(game.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    game.tagline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                )
                Text(
                    summaryText,
                    style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )
                Button(
                    onClick = onOpenAtlas,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("浏览${game.shortTitle}图鉴") }
            }
            Surface(
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    GameEmblemIcon(game = game, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}

@Composable
internal fun GamePackCatalogScreen(
    game: CompanionGame,
    repository: GamePackRepository,
    query: String,
    selectedCategoryId: String?,
    selectedEntryId: String?,
    onQueryChange: (String) -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenEntry: (String) -> Unit,
    onBackToCategories: () -> Unit,
    onCloseEntry: () -> Unit,
    categoryBackLabel: String = "全部分类",
    externalComparisonState: CharacterComparisonDraft? = null,
    onComparisonStateChange: ((CharacterComparisonDraft) -> Unit)? = null,
) {
    var history by rememberSaveable(game.id, selectedCategoryId, query) { mutableStateOf(arrayListOf<String>()) }
    var filterByCategory by rememberSaveable(game.id) { mutableStateOf(mapOf<String, String>()) }
    var pageByCategory by rememberSaveable(game.id) { mutableStateOf(mapOf<String, Int>()) }
    var localComparisonDraft by rememberSaveable(game.id, stateSaver = characterComparisonDraftSaver) {
        mutableStateOf(CharacterComparisonDraft())
    }
    val charComparisonDraft = externalComparisonState ?: localComparisonDraft
    val updateCharComparison: (CharacterComparisonDraft) -> Unit = { next ->
        if (onComparisonStateChange != null) onComparisonStateChange(next)
        else localComparisonDraft = next
    }
    var comparisonMessage by remember(game.id) { mutableStateOf<String?>(null) }
    var comparisonDetailStack by rememberSaveable(game.id) { mutableStateOf(arrayListOf<String>()) }
    val catKey = selectedCategoryId ?: "_search_"
    val selectedFilterGroup = filterByCategory[catKey]
    val pageIndex = pageByCategory[catKey] ?: 0
    val detailStates = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val openFromList: (String) -> Unit = { id ->
        history = arrayListOf()
        onOpenEntry(id)
    }
    val openLinked: (String) -> Unit = { id ->
        if (id != selectedEntryId) {
            selectedEntryId?.let { history = ArrayList(history + it) }
            onOpenEntry(id)
        }
    }
    val closeEntry: () -> Unit = {
        if (history.isEmpty()) {
            onCloseEntry()
        } else {
            val previous = history.last()
            history = ArrayList(history.dropLast(1))
            onOpenEntry(previous)
        }
    }
    val addComparison: (String) -> Unit = { id ->
        val selection = charComparisonDraft.toSelection(game.id)
        val mutation = selection.add(game.id, id)
        when (mutation.event) {
            ComparisonSelectionEvent.ALREADY_SELECTED -> {
                comparisonMessage = "该角色已在对比名单中，可直接查看对比或继续添加其他角色。"
            }
            ComparisonSelectionEvent.ADDED -> {
                comparisonMessage = null
                updateCharComparison(
                    charComparisonDraft.withSelection(
                        selection = mutation.selection,
                        open = mutation.selection.orderedIds.size >= 2,
                    ),
                )
            }
            else -> Unit
        }
    }
    val openCharacterComparison: () -> Unit = {
        comparisonDetailStack = arrayListOf()
        updateCharComparison(charComparisonDraft.copy(isOpen = true))
    }
    val activeCategory = repository.catalog.categories.firstOrNull { it.id == selectedCategoryId }

    if (charComparisonDraft.isOpen) {
        if (comparisonDetailStack.isNotEmpty()) {
            val currentDetailId = comparisonDetailStack.last()
            BackHandler {
                comparisonDetailStack = ArrayList(comparisonDetailStack.dropLast(1))
            }
            detailStates.SaveableStateProvider("cmp:$currentDetailId") {
                GamePackDetailLoaderPane(
                    game = game,
                    repository = repository,
                    entryId = currentDetailId,
                    onOpenEntry = { nextId ->
                        if (nextId != currentDetailId) {
                            comparisonDetailStack = ArrayList(comparisonDetailStack + nextId)
                        }
                    },
                    onCloseEntry = { comparisonDetailStack = ArrayList(comparisonDetailStack.dropLast(1)) },
                    backLabel = if (comparisonDetailStack.size > 1) "返回上一级" else "返回角色对比",
                    onCompare = addComparison,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            CharacterComparisonScreen(
                game = game,
                draft = charComparisonDraft,
                onDraftChange = updateCharComparison,
                onClose = { updateCharComparison(charComparisonDraft.copy(isOpen = false)) },
                onOpenEntry = { targetId -> comparisonDetailStack = arrayListOf(targetId) },
                gamePackRepository = repository,
            )
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            CharacterComparisonSelectionBar(
                game = game,
                draft = charComparisonDraft,
                gamePackRepository = repository,
                onOpenComparison = openCharacterComparison,
                onClear = {
                    val cleared = charComparisonDraft.toSelection(game.id).clear().selection
                    updateCharComparison(charComparisonDraft.withSelection(cleared, open = false))
                },
            )
            comparisonMessage?.let { text ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    TextButton(onClick = { comparisonMessage = null }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(text, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                val wide = maxWidth >= 720.dp
                val leftWeight = if (wide && selectedEntryId == null) 0.6f else 0.44f
                val detailBackLabel = when {
                    history.isNotEmpty() -> "返回上一级"
                    wide -> "关闭详情"
                    activeCategory != null -> "返回${activeCategory.title}"
                    else -> "返回列表"
                }
                if (wide && selectedEntryId != null) {
                    BackHandler(onBack = closeEntry)
                }
                Row(Modifier.fillMaxSize()) {
                    GamePackCatalogListPane(
                        game = game,
                        repository = repository,
                        query = query,
                        selectedCategoryId = selectedCategoryId,
                        selectedEntryId = if (wide) null else selectedEntryId,
                        selectedFilterGroup = selectedFilterGroup,
                        pageIndex = pageIndex,
                        onSelectFilterGroup = { next ->
                            filterByCategory = if (next == null) {
                                filterByCategory - catKey
                            } else {
                                filterByCategory + (catKey to next)
                            }
                            pageByCategory = pageByCategory + (catKey to 0)
                        },
                        onPageChange = { nextPage ->
                            pageByCategory = pageByCategory + (catKey to nextPage.coerceAtLeast(0))
                        },
                        onQueryChange = {
                            history = arrayListOf()
                            pageByCategory = pageByCategory + (catKey to 0)
                            onQueryChange(it)
                        },
                        onOpenCategory = { history = arrayListOf(); onOpenCategory(it) },
                        onOpenEntryFromList = openFromList,
                        onOpenLinkedEntry = openLinked,
                        onBackToCategories = { history = arrayListOf(); onBackToCategories() },
                        onCloseEntry = closeEntry,
                        categoryBackLabel = categoryBackLabel,
                        detailBackLabel = detailBackLabel,
                        detailStates = detailStates,
                        onCompare = addComparison,
                        onOpenCharacterComparison = openCharacterComparison,
                        modifier = Modifier.weight(if (wide) leftWeight else 1f),
                    )
                    if (wide) {
                        Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        if (selectedEntryId == null) {
                            Column(
                                Modifier.weight(1f - leftWeight).fillMaxHeight().padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                EditorialCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("${game.shortTitle} 百科详情区", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                                        Text("点击左侧任一角色、职业或装备条目，查看分档属性面板、可学技能矩阵与支援/好感资料。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        } else {
                            detailStates.SaveableStateProvider(selectedEntryId) {
                                GamePackDetailLoaderPane(
                                    game = game,
                                    repository = repository,
                                    entryId = selectedEntryId,
                                    onOpenEntry = openLinked,
                                    onCloseEntry = closeEntry,
                                    backLabel = detailBackLabel,
                                    onCompare = addComparison,
                                    modifier = Modifier.weight(1f - leftWeight),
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
private fun GamePackCatalogListPane(
    game: CompanionGame,
    repository: GamePackRepository,
    query: String,
    selectedCategoryId: String?,
    selectedEntryId: String?,
    selectedFilterGroup: String?,
    pageIndex: Int,
    onSelectFilterGroup: (String?) -> Unit,
    onPageChange: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenEntryFromList: (String) -> Unit,
    onOpenLinkedEntry: (String) -> Unit,
    onBackToCategories: () -> Unit,
    onCloseEntry: () -> Unit,
    categoryBackLabel: String,
    detailBackLabel: String,
    detailStates: androidx.compose.runtime.saveable.SaveableStateHolder,
    onCompare: ((String) -> Unit)? = null,
    onOpenCharacterComparison: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val filterOptions by produceState<List<GamePackFilterOption>>(emptyList(), repository, selectedCategoryId) {
        value = if (selectedCategoryId == null) emptyList() else withContext(Dispatchers.IO) {
            runCatching { repository.filterOptions(selectedCategoryId) }.getOrDefault(emptyList())
        }
    }
    val activeGroup = selectedFilterGroup?.takeIf { g -> filterOptions.any { it.value == g } }

    val request = remember(selectedCategoryId, activeGroup, query, pageIndex) {
        GamePackPageRequest(
            categoryId = selectedCategoryId,
            query = query,
            filterGroup = activeGroup,
            offset = pageIndex * GamePackPageRequest.PAGE_SIZE,
        )
    }
    val showList = selectedCategoryId != null || query.isNotBlank()
    val pageState by produceState<GamePackPage?>(null, repository, request, showList) {
        value = if (!showList) null else withContext(Dispatchers.IO) {
            runCatching { repository.page(request) }.getOrNull()
        }
    }
    val listState = rememberReadingListState(
        key = "gamepack:${game.id}:${selectedCategoryId ?: "_all_"}:${activeGroup ?: "_all_"}:$query:$pageIndex",
        ready = pageState != null,
    )

    if (selectedEntryId != null) {
        BackHandler(onBack = onCloseEntry)
        detailStates.SaveableStateProvider(selectedEntryId) {
            GamePackDetailLoaderPane(
                game = game,
                repository = repository,
                entryId = selectedEntryId,
                onOpenEntry = onOpenLinkedEntry,
                onCloseEntry = onCloseEntry,
                backLabel = detailBackLabel,
                onCompare = onCompare,
                modifier = modifier,
            )
        }
        return
    }
    if (selectedCategoryId != null) {
        BackHandler(onBack = onBackToCategories)
    }

    val activeCategory = repository.catalog.categories.firstOrNull { it.id == selectedCategoryId }

    Column(
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (activeCategory != null) {
                OutlinedButton(onClick = onBackToCategories, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                    Text(categoryBackLabel)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    activeCategory?.title ?: "${game.shortTitle} 图鉴",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                activeCategory?.let {
                    Text("${it.recordCount} 条记录", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (selectedCategoryId == "characters" && onOpenCharacterComparison != null) {
                OutlinedButton(
                    onClick = onOpenCharacterComparison,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("catalog-open-character-comparison"),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("角色对比", maxLines = 1)
                }
            }
        }
        FuzzySearchBox(
            query = query,
            onQueryChange = { onPageChange(0); onQueryChange(it) },
            placeholder = "模糊搜角色、技能、职业、中文或英文原名…",
            suggestionsProvider = { q -> repository.suggest(q, categoryId = selectedCategoryId, limit = 7) },
            onSelectSuggestion = { item -> onOpenEntryFromList(item.id) },
            modifier = Modifier.fillMaxWidth(),
            fieldTestTag = "game-pack-catalog-search",
            suggestionKey = "${game.id}:$selectedCategoryId",
            shapeRadiusDp = 16,
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (filterOptions.isNotEmpty() && selectedCategoryId != null) {
                item(key = "filter-bar:$selectedCategoryId") {
                    GamePackFilterBar(
                        game = game,
                        categoryId = selectedCategoryId,
                        options = filterOptions,
                        totalCount = activeCategory?.recordCount ?: filterOptions.sumOf { it.count },
                        selectedGroup = activeGroup,
                        onSelectGroup = { next -> onSelectFilterGroup(next) },
                    )
                }
            }
            if (selectedCategoryId == "community-skill-ratings") {
                item(key = "community-notice") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Text(
                            "社区评级说明：本分类数据整理自民间攻略表格的主观实用度评级，仅供构建思路参考，不代表官方设定或唯一标准。",
                            Modifier.fillMaxWidth().padding(14.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            if (!showList) {
                items(repository.catalog.categories, key = { "cat:${it.id}" }) { cat ->
                    GamePackCategoryTile(cat, Modifier.fillMaxWidth()) { onOpenCategory(cat.id) }
                }
            } else {
                val page = pageState
                if (page == null) {
                    item(key = "loading") { LoadingPackage() }
                } else if (page.totalMatches == 0) {
                    item(key = "empty") {
                        EditorialCard {
                            Text(
                                "没有找到匹配条目，试试清空搜索或切换筛选条件。",
                                Modifier.fillMaxWidth().padding(18.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    item(key = "page-top") {
                        GamePackPageBar(
                            page = page,
                            onPrev = { onPageChange((pageIndex - 1).coerceAtLeast(0)) },
                            onNext = { if (page.hasNext) onPageChange(pageIndex + 1) },
                        )
                    }
                    items(page.entries, key = { "entry:${it.id}" }) { entry ->
                        GamePackEntryRowCard(game = game, entry = entry) { onOpenEntryFromList(entry.id) }
                    }
                    item(key = "page-bottom") {
                        GamePackPageBar(
                            page = page,
                            onPrev = { onPageChange((pageIndex - 1).coerceAtLeast(0)) },
                            onNext = { if (page.hasNext) onPageChange(pageIndex + 1) },
                        )
                    }
                }
            }
            item(key = "bottom-spacer") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun GamePackFilterBar(
    game: CompanionGame,
    categoryId: String,
    options: List<GamePackFilterOption>,
    totalCount: Int,
    selectedGroup: String?,
    onSelectGroup: (String?) -> Unit,
) {
    val isCharacterGroup = categoryId == "characters"
    val heading = when {
        categoryId == "characters" && game == CompanionGame.THREE_HOUSES -> "按学级 / 势力筛选"
        categoryId == "characters" && game == CompanionGame.ENGAGE -> "按地区 / 国家筛选"
        categoryId == "emblems" -> "按纹章士来源筛选"
        categoryId == "bond-rings" -> "按品级、特技或所属纹章士筛选"
        categoryId == "classes" -> "按职业阶位筛选"
        categoryId == "skills" -> "按技能类型筛选"
        categoryId == "equipment" || categoryId == "weapons" -> "按武器 / 魔法分类筛选"
        categoryId == "well-drops" -> "按产出物品类型筛选"
        categoryId == "paralogues" -> "按外传类型筛选"
        categoryId == "chapters" || categoryId == "battles" -> "按路线 / 篇章筛选"
        categoryId == "meals" -> "按主厨与前缀分类筛选"
        categoryId == "achievements" -> "按成就分类筛选"
        categoryId == "social" -> "按活动类型筛选"
        else -> "按分类筛选"
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(heading, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("game-pack-filter-bar:$categoryId"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val allSelected = selectedGroup == null
            Surface(
                onClick = { onSelectGroup(null) },
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .semantics { selected = allSelected }
                    .testTag("game-pack-filter:all"),
                shape = RoundedCornerShape(14.dp),
                color = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                contentColor = if (allSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(
                    1.dp,
                    if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isCharacterGroup) {
                        GameEmblemIcon(
                            game = game,
                            modifier = Modifier.size(18.dp),
                            tint = if (allSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text("全部 · $totalCount", style = MaterialTheme.typography.labelLarge.tabularNumbers())
                }
            }
            options.forEach { opt ->
                val isSelected = selectedGroup == opt.value
                val visual = if (isCharacterGroup) factionVisualFor(game.id, opt.label) else null
                val containerColor = when {
                    isSelected && visual != null -> visual.accent
                    isSelected -> MaterialTheme.colorScheme.primary
                    visual != null -> visual.container
                    else -> MaterialTheme.colorScheme.surface
                }
                val contentColor = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    visual != null -> visual.content
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val borderColor = when {
                    isSelected && visual != null -> visual.accent
                    isSelected -> MaterialTheme.colorScheme.primary
                    visual != null -> visual.accent.copy(alpha = 0.35f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                Surface(
                    onClick = { onSelectGroup(if (isSelected) null else opt.value) },
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .semantics { selected = isSelected }
                        .testTag("game-pack-filter:${opt.value}"),
                    shape = RoundedCornerShape(14.dp),
                    color = containerColor,
                    contentColor = contentColor,
                    border = BorderStroke(1.dp, borderColor),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        visual?.let { v ->
                            Icon(
                                painter = painterResource(v.iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else v.accent,
                            )
                        }
                        Text(
                            "${opt.label} · ${opt.count}",
                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GamePackDetailLoaderPane(
    game: CompanionGame,
    repository: GamePackRepository,
    entryId: String,
    onOpenEntry: (String) -> Unit,
    onCloseEntry: () -> Unit,
    backLabel: String,
    onCompare: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val detail by produceState<GamePackEntryDetail?>(null, repository, entryId) {
        value = withContext(Dispatchers.IO) {
            runCatching { repository.entry(entryId) }.getOrNull()
        }
    }
    val current = detail
    if (current != null && current.summary.categoryId == "characters" && current.characterWiki != null) {
        GamePackCharacterWikiHub(
            game = game,
            repository = repository,
            detail = current,
            wiki = current.characterWiki!!,
            benchmarks = repository.statBenchmarks,
            onOpenEntry = onOpenEntry,
            onCloseEntry = onCloseEntry,
            backLabel = backLabel,
            onCompare = onCompare?.let { cmp -> { cmp(current.summary.id) } },
            modifier = modifier,
        )
        return
    }
    if (current != null) {
        current.emblemWiki?.let { embWiki ->
            GamePackEmblemWikiHub(
                detail = current,
                wiki = embWiki,
                onOpenEntry = onOpenEntry,
                onCloseEntry = onCloseEntry,
                backLabel = backLabel,
                modifier = modifier,
            )
            return
        }
        current.bondRing?.let { ring ->
            GamePackBondRingHub(
                detail = current,
                ring = ring,
                onOpenEntry = onOpenEntry,
                onCloseEntry = onCloseEntry,
                backLabel = backLabel,
                modifier = modifier,
            )
            return
        }
        current.chapterGuide?.let { chGuide ->
            GamePackChapterGuideHub(
                game = game,
                detail = current,
                guide = chGuide,
                onOpenEntry = onOpenEntry,
                onCloseEntry = onCloseEntry,
                backLabel = backLabel,
                modifier = modifier,
            )
            return
        }
        current.mealGuide?.let { meal ->
            GamePackMealHub(
                detail = current,
                meal = meal,
                repository = repository,
                onOpenEntry = onOpenEntry,
                onCloseEntry = onCloseEntry,
                backLabel = backLabel,
                modifier = modifier,
            )
            return
        }
        current.investmentGuide?.let { inv ->
            GamePackCountryInvestmentHub(
                detail = current,
                investment = inv,
                onCloseEntry = onCloseEntry,
                backLabel = backLabel,
                modifier = modifier,
            )
            return
        }
        current.socialMatrix?.let { social ->
            GamePackSocialMatrixHub(
                detail = current,
                social = social,
                repository = repository,
                onOpenEntry = onOpenEntry,
                onCloseEntry = onCloseEntry,
                backLabel = backLabel,
                modifier = modifier,
            )
            return
        }
        current.dlcLoadout?.let { dlcLoadout ->
            GamePackDlcLoadoutHub(
                detail = current,
                loadout = dlcLoadout,
                onOpenEntry = onOpenEntry,
                onCloseEntry = onCloseEntry,
                backLabel = backLabel,
                modifier = modifier,
            )
            return
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp).testTag("game-pack-entry-detail"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            OutlinedButton(onClick = onCloseEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(backLabel)
            }
        }
        if (current == null) {
            item { LoadingPackage() }
        } else {
            item { GamePackGenericHeaderCard(game, current) }
            if (current.isCommunityOpinion) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Text(
                            "提示：此条属于社区玩家整理的实用度评价，而非游戏官方文档结论。",
                            Modifier.fillMaxWidth().padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            if (current.supportConversations.isNotEmpty()) {
                val participantChars = current.relations.filter {
                    it.targetCategoryId == "characters"
                }.distinctBy { it.targetId }
                val participantActors = participantChars.map { rel ->
                    ActorRef(gameId = game.id, canonicalId = rel.targetId, displayName = rel.targetTitle)
                }
                if (participantChars.isNotEmpty()) {
                    item(key = "support-participants") {
                        GamePackSupportParticipantsCard(
                            game = game,
                            repository = repository,
                            participants = participantChars,
                            onOpenEntry = onOpenEntry,
                        )
                    }
                }
                item(key = "support-dialogues") {
                    GamePackSupportDialogueCard(
                        game = game,
                        repository = repository,
                        entryId = current.summary.id,
                        conversations = current.supportConversations,
                        participantActors = participantActors,
                    )
                }
            }
            if (current.summary.categoryId == "recruitment" && current.sections.isNotEmpty()) {
                item(key = "recruitment-structured") {
                    GamePackRecruitmentDetailCard(current)
                }
            } else {
                itemsIndexed(current.sections, key = { index, section -> "$index:${section.title}" }) { _, section ->
                    GamePackSmartSectionCard(
                        game = game,
                        categoryId = current.summary.categoryId,
                        section = section,
                        benchmarks = repository.statBenchmarks,
                    )
                }
            }
            current.teaPartyGuide?.let { teaGuide ->
                item(key = "tea-party-guide") {
                    GamePackTeaPartyCard(
                        guide = teaGuide,
                        gameId = game.id,
                        fallbackActorName = teaGuide.characterName ?: current.summary.title,
                        resolveActors = { refs -> withContext(Dispatchers.IO) { repository.resolveActors(refs) } },
                    )
                }
            }
            current.engravingGuide?.let { eng ->
                item(key = "engraving-guide") {
                    GamePackEngravingCard(engraving = eng, onOpenEntry = onOpenEntry)
                }
            }
            current.proficiencyGuide?.let { prof ->
                item(key = "proficiency-guide") {
                    GamePackProficiencyCard(proficiency = prof, onOpenEntry = onOpenEntry)
                }
            }
            if (current.images.size > 1 && !(current.summary.categoryId == "supports" && current.images.size <= 2)) {
                item { GamePackGalleryCard(current) }
            }
            if (current.relations.isNotEmpty()) {
                item { GamePackRelationsCard(current, onOpenEntry) }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun GamePackCharacterWikiHub(
    game: CompanionGame,
    repository: GamePackRepository,
    detail: GamePackEntryDetail,
    wiki: GamePackCharacterWikiData,
    benchmarks: GameStatBenchmarks,
    onOpenEntry: (String) -> Unit,
    onCloseEntry: () -> Unit,
    backLabel: String,
    onCompare: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val reactionQuotes by produceState<List<CharacterReactionQuote>>(
        initialValue = emptyList(),
        repository,
        detail.summary.id,
    ) {
        value = withContext(Dispatchers.IO) {
            repository.reactionQuotesForCharacter(detail.summary.id)
        }
    }
    val hasSkills = wiki.skillTracks.isNotEmpty()
    val hasSocial = wiki.supportPartners.isNotEmpty() ||
        wiki.likedGifts.isNotEmpty() ||
        wiki.dislikedGifts.isNotEmpty() ||
        wiki.likedMeals.isNotEmpty() ||
        wiki.dislikedMeals.isNotEmpty() ||
        wiki.lostItems.isNotEmpty() ||
        reactionQuotes.isNotEmpty()
    val hasAcademy = wiki.lectureQuestions.isNotEmpty() ||
        wiki.teaParty != null ||
        wiki.adviceQuestions.isNotEmpty()
    val nonSocialRelations = remember(detail.relations) {
        detail.relations.filterNot { rel ->
            rel.relationType in setOf("支援对象", "喜欢的礼物", "不喜欢的礼物", "喜欢的料理", "不喜欢的料理", "茶会指南")
        }
    }
    val hasArchive = detail.images.isNotEmpty() || nonSocialRelations.isNotEmpty()

    val layoutSettings = rememberCharacterDetailLayoutSettings(game.id)
    val rawTabs = remember(hasSkills, hasSocial, hasAcademy, hasArchive, game) {
        buildList {
            add("all" to "全部总览")
            add("overview" to "基础信息")
            if (hasSkills) add("skills" to if (game == CompanionGame.ENGAGE) "技能与资质" else "可学技能")
            if (hasSocial) add("social" to "好感与支援")
            if (hasAcademy) add("academy" to "教导与茶会")
            if (hasArchive) add("archive" to "立绘与档案")
        }
    }
    val tabs = remember(rawTabs, layoutSettings.config) {
        CharacterDetailLayoutEngine.resolveTabs(rawTabs, layoutSettings.config)
    }
    var selectedTab by rememberSaveable(detail.summary.id) {
        mutableStateOf(tabs.firstOrNull()?.first ?: "all")
    }
    if (tabs.none { it.first == selectedTab }) selectedTab = tabs.firstOrNull()?.first ?: "all"

    var showLayoutDialog by rememberSaveable(detail.summary.id) { mutableStateOf(false) }
    var activeEngagePartner by remember(detail.summary.id) { mutableStateOf<GamePackSocialPartner?>(null) }

    var allSkillsExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(false) }
    var allSocialExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(false) }
    var allAcademyExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(false) }
    var allArchiveExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(false) }

    var recruitmentExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var loadoutExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var skillsExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var supportsExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var giftsExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var mealsExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var quotesExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var lostItemsExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var lectureExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var teaPartyExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }
    var adviceBoxExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(true) }

    var selectedPortraitIndex by rememberSaveable(detail.summary.id) { mutableIntStateOf(0) }
    val activePortraitPath = detail.images.getOrNull(selectedPortraitIndex)?.assetPath ?: detail.summary.imageAsset

    val baseSection = detail.sections.firstOrNull { it.title == "初始属性" }
    val growthSection = detail.sections.firstOrNull { it.title == "成长率" }
    val capSection = detail.sections.firstOrNull { it.title == "能力上限" }
    val gearSection = detail.sections.firstOrNull { it.title == "人物武装与特技" }

    val overviewCardOrder = remember(layoutSettings.config) {
        CharacterDetailLayoutEngine.resolveSectionKeys(
            tabKey = "overview",
            availableKeys = listOf("base_stats", "growth_rates", "caps", "recruitment", "loadout"),
            config = layoutSettings.config,
        )
    }
    val socialCardOrder = remember(layoutSettings.config) {
        CharacterDetailLayoutEngine.resolveSectionKeys(
            tabKey = "social",
            availableKeys = listOf("supports", "gifts", "meals", "quotes", "lost_items"),
            config = layoutSettings.config,
        )
    }
    val academyCardOrder = remember(layoutSettings.config) {
        CharacterDetailLayoutEngine.resolveSectionKeys(
            tabKey = "academy",
            availableKeys = listOf("lecture_questions", "tea_party", "advice_box"),
            config = layoutSettings.config,
        )
    }
    val archiveCardOrder = remember(layoutSettings.config) {
        CharacterDetailLayoutEngine.resolveSectionKeys(
            tabKey = "archive",
            availableKeys = listOf("gallery", "relations"),
            config = layoutSettings.config,
        )
    }
    val overviewModuleOrder = remember(layoutSettings.config) {
        CharacterDetailLayoutEngine.resolveOverviewModuleOrder(
            availableModules = listOf("overview", "skills", "social", "academy", "archive"),
            config = layoutSettings.config,
        )
    }

    val handleSupportPartnerClick: (GamePackSocialPartner) -> Unit = { partner ->
        when (game) {
            CompanionGame.THREE_HOUSES -> {
                partner.supportEntryId?.let(onOpenEntry)
            }
            CompanionGame.ENGAGE -> {
                activeEngagePartner = partner
            }
            else -> {
                partner.targetEntryId?.let(onOpenEntry)
            }
        }
    }

    @Composable
    fun RenderOverviewCard(cardKey: String) {
        when (cardKey) {
            "base_stats" -> if (baseSection != null) {
                val (metaPairs, statTiles) = splitMetaAndStats(baseSection.fields)
                RatedStatGridCard(
                    title = "初始属性",
                    gameShortTitle = game.shortTitle,
                    metricKind = StatMetricKind.BASE_STAT,
                    benchmarks = benchmarks,
                    stats = statTiles,
                    metaBadges = metaPairs,
                )
            }
            "growth_rates" -> if (growthSection != null) {
                val totalField = growthSection.fields.firstOrNull { it.label == "成长合计" }
                val growthTiles = growthSection.fields
                    .filter { it.label != "成长合计" }
                    .map { StatTileEntry(it.label, it.value, it.value) }
                val totalTier = totalField?.let {
                    benchmarks.evaluate(StatMetricKind.GROWTH_TOTAL, it.label, it.value)?.tier
                }
                val totalBadge = totalField?.let {
                    val suffix = totalTier?.let { t -> " · ${t.label}" } ?: ""
                    "合计 ${it.value}$suffix" to totalTier
                }
                RatedStatGridCard(
                    title = "成长率",
                    gameShortTitle = game.shortTitle,
                    metricKind = StatMetricKind.GROWTH_RATE,
                    benchmarks = benchmarks,
                    stats = growthTiles,
                    summaryBadge = totalBadge,
                )
            }
            "caps" -> if (capSection != null) {
                val capTiles = capSection.fields.map { StatTileEntry(it.label, it.value, it.value) }
                RatedStatGridCard(
                    title = "能力上限修正",
                    gameShortTitle = game.shortTitle,
                    metricKind = StatMetricKind.CAP_MODIFIER,
                    benchmarks = benchmarks,
                    stats = capTiles,
                )
            }
            "recruitment" -> if (!wiki.routeAvailability.isNullOrBlank() || !wiki.joinCondition.isNullOrBlank()) {
                CollapsibleEditorialCard(
                    title = "入队与可用路线",
                    expanded = recruitmentExpanded,
                    onToggle = { recruitmentExpanded = !recruitmentExpanded },
                    modifier = Modifier.testTag("char-recruitment-card"),
                    headerTag = "gp-collapse-recruitment",
                ) {
                    wiki.routeAvailability?.let { routes ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("可用路线 / 章节", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            RouteAvailabilityBadgesRow(routes)
                        }
                    }
                    wiki.joinCondition?.let { join ->
                        val lines = join.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        val headParts = lines.firstOrNull().orEmpty()
                            .split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
                        val noteBody = lines.drop(1).joinToString("\n")
                        if (headParts.size >= 2) {
                            val reqFields = headParts.mapIndexed { idx, part ->
                                val label = when {
                                    part.startsWith("需求：") -> "招募门槛"
                                    idx == 0 -> "加入方式"
                                    "章" in part || "序幕" in part -> "最早章节"
                                    else -> "补充信息"
                                }
                                GamePackDetailField(label, part.removePrefix("需求："))
                            }
                            GamePackCompactFieldsGrid(reqFields)
                        } else if (headParts.isNotEmpty()) {
                            Text(headParts.first(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                        if (noteBody.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    noteBody,
                                    Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            "loadout" -> if (wiki.startingWeapons.isNotEmpty() || gearSection != null) {
                val extraLoadoutFields = gearSection?.fields.orEmpty().filter { f ->
                    f.label !in setOf(
                        "初始职业", "纹章", "个人特技", "个人特技说明", "初始武器与道具", "初始持有武器与道具",
                    )
                }
                if (wiki.startingWeapons.isNotEmpty() || extraLoadoutFields.isNotEmpty()) {
                    CollapsibleEditorialCard(
                        title = "入队配置与武装",
                        expanded = loadoutExpanded,
                        onToggle = { loadoutExpanded = !loadoutExpanded },
                        headerTag = "gp-collapse-loadout",
                    ) {
                        val weaponItems = wiki.startingWeaponItems.ifEmpty {
                            wiki.startingWeapons.map { com.fireemblem.companion.content.GamePackLinkedItem(it) }
                        }
                        if (weaponItems.isNotEmpty()) {
                            Text("初始持有武器与道具", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                weaponItems.forEach { w ->
                                    val clickable = w.targetEntryId != null
                                    Surface(
                                        onClick = { w.targetEntryId?.let(onOpenEntry) },
                                        enabled = clickable,
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (clickable) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                            else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            w.imageAsset?.let { iconPath ->
                                                GamePackAssetImage(iconPath, w.name, Modifier.size(20.dp))
                                            }
                                            Text(
                                                w.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            if (clickable) {
                                                Text("›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (extraLoadoutFields.isNotEmpty()) {
                            GamePackCompactFieldsGrid(extraLoadoutFields)
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun RenderSkillsContent() {
        StructuredSkillMatrixCard(
            tracks = wiki.skillTracks,
            onOpenEntry = onOpenEntry,
            universalFilterLabel = if (game == CompanionGame.ENGAGE) "纹章士传授" else "通用技能",
            strengthLabel = if (game == CompanionGame.ENGAGE) "天性擅长" else "擅长",
            skillIconContent = { item ->
                item.imageAsset?.let { assetPath ->
                    GamePackAssetImage(
                        assetPath = assetPath,
                        contentDescription = "${item.name}图标",
                        modifier = Modifier.size(22.dp),
                        loadedImageTestTag = "character-skill-original:" + (item.targetEntryId ?: item.kind + ":" + item.name),
                    )
                }
            },
            trackIconContent = { track ->
                val personalIcon = if (track.trackKey.equals("personal", ignoreCase = true)) {
                    track.items.firstOrNull { it.imageAsset != null }?.imageAsset
                } else null
                if (personalIcon != null) {
                    GamePackAssetImage(personalIcon, "个人特技图标", Modifier.size(30.dp),
                        loadedImageTestTag = "character-skill-track-original:personal")
                } else {
                    val rankPath = "games/${game.id}/assets/app/rank_${track.trackKey}.webp"
                    GamePackAssetImageOrFallback(
                        assetPath = rankPath,
                        contentDescription = "${track.trackLabel}图标",
                        modifier = Modifier.size(30.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(30.dp),
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(skillTrackDrawable(track.trackKey.ifBlank { track.trackLabel })),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            },
        )
    }

    @Composable
    fun RenderSocialCard(cardKey: String) {
        when (cardKey) {
            "supports" -> if (wiki.supportPartners.isNotEmpty()) {
                GamePackSupportPartnersCard(
                    game = game,
                    partners = wiki.supportPartners,
                    supportBonusNote = wiki.supportBonusNote,
                    expanded = supportsExpanded,
                    onToggle = { supportsExpanded = !supportsExpanded },
                    onSelectPartner = handleSupportPartnerClick,
                )
            }
            "gifts" -> if (wiki.likedGifts.isNotEmpty() || wiki.dislikedGifts.isNotEmpty()) {
                GamePackPreferencesCard(
                    title = "礼物偏好",
                    likedTitle = "喜欢的礼物",
                    dislikedTitle = "不喜欢的礼物",
                    kind = PreferenceIconKind.GIFT,
                    liked = wiki.likedGifts,
                    disliked = wiki.dislikedGifts,
                    expanded = giftsExpanded,
                    onToggle = { giftsExpanded = !giftsExpanded },
                    onOpenEntry = onOpenEntry,
                )
            }
            "meals" -> if (wiki.likedMeals.isNotEmpty() || wiki.dislikedMeals.isNotEmpty()) {
                GamePackPreferencesCard(
                    title = "食堂料理偏好",
                    likedTitle = "喜欢的料理",
                    dislikedTitle = "不喜欢的料理",
                    kind = PreferenceIconKind.MEAL,
                    liked = wiki.likedMeals,
                    disliked = wiki.dislikedMeals,
                    expanded = mealsExpanded,
                    onToggle = { mealsExpanded = !mealsExpanded },
                    onOpenEntry = onOpenEntry,
                )
            }
            "quotes" -> if (reactionQuotes.isNotEmpty()) {
                ActorQuoteShowcaseCard(
                    gameId = game.id,
                    quotes = reactionQuotes,
                    resolveActors = { refs -> withContext(Dispatchers.IO) { repository.resolveActors(refs) } },
                    title = if (game == CompanionGame.ENGAGE) "餐桌、下厨与赠礼台词" else "餐桌、赠礼与失物台词",
                    testTagPrefix = "game-pack-actor-quotes",
                    expanded = quotesExpanded,
                    onToggle = { quotesExpanded = !quotesExpanded },
                )
            }
            "lost_items" -> if (wiki.lostItems.isNotEmpty()) {
                GamePackLostItemsCard(
                    items = wiki.lostItems,
                    expanded = lostItemsExpanded,
                    onToggle = { lostItemsExpanded = !lostItemsExpanded },
                )
            }
        }
    }

    @Composable
    fun RenderAcademyCard(cardKey: String) {
        val resolveOnIo: suspend (List<ActorRef>) -> Map<String, ActorPresentation> = { refs ->
            withContext(Dispatchers.IO) { repository.resolveActors(refs) }
        }
        when (cardKey) {
            "lecture_questions" -> if (wiki.lectureQuestions.isNotEmpty()) {
                GamePackLectureQuestionsCard(
                    gameId = game.id,
                    actorName = detail.summary.title,
                    actorEntryId = detail.summary.id,
                    questions = wiki.lectureQuestions,
                    expanded = lectureExpanded,
                    onToggle = { lectureExpanded = !lectureExpanded },
                    resolveActors = resolveOnIo,
                )
            }
            "tea_party" -> wiki.teaParty?.let { tea ->
                GamePackTeaPartyCard(
                    guide = tea,
                    gameId = game.id,
                    fallbackActorName = detail.summary.title,
                    actorEntryId = detail.summary.id,
                    expanded = teaPartyExpanded,
                    onToggle = { teaPartyExpanded = !teaPartyExpanded },
                    resolveActors = resolveOnIo,
                )
            }
            "advice_box" -> if (wiki.adviceQuestions.isNotEmpty()) {
                GamePackAdviceBoxCard(
                    gameId = game.id,
                    actorName = detail.summary.title,
                    actorEntryId = detail.summary.id,
                    questions = wiki.adviceQuestions,
                    expanded = adviceBoxExpanded,
                    onToggle = { adviceBoxExpanded = !adviceBoxExpanded },
                    resolveActors = resolveOnIo,
                )
            }
        }
    }

    @Composable
    fun RenderArchiveCard(cardKey: String) {
        when (cardKey) {
            "gallery" -> if (detail.images.isNotEmpty()) {
                GamePackGalleryCard(detail)
            }
            "relations" -> if (nonSocialRelations.isNotEmpty()) {
                GamePackRelationsCard(detail.copy(relations = nonSocialRelations), onOpenEntry)
            }
        }
    }

    val characterListState = rememberLazyListState()
    var layoutApplyGeneration by remember(detail.summary.id) { mutableIntStateOf(0) }
    var layoutFocusGroup by remember(detail.summary.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(layoutApplyGeneration) {
        if (layoutApplyGeneration > 0) {
            var targetIndex = 3
            if (selectedTab == "all" && layoutFocusGroup != null) {
                targetIndex = 5
                for (group in overviewModuleOrder) {
                    if (group == layoutFocusGroup) break
                    targetIndex += when (group) {
                        "overview" -> overviewCardOrder.size
                        "skills" -> if (hasSkills) 1 else 0
                        "social" -> if (hasSocial) 1 else 0
                        "academy" -> if (hasAcademy) 1 else 0
                        "archive" -> if (hasArchive) 1 else 0
                        else -> 0
                    }
                }
            }
            characterListState.scrollToItem(targetIndex)
        }
    }
    LazyColumn(
        state = characterListState,
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp).testTag("character-wiki-hub")
            .semantics { stateDescription = detail.summary.title },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            OutlinedButton(onClick = onCloseEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(backLabel)
            }
        }

        // 1. Editorial Hero Card with Faction Emblem, Live Portrait Switcher & Personal Skill Spotlight
        item {
            EditorialCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            activePortraitPath?.let { path ->
                                FramedGamePackImage(
                                    assetPath = path,
                                    contentDescription = detail.summary.title,
                                    size = 96.dp,
                                )
                            }
                            if (detail.images.size > 1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    detail.images.take(3).forEachIndexed { idx, img ->
                                        val isCur = idx == selectedPortraitIndex
                                        val shortLabel = when {
                                            img.roleLabel.contains("五年后") -> "五年后"
                                            idx == 0 -> "默认"
                                            else -> "造型${idx + 1}"
                                        }
                                        Surface(
                                            onClick = { selectedPortraitIndex = idx },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isCur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                                            contentColor = if (isCur) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        ) {
                                            Text(
                                                shortLabel,
                                                Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            wiki.affiliation?.let { aff ->
                                val visual = factionVisualFor(game.id, aff)
                                Surface(
                                    color = visual.container,
                                    contentColor = visual.content,
                                    shape = RoundedCornerShape(100.dp),
                                    border = BorderStroke(1.dp, visual.accent.copy(alpha = 0.35f)),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(visual.iconRes),
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = visual.accent,
                                        )
                                        Text(aff, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            Text(
                                detail.summary.title,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.semantics { heading() }
                                    .testTag("character-detail-identity:" + detail.summary.id),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                wiki.startingClass?.let { cls ->
                                    EditorialBadge(
                                        text = "初始职业：$cls",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                wiki.crest?.let { crest ->
                                    EditorialBadge(
                                        text = "纹章：$crest",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    }

                    // Personal Skill Spotlight right in Hero (like fireemblem.top!)
                    wiki.personalSkillName?.let { skillName ->
                        val skillClickable = wiki.personalSkillEntryId != null
                        Surface(
                            onClick = { wiki.personalSkillEntryId?.let(onOpenEntry) },
                            enabled = skillClickable,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (skillClickable) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                wiki.personalSkillIconAsset?.let { iconPath ->
                                    FramedGamePackImage(
                                        assetPath = iconPath,
                                        contentDescription = "$skillName 图标",
                                        size = 40.dp,
                                        loadedImageTestTag = "character-personal-skill-original:" + detail.summary.id,
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        EditorialBadge(
                                            text = "个人特技",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(skillName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    }
                                    wiki.personalSkillDescription?.let { desc ->
                                        Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (skillClickable) {
                                    Text("›", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    if (onCompare != null) {
                        OutlinedButton(
                            onClick = onCompare,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("game-pack-add-compare"),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("加入比较")
                        }
                    }
                }
            }
        }

        // 2. Wiki Section Tab Bar + Custom Layout Sort Trigger
        item {
            WikiSectionTabBar(
                tabs = tabs,
                selectedKey = selectedTab,
                onSelect = { selectedTab = it },
                onCustomizeOrder = { showLayoutDialog = true },
                isCustomized = layoutSettings.config.isCustomized,
            )
        }

        if (selectedTab in setOf("all", "overview", "social", "academy")) {
            item(key = "tab-expand-controls-$selectedTab") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (selectedTab == "all") "长项已默认折叠，可按需展开" else "各分栏卡片支持单独折叠或一键收起",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            allSkillsExpanded = true
                            allSocialExpanded = true
                            allAcademyExpanded = true
                            allArchiveExpanded = true
                            recruitmentExpanded = true
                            loadoutExpanded = true
                            skillsExpanded = true
                            supportsExpanded = true
                            giftsExpanded = true
                            mealsExpanded = true
                            quotesExpanded = true
                            lostItemsExpanded = true
                            lectureExpanded = true
                            teaPartyExpanded = true
                            adviceBoxExpanded = true
                        },
                        modifier = Modifier.heightIn(min = 36.dp).testTag("wiki-detail-expand-all"),
                    ) {
                        Text("全部展开", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            allSkillsExpanded = false
                            allSocialExpanded = false
                            allAcademyExpanded = false
                            allArchiveExpanded = false
                            recruitmentExpanded = false
                            loadoutExpanded = false
                            supportsExpanded = false
                            giftsExpanded = false
                            mealsExpanded = false
                            quotesExpanded = false
                            lostItemsExpanded = false
                            lectureExpanded = false
                            teaPartyExpanded = false
                            adviceBoxExpanded = false
                        },
                        modifier = Modifier.heightIn(min = 36.dp).testTag("wiki-detail-collapse-all"),
                    ) {
                        Text("收起长项", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // 3. Active Tab Body (respecting user-saved tab & card ordering)
        when (selectedTab) {
            "all" -> {
                overviewModuleOrder.forEach { moduleKey ->
                    when (moduleKey) {
                        "overview" -> {
                            overviewCardOrder.forEach { cardKey ->
                                item(key = "all-overview-$cardKey") { RenderOverviewCard(cardKey) }
                            }
                        }
                        "skills" -> if (hasSkills) {
                            item(key = "all-skills") {
                                CollapsibleEditorialCard(
                                    title = if (game == CompanionGame.ENGAGE) "技能与资质" else "可学技能",
                                    expanded = allSkillsExpanded,
                                    onToggle = { allSkillsExpanded = !allSkillsExpanded },
                                    badge = "${wiki.skillTracks.size} 项轨道",
                                    headerTag = "gp-collapse-skills",
                                ) {
                                    RenderSkillsContent()
                                }
                            }
                        }
                        "social" -> if (hasSocial) {
                            val socialCount = wiki.supportPartners.size +
                                wiki.likedGifts.size + wiki.dislikedGifts.size +
                                wiki.likedMeals.size + wiki.dislikedMeals.size +
                                wiki.lostItems.size + reactionQuotes.size
                            item(key = "all-social") {
                                CollapsibleEditorialCard(
                                    title = "好感与支援（支援·礼物·料理）",
                                    expanded = allSocialExpanded,
                                    onToggle = { allSocialExpanded = !allSocialExpanded },
                                    badge = "$socialCount 项",
                                    headerTag = "gp-collapse-social",
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        socialCardOrder.forEach { cardKey -> RenderSocialCard(cardKey) }
                                    }
                                }
                            }
                        }
                        "academy" -> if (hasAcademy) {
                            val academyCount = wiki.lectureQuestions.size + wiki.adviceQuestions.size +
                                if (wiki.teaParty != null) 1 else 0
                            item(key = "all-academy") {
                                CollapsibleEditorialCard(
                                    title = "教导与茶会",
                                    expanded = allAcademyExpanded,
                                    onToggle = { allAcademyExpanded = !allAcademyExpanded },
                                    badge = "$academyCount 项",
                                    headerTag = "gp-collapse-academy",
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        academyCardOrder.forEach { cardKey -> RenderAcademyCard(cardKey) }
                                    }
                                }
                            }
                        }
                        "archive" -> if (hasArchive) {
                            item(key = "all-archive") {
                                CollapsibleEditorialCard(
                                    title = "立绘与档案",
                                    expanded = allArchiveExpanded,
                                    onToggle = { allArchiveExpanded = !allArchiveExpanded },
                                    badge = "${detail.images.size} 图",
                                    headerTag = "gp-collapse-archive",
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        archiveCardOrder.forEach { cardKey -> RenderArchiveCard(cardKey) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "overview" -> {
                overviewCardOrder.forEach { cardKey ->
                    item(key = "char-overview-$cardKey") { RenderOverviewCard(cardKey) }
                }
            }

            "skills" -> {
                item(key = "char-skill-matrix") {
                    CollapsibleEditorialCard(
                        title = if (game == CompanionGame.ENGAGE) "技能与资质" else "可学技能",
                        expanded = skillsExpanded,
                        onToggle = { skillsExpanded = !skillsExpanded },
                        badge = "${wiki.skillTracks.size} 项轨道",
                        headerTag = "gp-tab-collapse-skills",
                    ) {
                        RenderSkillsContent()
                    }
                }
            }

            "social" -> {
                socialCardOrder.forEach { cardKey ->
                    item(key = "char-social-$cardKey") {
                        Box(Modifier.fillMaxWidth().testTag("character-social-item:$cardKey")) {
                            RenderSocialCard(cardKey)
                        }
                    }
                }
            }

            "academy" -> {
                academyCardOrder.forEach { cardKey ->
                    item(key = "char-academy-$cardKey") { RenderAcademyCard(cardKey) }
                }
            }

            "archive" -> {
                archiveCardOrder.forEach { cardKey ->
                    item(key = "char-archive-$cardKey") { RenderArchiveCard(cardKey) }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showLayoutDialog) {
        CharacterLayoutCustomizerDialog(
            gameId = game.id,
            gameTitle = game.shortTitle,
            currentConfig = layoutSettings.config,
            onSave = { next ->
                val changedGroups = CharacterDetailLayoutEngine.changedSectionGroups(game.id, layoutSettings.config, next)
                val nextTabs = CharacterDetailLayoutEngine.resolveTabs(rawTabs, next)
                val affectedTab = changedGroups.firstOrNull { group -> nextTabs.any { it.first == group } }
                val tabsChanged = tabs.map { it.first } != nextTabs.map { it.first }
                layoutSettings.save(next)
                layoutFocusGroup = affectedTab
                if (selectedTab == "all" && affectedTab != null) {
                    if ("social" in changedGroups) allSocialExpanded = true
                    if ("academy" in changedGroups) allAcademyExpanded = true
                    if ("archive" in changedGroups) allArchiveExpanded = true
                } else if (affectedTab != null) {
                    selectedTab = affectedTab
                } else if (tabsChanged) {
                    selectedTab = nextTabs.firstOrNull()?.first ?: "all"
                }
                layoutApplyGeneration++
            },
            onReset = {
                layoutSettings.reset()
                selectedTab = "all"
                layoutFocusGroup = null
                layoutApplyGeneration++
            },
            onDismiss = { showLayoutDialog = false },
        )
    }

    activeEngagePartner?.let { partner ->
        EngageSupportPairDialog(
            repository = repository,
            selfName = detail.summary.title,
            selfEntryId = detail.summary.id,
            selfPortraitAsset = activePortraitPath,
            partner = partner,
            selfFallbackNote = wiki.supportBonusNote,
            onOpenCharacter = onOpenEntry,
            onDismiss = { activeEngagePartner = null },
        )
    }
}

@Composable
private fun GamePackSupportPartnersCard(
    game: CompanionGame,
    partners: List<GamePackSocialPartner>,
    supportBonusNote: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelectPartner: (GamePackSocialPartner) -> Unit,
) {
    CollapsibleEditorialCard(
        title = "支援对象",
        expanded = expanded,
        onToggle = onToggle,
        modifier = Modifier.fillMaxWidth().testTag("character-support-partners"),
        badge = "${partners.size} 位",
        headerTag = "character-support-partners-toggle",
        titleTag = "character-support-partners-title",
    ) {
            Text(
                when (game) {
                    CompanionGame.THREE_HOUSES -> "点击任意对象直接阅读两人的 C / B / A / S 支援对话原文"
                    CompanionGame.ENGAGE -> "选择对象，查看支援对话与加成资料"
                    else -> "点击查看支援详情"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!supportBonusNote.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        supportBonusNote,
                        Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cols = if (maxWidth >= 560.dp) 3 else 2
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    partners.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { partner ->
                                val clickable = when (game) {
                                    CompanionGame.THREE_HOUSES -> partner.supportEntryId != null
                                    CompanionGame.ENGAGE -> true
                                    else -> partner.targetEntryId != null
                                }
                                val subtitleText = when {
                                    partner.dialogueRanks.isNotEmpty() ->
                                        "${partner.dialogueRanks.joinToString("·")} 对话"
                                    game == CompanionGame.THREE_HOUSES && partner.supportEntryId != null ->
                                        "支援对话"
                                    game == CompanionGame.ENGAGE ->
                                        "支援资料"
                                    partner.note.isNotBlank() -> partner.note
                                    game == CompanionGame.THREE_HOUSES -> "尚未收录对话"
                                    else -> ""
                                }
                                Surface(
                                    onClick = { onSelectPartner(partner) },
                                    enabled = clickable,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                        .testTag("game-pack-support-partner:${partner.name}"),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (partner.imageAsset != null) {
                                            ActorAvatar(
                                                fullAssetPath = partner.imageAsset,
                                                displayName = partner.name,
                                                tier = ActorAvatarTier.SM,
                                                sizeOverride = 40.dp,
                                            )
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                partner.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (subtitleText.isNotEmpty()) {
                                                Text(
                                                    subtitleText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (clickable) {
                                            Text("›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                                        }
                                    }
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
    }
}

@Composable
private fun GamePackPreferencesCard(
    title: String,
    likedTitle: String,
    dislikedTitle: String,
    kind: PreferenceIconKind,
    liked: List<GamePackPreferenceItem>,
    disliked: List<GamePackPreferenceItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenEntry: (String) -> Unit,
) {
    val highPal = statTierPalette(StatRatingTier.HIGH)
    val lowPal = statTierPalette(StatRatingTier.LOW)
    val kindKey = kind.name.lowercase()
    fun tiles(items: List<GamePackPreferenceItem>) = items.map {
        CharacterPreferenceTileItem(
            key = it.targetEntryId ?: it.name,
            name = it.name,
            assetPath = it.imageAsset,
            targetEntryId = it.targetEntryId,
        )
    }
    CollapsibleEditorialCard(
        title = title,
        expanded = expanded,
        onToggle = onToggle,
        modifier = Modifier.fillMaxWidth().testTag("game-pack-pref-card:$kindKey"),
        badge = "${liked.size + disliked.size} 项",
        headerTag = "game-pack-pref-toggle:$kindKey",
        titleTag = "game-pack-pref-title:$kindKey",
    ) {
        CharacterPreferenceGroup(likedTitle, tiles(liked), highPal.content,
            "game-pack-" + kindKey + ":liked", onOpenEntry)
        CharacterPreferenceGroup(dislikedTitle, tiles(disliked), lowPal.content,
            "game-pack-" + kindKey + ":disliked", onOpenEntry)
    }
}

@Composable
private fun GamePackSupportParticipantsCard(
    game: CompanionGame,
    repository: GamePackRepository,
    participants: List<GamePackRelation>,
    onOpenEntry: (String) -> Unit,
) {
    val refs = remember(participants, game.id) {
        participants.map { ActorRef(gameId = game.id, canonicalId = it.targetId, displayName = it.targetTitle) }
    }
    val presentations by produceState<Map<String, ActorPresentation>>(emptyMap(), refs, repository) {
        value = withContext(Dispatchers.IO) { repository.resolveActors(refs) }
    }
    EditorialCard(modifier = Modifier.fillMaxWidth().testTag("support-participants-card")) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("支援角色快捷入口", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                participants.forEachIndexed { idx, rel ->
                    val pres = presentations[refs[idx].stableCacheKey]
                    OutlinedButton(
                        onClick = { onOpenEntry(rel.targetId) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("support-participant-btn:${rel.targetTitle}"),
                    ) {
                        ActorAvatar(
                            presentation = pres,
                            tier = ActorAvatarTier.XS,
                            testTag = "support-participant-avatar:${rel.targetTitle}",
                        )
                        Spacer(Modifier.size(8.dp))
                        Text("查看${rel.targetTitle} ›", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun GamePackLectureQuestionsCard(
    gameId: String,
    actorName: String,
    actorEntryId: String?,
    questions: List<GamePackLectureQuestion>,
    expanded: Boolean,
    onToggle: () -> Unit,
    resolveActors: suspend (List<ActorRef>) -> Map<String, ActorPresentation>,
) {
    val highPal = statTierPalette(StatRatingTier.HIGH)
    val lowPal = statTierPalette(StatRatingTier.LOW)
    val palette = rememberGameDialoguePalette(gameId)
    val speakerRef = remember(gameId, actorEntryId, actorName) {
        ActorRef(gameId = gameId, canonicalId = actorEntryId, displayName = actorName)
    }
    val actorRefs = remember(speakerRef, questions, gameId) {
        val seen = linkedMapOf(speakerRef.stableCacheKey to speakerRef)
        protagonistChoiceActors(gameId).forEach { seen.putIfAbsent(it.stableCacheKey, it) }
        questions.forEach { q ->
            q.options.forEach { opt ->
                opt.reactions.forEach { react ->
                    val ref = ActorRef(gameId = gameId, displayName = react.actor)
                    seen.putIfAbsent(ref.stableCacheKey, ref)
                }
            }
        }
        seen.values.toList()
    }
    val presentations by produceState<Map<String, ActorPresentation>>(emptyMap(), actorRefs) {
        value = resolveActors(actorRefs)
    }
    val speakerPresentation = presentations[speakerRef.stableCacheKey]

    CollapsibleEditorialCard(
        title = "课堂教导问答",
        expanded = expanded,
        onToggle = onToggle,
        modifier = Modifier.fillMaxWidth().testTag("character-lecture-questions"),
        badge = "${questions.size} 问",
        headerTag = "character-lecture-questions-toggle",
    ) {
        Text(
            "每周教导课程触发学生提问时的选项与各方反应，标有「推荐答案」的选项可获得提问者好感与干劲回复。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        questions.forEachIndexed { idx, q ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val badges = buildList {
                    add(q.part)
                        if (q.companions.isNotEmpty()) add("同席：${q.companions.joinToString("、")}")
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        ActorAvatar(
                            presentation = speakerPresentation,
                            tier = ActorAvatarTier.SM,
                            testTag = "lecture-question-avatar:$idx",
                        )
                        GameStyleDialogueFrame(
                            palette = palette,
                            speakerLabel = actorName,
                            speakerSlot = 0,
                            useAltSurface = idx % 2 == 1,
                            badges = badges,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                q.question,
                                style = gameDialogueBodyStyle(MaterialTheme.typography.bodyMedium),
                                color = palette.textPrimary,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GamePackProtagonistChoiceStrip(
                            gameId = gameId,
                            resolvedActors = presentations,
                            accentColor = palette.choiceAccent,
                            label = "你的回答 · 主角选择",
                            testTag = "lecture-protagonist-choice:$idx",
                        )
                        q.options.forEach { opt ->
                            val isBest = opt.recommended || opt.askerLikes
                            val container = if (isBest) highPal.container else MaterialTheme.colorScheme.surfaceContainerLow
                            val border = if (isBest) BorderStroke(1.dp, highPal.bar.copy(alpha = 0.5f)) else null
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = container,
                                border = border,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            opt.text,
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isBest) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isBest) highPal.content else MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (isBest) {
                                            Spacer(Modifier.width(8.dp))
                                            EditorialBadge(
                                                text = "推荐答案",
                                                containerColor = highPal.bar.copy(alpha = 0.16f),
                                                contentColor = highPal.content,
                                            )
                                        }
                                    }
                                    if (opt.reactions.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            opt.reactions.forEach { react ->
                                                val like = react.sentiment.equals("Like", ignoreCase = true)
                                                val pal = if (like) highPal else lowPal
                                                val reactKey = ActorRef(gameId = gameId, displayName = react.actor).stableCacheKey
                                                val reactPres = presentations[reactKey]
                                                Surface(
                                                    shape = RoundedCornerShape(100.dp),
                                                    color = pal.container,
                                                    contentColor = pal.content,
                                                    border = BorderStroke(1.dp, pal.bar.copy(alpha = 0.35f)),
                                                ) {
                                                    Row(
                                                        Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        ActorAvatar(
                                                            presentation = reactPres,
                                                            tier = ActorAvatarTier.XS,
                                                        )
                                                        Text(
                                                            "${react.actor}：${react.sentimentZh}",
                                                            style = MaterialTheme.typography.labelSmall,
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
            }
        }
}

@Composable
private fun GamePackTeaPartyCard(
    guide: GamePackTeaPartyGuide,
    gameId: String = "three-houses",
    fallbackActorName: String? = null,
    actorEntryId: String? = null,
    expanded: Boolean? = null,
    onToggle: (() -> Unit)? = null,
    resolveActors: (suspend (List<ActorRef>) -> Map<String, ActorPresentation>)? = null,
) {
    var internalExpanded by rememberSaveable(guide.characterName ?: "", gameId) { mutableStateOf(true) }
    val cardExpanded = expanded ?: internalExpanded
    val cardToggle: () -> Unit = onToggle ?: { internalExpanded = !internalExpanded }
    val highPal = statTierPalette(StatRatingTier.HIGH)
    val elitePal = statTierPalette(StatRatingTier.MEDIUM)
    val lowPal = statTierPalette(StatRatingTier.LOW)
    val palette = rememberGameDialoguePalette(gameId)
    val actorDisplayName = guide.characterName?.takeIf { it.isNotBlank() } ?: fallbackActorName.orEmpty()
    val speakerRef = remember(gameId, actorEntryId, actorDisplayName) {
        if (actorDisplayName.isNotBlank()) ActorRef(gameId = gameId, canonicalId = actorEntryId, displayName = actorDisplayName) else null
    }
    val presentations by produceState<Map<String, ActorPresentation>>(emptyMap(), speakerRef) {
        value = if (speakerRef != null && resolveActors != null) resolveActors(listOf(speakerRef)) else emptyMap()
    }
    val speakerPresentation = speakerRef?.let { presentations[it.stableCacheKey] }
    var search by rememberSaveable(guide.characterName ?: "", guide.finalComments.size) { mutableStateOf("") }
    var showAllTopics by rememberSaveable(guide.characterName ?: "", guide.interestedTopics.size) { mutableStateOf(false) }
    var showAllComments by rememberSaveable(guide.characterName ?: "", guide.finalComments.size) { mutableStateOf(false) }

    val variants = remember(guide.finalComments) {
        guide.finalComments.mapNotNull { it.variant }.distinct()
    }
    var selectedVariant by rememberSaveable(guide.characterName ?: "", variants.size) {
        mutableStateOf(variants.firstOrNull() ?: "")
    }

    val normalizedQuery = search.trim()
    val filteredComments = remember(guide.finalComments, variants, selectedVariant, normalizedQuery) {
        guide.finalComments.filter { fc ->
            val variantOk = variants.isEmpty() || selectedVariant.isBlank() || fc.variant == selectedVariant
            val queryOk = normalizedQuery.isEmpty() ||
                fc.commentZh.contains(normalizedQuery, ignoreCase = true) ||
                fc.commentEn.contains(normalizedQuery, ignoreCase = true) ||
                fc.validAnswers.any { it.contains(normalizedQuery, ignoreCase = true) }
            variantOk && queryOk
        }
    }
    val filteredTopics = remember(guide.interestedTopics, normalizedQuery) {
        if (normalizedQuery.isEmpty()) {
            guide.interestedTopics
        } else {
            guide.interestedTopics.filter { it.contains(normalizedQuery, ignoreCase = true) }
        }
    }

    CollapsibleEditorialCard(
        title = "茶会完整答案",
        expanded = cardExpanded,
        onToggle = cardToggle,
        modifier = Modifier.fillMaxWidth().testTag("character-tea-party"),
        badge = "终轮 ${guide.finalComments.size} 句",
        subtitle = if (guide.isDlcOrPatch) "DLC / 更新角色" else null,
        headerTag = "character-tea-party-toggle",
    ) {

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text("输入台词关键词或话题名称快速筛查…") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )

            if (guide.favoriteTeas.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("最爱茶叶（+1 好感 / 魅力加成）", style = MaterialTheme.typography.titleSmall, color = elitePal.content)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        guide.favoriteTeas.forEach { tea ->
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = elitePal.container,
                                contentColor = elitePal.content,
                                border = BorderStroke(1.dp, elitePal.bar.copy(alpha = 0.4f)),
                            ) {
                                Text(
                                    tea,
                                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }

            if (guide.blushLikedTopics.isNotEmpty() || guide.blushDislikedTopics.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("第 1~3 轮：脸红特写话题反应", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (guide.blushLikedTopics.isNotEmpty()) {
                        Text("脸红 · 喜欢", style = MaterialTheme.typography.labelMedium, color = highPal.content)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            guide.blushLikedTopics.forEach { topic ->
                                Surface(
                                    shape = RoundedCornerShape(100.dp),
                                    color = highPal.container,
                                    contentColor = highPal.content,
                                    border = BorderStroke(1.dp, highPal.bar.copy(alpha = 0.35f)),
                                ) {
                                    Text(
                                        topic,
                                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                    if (guide.blushDislikedTopics.isNotEmpty()) {
                        Text("脸红 · 讨厌（慎选）", style = MaterialTheme.typography.labelMedium, color = lowPal.content)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            guide.blushDislikedTopics.forEach { topic ->
                                Surface(
                                    shape = RoundedCornerShape(100.dp),
                                    color = lowPal.container,
                                    contentColor = lowPal.content,
                                    border = BorderStroke(1.dp, lowPal.bar.copy(alpha = 0.35f)),
                                ) {
                                    Text(
                                        topic,
                                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filteredTopics.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "感兴趣的话题（共 ${filteredTopics.size} 项）",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (filteredTopics.size > 16 && normalizedQuery.isEmpty()) {
                            TextButton(
                                onClick = { showAllTopics = !showAllTopics },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(if (showAllTopics) "收起部分" else "展开全部 ${filteredTopics.size} 项")
                            }
                        }
                    }
                    val visibleTopics = if (showAllTopics || normalizedQuery.isNotEmpty()) {
                        filteredTopics
                    } else {
                        filteredTopics.take(16)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        visibleTopics.forEach { topic ->
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    topic,
                                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "第 4 轮最终对话与正确反应",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (variants.isNotEmpty()) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        variants.forEach { variant ->
                            val selected = selectedVariant == variant
                            Surface(
                                onClick = { selectedVariant = variant },
                                modifier = Modifier.heightIn(min = 48.dp),
                                shape = RoundedCornerShape(100.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(variant, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                if (filteredComments.isEmpty()) {
                    Text(
                        "未匹配到包含“$normalizedQuery”的最终对话。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val shownComments = if (showAllComments || normalizedQuery.isNotEmpty() || filteredComments.size <= 4) {
                        filteredComments
                    } else {
                        filteredComments.take(4)
                    }
                    shownComments.forEachIndexed { cIdx, fc ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            if (speakerRef != null) {
                                ActorAvatar(
                                    presentation = speakerPresentation,
                                    tier = ActorAvatarTier.SM,
                                    testTag = "tea-party-comment-avatar:$cIdx",
                                )
                            }
                            GameStyleDialogueFrame(
                                palette = palette,
                                speakerLabel = actorDisplayName.ifBlank { "第 4 轮对话" },
                                speakerSlot = 0,
                                useAltSurface = cIdx % 2 == 1,
                                badges = listOfNotNull(fc.variant?.takeIf { it.isNotBlank() }),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    fc.commentZh,
                                    style = gameDialogueBodyStyle(MaterialTheme.typography.bodyMedium),
                                    color = palette.textPrimary,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    fc.validAnswers.forEach { ans ->
                                        Surface(
                                            shape = RoundedCornerShape(100.dp),
                                            color = highPal.container,
                                            contentColor = highPal.content,
                                            border = BorderStroke(1.dp, highPal.bar.copy(alpha = 0.4f)),
                                        ) {
                                            Text(
                                                "推荐反应：$ans",
                                                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (filteredComments.size > 4 && normalizedQuery.isEmpty()) {
                        TextButton(
                            onClick = { showAllComments = !showAllComments },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("tea-party-comments-show-all"),
                        ) {
                            Text(if (showAllComments) "收起终轮对话（仅看前 4 句）" else "展开全部 ${filteredComments.size} 句终轮对话")
                        }
                    }
                }
            }
        }
}

@Composable
private fun GamePackAdviceBoxCard(
    gameId: String,
    actorName: String,
    actorEntryId: String?,
    questions: List<GamePackAdviceQuestion>,
    expanded: Boolean,
    onToggle: () -> Unit,
    resolveActors: suspend (List<ActorRef>) -> Map<String, ActorPresentation>,
) {
    val highPal = statTierPalette(StatRatingTier.HIGH)
    val palette = rememberGameDialoguePalette(gameId)
    val speakerRef = remember(gameId, actorEntryId, actorName) {
        ActorRef(gameId = gameId, canonicalId = actorEntryId, displayName = actorName)
    }
    val actorRefs = remember(speakerRef, gameId) {
        buildList {
            add(speakerRef)
            addAll(protagonistChoiceActors(gameId))
        }
    }
    val presentations by produceState<Map<String, ActorPresentation>>(emptyMap(), actorRefs) {
        value = resolveActors(actorRefs)
    }
    val speakerPresentation = presentations[speakerRef.stableCacheKey]
    CollapsibleEditorialCard(
        title = "烦恼信箱投书答案",
        expanded = expanded,
        onToggle = onToggle,
        modifier = Modifier.fillMaxWidth().testTag("character-advice-box"),
        badge = "${questions.size} 封",
        headerTag = "character-advice-box-toggle",
    ) {
        questions.forEachIndexed { idx, aq ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    ActorAvatar(
                        presentation = speakerPresentation,
                        tier = ActorAvatarTier.SM,
                        testTag = "advice-box-avatar:$idx",
                    )
                    GameStyleDialogueFrame(
                        palette = palette,
                        speakerLabel = actorName,
                        speakerSlot = 0,
                        useAltSurface = idx % 2 == 1,
                        badges = listOf(aq.part),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            aq.question,
                            style = gameDialogueBodyStyle(MaterialTheme.typography.bodyMedium),
                            color = palette.textPrimary,
                        )
                    }
                }
                GamePackProtagonistChoiceStrip(
                    gameId = gameId,
                    resolvedActors = presentations,
                    accentColor = palette.choiceAccent,
                    label = "你的建议 · 主角选择",
                    testTag = "advice-protagonist-choice:$idx",
                )
                aq.options.forEach { opt ->
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (opt.isBest) highPal.container else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = if (opt.isBest) BorderStroke(1.dp, highPal.bar.copy(alpha = 0.4f)) else null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                opt.text,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (opt.isBest) highPal.content else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (opt.isBest) {
                                Spacer(Modifier.width(8.dp))
                                EditorialBadge(
                                    text = "正确答案",
                                    containerColor = highPal.bar.copy(alpha = 0.16f),
                                    contentColor = highPal.content,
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
private fun GamePackProtagonistChoiceStrip(
    gameId: String,
    resolvedActors: Map<String, ActorPresentation>,
    accentColor: Color,
    label: String,
    testTag: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = accentColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProtagonistChoiceAvatarPair(
                gameId = gameId,
                resolvedActors = resolvedActors,
                compact = true,
                accentColor = accentColor,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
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

@Composable
private fun GamePackLostItemsCard(
    items: List<GamePackLostItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    CollapsibleEditorialCard(
        title = "失物归属",
        expanded = expanded,
        onToggle = onToggle,
        modifier = Modifier.fillMaxWidth().testTag("character-lost-items"),
        badge = "${items.size} 件",
        headerTag = "character-lost-items-toggle",
    ) {
        items.forEach { li ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(li.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    if (li.clue.isNotBlank()) {
                        Text(li.clue, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun GamePackGenericHeaderCard(game: CompanionGame, current: GamePackEntryDetail) {
    EditorialCard {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isSupportDual = current.summary.categoryId == "supports" && current.images.size >= 2
            val imgPath = current.summary.imageAsset
            if (isSupportDual) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ActorAvatar(
                        fullAssetPath = current.images[0].assetPath,
                        displayName = current.summary.title,
                        tier = ActorAvatarTier.MD,
                        sizeOverride = 56.dp,
                    )
                    Text("×", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    ActorAvatar(
                        fullAssetPath = current.images[1].assetPath,
                        displayName = current.summary.title,
                        tier = ActorAvatarTier.MD,
                        sizeOverride = 56.dp,
                    )
                }
            } else if (imgPath != null) {
                FramedGamePackImage(
                    assetPath = imgPath,
                    contentDescription = current.summary.title,
                    size = 88.dp,
                )
            } else {
                GamePackSemanticBadgeTile(
                    gameId = game.id,
                    categoryId = current.summary.categoryId,
                    title = current.summary.title,
                    subtitle = current.summary.subtitle,
                    size = 84.dp,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(current.summary.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                val hasChineseTitle = current.summary.title.any { it in '\u4E00'..'\u9FFF' }
                if (!hasChineseTitle) {
                    val altNames = listOfNotNull(current.summary.titleJa)
                        .distinct()
                        .filter { it != current.summary.title }
                    if (altNames.isNotEmpty()) {
                        Text(
                            altNames.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (current.summary.subtitle.isNotBlank()) {
                    Text(
                        current.summary.subtitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (current.isCommunityOpinion) {
                    EditorialBadge(
                        text = "社区主观观点",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun GamePackSmartSectionCard(
    game: CompanionGame,
    categoryId: String,
    section: GamePackDetailSection,
    benchmarks: GameStatBenchmarks,
) {
    when {
        categoryId == "classes" && section.title == "基础能力" -> {
            val (meta, tiles) = splitMetaAndStats(section.fields)
            RatedStatGridCard(
                title = section.title,
                gameShortTitle = game.shortTitle,
                metricKind = StatMetricKind.CLASS_BASE_STAT,
                benchmarks = benchmarks,
                stats = tiles,
                metaBadges = meta,
            )
            return
        }
        categoryId == "classes" && section.title == "成长补正" -> {
            val tiles = section.fields.map { StatTileEntry(it.label, it.value, it.value) }
            RatedStatGridCard(
                title = section.title,
                gameShortTitle = game.shortTitle,
                metricKind = StatMetricKind.CLASS_GROWTH_MODIFIER,
                benchmarks = benchmarks,
                stats = tiles,
            )
            return
        }
        section.title in setOf("转职能力补正", "下马能力变化", "满级属性加成（Lv.5）", "初始属性加成（Lv.1）") &&
            section.fields.any { parseStatNumeric(it.value) != null } -> {
            val tiles = section.fields.map { StatTileEntry(it.label, it.value, it.value) }
            RatedStatGridCard(
                title = section.title,
                gameShortTitle = game.shortTitle,
                metricKind = StatMetricKind.CAP_MODIFIER,
                benchmarks = benchmarks,
                stats = tiles,
            )
            return
        }
        section.title in setOf("能力上限", "属性加成") && section.fields.all { parseStatNumeric(it.value) != null } -> {
            CompactNumericGridCard(
                title = section.title,
                items = section.fields.map { it.label to it.value },
            )
            return
        }
    }

    val numericFields = section.fields.filter { f ->
        f.label in NUMERIC_COMBAT_LABELS && (
            parseStatNumeric(f.value) != null ||
                (f.label in FLEX_COMBAT_LABELS && f.value.isNotBlank() && f.value.length <= 16)
            )
    }
    val showCombatGrid = numericFields.size >= 3 || (numericFields.size >= 2 && numericFields.any { it.label == "射程" })
    val otherFields = section.fields.filterNot { it in numericFields }
    val isBulky = section.fields.size >= 6 || section.fields.sumOf { it.value.length } >= 260
    var expanded by rememberSaveable(categoryId, section.title, section.fields.size) { mutableStateOf(true) }
    val cardBody: @Composable ColumnScope.() -> Unit = {
        if (showCombatGrid) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cols = if (maxWidth >= 560.dp) 4 else 3
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    numericFields.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { f ->
                                val isRange = f.label == "射程"
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    color = if (isRange) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isRange) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            f.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isRange) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                        Text(
                                            f.value,
                                            style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                                            color = if (isRange) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        val remaining = if (showCombatGrid) otherFields else section.fields
        if (remaining.isNotEmpty()) {
            GamePackCompactFieldsGrid(remaining)
        }
    }
    if (isBulky) {
        CollapsibleEditorialCard(
            title = section.title,
            badge = "${section.fields.size} 项",
            expanded = expanded,
            onToggle = { expanded = !expanded },
        ) {
            cardBody()
        }
    } else {
        EditorialCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(section.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                cardBody()
            }
        }
    }
}

@Composable
private fun GamePackCompactFieldsGrid(fields: List<GamePackDetailField>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var idx = 0
        while (idx < fields.size) {
            val cur = fields[idx]
            val isLong = cur.value.length > 22 || '\n' in cur.value || cur.label.contains("说明") || cur.label.contains("效果") || cur.label.contains("备注") || cur.label.contains("条件")
            if (isLong) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(cur.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(cur.value, style = MaterialTheme.typography.bodyMedium.tabularNumbers())
                    }
                }
                idx++
            } else {
                val nxt = fields.getOrNull(idx + 1)?.takeUnless { f ->
                    f.value.length > 22 || '\n' in f.value || f.label.contains("说明") || f.label.contains("效果") || f.label.contains("备注") || f.label.contains("条件")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactFactTile(cur, Modifier.weight(1f))
                    if (nxt != null) CompactFactTile(nxt, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                }
                idx += if (nxt != null) 2 else 1
            }
        }
    }
}

@Composable
private fun CompactFactTile(field: GamePackDetailField, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(field.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(field.value, style = MaterialTheme.typography.bodyMedium.tabularNumbers(), fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun GamePackGalleryCard(current: GamePackEntryDetail) {
    EditorialCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("相关立绘与图像", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(current.images, key = { it.assetPath }) { img ->
                    Column(
                        Modifier.width(104.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FramedGamePackImage(
                            assetPath = img.assetPath,
                            contentDescription = "${current.summary.title} · ${img.roleLabel}",
                            size = 96.dp,
                        )
                        Text(
                            img.roleLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GamePackRecruitmentDetailCard(current: GamePackEntryDetail) {
    val allFields = current.sections.flatMap { it.fields }
    val fieldMap = allFields.associate { it.label to it.value }
    val routes = fieldMap["可用路线"]
    val house = fieldMap["所属学级 / 阵营"] ?: fieldMap["归属分类"]
    val method = fieldMap["招募方式"]
    val chapter = fieldMap["最早加入章节"] ?: fieldMap["首次登场"]
    val statReq = fieldMap["属性门槛"]
    val skillReq = fieldMap["技能门槛"]
    val tips = fieldMap["招募贴士"] ?: fieldMap["规则说明"]
    val supportRule = fieldMap["计算公式"]

    EditorialCard(modifier = Modifier.fillMaxWidth().testTag("recruitment-detail-card")) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("招募与入队攻略", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                house?.let { EditorialBadge(text = it) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            routes?.let {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("可用路线", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RouteAvailabilityBadgesRow(it)
                }
            }
            val requirementTiles = buildList {
                method?.let { add(GamePackDetailField("招募方式", it)) }
                chapter?.let { add(GamePackDetailField("加入时机", it)) }
                statReq?.let { add(GamePackDetailField("属性门槛", it)) }
                skillReq?.let { add(GamePackDetailField("技能门槛", it)) }
            }
            if (requirementTiles.isNotEmpty()) {
                GamePackCompactFieldsGrid(requirementTiles)
            }
            tips?.takeIf { it.isNotBlank() }?.let { note ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("招募说明与要点", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(note, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            supportRule?.takeIf { it.isNotBlank() }?.let { rule ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("支援等级降门槛机制", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text(rule, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun GamePackSupportDialogueCard(
    game: CompanionGame,
    repository: GamePackRepository,
    entryId: String,
    conversations: List<SupportRankConversation>,
    participantActors: List<ActorRef> = emptyList(),
) {
    var selectedRank by rememberSaveable(entryId) { mutableStateOf(conversations.first().rank) }
    var textExpanded by rememberSaveable(entryId, selectedRank) { mutableStateOf(true) }
    var openModeName by rememberSaveable(entryId, selectedRank) { mutableStateOf(DialogueMode.SEQUENTIAL.name) }
    var forceOpenMode by rememberSaveable(entryId, selectedRank) { mutableStateOf(false) }
    val openMode = runCatching { DialogueMode.valueOf(openModeName) }.getOrDefault(DialogueMode.SEQUENTIAL)
    val active = conversations.firstOrNull { it.rank == selectedRank } ?: conversations.first()

    val editions = remember(conversations, game.id, repository.catalog.contentVersion) {
        listOf(
            DialogueEditionOption(
                languageTag = "zh-CN",
                shortLabel = "中",
                languageLabel = "简体中文 · 原生资料",
                sourceTitle = "${game.shortTitle} · 支援对话实录",
                sourceUrl = "",
                sourceRevision = repository.catalog.contentVersion,
                isMachineTranslated = false,
                conversations = conversations,
            ),
        )
    }

    EditorialCard(modifier = Modifier.fillMaxWidth().testTag("support-dialogue-card")) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("支援对话原文", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                EditorialBadge(text = "${active.lines.size} 句")
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                conversations.forEach { conv ->
                    val sel = conv.rank == active.rank
                    Surface(
                        onClick = { selectedRank = conv.rank },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { selected = sel }.testTag("support-rank:${conv.rank}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            1.dp,
                            if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Box(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text("${conv.rank} 级支援", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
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
                            openModeName = DialogueMode.SEQUENTIAL.name
                            forceOpenMode = true
                            textExpanded = true
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("support-dialogue-toggle"),
                ) { Text(if (textExpanded) "收起对话" else "展开对话") }

                if (!textExpanded) {
                    OutlinedButton(
                        onClick = {
                            openModeName = DialogueMode.ILLUSTRATED_FULL_TEXT.name
                            forceOpenMode = true
                            textExpanded = true
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("support-dialogue-open-fulltext"),
                    ) {
                        Text("图文全文浏览")
                    }
                }
            }
            if (textExpanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                UnifiedDialogueReader(
                    gameId = game.id,
                    pairOrSourceId = entryId,
                    editions = editions,
                    resolveActors = { refs -> withContext(Dispatchers.IO) { repository.resolveActors(refs) } },
                    variantKey = active.variantLabel.orEmpty(),
                    confirmedPairParticipants = participantActors,
                    initialRank = active.rank,
                    initialMode = openMode,
                    forceInitialMode = forceOpenMode,
                    showRankSelector = false,
                    turnTagPrefix = "support-dialogue-turn",
                    onRankChanged = { newRank -> selectedRank = newRank },
                    onRequestCollapse = { textExpanded = false },
                    testTagPrefix = "game-pack-unified-reader",
                )
            }
        }
    }
}

@Composable
private fun GamePackRelationsCard(current: GamePackEntryDetail, onOpenEntry: (String) -> Unit) {
    var expanded by rememberSaveable(current.summary.id) { mutableStateOf(current.relations.size <= 5) }
    CollapsibleEditorialCard(
        title = "关联条目",
        badge = "${current.relations.size} 项",
        expanded = expanded,
        onToggle = { expanded = !expanded },
        headerTag = "game-pack-relations",
    ) {
        current.relations.forEach { rel ->
            OutlinedButton(
                onClick = { onOpenEntry(rel.targetId) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .testTag("game-pack-relation:${rel.relationType}:${rel.targetId}"),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rel.targetImageAsset?.let { iconPath ->
                        FramedGamePackImage(iconPath, rel.targetTitle, 34.dp)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text("${rel.relationType} · ${rel.targetTitle}", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

private fun splitMetaAndStats(fields: List<GamePackDetailField>): Pair<List<Pair<String, String>>, List<StatTileEntry>> {
    val meta = mutableListOf<Pair<String, String>>()
    val stats = mutableListOf<StatTileEntry>()
    fields.forEach { f ->
        if (f.label in META_STAT_LABELS) {
            meta += f.label to f.value
        } else {
            stats += StatTileEntry(f.label, f.value, f.value)
        }
    }
    return meta to stats
}

private val META_STAT_LABELS = setOf("初始等级", "内置等级", "移动力", "初始SP", "等级", "SP")
private val NUMERIC_COMBAT_LABELS = setOf(
    "射程", "等级", "所需武器等级", "使用次数", "耐久消耗", "威力", "命中", "必杀", "回避", "必避", "重量", "耐久", "价格", "售出价格",
    "移动力", "继承 SP", "所需金钱", "铁晶石", "钢晶石", "银晶石",
    "HP", "力量", "魔力", "技巧", "速度", "幸运", "防守", "魔防", "魅力", "体格",
)
private val FLEX_COMBAT_LABELS = setOf("射程", "等级", "所需武器等级", "使用次数", "耐久", "耐久消耗")

@Composable
internal fun GamePackGuidesScreen(
    game: CompanionGame,
    packState: GamePackLibraryState,
    onRetry: () -> Unit,
    onOpenCategory: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            ScreenHeading("${game.shortTitle} 攻略专辑", "按游戏特色机制与路线系统分组查阅。")
        }
        when (packState) {
            GamePackLibraryState.Idle, GamePackLibraryState.Loading -> item { LoadingPackage() }
            is GamePackLibraryState.Failed -> item { FailedPackage(packState.message, onRetry) }
            is GamePackLibraryState.Ready -> {
                val categoriesById = packState.repository.catalog.categories.associateBy { it.id }
                val sections = guideSectionsFor(game)
                sections.forEach { (heading, ids) ->
                    val cats = ids.mapNotNull(categoriesById::get)
                    if (cats.isNotEmpty()) {
                        item {
                            EditorialSectionHeader(title = heading)
                        }
                        items(cats.chunked(2), key = { "$heading:${it.first().id}" }) { rowCats ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                rowCats.forEach { cat ->
                                    GamePackCategoryTile(cat, Modifier.weight(1f)) { onOpenCategory(cat.id) }
                                }
                                if (rowCats.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun GamePackCategoryTile(
    category: GamePackCategory,
    modifier: Modifier = Modifier,
    tagPrefix: String = "game-pack-cat",
    onClick: () -> Unit,
) {
    EditorialCard(
        onClick = onClick,
        modifier = modifier.heightIn(min = 104.dp).testTag("$tagPrefix:${category.id}"),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val catIcon = category.iconAsset
                if (catIcon != null) {
                    FramedGamePackImage(
                        assetPath = catIcon,
                        contentDescription = category.title,
                        size = 36.dp,
                    )
                } else {
                    Icon(iconForCategory(category.id), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                EditorialBadge(text = "${category.recordCount} 条")
            }
            Text(category.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (category.description.isNotBlank()) {
                Text(category.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun GamePackEntryRowCard(
    game: CompanionGame,
    entry: GamePackEntrySummary,
    onClick: () -> Unit,
) {
    val isChar = entry.categoryId == "characters"
    val subParts = if (isChar && " · " in entry.subtitle) entry.subtitle.split(" · ", limit = 2) else null
    val factionTag = subParts?.firstOrNull()?.takeIf { it.isNotBlank() }
    val restSubtitle = subParts?.getOrNull(1) ?: entry.subtitle

    EditorialCard(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag("game-pack-entry:${entry.id}")) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val imgPath = entry.imageAsset
            if (imgPath != null) {
                FramedGamePackImage(
                    assetPath = imgPath,
                    contentDescription = entry.title,
                    size = 58.dp,
                )
            } else {
                GamePackSemanticBadgeTile(
                    gameId = game.id,
                    categoryId = entry.categoryId,
                    title = entry.title,
                    subtitle = entry.subtitle,
                    size = 58.dp,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (factionTag != null) {
                    val v = factionVisualFor(game.id, factionTag)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            color = v.container,
                            contentColor = v.content,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    painter = painterResource(v.iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = v.accent,
                                )
                                Text(factionTag, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (restSubtitle.isNotBlank()) {
                            Text(
                                restSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else if (entry.subtitle.isNotBlank()) {
                    Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("查看", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun GamePackPageBar(
    page: GamePackPage,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = onPrev, enabled = page.hasPrevious, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("上一页")
        }
        val from = page.offset + 1
        val to = (page.offset + page.entries.size).coerceAtLeast(from)
        Text(
            "第 $from–$to / 共 ${page.totalMatches} 条",
            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onNext, enabled = page.hasNext, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("下一页")
        }
    }
}

@Composable
internal fun FramedGamePackImage(
    assetPath: String,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp,
    loadedImageTestTag: String? = null,
) {
    Surface(
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        GamePackAssetImage(
            assetPath = assetPath,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize().padding(4.dp),
            loadedImageTestTag = loadedImageTestTag,
        )
    }
}

@Composable
internal fun GamePackAssetImageOrFallback(
    assetPath: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, assetPath, context) {
        value = withContext(Dispatchers.IO) {
            try {
                context.assets.open(assetPath).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }
    val img = bitmap
    if (img != null) {
        Image(img, contentDescription = contentDescription, modifier = modifier, contentScale = ContentScale.Fit)
    } else {
        fallback()
    }
}

@Composable
internal fun GamePackAssetImage(
    assetPath: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    loadedImageTestTag: String? = null,
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, assetPath, context) {
        value = withContext(Dispatchers.IO) {
            try {
                context.assets.open(assetPath).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }
    bitmap?.let { img ->
        Image(img, contentDescription = contentDescription,
            modifier = modifier.then(loadedImageTestTag?.let { Modifier.testTag(it) } ?: Modifier),
            contentScale = ContentScale.Fit)
    } ?: Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(10.dp),
    ) {}
}

private fun featuredCategoryIdsFor(game: CompanionGame): List<String> = when (game) {
    CompanionGame.ENGAGE -> listOf("emblems", "bond-rings", "engravings", "characters", "classes", "community-skill-ratings")
    CompanionGame.THREE_HOUSES -> listOf("characters", "recruitment", "classes", "supports", "battalions", "chapters")
    CompanionGame.FORTUNES_WEAVE -> emptyList()
}

private fun guideSectionsFor(game: CompanionGame): List<Pair<String, List<String>>> = when (game) {
    CompanionGame.ENGAGE -> listOf(
        "纹章士与戒指系统" to listOf("emblems", "bond-rings", "engravings", "skills", "community-skill-ratings"),
        "角色、职业与关卡" to listOf("characters", "classes", "chapters", "paralogues", "dlc-chapters", "dlc-characters"),
        "索拉涅尔与数值规则" to listOf("country-investment", "gifts", "meals", "well-drops", "animal-drops", "game-mechanics", "growth-mechanics"),
    )
    CompanionGame.THREE_HOUSES -> listOf(
        "学级、路线与招募" to listOf("routes", "characters", "recruitment", "chapters", "dlc"),
        "培养、职业与战斗" to listOf("classes", "crests", "skills", "battalions", "equipment"),
        "修道院与支援系统" to listOf("supports", "social", "monastery", "mechanics"),
    )
    CompanionGame.FORTUNES_WEAVE -> emptyList()
}

private fun iconForCategory(categoryId: String): ImageVector = when {
    "emblem" in categoryId || "crest" in categoryId -> Icons.Outlined.WorkspacePremium
    "bond" in categoryId || "support" in categoryId -> Icons.Outlined.Groups
    "char" in categoryId || "recruit" in categoryId -> Icons.Outlined.Person
    "chapter" in categoryId || "route" in categoryId || "battle" in categoryId || "paralogue" in categoryId -> Icons.Outlined.Map
    "skill" in categoryId || "engraving" in categoryId || "mechanic" in categoryId || "growth" in categoryId -> Icons.Outlined.AutoFixHigh
    "rating" in categoryId || "achieve" in categoryId -> Icons.Outlined.MilitaryTech
    "item" in categoryId || "weapon" in categoryId || "equip" in categoryId || "gift" in categoryId -> Icons.Outlined.Inventory2
    else -> Icons.Outlined.Book
}
