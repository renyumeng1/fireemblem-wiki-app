package com.fireemblem.companion.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fireemblem.companion.content.ActorArtResolutionStatus
import com.fireemblem.companion.content.ActorPresentation
import com.fireemblem.companion.content.ActorRef
import com.fireemblem.companion.content.CharacterReactionQuote
import com.fireemblem.companion.content.CompanionGame
import com.fireemblem.companion.content.GameDataV1Repository
import com.fireemblem.companion.content.GamePackPageRequest
import com.fireemblem.companion.content.SupportDialogueLine
import com.fireemblem.companion.content.SupportRankConversation
import com.fireemblem.companion.content.WikiDatabaseRepository
import com.fireemblem.companion.ui.theme.FireEmblemTheme
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UnifiedDialogueReaderUxTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var root: File
    private lateinit var context: Context

    @Before
    fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        root = Files.createTempDirectory(target.cacheDir.toPath(), "unified-reader-").toFile()
        context = object : ContextWrapper(target) {
            override fun getNoBackupFilesDir() = File(root, "no-backup").apply { mkdirs() }
            override fun getFilesDir() = File(root, "files").apply { mkdirs() }
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int) =
                target.getSharedPreferences("${root.name}-$name", mode)
        }
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Composable
    private fun TestSurface(
        appearanceOverride: AppAppearanceMode = AppAppearanceMode.LIGHT,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        val cur = LocalDensity.current
        FireEmblemTheme(appearanceOverride = appearanceOverride) {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalDensity provides Density(cur.density, fontScale),
            ) {
                Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun sequentialAndFullTextModeTransitionsPreservePositionAndBranches() {
        val editions = listOf(
            DialogueEditionOption(
                languageTag = "zh-CN",
                shortLabel = "中",
                languageLabel = "简体中文",
                sourceTitle = "风花雪月测试台词",
                sourceUrl = "https://example.invalid/th",
                sourceRevision = "rev-test-1",
                conversations = listOf(
                    SupportRankConversation(
                        rank = "C",
                        lines = listOf(
                            SupportDialogueLine("贝雷特", "第一句开场白。", speakerActorId = "char:byleth", speakerVariant = "male"),
                            SupportDialogueLine("选项", "选择回答A", kind = "choice", branchTag = "NCA", branchOption = "A", branchPhase = "PROMPT"),
                            SupportDialogueLine("选项", "选择回答B", kind = "choice", branchTag = "NCB", branchOption = "B", branchPhase = "PROMPT"),
                            SupportDialogueLine("艾黛尔贾特", "分支A回复。", speakerActorId = "char:edelgard", branchTag = "ACA", branchOption = "A", branchPhase = "REPLY"),
                            SupportDialogueLine("艾黛尔贾特", "分支B回复。", speakerActorId = "char:edelgard", branchTag = "ACB", branchOption = "B", branchPhase = "REPLY"),
                            SupportDialogueLine("帝国兵", "通用士兵台词。", isGenericSpeaker = true),
                        ),
                    ),
                    SupportRankConversation(
                        rank = "B",
                        lines = listOf(
                            SupportDialogueLine("艾黛尔贾特", "B级支援开场。", speakerActorId = "char:edelgard"),
                        ),
                    ),
                ),
            ),
        )
        val participants = listOf(
            ActorRef("three-houses", "char:byleth", "male", "贝雷特"),
            ActorRef("three-houses", "char:edelgard", "", "艾黛尔贾特"),
        )
        compose.setContent {
            TestSurface(appearanceOverride = AppAppearanceMode.DARK, fontScale = 1.3f) {
                UnifiedDialogueReader(
                    gameId = "three-houses",
                    pairOrSourceId = "test-pair-th",
                    editions = editions,
                    resolveActors = { refs ->
                        refs.associate {
                            it.stableCacheKey to ActorPresentation(
                                ref = it,
                                fullAssetPath = null,
                                status = if (it.isGenericNpc) ActorArtResolutionStatus.GENERIC_NPC else ActorArtResolutionStatus.NO_SOURCE_ART,
                            )
                        }
                    },
                    confirmedPairParticipants = participants,
                )
            }
        }

        // Starts at turn 0 in Sequential mode; previous is disabled, next is enabled
        compose.onNodeWithTag("dialogue-prev-btn").assertIsNotEnabled()
        compose.onNodeWithTag("dialogue-next-btn").assertIsEnabled()
        compose.onNodeWithText("第一句开场白。").assertIsDisplayed()

        // Step next to the verified choice point. Playback waits for an explicit option.
        compose.onNodeWithTag("dialogue-next-btn").performClick()
        compose.onNodeWithTag("dialogue-next-btn").assertIsNotEnabled()
        compose.onNodeWithText("请在下方选择回应，选定后将只播放对应分支。").assertIsDisplayed()
        compose.onNodeWithTag("dialogue-choice-option:1:A").assertIsDisplayed()
        compose.onNodeWithTag("dialogue-choice-option:1:B").assertIsDisplayed()

        // Full-text keeps one readable route with protagonist duo avatar and folds alternatives at the choice point.
        compose.onNodeWithTag("dialogue-mode:fulltext").performClick()
        compose.onNodeWithTag("dialogue-fulltext-list").assertIsDisplayed()
        compose.onNodeWithTag("dialogue-choice-protagonist-avatar:1").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("查看其他回应（1）").performScrollTo().performClick()
        compose.onNodeWithTag("dialogue-play-alternate:1:B").performScrollTo().assertIsDisplayed()

        // Explicitly play the alternative -> sequential mode adopts only that branch.
        compose.onNodeWithTag("dialogue-play-alternate:1:B").performClick()
        compose.onNodeWithText("分支B回复。").assertIsDisplayed()

        // Returning to the choice shows the selected B prompt rather than duplicating option A.
        compose.onNodeWithTag("dialogue-prev-btn").performClick()
        compose.onNode(
            hasText("选择回答B") and hasAnyAncestor(hasTestTag("dialogue-advance-surface")),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        compose.onNodeWithTag("dialogue-next-btn").assertIsEnabled()
        compose.onNodeWithTag("dialogue-next-btn").performClick()
        compose.onNodeWithText("分支B回复。").assertIsDisplayed()

        // Next reaches the shared continuation, then offers the B-rank continuation.
        compose.onNodeWithTag("dialogue-next-btn").performClick()
        compose.onNodeWithText("通用士兵台词。").assertIsDisplayed()
        compose.onNodeWithTag("dialogue-next-rank-btn").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("dialogue-next-rank-btn").performClick()
        compose.onNodeWithText("B级支援开场。").assertIsDisplayed()
    }

    @Test
    fun languageSwitchInReaderPreservesAlignedBranchAndShowsNoticeOnUnalignedEdition() {
        fun alignedLines(prefix: String) = listOf(
            SupportDialogueLine("选项", "$prefix 选A", kind = "choice", branchTag = "NCA", branchOption = "A", branchPhase = "PROMPT", sourceLineId = "L0"),
            SupportDialogueLine("选项", "$prefix 选B", kind = "choice", branchTag = "NCB", branchOption = "B", branchPhase = "PROMPT", sourceLineId = "L1"),
            SupportDialogueLine("丹提", "$prefix A回应", speakerActorId = "char:dante", branchTag = "ACA", branchOption = "A", branchPhase = "REPLY", sourceLineId = "L2"),
            SupportDialogueLine("丹提", "$prefix B回应", speakerActorId = "char:dante", branchTag = "ACB", branchOption = "B", branchPhase = "REPLY", sourceLineId = "L3"),
            SupportDialogueLine("丹提", "$prefix 汇合", speakerActorId = "char:dante", branchPhase = "MERGE", sourceLineId = "L4"),
        )
        val editions = listOf(
            DialogueEditionOption(
                languageTag = "zh-Hans",
                shortLabel = "中",
                languageLabel = "中文译文",
                sourceTitle = "测试中文",
                sourceUrl = "https://example.invalid/zh",
                sourceRevision = "rev-1",
                conversations = listOf(SupportRankConversation("A", alignedLines("中"))),
            ),
            DialogueEditionOption(
                languageTag = "en",
                shortLabel = "英",
                languageLabel = "官方英语",
                sourceTitle = "Test EN",
                sourceUrl = "https://example.invalid/en",
                sourceRevision = "rev-1",
                conversations = listOf(SupportRankConversation("A", alignedLines("EN"))),
            ),
            DialogueEditionOption(
                languageTag = "ja",
                shortLabel = "日",
                languageLabel = "日语原文",
                sourceTitle = "Test JA",
                sourceUrl = "https://example.invalid/ja",
                sourceRevision = "rev-1",
                conversations = listOf(
                    SupportRankConversation(
                        "A",
                        listOf(
                            SupportDialogueLine("ダンテ", "別の構造1", speakerActorId = "char:dante", sourceLineId = "JP0"),
                            SupportDialogueLine("ダンテ", "別の構造2", speakerActorId = "char:dante", sourceLineId = "JP1"),
                        ),
                    ),
                ),
            ),
        )
        compose.setContent {
            TestSurface {
                UnifiedDialogueReader(
                    gameId = "fortunes-weave",
                    pairOrSourceId = "test-lang-switch",
                    editions = editions,
                    resolveActors = { refs ->
                        refs.associate {
                            it.stableCacheKey to ActorPresentation(
                                ref = it,
                                fullAssetPath = null,
                                status = ActorArtResolutionStatus.NO_SOURCE_ART,
                            )
                        }
                    },
                )
            }
        }
        compose.onNodeWithTag("dialogue-choice-option:0:B").performClick()
        compose.onNodeWithText("中 B回应").assertIsDisplayed()
        compose.onNodeWithTag("dialogue-next-btn").performClick()
        compose.onNodeWithText("中 汇合").assertIsDisplayed()

        // Switch zh -> en: aligned turn index & selected branch must survive recomposition.
        compose.onNodeWithTag("dialogue-lang-toggle").performClick()
        compose.onNodeWithText("EN 汇合").assertIsDisplayed()
        compose.onNodeWithTag("dialogue-prev-btn").performClick()
        compose.onNodeWithText("EN B回应").assertIsDisplayed()

        // Switch en -> ja (unaligned): must reset cleanly to turn 0 and display status notice.
        compose.onNodeWithTag("dialogue-lang-toggle").performClick()
        compose.onNodeWithText("別の構造1").assertIsDisplayed()
        compose.onNodeWithTag("dialogue-status-notice").assertIsDisplayed()
    }

    @Test
    fun threeHousesPairDiningQuotesAndEngageRafalCleanOmissionWorkAgainstRealPacks() {
        GameDataV1Repository.open(context, CompanionGame.THREE_HOUSES.id).use { thRepo ->
            val edelgard = thRepo.page(GamePackPageRequest(categoryId = "characters", query = "艾黛尔贾特", limit = 40))
                .entries.first { it.title.contains("艾黛尔贾特") }
            compose.setContent {
                TestSurface {
                    val quotes = thRepo.reactionQuotesForCharacter(edelgard.id)
                    assertTrue("Expected TH Edelgard verified quotes", quotes.isNotEmpty())
                    Column {
                        ActorQuoteShowcaseCard(
                            gameId = CompanionGame.THREE_HOUSES.id,
                            quotes = quotes,
                            resolveActors = { refs -> withContext(Dispatchers.IO) { thRepo.resolveActors(refs) } },
                            testTagPrefix = "th-quotes-card",
                        )
                        // Empty quotes must omit showcase cleanly without fabricating lines (Rafal/Nel contract)
                        ActorQuoteShowcaseCard(
                            gameId = CompanionGame.ENGAGE.id,
                            quotes = emptyList<CharacterReactionQuote>(),
                            resolveActors = { emptyMap() },
                            testTagPrefix = "empty-quotes-card",
                        )
                    }
                }
            }
            compose.onNodeWithTag("th-quotes-card").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("th-quotes-card-kind:dining_pair").performScrollTo().performClick()
            compose.onNodeWithTag("th-quotes-card-pair-avatar:0:0").performScrollTo().assertIsDisplayed()
            assertTrue(compose.onAllNodesWithTag("empty-quotes-card").fetchSemanticsNodes().isEmpty())
        }
    }

    @Test
    fun fwReactionQuotesRenderOfficialJpAndEnCleanlyAndMultiActorClusterCapsAtThreePlusOverflow() {
        WikiDatabaseRepository.open(context).use { fwRepo ->
            val dante = fwRepo.entry("characters:09a68b2a-2299-5c02-9a3f-cd17fd3475ef")
                ?: fwRepo.page(com.fireemblem.companion.content.WikiPageRequest(categoryId = "characters", query = "丹提", limit = 20))
                    .entries.first()
            val quotes = fwRepo.reactionQuotesForCharacter(dante.id)
            assertTrue("Expected FW Dante verified meal/gift quotes", quotes.isNotEmpty())

            val fakeActors = (1..5).map { idx ->
                ActorPresentation(
                    ref = ActorRef("fortunes-weave", "c$idx", displayName = "角色$idx"),
                    fullAssetPath = null,
                    status = ActorArtResolutionStatus.NO_SOURCE_ART,
                )
            }

            compose.setContent {
                TestSurface {
                    Column {
                        ActorQuoteShowcaseCard(
                            gameId = CompanionGame.FORTUNES_WEAVE.id,
                            quotes = quotes,
                            resolveActors = { refs -> withContext(Dispatchers.IO) { fwRepo.resolveActors(refs) } },
                            testTagPrefix = "fw-dante-quotes",
                        )
                        MultiActorAvatarCluster(
                            participants = fakeActors,
                            fallbackIcon = Icons.Outlined.Leaderboard,
                            testTag = "multi-cluster-test",
                        )
                    }
                }
            }
            compose.onNodeWithTag("fw-dante-quotes").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("fw-dante-quotes-lang-toggle").performScrollTo().assertIsDisplayed()
            compose.onNode(
                hasText("中 →", substring = true) and hasAnyAncestor(hasTestTag("fw-dante-quotes-lang-toggle")),
                useUnmergedTree = true,
            ).assertExists()
            if (compose.onAllNodesWithTag("fw-dante-quotes-show-all").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("fw-dante-quotes-show-all").performScrollTo().performClick()
            }
            compose.onNodeWithTag("fw-dante-quotes-toggle").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("fw-dante-quotes-toggle").performClick()
            compose.onNodeWithTag("multi-cluster-test").performScrollTo().assertIsDisplayed()
            compose.onNode(hasText("+2") and hasAnyAncestor(hasTestTag("multi-cluster-test"))).assertIsDisplayed()
        }
    }
}
