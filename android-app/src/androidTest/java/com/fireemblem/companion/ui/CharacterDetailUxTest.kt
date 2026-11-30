package com.fireemblem.companion.ui

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.swipe
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.core.view.WindowInsetsControllerCompat
import com.fireemblem.companion.content.CharacterLayoutOrderConfig
import com.fireemblem.companion.content.CharacterDetailLayoutDefaults
import com.fireemblem.companion.content.CompanionGame
import com.fireemblem.companion.content.GameDataV1Repository
import com.fireemblem.companion.content.GamePackPageRequest
import com.fireemblem.companion.content.GamePackRepository
import com.fireemblem.companion.content.SupportPairRequest
import com.fireemblem.companion.content.SkillMatrixItem
import com.fireemblem.companion.content.WikiDatabaseRepository
import com.fireemblem.companion.content.WikiPageRequest
import com.fireemblem.companion.ui.theme.FireEmblemTheme
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CharacterDetailUxTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var root: File
    private lateinit var context: Context

    @Before fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        root = Files.createTempDirectory(target.cacheDir.toPath(), "character-ux-").toFile()
        context = object : ContextWrapper(target) {
            override fun getNoBackupFilesDir() = File(root, "no-backup").apply { mkdirs() }
            override fun getFilesDir() = File(root, "files").apply { mkdirs() }
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int) =
                target.getSharedPreferences("${root.name}-$name", mode)
        }
    }

    @After fun tearDown() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .deleteSharedPreferences("${root.name}-personal-view")
        root.deleteRecursively()
    }

    @Composable
    private fun TestSurface(
        viewportWidthDp: Float? = null,
        fontScale: Float? = null,
        content: @Composable () -> Unit,
    ) {
        val view = LocalView.current
        val actualDensity = LocalDensity.current
        val windowWidthPx = LocalWindowInfo.current.containerSize.width.takeIf { it > 0 } ?: view.width
        val args = InstrumentationRegistry.getArguments()
        val requestedWidth = viewportWidthDp ?: args.getString("viewport_width_dp")?.toFloatOrNull()
        val requestedFontScale = fontScale ?: args.getString("test_font_scale")?.toFloatOrNull()
        val density = requestedWidth?.takeIf { it > 0f }?.let {
            maxOf(actualDensity.density, windowWidthPx / it)
        } ?: actualDensity.density
        SideEffect {
            (view.context as? android.app.Activity)?.let { activity ->
                WindowInsetsControllerCompat(activity.window, view).apply {
                    isAppearanceLightStatusBars = true
                    isAppearanceLightNavigationBars = true
                }
            }
        }
        CompositionLocalProvider(
            LocalContext provides context,
            LocalDensity provides Density(density, requestedFontScale?.takeIf { it > 0f } ?: actualDensity.fontScale),
        ) {
            FireEmblemTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
                }
            }
        }
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForDisplayedTag(tag: String) {
        waitForTag(tag)
        compose.waitUntil(15_000) {
            runCatching { compose.onNodeWithTag(tag).assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun clickTag(tag: String, scroll: Boolean = false) {
        if (scroll && (tag.startsWith("wiki-hub-tab:") || tag == "wiki-hub-customize-order")) {
            if (compose.onAllNodesWithTag("character-wiki-hub").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag("wiki-hub-tab-bar"))
            } else {
                compose.onNodeWithTag("wiki-hub-tab-bar").performScrollTo()
            }
        }
        if (scroll && compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag(tag))
        }
        waitForTag(tag)
        val node = compose.onNodeWithTag(tag)
        if (scroll) node.performScrollTo()
        node.performClick()
    }

    private fun capture(name: String) {
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("capture_character_ux_shots") != "true") return
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(target.getExternalFilesDir(null), "character_detail_ux_accept").apply { mkdirs() }
        val prefix = args.getString("shot_prefix") ?: "tablet"
        compose.waitForIdle()
        Thread.sleep(550)
        val bitmap = requireNotNull(
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot(),
        ) { "Device screenshot unavailable for $name" }
        File(directory, "${name.take(2)}_${prefix}_${name.drop(3)}.png").outputStream().use {
            assertTrue("Failed to write screenshot $name", bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }

    private fun dragBefore(source: String, target: String) {
        val handle = compose.onNodeWithTag("layout-drag:$source").performScrollTo()
        val sourceBounds = handle.fetchSemanticsNode().boundsInRoot
        val targetBounds = compose.onNodeWithTag("layout-row:$target").fetchSemanticsNode().boundsInRoot
        val delta = targetBounds.center.y - sourceBounds.center.y - 24f * context.resources.displayMetrics.density
        handle.performTouchInput {
            swipe(start = center, end = center + Offset(0f, delta), durationMillis = 650)
        }
        compose.waitForIdle()
    }

    private fun assertFirstRow(key: String) {
        compose.onNodeWithTag("layout-row:$key").assert(SemanticsMatcher("First row") { node ->
            node.config.getOrNull(SemanticsProperties.StateDescription)?.startsWith("第 1 项") == true
        })
    }

    @Test fun customizerRetainsDraftAcrossRecreationAndHonorsCancelResetAndGameIsolation() {
        val game = mutableStateOf(CompanionGame.FORTUNES_WEAVE)
        val visible = mutableStateOf(true)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            TestSurface {
                val settings = rememberCharacterDetailLayoutSettings(game.value.id)
                if (visible.value) {
                    CharacterLayoutCustomizerDialog(
                        gameId = game.value.id,
                        gameTitle = game.value.id,
                        currentConfig = settings.config,
                        onSave = settings.save,
                        onReset = settings.reset,
                        onDismiss = { visible.value = false },
                    )
                }
            }
        }

        CompanionGame.entries.forEach { selectedGame ->
            compose.runOnIdle { game.value = selectedGame; visible.value = true }
            dragBefore("tab:social", "tab:all")
            clickTag("layout-mode:sections")
            clickTag("layout-group:social")
            val firstSocialCard = CharacterDetailLayoutDefaults.groupsForGame(selectedGame.id)
                .first { it.tabKey == "social" }.cards.first().key
            dragBefore("sec:social:meals", "sec:social:$firstSocialCard")
            assertFirstRow("sec:social:meals")
            restoration.emulateSavedInstanceStateRestore()
            waitForTag("layout-row:sec:social:meals")
            assertFirstRow("sec:social:meals")
            clickTag("layout-mode:tabs")
            assertFirstRow("tab:social")
            assertFalse(CharacterDetailLayoutStore.read(context, selectedGame.id).isCustomized)
            compose.onNodeWithText("取消").performScrollTo().performClick()
            assertFalse(CharacterDetailLayoutStore.read(context, selectedGame.id).isCustomized)

            compose.runOnIdle { visible.value = true }
            dragBefore("tab:social", "tab:all")
            clickTag("layout-save", scroll = true)
            compose.waitForIdle()
            assertEquals("social", CharacterDetailLayoutStore.read(context, selectedGame.id).tabOrder.first())
            CompanionGame.entries.filter { it != selectedGame }.forEach {
                assertFalse("Settings leaked to ${it.id}", CharacterDetailLayoutStore.read(context, it.id).isCustomized)
            }
            compose.runOnIdle { visible.value = true }
            clickTag("layout-reset-default", scroll = true)
            compose.waitForIdle()
            assertFalse(CharacterDetailLayoutStore.read(context, selectedGame.id).isCustomized)
        }
    }

    @Test fun fortunesWeaveSavedOrderAndSupportPairNavigationWorkWithBundledData() {
        WikiDatabaseRepository.open(context).use { repository ->
            val character = repository.page(WikiPageRequest(categoryId = "characters", query = "丹提"))
                .entries.first { it.title == "丹提" }
            val pair = requireNotNull(repository.supportPairs(
                SupportPairRequest(characterName = character.title, limit = 100),
            )).entries.first {
                it.dialogueCount > 0 && listOf(it.first, it.second).all { person -> person.wikiCharacterId != null } &&
                    repository.supportDialogueForPair(it.pairId).isNotEmpty()
            }
            val partner = if (pair.first.wikiCharacterId == character.id) pair.second else pair.first
            var openedId: String? = null
            val restoration = StateRestorationTester(compose)
            restoration.setContent {
                TestSurface {
                    WikiCatalogScreen(
                        repository = repository,
                        query = "",
                        selectedCategoryId = "characters",
                        selectedEntryId = character.id,
                        onQueryChange = {},
                        onOpenCategory = {},
                        onOpenEntry = { openedId = it },
                        onBackToCategories = {},
                        onCloseEntry = {},
                    )
                }
            }
            waitForTag("wiki-hub-customize-order")
            capture("01_fortunes_character_overview")
            clickTag("wiki-hub-customize-order")
            clickTag("layout-mode:sections")
            clickTag("layout-group:social")
            dragBefore("sec:social:supports", "sec:social:gifts")
            clickTag("layout-mode:tabs")
            dragBefore("tab:social", "tab:all")
            capture("02_fortunes_order_customizer")
            compose.onNodeWithTag("layout-save").performScrollTo().assertIsDisplayed()
            assertSortingActionTextFits()
            capture("17_fortunes_order_footer")
            clickTag("layout-save", scroll = true)
            clickTag("wiki-hub-tab:social", scroll = true)
            waitForTag("wiki-character-supports")
            waitForTag("wiki-character-gifts")
            assertEquals("supports", CharacterDetailLayoutStore.read(context, CompanionGame.FORTUNES_WEAVE.id)
                .sectionOrders.getValue("social").first())
            assertTrue(
                "Saved support order must be rendered above gifts",
                compose.onNodeWithTag("wiki-character-supports").getUnclippedBoundsInRoot().top <
                    compose.onNodeWithTag("wiki-character-gifts").getUnclippedBoundsInRoot().top,
            )
            capture("03_fortunes_reordered_social")
            restoration.emulateSavedInstanceStateRestore()
            waitForTag("wiki-hub-tab:social")
            compose.onNodeWithTag("wiki-hub-tab:social").assertIsSelected()
            clickTag("wiki-character-supports", scroll = true)
            clickTag("wiki-support-partner:${partner.displayName}", scroll = true)
            waitForTag("wiki-support-pair-dialog")
            waitForTag("support-transcript-card")
            compose.onNodeWithTag("support-transcript-source").performScrollTo().assertIsDisplayed()
            capture("04_fortunes_support_pair")
            clickTag("support-dialog-open-partner", scroll = true)
            compose.runOnIdle { assertEquals(partner.wikiCharacterId, openedId) }
        }
    }

    @Test fun threeHousesSupportOpensExactDialogueAndUsesSavedLayout() {
        verifyGamePackCharacter(CompanionGame.THREE_HOUSES, "亚修", "05", "06", "07")
    }

    @Test fun engageSupportShowsPairBonusesAndUsesSavedLayout() {
        verifyGamePackCharacter(CompanionGame.ENGAGE, "安娜", "08", "09", "10")
    }

    private fun verifyGamePackCharacter(
        game: CompanionGame,
        query: String,
        overviewShot: String,
        socialShot: String,
        pairShot: String,
    ) {
        GameDataV1Repository.open(context, game.id).use { repository ->
            val character = repository.page(GamePackPageRequest(categoryId = "characters", query = query, limit = 100))
                .entries.first { it.title.contains(query) }
            val data = requireNotNull(repository.entry(character.id)?.characterWiki)
            val partner = data.supportPartners.first {
                if (game == CompanionGame.THREE_HOUSES) it.supportEntryId != null
                else it.targetEntryId != null &&
                    repository.supportDialogueForCharacters(character.id, requireNotNull(it.targetEntryId)).isNotEmpty()
            }
            val selectedEntry = mutableStateOf<String?>(character.id)
            CharacterDetailLayoutStore.write(context, game.id, CharacterLayoutOrderConfig(
                tabOrder = listOf("social", "all", "overview", "skills", "academy", "archive"),
                sectionOrders = mapOf("social" to listOf("gifts", "supports", "meals", "lost_items")),
            ))
            compose.setContent {
                TestSurface {
                    GamePackCatalogScreen(
                        game = game,
                        repository = repository,
                        query = "",
                        selectedCategoryId = "characters",
                        selectedEntryId = selectedEntry.value,
                        onQueryChange = {},
                        onOpenCategory = {},
                        onOpenEntry = { selectedEntry.value = it },
                        onBackToCategories = {},
                        onCloseEntry = { selectedEntry.value = null },
                    )
                }
            }
            waitForTag("character-wiki-hub")
            compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag("wiki-hub-tab:social"))
            compose.onNodeWithTag("wiki-hub-tab:social").assertIsSelected()
            compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag("game-pack-pref-card:gift"))
            waitForTag("game-pack-pref-card:gift")
            capture("${overviewShot}_${game.id.replace('-', '_')}_saved_social")
            compose.onNodeWithTag("game-pack-pref-card:gift").performScrollTo().assertIsDisplayed()
            capture("${socialShot}_${game.id.replace('-', '_')}_gift_icons")
            val longestMeal = (data.likedMeals + data.dislikedMeals).maxByOrNull { it.name.length }
            if (longestMeal != null) {
                compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag("game-pack-pref-card:meal"))
                val nameNode = compose.onNodeWithText(longestMeal.name, useUnmergedTree = true)
                    .performScrollTo().assertIsDisplayed()
                val layouts = mutableListOf<TextLayoutResult>()
                nameNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertTrue("Meal names must remain readable without truncation: ${longestMeal.name}",
                    layouts.isNotEmpty() && layouts.none { it.hasVisualOverflow })
                capture("13_${game.id.replace('-', '_')}_meal_name_wrapping")
            }
            val partnerTag = "game-pack-support-partner:${partner.name}"
            compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag(partnerTag))
            val partnerNode = compose.onNodeWithTag(partnerTag).performScrollTo().assertIsDisplayed()
            capture("11_${game.id.replace('-', '_')}_partner_before_click")
            partnerNode.performClick()
            capture("12_${game.id.replace('-', '_')}_partner_after_click")
            if (game == CompanionGame.THREE_HOUSES) {
                compose.waitUntil(15_000) { selectedEntry.value == partner.supportEntryId }
                waitForTag("game-pack-entry-detail")
                compose.onNodeWithTag("game-pack-entry-detail").performScrollToNode(hasTestTag("support-participants-card"))
                compose.onNodeWithTag("support-participants-card").assertIsDisplayed()
                compose.onNodeWithTag("game-pack-entry-detail").performScrollToNode(hasTestTag("support-dialogue-card"))
                compose.onNodeWithTag("support-dialogue-card").assertIsDisplayed()
                assertTrue("Three Houses support starts collapsed",
                    compose.onAllNodesWithTag("support-dialogue-turn:0").fetchSemanticsNodes().isEmpty())
                clickTag("support-dialogue-toggle", scroll = true)
                waitForTag("support-dialogue-turn:0")
                compose.onNodeWithTag("support-dialogue-turn:0").performScrollTo().assertIsDisplayed()
                clickTag("support-dialogue-toggle", scroll = true)
                assertTrue(compose.onAllNodesWithTag("support-dialogue-turn:0").fetchSemanticsNodes().isEmpty())
                val supportDetail = requireNotNull(repository.entry(requireNotNull(partner.supportEntryId)))
                val gameplayInfo = supportDetail.sections.single { it.title == "支援信息" }
                val rank = gameplayInfo.fields.single { it.label == "支援等级" }
                compose.onNodeWithTag("game-pack-entry-detail").performScrollToNode(hasText(rank.label))
                compose.onNodeWithText(rank.label, useUnmergedTree = true).assertIsDisplayed()
                assertTrue("Recorded support ranks must remain in the player-facing information",
                    compose.onAllNodesWithText(rank.value, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
                val recordedRelations = supportDetail.relations
                assertTrue("The actual support page must keep its recorded related entries", recordedRelations.isNotEmpty())
                val expectedTargets = recordedRelations.associate { relation ->
                    relation.targetId to requireNotNull(repository.entry(relation.targetId)).summary
                }
                val relationTags = recordedRelations.associate { relation ->
                    "game-pack-relation:${relation.relationType}:${relation.targetId}" to relation.targetId
                }
                compose.onNodeWithTag("game-pack-entry-detail").performScrollToNode(hasTestTag("game-pack-relations"))
                compose.onNodeWithTag("game-pack-relations").assert(hasText("${recordedRelations.size} 项"))
                val renderedRows = compose.onAllNodes(SemanticsMatcher("Related-entry navigation row") {
                    it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("game-pack-relation:") == true
                }).fetchSemanticsNodes()
                val renderedTags = renderedRows.map { requireNotNull(it.config.getOrNull(SemanticsProperties.TestTag)) }
                assertEquals("Render every recorded relation without inventing an unresolved participant",
                    recordedRelations.size, renderedRows.size)
                assertEquals(relationTags.keys, renderedTags.toSet())
                assertEquals("Related navigation must preserve the repository's actual target ID set",
                    expectedTargets.keys, renderedTags.map { relationTags.getValue(it) }.toSet())
                recordedRelations.forEach { relation ->
                    val relationTag = "game-pack-relation:${relation.relationType}:${relation.targetId}"
                    compose.onNodeWithTag(relationTag).performScrollTo().assertIsDisplayed()
                    compose.onNodeWithText("${relation.relationType} · ${relation.targetTitle}", useUnmergedTree = true)
                        .assertIsDisplayed()
                    assertTrue("Source matching evidence belongs to provenance, not the related-character card",
                        relation.evidence.isBlank() || compose.onAllNodesWithText(relation.evidence, useUnmergedTree = true)
                            .fetchSemanticsNodes().isEmpty())
                    compose.onNodeWithTag(relationTag).performClick()
                    compose.waitUntil(15_000) { selectedEntry.value == relation.targetId }
                    val target = expectedTargets.getValue(relation.targetId)
                    if (target.categoryId == "characters") waitForGamePackCharacter(target.title)
                    compose.runOnIdle { selectedEntry.value = supportDetail.summary.id }
                    waitForTag("game-pack-entry-detail")
                    compose.onNodeWithTag("game-pack-entry-detail").performScrollToNode(hasTestTag("support-dialogue-card"))
                    assertTrue("Returning from a related entry must keep the support body collapsed",
                        compose.onAllNodesWithTag("support-dialogue-turn:0").fetchSemanticsNodes().isEmpty())
                    compose.onNodeWithTag("game-pack-entry-detail").performScrollToNode(hasTestTag("game-pack-relations"))
                }
            } else {
                waitForTag("engage-support-pair-dialog")
                waitForTag("support-transcript-card")
                waitForTag("support-dialog-open-partner")
                compose.runOnIdle { assertEquals(character.id, selectedEntry.value) }
                assertTrue("Engage support starts collapsed",
                    compose.onAllNodesWithTag("support-transcript-turn:0").fetchSemanticsNodes().isEmpty())
                clickTag("support-transcript-toggle", scroll = true)
                waitForTag("support-transcript-turn:0")
                compose.onNodeWithTag("support-transcript-turn:0").performScrollTo().assertIsDisplayed()
                clickTag("support-transcript-toggle", scroll = true)
                assertTrue(compose.onAllNodesWithTag("support-transcript-turn:0").fetchSemanticsNodes().isEmpty())
            }
            capture("${pairShot}_${game.id.replace('-', '_')}_support_pair")
            if (game == CompanionGame.ENGAGE) {
                clickTag("support-dialog-open-partner", scroll = true)
                compose.runOnIdle { assertEquals(partner.targetEntryId, selectedEntry.value) }
            }
        }
    }

    @Test fun supportReadFailureOffersRetryAndLoadsTheRequestedPair() {
        GameDataV1Repository.open(context, CompanionGame.ENGAGE.id).use { repository ->
            val anna = repository.page(GamePackPageRequest(categoryId = "characters", query = "安娜", limit = 100))
                .entries.first { it.title == "安娜" }
            val data = requireNotNull(repository.entry(anna.id)?.characterWiki)
            val partner = data.supportPartners.first { it.targetEntryId != null &&
                repository.supportDialogueForCharacters(anna.id, requireNotNull(it.targetEntryId)).isNotEmpty() }
            val fail = AtomicBoolean(true)
            val failingRepository = object : GamePackRepository by repository {
                override fun supportTiersForCharacter(
                    characterName: String,
                    characterEntryId: String?,
                ): List<Pair<String, String>> {
                    check(!fail.get()) { "Simulated support read failure" }
                    return repository.supportTiersForCharacter(characterName, characterEntryId)
                }
            }
            compose.setContent {
                TestSurface {
                    EngageSupportPairDialog(
                        repository = failingRepository,
                        selfName = anna.title,
                        selfEntryId = anna.id,
                        selfPortraitAsset = null,
                        partner = partner,
                        selfFallbackNote = null,
                        onOpenCharacter = {},
                        onDismiss = {},
                    )
                }
            }
            waitForTag("support-detail-retry")
            compose.onNodeWithText("支援资料读取失败，请重试。").assertIsDisplayed()
            fail.set(false)
            clickTag("support-detail-retry", scroll = true)
            compose.waitUntil(15_000) {
                compose.onAllNodesWithTag("support-detail-retry").fetchSemanticsNodes().isEmpty() &&
                    compose.onAllNodesWithTag("support-transcript-card").fetchSemanticsNodes().isNotEmpty()
            }
            clickTag("support-secondary-details", scroll = true)
            waitForText("命中+10 回避+5")
        }
    }

    @Test fun engageSupportBonusQueryUsesExactCharacterIdentity() {
        GameDataV1Repository.open(context, CompanionGame.ENGAGE.id).use { repository ->
            val anna = repository.page(GamePackPageRequest(categoryId = "characters", query = "安娜", limit = 100))
                .entries.first { it.title == "安娜" }
            val tiers = repository.supportTiersForCharacter(anna.title, anna.id)
            assertEquals(listOf(
                "C" to "命中+10 回避+5",
                "B" to "命中+10 回避+5 必杀+3",
                "A" to "命中+10 回避+10 必杀+3",
                "S" to "命中+10 回避+20 必杀+3",
            ), tiers)
            assertEquals("Stable ID must take precedence over stale display name", tiers,
                repository.supportTiersForCharacter("奥尔坦希亚", anna.id))
            assertTrue("An unknown identity must not borrow another character's bonuses",
                repository.supportTiersForCharacter("未收录角色", "characters:missing").isEmpty())
        }
    }

    @Test fun fortunesWeaveOriginalChoicesBranchesLanguagesAndRanksRemainReadable() {
        WikiDatabaseRepository.open(context).use { repository ->
            val pairId = "support-pair:5716eeba-ea41-5491-afe3-0df37a531c9f"
            val pair = requireNotNull(repository.supportPair(pairId)).summary
            val transcripts = repository.supportDialogueForPair(pairId)
            val originals = transcripts.filter { it.languageTag.startsWith("ja") || it.languageTag.startsWith("en") }
            assertEquals(2, originals.size)
            originals.forEach { transcript ->
                assertEquals(2, transcript.conversations.size)
                assertEquals(setOf("A", "S"), transcript.conversations.map { it.rank }.toSet())
                transcript.conversations.forEach { conversation ->
                    assertEquals(if (conversation.rank == "A") 6 else 5,
                        conversation.lines.count { it.kind == "choice" })
                    assertEquals(2, conversation.lines.count { it.kind == "speech" && it.branchTag != null })
                    assertTrue(conversation.lines.none { it.text.contains(Regex("<(?:NCA|ACA|ACB|RSDS|#TAG)")) })
                    assertTrue(conversation.lines.none { it.branchTag == "null" || it.branchOption == "null" })
                }
            }
            val chinese = transcripts.firstOrNull { it.languageTag.equals("zh-CN", ignoreCase = true) }
                ?: transcripts.first { it.languageTag.equals("zh-Hans", ignoreCase = true) }
            assertTrue("Chinese must contain Chinese dialogue, not only a renamed language label",
                chinese.conversations.flatMap { it.lines }.any { Regex("\\p{IsHan}").containsMatchIn(it.text) })
            if (chinese.languageTag == "zh-Hans") {
                assertNotNull("Translated text must keep provider/source provenance", chinese.translation)
                assertTrue(chinese.conversations.flatMap { it.lines }.any {
                    !it.originalText.isNullOrBlank() && it.text != it.originalText
                })
            }
            compose.setContent {
                TestSurface {
                    FortunesWeaveSupportPairDialog(
                        repository = repository,
                        pair = pair,
                        currentCharacterEntryId = requireNotNull(pair.first.wikiCharacterId),
                        onOpenCharacter = {},
                        onDismiss = {},
                    )
                }
            }
            waitForTag("support-transcript-card")
            compose.onNodeWithTag("support-transcript-language:" + chinese.languageTag).assertIsSelected()
            assertTrue("Opening support must not compose the long body",
                compose.onAllNodesWithTag("support-transcript-turn:0").fetchSemanticsNodes().isEmpty())
            capture("14_fortunes_zh_dialogue_collapsed")
            chinese.conversations.forEachIndexed { index, conversation ->
                clickTag("support-transcript-rank:$index", scroll = true)
                compose.onNodeWithTag("support-transcript-rank:$index").assertIsSelected()
                assertTrue("A newly selected rank starts collapsed",
                    compose.onAllNodesWithTag("support-transcript-turn:0").fetchSemanticsNodes().isEmpty())
                clickTag("support-transcript-toggle", scroll = true)
                val choiceIndex = conversation.lines.indexOfFirst { it.kind == "choice" }
                val choice = conversation.lines[choiceIndex]
                compose.onNodeWithTag("support-transcript-turn:$choiceIndex").performScrollTo().assertIsDisplayed()
                compose.onNodeWithTag("support-transcript-choice:$choiceIndex").assertIsDisplayed()
                compose.onNodeWithText(choice.text, useUnmergedTree = true).assertIsDisplayed()
                if (index == 0) capture("15_fortunes_zh_choice")
                val branchIndex = conversation.lines.indexOfFirst { it.kind == "speech" && it.branchTag != null }
                compose.onNodeWithTag("support-transcript-branch:$branchIndex").performScrollTo().assertIsDisplayed()
                if (index == 1) capture("16_fortunes_zh_branch_second_rank")
            }
        }
    }

    @Test fun dialogHonorsApplicationLocalNarrowViewportAndLargeFont() {
        val visibleDialog = mutableStateOf("layout")
        WikiDatabaseRepository.open(context).use { fortunesRepository ->
        GameDataV1Repository.open(context, CompanionGame.ENGAGE.id).use { engageRepository ->
        val pairId = "support-pair:5716eeba-ea41-5491-afe3-0df37a531c9f"
        val pair = requireNotNull(fortunesRepository.supportPair(pairId)).summary
        val fortunesChinese = fortunesRepository.supportDialogueForPair(pairId)
            .first { it.languageTag == "zh-Hans" }
        val anna = engageRepository.page(GamePackPageRequest(categoryId = "characters", query = "安娜"))
            .entries.first { it.title == "安娜" }
        val partner = requireNotNull(engageRepository.entry(anna.id)?.characterWiki).supportPartners.first {
            it.targetEntryId != null && engageRepository.supportDialogueForCharacters(anna.id,
                requireNotNull(it.targetEntryId)).isNotEmpty()
        }
        val engageChinese = engageRepository.supportDialogueForCharacters(anna.id, requireNotNull(partner.targetEntryId))
            .first { it.languageTag == "zh-CN" }
        compose.setContent {
            TestSurface(viewportWidthDp = 360f, fontScale = 1.3f) {
                when (visibleDialog.value) {
                    "layout" -> CharacterLayoutCustomizerDialog(
                        gameId = CompanionGame.ENGAGE.id,
                        gameTitle = CompanionGame.ENGAGE.shortTitle,
                        currentConfig = CharacterLayoutOrderConfig(),
                        onSave = {}, onReset = {}, onDismiss = {},
                    )
                    "fortunes" -> FortunesWeaveSupportPairDialog(
                        repository = fortunesRepository, pair = pair,
                        currentCharacterEntryId = requireNotNull(pair.first.wikiCharacterId),
                        onOpenCharacter = {}, onDismiss = {},
                    )
                    else -> EngageSupportPairDialog(
                        repository = engageRepository, selfName = anna.title, selfEntryId = anna.id,
                        selfPortraitAsset = null, partner = partner, selfFallbackNote = null,
                        onOpenCharacter = {}, onDismiss = {},
                    )
                }
            }
        }
        waitForTag("character-layout-order-dialog")
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("调整角色页顺序", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val textDensity = layouts.single().layoutInput.density
        assertEquals(1.3f, textDensity.fontScale, 0.01f)
        val dialogPixels = compose.onNodeWithTag("character-layout-order-dialog").fetchSemanticsNode().boundsInRoot
        assertTrue("Dialog must inherit the app-local 360dp viewport", dialogPixels.width / textDensity.density <= 361f)
        assertTrue("Dialog must remain a readable narrow viewport", dialogPixels.width / textDensity.density >= 240f)
        compose.onNodeWithTag("layout-save").performScrollTo().assertIsDisplayed()
        assertSortingActionTextFits(expectedFontScale = 1.3f)
        val resetBounds = compose.onNodeWithTag("layout-reset-default").fetchSemanticsNode().boundsInRoot
        val saveBounds = compose.onNodeWithTag("layout-save").fetchSemanticsNode().boundsInRoot
        assertTrue("Narrow-window actions must give reset its own row", resetBounds.bottom <= saveBounds.top)
        capture("18_customizer_app_local_narrow_large_font")
        compose.runOnIdle { visibleDialog.value = "fortunes" }
        assertSupportDialogDensity(
            "wiki-support-pair-dialog", "支援对话与组合资料",
            fortunesChinese.conversations.first().lines.first().text,
        )
        capture("19_fortunes_support_app_local_narrow_large_font")
        compose.runOnIdle { visibleDialog.value = "engage" }
        assertSupportDialogDensity(
            "engage-support-pair-dialog", "支援对话与双方加成",
            engageChinese.conversations.first().lines.first().text,
        )
        capture("20_engage_support_app_local_narrow_large_font")
        }
        }
    }

    private fun assertSupportDialogDensity(dialogTag: String, subtitle: String, firstLine: String) {
        waitForTag(dialogTag)
        val titleLayouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(subtitle, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(titleLayouts) }
        val density = titleLayouts.single().layoutInput.density
        assertEquals("Support dialog must inherit app-local font scale", 1.3f, density.fontScale, 0.01f)
        val bounds = compose.onNodeWithTag(dialogTag).fetchSemanticsNode().boundsInRoot
        assertTrue("Support dialog must inherit the 360dp viewport", bounds.width / density.density <= 361f)
        assertTrue("Support dialog must keep a readable width", bounds.width / density.density >= 240f)
        waitForTag("support-transcript-card")
        clickTag("support-transcript-toggle", scroll = true)
        waitForTag("support-transcript-turn:0")
        val bodyLayouts = mutableListOf<TextLayoutResult>()
        compose.onNode(hasText(firstLine) and hasAnyAncestor(hasTestTag("support-transcript-turn:0")),
            useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(bodyLayouts) }
        val bodyFits = bodyLayouts.isNotEmpty() && bodyLayouts.none { it.hasVisualOverflow }
        if (!bodyFits) capture("29_${dialogTag.replace('-', '_')}_body_overflow")
        assertTrue(
            "Actual support dialogue text must remain readable: text=${firstLine.take(120)}; " +
                "layouts=${bodyLayouts.size}; details=${bodyLayouts.map { layout ->
                    "size=${layout.size}, constraints=${layout.layoutInput.constraints}, " +
                        "density=${layout.layoutInput.density}, lines=${layout.lineCount}, " +
                        "fontSize=${layout.layoutInput.style.fontSize}, lineHeight=${layout.layoutInput.style.lineHeight}, " +
                        "widthOverflow=${layout.didOverflowWidth}, heightOverflow=${layout.didOverflowHeight}"
                }}",
            bodyFits,
        )
        bodyLayouts.forEach { layout ->
            assertEquals("Actual dialogue body must inherit app-local font scale", 1.3f,
                layout.layoutInput.density.fontScale, 0.01f)
        }
    }

    private fun assertSortingActionTextFits(expectedFontScale: Float? = null) {
        listOf("恢复默认", "取消", "保存排序").forEach { label ->
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertTrue(
                "Sorting actions must remain readable: $label; layouts=${layouts.size}; " +
                    "details=${layouts.map { layout ->
                        "size=${layout.size}, constraints=${layout.layoutInput.constraints}, " +
                            "density=${layout.layoutInput.density}, lines=${layout.lineCount}, " +
                            "widthOverflow=${layout.didOverflowWidth}, heightOverflow=${layout.didOverflowHeight}"
                    }}",
                layouts.isNotEmpty() && layouts.none { it.hasVisualOverflow },
            )
            expectedFontScale?.let { expected ->
                layouts.forEach { layout ->
                    assertEquals("Font scale must reach the actual $label text", expected,
                        layout.layoutInput.density.fontScale, 0.01f)
                }
            }
        }
    }

    private fun assertRenderedOrder(
        firstTag: String,
        secondTag: String,
        gameId: String? = null,
        activeTab: String? = null,
    ) {
        waitForTag(firstTag)
        waitForTag(secondTag)
        var measuredBounds = "not measured"
        var renderedInOrder = false
        val laidOut = runCatching {
            compose.waitUntil(5_000) {
                val firstNode = compose.onAllNodesWithTag(firstTag).fetchSemanticsNodes().singleOrNull()
                val secondNode = compose.onAllNodesWithTag(secondTag).fetchSemanticsNodes().singleOrNull()
                val first = firstNode?.let { compose.onNodeWithTag(firstTag).getUnclippedBoundsInRoot() }
                val second = secondNode?.let { compose.onNodeWithTag(secondTag).getUnclippedBoundsInRoot() }
                measuredBounds = nodePlacementDiagnostics(firstTag) + "; " + nodePlacementDiagnostics(secondTag)
                val bothPlaced = firstNode != null && secondNode != null &&
                    firstNode.layoutInfo.isPlaced && secondNode.layoutInfo.isPlaced &&
                    firstNode.layoutInfo.isAttached && secondNode.layoutInfo.isAttached &&
                    first != null && second != null && first.right > first.left && first.bottom > first.top &&
                    second.right > second.left && second.bottom > second.top
                if (bothPlaced) renderedInOrder = requireNotNull(first).top < requireNotNull(second).top
                bothPlaced
            }
        }.isSuccess
        val savedOrder = gameId?.let { CharacterDetailLayoutStore.read(context, it).sectionOrders }
        assertTrue(
            "Cards were not both laid out; tab=$activeTab savedOrder=$savedOrder $measuredBounds",
            laidOut,
        )
        assertTrue(
            "Rendered $firstTag must appear before $secondTag; tab=$activeTab savedOrder=$savedOrder " +
                measuredBounds,
            renderedInOrder,
        )
    }

    private fun nodePlacementDiagnostics(tag: String): String {
        val node = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().singleOrNull() ?: return "$tag=missing"
        val bounds = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        return "$tag(id=${node.id}, placed=${node.layoutInfo.isPlaced}, attached=${node.layoutInfo.isAttached}, " +
            "NaN=${bounds.top.value.isNaN()}, bounds=$bounds)"
    }

    private fun displayedSocialItemIndex(headerTag: String, cardKey: String): Int {
        // Read each title in a separate placement frame: long lazy cards need not coexist on screen.
        val list = compose.onNodeWithTag("character-wiki-hub")
        list.performScrollToNode(hasTestTag(headerTag))
        waitForDisplayedTag(headerTag)
        compose.onNodeWithTag(headerTag).assert(hasAnyAncestor(hasTestTag("character-social-item:$cardKey")))
        val title = compose.onNodeWithTag(headerTag).fetchSemanticsNode()
        assertTrue("Title must be placed and attached: " + nodePlacementDiagnostics(headerTag),
            title.layoutInfo.isPlaced && title.layoutInfo.isAttached)
        val indexForKey = requireNotNull(list.fetchSemanticsNode().config.getOrNull(SemanticsProperties.IndexForKey)) {
            "Character lazy list must expose its actual item-provider indices"
        }
        val itemKey = "char-social-$cardKey"
        val index = compose.runOnIdle { indexForKey(itemKey) }
        assertTrue("Missing rendered $itemKey; " + nodePlacementDiagnostics(headerTag) +
            "; viewport=" + list.getUnclippedBoundsInRoot(), index >= 0)
        return index
    }

    private fun assertLazySocialOrder(gameId: String) {
        val giftIndex = displayedSocialItemIndex("game-pack-pref-title:gift", "gifts")
        val supportIndex = displayedSocialItemIndex("character-support-partners-title", "supports")
        assertTrue(
            "Rendered gifts must precede supports; game=$gameId tab=social " +
                "char-social-gifts=$giftIndex char-social-supports=$supportIndex; " +
                nodePlacementDiagnostics("game-pack-pref-title:gift") + "; " +
                nodePlacementDiagnostics("character-support-partners-title"),
            giftIndex < supportIndex,
        )
    }

    private fun waitForGamePackCharacter(title: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("character-wiki-hub").fetchSemanticsNodes().singleOrNull()
                ?.config?.getOrNull(SemanticsProperties.StateDescription) == title
        }
    }

    @Test fun fortunesWeaveContentSaveAppliesImmediatelyInOverviewTabsAndOtherCharacters() {
        WikiDatabaseRepository.open(context).use { repository ->
            val first = repository.page(WikiPageRequest(categoryId = "characters", query = "丹提"))
                .entries.first { it.title == "丹提" }
            val second = repository.page(WikiPageRequest(categoryId = "characters", limit = 100)).entries.first {
                it.id != first.id && repository.giftPreferencesForCharacter(it.id)?.preferences?.isNotEmpty() == true &&
                    repository.supportPairs(SupportPairRequest(characterName = it.title, limit = 100))?.entries?.isNotEmpty() == true
            }
            val selected = mutableStateOf<String?>(first.id)
            compose.setContent {
                TestSurface {
                    WikiCatalogScreen(
                        repository = repository, query = "", selectedCategoryId = "characters",
                        selectedEntryId = selected.value, onQueryChange = {}, onOpenCategory = {},
                        onOpenEntry = { selected.value = it }, onBackToCategories = {},
                        onCloseEntry = { selected.value = null },
                    )
                }
            }
            waitForTag("character-detail-identity:" + first.id)
            clickTag("wiki-hub-customize-order", scroll = true)
            clickTag("layout-mode:sections")
            clickTag("layout-group:social")
            dragBefore("sec:social:supports", "sec:social:gifts")
            clickTag("layout-save", scroll = true)

            // All overview opens the changed group immediately; assert actual screen positions.
            waitForDisplayedTag("wiki-character-supports")
            assertRenderedOrder(
                "wiki-character-supports", "wiki-character-gifts",
                CompanionGame.FORTUNES_WEAVE.id, activeTab = "all",
            )
            clickTag("wiki-hub-tab:social", scroll = true)
            compose.onNodeWithTag("wiki-hub-tab:social").assertIsSelected()
            assertRenderedOrder(
                "wiki-character-supports", "wiki-character-gifts",
                CompanionGame.FORTUNES_WEAVE.id, activeTab = "social",
            )

            compose.runOnIdle { selected.value = null }
            compose.waitForIdle()
            compose.runOnIdle { selected.value = first.id }
            waitForTag("character-detail-identity:" + first.id)
            clickTag("wiki-hub-tab:social", scroll = true)
            assertRenderedOrder(
                "wiki-character-supports", "wiki-character-gifts",
                CompanionGame.FORTUNES_WEAVE.id, activeTab = "social",
            )
            compose.runOnIdle { selected.value = second.id }
            waitForTag("character-detail-identity:" + second.id)
            clickTag("wiki-hub-tab:social", scroll = true)
            assertRenderedOrder(
                "wiki-character-supports", "wiki-character-gifts",
                CompanionGame.FORTUNES_WEAVE.id, activeTab = "social",
            )
            assertFalse(CharacterDetailLayoutStore.read(context, CompanionGame.THREE_HOUSES.id).isCustomized)
            assertFalse(CharacterDetailLayoutStore.read(context, CompanionGame.ENGAGE.id).isCustomized)
        }
    }

    @Test fun threeHousesContentSaveAppliesImmediatelyInOverviewTabsAndOtherCharacters() {
        verifyGamePackContentSave(CompanionGame.THREE_HOUSES)
    }

    @Test fun engageContentSaveAppliesImmediatelyInOverviewTabsAndOtherCharacters() {
        verifyGamePackContentSave(CompanionGame.ENGAGE)
    }

    private fun verifyGamePackContentSave(game: CompanionGame) {
        GameDataV1Repository.open(context, game.id).use { repository ->
            val characters = repository.page(GamePackPageRequest(categoryId = "characters", limit = 100)).entries
                .mapNotNull { repository.entry(it.id) }
                .filter {
                    val wiki = it.characterWiki
                    wiki != null && wiki.supportPartners.isNotEmpty() &&
                        wiki.likedGifts.size + wiki.dislikedGifts.size > 0
                }.sortedBy { it.characterWiki!!.likedGifts.size + it.characterWiki!!.dislikedGifts.size }
            assertTrue("Need two real characters with gifts/support data", characters.size >= 2)
            val first = characters[0]
            val second = characters[1]
            val selected = mutableStateOf<String?>(first.summary.id)
            compose.setContent {
                TestSurface {
                    GamePackCatalogScreen(
                        game = game, repository = repository, query = "", selectedCategoryId = "characters",
                        selectedEntryId = selected.value, onQueryChange = {}, onOpenCategory = {},
                        onOpenEntry = { selected.value = it }, onBackToCategories = {},
                        onCloseEntry = { selected.value = null },
                    )
                }
            }
            waitForGamePackCharacter(first.summary.title)
            clickTag("wiki-hub-customize-order", scroll = true)
            clickTag("layout-mode:sections")
            clickTag("layout-group:social")
            dragBefore("sec:social:gifts", "sec:social:supports")
            clickTag("layout-save", scroll = true)
            waitForTag("gp-collapse-social")
            compose.onNodeWithTag("game-pack-pref-card:gift").assertIsDisplayed()
            assertRenderedOrder("game-pack-pref-card:gift", "character-support-partners", game.id, "all")

            fun assertSocialOrder() {
                clickTag("wiki-hub-tab:social", scroll = true)
                compose.onNodeWithTag("wiki-hub-tab:social").assertIsSelected()
                assertLazySocialOrder(game.id)
            }
            assertSocialOrder()
            compose.runOnIdle { selected.value = null }
            compose.waitForIdle()
            compose.runOnIdle { selected.value = first.summary.id }
            waitForGamePackCharacter(first.summary.title)
            assertSocialOrder()
            compose.runOnIdle { selected.value = second.summary.id }
            waitForGamePackCharacter(second.summary.title)
            assertSocialOrder()
            CompanionGame.entries.filter { it != game }.forEach {
                assertFalse("Saved order must stay within " + game.id,
                    CharacterDetailLayoutStore.read(context, it.id).isCustomized)
            }
        }
    }

    @Test fun engageOriginalSkillsAndChineseDlcSupportRenderFromActualCharacterPages() {
        GameDataV1Repository.open(context, CompanionGame.ENGAGE.id).use { repository ->
            val samples = listOf(
                Triple("安娜", "一夕致富", "anna"),
                Triple("琉尔（男）", "神龙团结", "alear_male"),
                Triple("孤雷葛里", "生存战略", "gregory"),
            )
            val details = samples.map { (title, _, _) ->
                val summary = repository.page(GamePackPageRequest(categoryId = "characters", query = title, limit = 100))
                    .entries.single { it.title == title }
                requireNotNull(repository.entry(summary.id))
            }
            val alear = details[1]
            val gregory = details[2]
            val dlcPartner = requireNotNull(alear.characterWiki).supportPartners.singleOrNull {
                it.targetEntryId == gregory.summary.id
            }
            assertNotNull("Alear's actual support matrix must expose Gregory before the pair can be opened", dlcPartner)

            val selected = mutableStateOf<String?>(details.first().summary.id)
            compose.setContent {
                TestSurface {
                    GamePackCatalogScreen(
                        game = CompanionGame.ENGAGE, repository = repository, query = "", selectedCategoryId = "characters",
                        selectedEntryId = selected.value, onQueryChange = {}, onOpenCategory = {},
                        onOpenEntry = { selected.value = it }, onBackToCategories = {}, onCloseEntry = { selected.value = null },
                    )
                }
            }

            fun showDecodedImage(tag: String, ancestorTag: String? = null) {
                val matcher = hasTestTag(tag).let { image ->
                    if (ancestorTag == null) image else image and hasAnyAncestor(hasTestTag(ancestorTag))
                }
                compose.waitUntil(15_000) {
                    compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onAllNodes(matcher, useUnmergedTree = true)[0].performScrollTo().assertIsDisplayed()
            }

            fun assertOriginalItem(item: SkillMatrixItem, trackKey: String, nativeSkill: Boolean, portraitPaths: Set<String>) {
                val asset = requireNotNull(item.imageAsset) { "Missing original image for ${item.kind}: ${item.name}" }
                assertFalse("Skill artwork must not reuse character art: ${item.name}", asset in portraitPaths)
                if (nativeSkill) {
                    val skillId = requireNotNull(item.targetEntryId)
                    assertTrue("Native skills must retain their exact skill identity", skillId.startsWith("skills:"))
                    assertEquals(item.name, requireNotNull(repository.entry(skillId)).summary.title)
                    assertTrue("Expected the original FE17 skill bitmap for ${item.name}: $asset",
                        asset.startsWith("games/engage/assets/app/native-skills/Is_fe17_") && asset.endsWith(".png"))
                } else {
                    assertEquals("Proficiency items must use the matching original weapon symbol",
                        "games/engage/assets/app/rank_$trackKey.webp", asset)
                }
                val bitmap = requireNotNull(context.assets.open(asset).use { BitmapFactory.decodeStream(it) }) {
                    "Original skill image failed offline decoding: $asset"
                }
                if (nativeSkill) {
                    assertEquals(52, bitmap.width)
                    assertEquals(52, bitmap.height)
                }
                bitmap.recycle()
                showDecodedImage("character-skill-original:" + (item.targetEntryId ?: item.kind + ":" + item.name),
                    "skill-track-row:$trackKey")
            }

            val proficiencyKeys = setOf("sword", "lance", "axe", "bow", "dagger", "reason", "faith", "brawl")
            details.forEachIndexed { sampleIndex, detail ->
                compose.runOnIdle { selected.value = detail.summary.id }
                waitForGamePackCharacter(detail.summary.title)
                val wiki = requireNotNull(detail.characterWiki)
                val personalTrack = wiki.skillTracks.single { it.trackKey == "personal" }
                val personal = personalTrack.items.single { it.kind == "个人特技" }
                val classSkill = personalTrack.items.single { it.kind == "兵种特技" }
                assertEquals(samples[sampleIndex].second, personal.name)
                assertEquals(personal.imageAsset, wiki.personalSkillIconAsset)
                assertEquals(personal.targetEntryId, wiki.personalSkillEntryId)
                val portraits = detail.images.map { it.assetPath }.toSet()
                showDecodedImage("character-personal-skill-original:" + detail.summary.id)
                clickTag("wiki-hub-tab:skills", scroll = true)
                compose.onNodeWithTag("wiki-hub-tab:skills").assertIsSelected()
                waitForTag("structured-skill-matrix")
                clickTag("skill-matrix-filter:all", scroll = true)
                showDecodedImage("character-skill-track-original:personal", "skill-track-row:personal")
                listOf(personal, classSkill).forEach { assertOriginalItem(it, "personal", true, portraits) }
                capture("${21 + sampleIndex * 2}_engage_${samples[sampleIndex].third}_original_personal_class_skills")

                val tracks = wiki.skillTracks.filter { it.trackKey in proficiencyKeys }
                assertEquals("All eight weapon proficiencies must be represented", proficiencyKeys, tracks.map { it.trackKey }.toSet())
                tracks.forEach { track ->
                    assertTrue("Expected actual proficiency items in ${track.trackLabel}", track.items.isNotEmpty())
                    // Cover natural, starting and emblem-granted items when each kind is recorded.
                    track.items.groupBy { it.kind }.values.map { it.first() }.forEach { item ->
                        assertOriginalItem(item, track.trackKey, false, portraits)
                    }
                }
                capture("${22 + sampleIndex * 2}_engage_${samples[sampleIndex].third}_original_proficiency_items")
            }

            val partner = requireNotNull(dlcPartner)
            val transcripts = repository.supportDialogueForCharacters(alear.summary.id, gregory.summary.id)
            val chinese = requireNotNull(transcripts.singleOrNull { it.languageTag == "zh-Hans" }) {
                "Alear/Gregory DLC support requires the completed Chinese overlay"
            }
            val translation = requireNotNull(chinese.translation)
            assertTrue("Chinese DLC text must be labelled as a translation", chinese.languageLabel.contains("译"))
            assertTrue(translation.providerName.isNotBlank() && translation.sourceLanguageTag.startsWith("en"))
            assertTrue(translation.sourceSha256.length == 64 && translation.cacheSha256.length == 64)
            val chineseLine = chinese.conversations.first().lines.withIndex().first {
                Regex("\\p{IsHan}").containsMatchIn(it.value.text) && it.value.kind == "speech"
            }
            assertTrue("Translated DLC dialogue must preserve its distinct original text",
                !chineseLine.value.originalText.isNullOrBlank() && chineseLine.value.text != chineseLine.value.originalText)

            compose.runOnIdle { selected.value = alear.summary.id }
            waitForGamePackCharacter(alear.summary.title)
            clickTag("wiki-hub-tab:social", scroll = true)
            val partnerTag = "game-pack-support-partner:${partner.name}"
            compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag(partnerTag))
            compose.onNodeWithTag(partnerTag).performScrollTo().assertIsDisplayed().performClick()
            waitForTag("engage-support-pair-dialog")
            waitForTag("support-transcript-card")
            compose.runOnIdle { assertEquals("Reading the pair must stay on Alear's page", alear.summary.id, selected.value) }
            compose.onNodeWithTag("support-transcript-language:zh-Hans").performScrollTo().assertIsSelected()
            compose.onNodeWithText("对话语言：${chinese.languageLabel}（${translation.providerName}）", useUnmergedTree = true)
                .performScrollTo().assertIsDisplayed()
            assertTrue("DLC dialogue must initially be collapsed",
                compose.onAllNodesWithTag("support-transcript-turn:0").fetchSemanticsNodes().isEmpty())
            compose.onNodeWithTag("support-transcript-toggle").assert(SemanticsMatcher("Collapsed dialogue") {
                it.config.getOrNull(SemanticsProperties.StateDescription) == "已收起"
            })
            compose.onNodeWithText("文本来源：${chinese.sourceTitle}", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            capture("27_engage_alear_gregory_chinese_dlc_collapsed")
            clickTag("support-transcript-toggle", scroll = true)
            val turnTag = "support-transcript-turn:${chineseLine.index}"
            waitForTag(turnTag)
            compose.onNodeWithTag(turnTag).performScrollTo().assertIsDisplayed()
            compose.onNode(hasText(chineseLine.value.text) and hasAnyAncestor(hasTestTag(turnTag)), useUnmergedTree = true)
                .assertIsDisplayed()
            capture("28_engage_alear_gregory_chinese_dlc_expanded")
        }
    }

    @Test fun bundledOriginalPreferenceArtworkAndSupportTextResolveByExactIdentity() {
        listOf(CompanionGame.THREE_HOUSES to "亚修", CompanionGame.ENGAGE to "安娜").forEach { (game, query) ->
            GameDataV1Repository.open(context, game.id).use { repository ->
                val character = repository.page(GamePackPageRequest(categoryId = "characters", query = query, limit = 100))
                    .entries.first { it.title.contains(query) }
                val detail = requireNotNull(repository.entry(character.id))
                val data = requireNotNull(detail.characterWiki)
                val portraitPaths = detail.images.map { it.assetPath }.toSet()
                val gifts = data.likedGifts + data.dislikedGifts
                assertTrue("Expected actual gift records for ${game.id}", gifts.isNotEmpty())
                assertTrue("Every gift must use recorded original game artwork", gifts.all { it.imageAsset != null })
                val artworkItems = gifts + (data.likedMeals + data.dislikedMeals).filter { it.imageAsset != null }
                artworkItems.distinctBy { it.name }.forEach { item ->
                    val path = requireNotNull(item.imageAsset) { "Missing game artwork for ${game.id}: ${item.name}" }
                    assertFalse("Preference artwork must not borrow character portrait: ${item.name}", path in portraitPaths)
                    item.targetEntryId?.let { target ->
                        assertNotNull("A clickable preference must open a real entry: ${item.name}", repository.entry(target))
                    }
                    val bitmap = context.assets.open(path).use { BitmapFactory.decodeStream(it) }
                    assertNotNull("Original artwork must decode offline: $path", bitmap)
                    bitmap?.recycle()
                }
                if (game == CompanionGame.ENGAGE) {
                    val partner = data.supportPartners.first { it.targetEntryId != null &&
                        repository.supportDialogueForCharacters(character.id, requireNotNull(it.targetEntryId)).isNotEmpty() }
                    val transcripts = repository.supportDialogueForCharacters(character.id, requireNotNull(partner.targetEntryId))
                    assertTrue("Expected original Chinese Engage support text", transcripts.any { it.languageTag.startsWith("zh") })
                    transcripts.forEach { transcript ->
                        assertTrue(transcript.sourceRevision.isNotBlank())
                        assertTrue(transcript.sourceUrl.startsWith("https://"))
                        assertTrue(transcript.conversations.all { it.lines.isNotEmpty() && it.lines.all { line -> line.text.isNotBlank() } })
                    }
                    assertTrue("Unknown identity cannot borrow another pair's conversation",
                        repository.supportDialogueForCharacters(character.id, "characters:missing").isEmpty())
                }
            }
        }
        WikiDatabaseRepository.open(context).use { repository ->
            val pairs = requireNotNull(repository.supportPairs(SupportPairRequest(characterName = "丹提", limit = 100))).entries
            val transcripts = pairs.asSequence().map { repository.supportDialogueForPair(it.pairId) }.first { it.isNotEmpty() }
            assertTrue("Fortunes Weave must preserve original Japanese", transcripts.any { it.languageTag.startsWith("ja") })
            assertTrue("Fortunes Weave must preserve official English", transcripts.any { it.languageTag.startsWith("en") })
            assertTrue(transcripts.all { it.conversations.isNotEmpty() && it.sourceRevision.isNotBlank() })
        }
    }
}
