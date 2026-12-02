package com.fireemblem.companion.ui

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fireemblem.companion.content.CharacterComparisonProjector
import com.fireemblem.companion.content.ComparisonGroupSourceStatus
import com.fireemblem.companion.content.ComparisonMetricGroup
import com.fireemblem.companion.content.ComparisonMetricKey
import com.fireemblem.companion.content.ComparisonMetricUnit
import com.fireemblem.companion.content.ComparisonSelection
import com.fireemblem.companion.content.CompanionGame
import com.fireemblem.companion.content.GameDataV1Repository
import com.fireemblem.companion.content.WikiDatabaseRepository
import com.fireemblem.companion.content.WikiPageRequest
import com.fireemblem.companion.content.loadFortunesWeaveComparisonProfile
import com.fireemblem.companion.content.loadGamePackComparisonProfile
import com.fireemblem.companion.ui.theme.FireEmblemTheme
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CharacterComparisonScreenTest {

    @get:Rule val compose = createComposeRule()
    private lateinit var root: File
    private lateinit var context: Context

    @Before
    fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        root = Files.createTempDirectory(target.cacheDir.toPath(), "char-cmp-").toFile()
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

    @Test
    fun realAdaptersProjectThreeGamesAccuratelyWithExplicitGaps() {
        WikiDatabaseRepository.open(context).use { fwRepo ->
            val dante = loadFortunesWeaveComparisonProfile(fwRepo, "characters:844d9b66-6a32-530c-bfc5-263b3fb67fab", "S")
            assertTrue(dante.available)
            assertEquals("丹提", dante.title)
            assertEquals("S", dante.personalTierBadge)
            assertTrue(dante.groupAvailability[ComparisonMetricGroup.CAP_MODIFIER] is ComparisonGroupSourceStatus.Unavailable)
            assertTrue(dante.metrics.any { it.key.group == ComparisonMetricGroup.PERSONAL_GROWTH && it.rawText.endsWith("%") })
            assertTrue(dante.personalTraits.isNotEmpty())
        }

        GameDataV1Repository.open(context, CompanionGame.THREE_HOUSES.id).use { thRepo ->
            val ashe = loadGamePackComparisonProfile(CompanionGame.THREE_HOUSES, thRepo, "characters:673fb05b-fe0a-55a5-bfd1-6005bf282d50", null)
            assertTrue(ashe.available)
            assertTrue(ashe.groupAvailability[ComparisonMetricGroup.CAP_MODIFIER] is ComparisonGroupSourceStatus.Unavailable)
            assertTrue(ashe.metrics.any { it.key.statKey == "魅力" })
            assertTrue(ashe.weaponProficiencies.isNotEmpty())
            assertTrue(ashe.skills.isNotEmpty())
        }

        GameDataV1Repository.open(context, CompanionGame.ENGAGE.id).use { engageRepo ->
            val kagetsu = loadGamePackComparisonProfile(CompanionGame.ENGAGE, engageRepo, "characters:dc307ed2-42eb-5539-bd6c-fc6ba98bef5c", null)
            assertTrue(kagetsu.available)
            assertTrue(kagetsu.groupAvailability[ComparisonMetricGroup.CAP_MODIFIER] is ComparisonGroupSourceStatus.Recorded)
            assertTrue(kagetsu.metrics.any { it.key.statKey == "体格" })
            assertTrue(kagetsu.skills.any { !it.imageAsset.isNullOrBlank() })

            val rafal = loadGamePackComparisonProfile(CompanionGame.ENGAGE, engageRepo, "characters:9a4e7560-f938-58ac-8d3e-ed3e996bfa58", null)
            assertTrue(rafal.available)
            assertTrue(rafal.groupAvailability[ComparisonMetricGroup.CAP_MODIFIER] is ComparisonGroupSourceStatus.Unavailable)
            val projection = CharacterComparisonProjector.project(
                gameId = CompanionGame.ENGAGE.id,
                selection = ComparisonSelection(CompanionGame.ENGAGE.id, listOf(kagetsu.ref.entryId, rafal.ref.entryId), kagetsu.ref.entryId),
                profiles = listOf(kagetsu, rafal),
                requestedGroup = ComparisonMetricGroup.CAP_MODIFIER,
            )
            assertTrue(projection.metricRows.any { row -> row.cells.last().rawText == "未收录" })
        }
    }

    @Test
    fun fortunesWeaveFourPlusCharactersPickerTabsMatrixAndBackStackWork() {
        val repo = WikiDatabaseRepository.open(context)
        try {
            val danteId = "characters:844d9b66-6a32-530c-bfc5-263b3fb67fab"
            val ursulaId = "characters:dfde48e0-9efb-558c-aa56-de1da7c23a56"
            val thirdId = "characters:4d07c9a1-6826-503f-821b-f92b6cf6ffc8"
            val fourthId = "characters:172b1879-9b93-502b-be0b-9bdb5c1032aa"

            compose.setContent {
                var catId by rememberSaveable { mutableStateOf<String?>("characters") }
                var entryId by rememberSaveable { mutableStateOf<String?>(null) }
                CompositionLocalProvider(LocalContext provides context) {
                    FireEmblemTheme {
                        ReadingPositionProvider {
                            WikiCatalogScreen(
                                repository = repo,
                                query = "",
                                selectedCategoryId = catId,
                                selectedEntryId = entryId,
                                onQueryChange = {},
                                onOpenCategory = { catId = it },
                                onOpenEntry = { entryId = it },
                                onBackToCategories = { catId = null },
                                onCloseEntry = { entryId = null },
                            )
                        }
                    }
                }
            }

            // 1. Open comparison directly from catalog
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("catalog-open-character-comparison").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("catalog-open-character-comparison").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-picker-item:$danteId").fetchSemanticsNodes().isNotEmpty()
            }

            // 2. Multi-select 4 characters inside one picker session without closing or hitting a cap
            compose.onNodeWithTag("comparison-picker-item:$danteId").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("已加入").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-picker-item:$ursulaId").performClick()
            compose.onNodeWithTag("comparison-picker-item:$thirdId").performClick()
            compose.onNodeWithTag("comparison-picker-item:$fourthId").performClick()
            compose.onNodeWithTag("comparison-picker-done").performClick()

            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-overview-card").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-actor-card:$danteId").assertIsDisplayed()
            compose.onNodeWithTag("comparison-actor-card:$fourthId").performScrollTo().assertIsDisplayed()

            // Switch baseline by tapping 2nd actor column
            compose.onNodeWithTag("comparison-actor-card:$ursulaId").performScrollTo().performClick()

            // Star HP to pin focus, verify "清除关注" appears and works
            val hpKey = ComparisonMetricKey(ComparisonMetricGroup.INITIAL, "HP", ComparisonMetricUnit.INTEGER).encode()
            compose.onNodeWithTag("comparison-focus:$hpKey").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("comparison-clear-focus").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-clear-focus").performClick()

            // Switch to Personal Growth (pt delta) & unavailable Cap Modifier tab
            compose.onNodeWithTag("comparison-group-tab:${ComparisonMetricGroup.PERSONAL_GROWTH.key}").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("pt", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-group-tab:${ComparisonMetricGroup.CAP_MODIFIER.key}").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("comparison-group-unavailable").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-group-tab:${ComparisonMetricGroup.INITIAL.key}").performClick()

            // Switch to Traits tab & Skills matrix tab
            compose.onNodeWithTag("comparison-tab:${ComparisonSectionTab.TRAITS.key}").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("comparison-pinned-traits").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-tab:${ComparisonSectionTab.SKILLS.key}").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("comparison-skills-section").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-skill-search").performTextInput("战场剧作家")
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("战场剧作家").fetchSemanticsNodes().isNotEmpty()
            }

            // Navigate to character detail from pinned header and return cleanly
            compose.onNodeWithTag("comparison-actor-detail:$danteId").performScrollTo().performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("返回角色对比").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("返回角色对比").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-skills-section").fetchSemanticsNodes().isNotEmpty()
            }

            // Close comparison -> strip shows "已选 4 人" -> reopen -> close & clear
            compose.onNodeWithTag("comparison-close").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("character-comparison-strip").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("已选 4 人").assertIsDisplayed()
            val weaponId = repo.page(WikiPageRequest(categoryId = "weapons", limit = 1)).entries.first().id
            assertFalse(weaponId.startsWith("characters:"))
            compose.onNodeWithTag("character-comparison-strip-open").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("comparison-actor-card:$danteId").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-close").performClick()
            compose.onNodeWithTag("character-comparison-strip-clear").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("character-comparison-strip").fetchSemanticsNodes().isEmpty()
            }
        } finally {
            repo.close()
        }
    }

    @Test
    fun threeHousesSupportsUnlimitedAddingFromDetailUnavailableCapsTraitsAndSkillMatrix() {
        val thRepo = GameDataV1Repository.open(context, CompanionGame.THREE_HOUSES.id)
        try {
            val asheId = "characters:673fb05b-fe0a-55a5-bfd1-6005bf282d50"
            val ignatzId = "characters:ddb2a3c5-030a-53b7-984a-12ad49ca8720"
            val petraId = "characters:18d2d7d3-ae7f-50f9-b9b1-87a2de8ced3d"
            val hubertId = "characters:952b98a2-b51b-5d3b-a857-ef7cd2e3137a"

            compose.setContent {
                var catId by rememberSaveable { mutableStateOf<String?>("characters") }
                var entryId by rememberSaveable { mutableStateOf<String?>(null) }
                CompositionLocalProvider(LocalContext provides context) {
                    FireEmblemTheme {
                        ReadingPositionProvider {
                            GamePackCatalogScreen(
                                game = CompanionGame.THREE_HOUSES,
                                repository = thRepo,
                                query = "",
                                selectedCategoryId = catId,
                                selectedEntryId = entryId,
                                onQueryChange = {},
                                onOpenCategory = { catId = it },
                                onOpenEntry = { entryId = it },
                                onBackToCategories = { catId = null },
                                onCloseEntry = { entryId = null },
                            )
                        }
                    }
                }
            }

            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("catalog-open-character-comparison").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("catalog-open-character-comparison").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-picker-item:$asheId").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-picker-item:$asheId").performClick()
            compose.onNodeWithTag("comparison-picker-item:$ignatzId").performClick()
            compose.onNodeWithTag("comparison-picker-item:$petraId").performClick()
            compose.onNodeWithTag("comparison-picker-done").performClick()

            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-overview-card").fetchSemanticsNodes().isNotEmpty()
            }
            // TH caps unavailable
            compose.onNodeWithTag("comparison-group-tab:${ComparisonMetricGroup.CAP_MODIFIER.key}").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("comparison-group-unavailable").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-close").performClick()

            // Add 4th character from detail directly — no limit/replace dialog, immediately opens 4-actor comparison
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("修伯特·冯·贝斯特拉").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("修伯特·冯·贝斯特拉").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("game-pack-add-compare").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("game-pack-add-compare").performClick()

            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-actor-card:$hubertId").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-actor-card:$asheId").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("comparison-actor-card:$hubertId").performScrollTo().assertIsDisplayed()

            // Verify Traits & Skills matrix tabs render for all 4 actors
            compose.onNodeWithTag("comparison-tab:${ComparisonSectionTab.TRAITS.key}").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("comparison-pinned-traits").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-tab:${ComparisonSectionTab.SKILLS.key}").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("comparison-skills-section").fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            thRepo.close()
        }
    }

    @Test
    fun threeHousesAndEngageEntrypointsWorkAtNarrowLargeFontAndRestoreState() {
        val restorationTester = StateRestorationTester(compose)
        val engageRepo = GameDataV1Repository.open(context, CompanionGame.ENGAGE.id)
        try {
            val kagetsuId = "characters:dc307ed2-42eb-5539-bd6c-fc6ba98bef5c"
            val chloeId = "characters:57e65316-a328-51c4-af99-de802c5681fa"

            restorationTester.setContent {
                val baseDensity = LocalDensity.current
                val narrowLargeDensity = Density(baseDensity.density, fontScale = 1.3f)
                var catId by rememberSaveable { mutableStateOf<String?>("characters") }
                var entryId by rememberSaveable { mutableStateOf<String?>(kagetsuId) }
                CompositionLocalProvider(
                    LocalContext provides context,
                    LocalDensity provides narrowLargeDensity,
                ) {
                    FireEmblemTheme {
                        ReadingPositionProvider {
                            Box(Modifier.width(360.dp).fillMaxSize()) {
                                GamePackCatalogScreen(
                                    game = CompanionGame.ENGAGE,
                                    repository = engageRepo,
                                    query = "",
                                    selectedCategoryId = catId,
                                    selectedEntryId = entryId,
                                    onQueryChange = {},
                                    onOpenCategory = { catId = it },
                                    onOpenEntry = { entryId = it },
                                    onBackToCategories = { catId = null },
                                    onCloseEntry = { entryId = null },
                                )
                            }
                        }
                    }
                }
            }

            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("game-pack-add-compare").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("game-pack-add-compare").performClick()

            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("character-comparison-strip-open").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("character-comparison-strip-open").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-picker-search").fetchSemanticsNodes().isNotEmpty()
            }
            val dialogFontScale = compose.onNodeWithTag("comparison-picker-dialog")
                .fetchSemanticsNode().layoutInfo.density.fontScale
            assertTrue("Expected dialog to inherit fontScale=1.3, got $dialogFontScale", dialogFontScale >= 1.29f)
            compose.onNodeWithTag("comparison-picker-search").performTextInput("克萝艾")
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-picker-item:$chloeId").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-picker-item:$chloeId").performClick()
            compose.onNodeWithTag("comparison-picker-done").performClick()

            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-overview-card").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-actor-card:$kagetsuId").assertIsDisplayed()
            compose.onNodeWithTag("comparison-actor-card:$chloeId").assertIsDisplayed()

            restorationTester.emulateSavedInstanceStateRestore()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("comparison-actor-card:$kagetsuId").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("comparison-actor-card:$chloeId").assertIsDisplayed()
        } finally {
            engageRepo.close()
        }
    }

    @Composable
    private fun AcceptanceSurface(
        viewportWidthDp: Float? = null,
        fontScale: Float? = null,
        appearanceMode: AppAppearanceMode = AppAppearanceMode.LIGHT,
        content: @Composable () -> Unit,
    ) {
        val view = LocalView.current
        val actualDensity = LocalDensity.current
        val windowWidthPx = LocalWindowInfo.current.containerSize.width.takeIf { it > 0 } ?: view.width
        val density = viewportWidthDp?.takeIf { it > 0f }?.let {
            maxOf(actualDensity.density, windowWidthPx / it)
        } ?: actualDensity.density
        val resolvedFontScale = fontScale?.takeIf { it > 0f } ?: actualDensity.fontScale
        SideEffect {
            (view.context as? android.app.Activity)?.let { activity ->
                WindowInsetsControllerCompat(activity.window, view).apply {
                    val lightBars = appearanceMode == AppAppearanceMode.LIGHT
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
        }
        CompositionLocalProvider(
            LocalContext provides context,
            LocalDensity provides Density(density, resolvedFontScale),
        ) {
            FireEmblemTheme(appearanceOverride = appearanceMode) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
                }
            }
        }
    }

    private fun captureShot(filename: String) {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(target.getExternalFilesDir(null), "v034_comparison_accept").apply { mkdirs() }
        compose.waitForIdle()
        Thread.sleep(550)
        val bitmap = requireNotNull(
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot(),
        ) { "Device screenshot unavailable for $filename" }
        File(dir, filename).outputStream().use {
            assertTrue("Failed to write $filename", bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }

    @Test
    fun captureV034ComparisonAcceptanceShots() {
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("capture_v034_shots") != "true") return
        val profile = args.getString("shot_profile") ?: "tablet_light"

        val danteId = "characters:844d9b66-6a32-530c-bfc5-263b3fb67fab"
        val ursulaId = "characters:dfde48e0-9efb-558c-aa56-de1da7c23a56"
        val ishmaelId = "characters:4d07c9a1-6826-503f-821b-f92b6cf6ffc8"
        val etzelId = "characters:172b1879-9b93-502b-be0b-9bdb5c1032aa"

        val asheId = "characters:673fb05b-fe0a-55a5-bfd1-6005bf282d50"
        val ignatzId = "characters:ddb2a3c5-030a-53b7-984a-12ad49ca8720"
        val petraId = "characters:18d2d7d3-ae7f-50f9-b9b1-87a2de8ced3d"
        val hubertId = "characters:952b98a2-b51b-5d3b-a857-ef7cd2e3137a"

        val kagetsuId = "characters:dc307ed2-42eb-5539-bd6c-fc6ba98bef5c"
        val merrinId = "characters:62c37e5c-4ee4-561d-9c3d-cc801351d71b"
        val rafalId = "characters:9a4e7560-f938-58ac-8d3e-ed3e996bfa58"
        val chloeId = "characters:57e65316-a328-51c4-af99-de802c5681fa"

        when (profile) {
            "tablet_light" -> {
                val fwRepo = WikiDatabaseRepository.open(context)
                val thRepo = GameDataV1Repository.open(context, CompanionGame.THREE_HOUSES.id)
                val engageRepo = GameDataV1Repository.open(context, CompanionGame.ENGAGE.id)
                try {
                    val activeGame = mutableStateOf(CompanionGame.FORTUNES_WEAVE)
                    val draftState = mutableStateOf(
                        CharacterComparisonDraft(
                            orderedIds = listOf(danteId, ursulaId, ishmaelId, etzelId),
                            baselineId = danteId,
                            isOpen = true,
                        ),
                    )
                    compose.setContent {
                        AcceptanceSurface(appearanceMode = AppAppearanceMode.LIGHT) {
                            ReadingPositionProvider {
                                when (activeGame.value) {
                                    CompanionGame.FORTUNES_WEAVE -> CharacterComparisonScreen(
                                        game = CompanionGame.FORTUNES_WEAVE,
                                        draft = draftState.value,
                                        onDraftChange = { draftState.value = it },
                                        onClose = {},
                                        onOpenEntry = {},
                                        wikiRepository = fwRepo,
                                    )
                                    CompanionGame.THREE_HOUSES -> CharacterComparisonScreen(
                                        game = CompanionGame.THREE_HOUSES,
                                        draft = draftState.value,
                                        onDraftChange = { draftState.value = it },
                                        onClose = {},
                                        onOpenEntry = {},
                                        gamePackRepository = thRepo,
                                    )
                                    CompanionGame.ENGAGE -> CharacterComparisonScreen(
                                        game = CompanionGame.ENGAGE,
                                        draft = draftState.value,
                                        onDraftChange = { draftState.value = it },
                                        onClose = {},
                                        onOpenEntry = {},
                                        gamePackRepository = engageRepo,
                                    )
                                }
                            }
                        }
                    }

                    // 01: FW 4-char Stats tab with avatar-backed 差异速览 & clean ledger rows
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-overview-card").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("01_tablet_light_fw_4char_stats.png")

                    // 02: FW 4-char Learnable Skills Matrix tab
                    compose.runOnIdle {
                        draftState.value = draftState.value.copy(activeTabKey = ComparisonSectionTab.SKILLS.key)
                    }
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithTag("comparison-skills-section").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("02_tablet_light_fw_4char_skills_matrix.png")

                    // 03: FW 4-char Personal Growth (% & pt) scrolled to bottom to show 合计 footer row
                    compose.runOnIdle {
                        draftState.value = CharacterComparisonDraft(
                            orderedIds = listOf(danteId, ursulaId, ishmaelId, etzelId),
                            baselineId = ishmaelId,
                            isOpen = true,
                            activeGroupKey = ComparisonMetricGroup.PERSONAL_GROWTH.key,
                            activeTabKey = ComparisonSectionTab.STATS.key,
                        )
                    }
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithText("pt", substring = true).fetchSemanticsNodes().isNotEmpty()
                    }
                    compose.onNodeWithTag("comparison-group-total").performScrollTo()
                    captureShot("03_tablet_light_fw_growth_pp.png")

                    // 07: Picker multi-select dialog with 3 already selected + 完成 button
                    compose.runOnIdle {
                        draftState.value = CharacterComparisonDraft(
                            orderedIds = listOf(danteId, ursulaId, ishmaelId),
                            baselineId = danteId,
                            isOpen = true,
                        )
                    }
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithTag("comparison-add-actor").fetchSemanticsNodes().isNotEmpty()
                    }
                    compose.onNodeWithTag("comparison-add-actor").performClick()
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithTag("comparison-picker-item:$danteId").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("07_tablet_light_picker_multiselect.png")
                    compose.onNodeWithTag("comparison-picker-done").performClick()

                    // 04: TH 4-char 特技与资质 tab
                    compose.runOnIdle {
                        activeGame.value = CompanionGame.THREE_HOUSES
                        draftState.value = CharacterComparisonDraft(
                            orderedIds = listOf(asheId, ignatzId, petraId, hubertId),
                            baselineId = asheId,
                            isOpen = true,
                            activeTabKey = ComparisonSectionTab.TRAITS.key,
                        )
                    }
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-pinned-traits").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("04_tablet_light_th_4char_traits.png")

                    // 05: TH unavailable Caps Modifier gap notice
                    compose.runOnIdle {
                        draftState.value = draftState.value.copy(
                            activeTabKey = ComparisonSectionTab.STATS.key,
                            activeGroupKey = ComparisonMetricGroup.CAP_MODIFIER.key,
                        )
                    }
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithTag("comparison-group-unavailable").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("05_tablet_light_th_missing_caps.png")

                    // 06: Engage 3-char Cap Modifier with 拉法尔 未收录
                    compose.runOnIdle {
                        activeGame.value = CompanionGame.ENGAGE
                        draftState.value = CharacterComparisonDraft(
                            orderedIds = listOf(kagetsuId, merrinId, rafalId),
                            baselineId = kagetsuId,
                            isOpen = true,
                            activeTabKey = ComparisonSectionTab.STATS.key,
                            activeGroupKey = ComparisonMetricGroup.CAP_MODIFIER.key,
                        )
                    }
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-actor-card:$rafalId").fetchSemanticsNodes().isNotEmpty() &&
                            compose.onAllNodesWithText("已录最高").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("06_tablet_light_engage_3char_caps.png")
                } finally {
                    fwRepo.close()
                    thRepo.close()
                    engageRepo.close()
                }
            }

            "tablet_dark" -> {
                val engageRepo = GameDataV1Repository.open(context, CompanionGame.ENGAGE.id)
                try {
                    val draftState = mutableStateOf(
                        CharacterComparisonDraft(
                            orderedIds = listOf(kagetsuId, merrinId, rafalId, chloeId),
                            baselineId = kagetsuId,
                            isOpen = true,
                        ),
                    )
                    compose.setContent {
                        AcceptanceSurface(appearanceMode = AppAppearanceMode.DARK) {
                            ReadingPositionProvider {
                                CharacterComparisonScreen(
                                    game = CompanionGame.ENGAGE,
                                    draft = draftState.value,
                                    onDraftChange = { draftState.value = it },
                                    onClose = {},
                                    onOpenEntry = {},
                                    gamePackRepository = engageRepo,
                                )
                            }
                        }
                    }
                    // 08: Dark mode Engage 4-char Stats tab
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-overview-card").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("08_tablet_dark_engage_4char_stats.png")

                    // 09: Dark mode Engage 4-char Skills Matrix tab
                    compose.runOnIdle {
                        draftState.value = draftState.value.copy(activeTabKey = ComparisonSectionTab.SKILLS.key)
                    }
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithTag("comparison-skills-section").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("09_tablet_dark_engage_4char_skills.png")
                } finally {
                    engageRepo.close()
                }
            }

            "narrow_light" -> {
                val fwRepo = WikiDatabaseRepository.open(context)
                val thRepo = GameDataV1Repository.open(context, CompanionGame.THREE_HOUSES.id)
                try {
                    val activeGame = mutableStateOf(CompanionGame.FORTUNES_WEAVE)
                    val draftState = mutableStateOf(
                        CharacterComparisonDraft(
                            orderedIds = listOf(danteId, ursulaId, ishmaelId, etzelId),
                            baselineId = danteId,
                            isOpen = true,
                        ),
                    )
                    compose.setContent {
                        AcceptanceSurface(
                            viewportWidthDp = 360f,
                            fontScale = 1.3f,
                            appearanceMode = AppAppearanceMode.LIGHT,
                        ) {
                            ReadingPositionProvider {
                                if (activeGame.value == CompanionGame.FORTUNES_WEAVE) {
                                    CharacterComparisonScreen(
                                        game = CompanionGame.FORTUNES_WEAVE,
                                        draft = draftState.value,
                                        onDraftChange = { draftState.value = it },
                                        onClose = {},
                                        onOpenEntry = {},
                                        wikiRepository = fwRepo,
                                    )
                                } else {
                                    CharacterComparisonScreen(
                                        game = CompanionGame.THREE_HOUSES,
                                        draft = draftState.value,
                                        onDraftChange = { draftState.value = it },
                                        onClose = {},
                                        onOpenEntry = {},
                                        gamePackRepository = thRepo,
                                    )
                                }
                            }
                        }
                    }

                    // 10: Narrow 360dp / 1.3x FW 4-char Stats tab (pinned header + avatar overview + stat rows immediately visible)
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-overview-card").fetchSemanticsNodes().isNotEmpty()
                    }
                    compose.onNodeWithTag("comparison-actor-card:$danteId").assertIsDisplayed()
                    captureShot("10_narrow360_font13_light_fw_4char_stats.png")

                    // 11: Narrow 360dp / 1.3x TH 4-char Skills Matrix tab
                    compose.runOnIdle {
                        activeGame.value = CompanionGame.THREE_HOUSES
                        draftState.value = CharacterComparisonDraft(
                            orderedIds = listOf(asheId, ignatzId, petraId, hubertId),
                            baselineId = asheId,
                            isOpen = true,
                            activeTabKey = ComparisonSectionTab.SKILLS.key,
                        )
                    }
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-skills-section").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("11_narrow360_font13_light_th_skills_matrix.png")

                    // 12: Narrow 360dp / 1.3x multi-select picker inheriting fontScale=1.3
                    compose.onNodeWithTag("comparison-add-actor").performClick()
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithTag("comparison-picker-dialog").fetchSemanticsNodes().isNotEmpty()
                    }
                    val dialogScale = compose.onNodeWithTag("comparison-picker-dialog")
                        .fetchSemanticsNode().layoutInfo.density.fontScale
                    assertTrue("Picker dialog must inherit fontScale=1.3, got $dialogScale", dialogScale >= 1.29f)
                    captureShot("12_narrow360_font13_light_picker_dialog.png")
                } finally {
                    fwRepo.close()
                    thRepo.close()
                }
            }

            "narrow_dark" -> {
                val engageRepo = GameDataV1Repository.open(context, CompanionGame.ENGAGE.id)
                try {
                    val draftState = mutableStateOf(
                        CharacterComparisonDraft(
                            orderedIds = listOf(kagetsuId, merrinId, rafalId),
                            baselineId = kagetsuId,
                            isOpen = true,
                        ),
                    )
                    compose.setContent {
                        AcceptanceSurface(
                            viewportWidthDp = 360f,
                            fontScale = 1.3f,
                            appearanceMode = AppAppearanceMode.DARK,
                        ) {
                            ReadingPositionProvider {
                                CharacterComparisonScreen(
                                    game = CompanionGame.ENGAGE,
                                    draft = draftState.value,
                                    onDraftChange = { draftState.value = it },
                                    onClose = {},
                                    onOpenEntry = {},
                                    gamePackRepository = engageRepo,
                                )
                            }
                        }
                    }
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-overview-card").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("13_narrow360_font13_dark_engage_3char_stats.png")
                } finally {
                    engageRepo.close()
                }
            }

            "tablet_extra" -> {
                val fwRepo = WikiDatabaseRepository.open(context)
                val thRepo = GameDataV1Repository.open(context, CompanionGame.THREE_HOUSES.id)
                try {
                    val spdKey = ComparisonMetricKey(ComparisonMetricGroup.INITIAL, "速度", ComparisonMetricUnit.INTEGER).encode()
                    val defKey = ComparisonMetricKey(ComparisonMetricGroup.INITIAL, "防守", ComparisonMetricUnit.INTEGER).encode()
                    val showCatalog = mutableStateOf(true)
                    val activeGame = mutableStateOf(CompanionGame.FORTUNES_WEAVE)
                    val draftState = mutableStateOf(
                        CharacterComparisonDraft(
                            orderedIds = listOf(danteId, ursulaId, ishmaelId, etzelId),
                            baselineId = danteId,
                            isOpen = false,
                        ),
                    )
                    compose.setContent {
                        AcceptanceSurface(appearanceMode = AppAppearanceMode.LIGHT) {
                            ReadingPositionProvider {
                                if (showCatalog.value) {
                                    WikiCatalogScreen(
                                        repository = fwRepo,
                                        query = "",
                                        selectedCategoryId = "characters",
                                        selectedEntryId = null,
                                        onQueryChange = {},
                                        onOpenCategory = {},
                                        onOpenEntry = {},
                                        onBackToCategories = {},
                                        onCloseEntry = {},
                                        externalComparisonState = draftState.value,
                                        onComparisonStateChange = { draftState.value = it },
                                    )
                                } else if (activeGame.value == CompanionGame.FORTUNES_WEAVE) {
                                    CharacterComparisonScreen(
                                        game = CompanionGame.FORTUNES_WEAVE,
                                        draft = draftState.value,
                                        onDraftChange = { draftState.value = it },
                                        onClose = {},
                                        onOpenEntry = {},
                                        wikiRepository = fwRepo,
                                    )
                                } else {
                                    CharacterComparisonScreen(
                                        game = CompanionGame.THREE_HOUSES,
                                        draft = draftState.value,
                                        onDraftChange = { draftState.value = it },
                                        onClose = {},
                                        onOpenEntry = {},
                                        gamePackRepository = thRepo,
                                    )
                                }
                            }
                        }
                    }

                    // 14: Catalog entrypoint ("角色对比") + 4-actor top selection strip ("已选 4 人")
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("character-comparison-strip").fetchSemanticsNodes().isNotEmpty() &&
                            compose.onAllNodesWithTag("catalog-open-character-comparison").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("14_tablet_light_catalog_entry_strip.png")

                    // 15: Star-focused overview ("重点关注（2/3）" + "清除关注") + "只看差异"
                    compose.runOnIdle {
                        activeGame.value = CompanionGame.FORTUNES_WEAVE
                        draftState.value = CharacterComparisonDraft(
                            orderedIds = listOf(danteId, ursulaId, ishmaelId, etzelId),
                            baselineId = danteId,
                            isOpen = true,
                            differencesOnly = true,
                            focusedKeysByGroup = mapOf(
                                ComparisonMetricGroup.INITIAL.key to listOf(spdKey, defKey),
                            ),
                        )
                        showCatalog.value = false
                    }
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-clear-focus").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("15_tablet_light_fw_focused_diff_only.png")

                    // 16: TH 4-char Learnable Skills Matrix tab (normal 1.0x tablet density)
                    compose.runOnIdle {
                        activeGame.value = CompanionGame.THREE_HOUSES
                        draftState.value = CharacterComparisonDraft(
                            orderedIds = listOf(asheId, ignatzId, petraId, hubertId),
                            baselineId = asheId,
                            isOpen = true,
                            activeTabKey = ComparisonSectionTab.SKILLS.key,
                        )
                    }
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-skills-section").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("16_tablet_light_th_4char_skills_matrix.png")

                    // 17: FW 4-char Traits & Proficiencies tab (normal 1.0x tablet density)
                    compose.runOnIdle {
                        activeGame.value = CompanionGame.FORTUNES_WEAVE
                        draftState.value = CharacterComparisonDraft(
                            orderedIds = listOf(danteId, ursulaId, ishmaelId, etzelId),
                            baselineId = danteId,
                            isOpen = true,
                            activeTabKey = ComparisonSectionTab.TRAITS.key,
                        )
                    }
                    compose.waitUntil(15_000) {
                        compose.onAllNodesWithTag("comparison-pinned-traits").fetchSemanticsNodes().isNotEmpty()
                    }
                    captureShot("17_tablet_light_fw_4char_traits.png")
                } finally {
                    fwRepo.close()
                    thRepo.close()
                }
            }
        }
    }
}
