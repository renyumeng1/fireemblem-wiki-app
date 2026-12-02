package com.fireemblem.companion.ui

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fireemblem.companion.content.ActorRef
import com.fireemblem.companion.content.BirdDialogueRequest
import com.fireemblem.companion.content.CharacterLayoutOrderConfig
import com.fireemblem.companion.content.CompanionGame
import com.fireemblem.companion.content.GameDataV1Repository
import com.fireemblem.companion.content.GamePackPageRequest
import com.fireemblem.companion.content.SupportPairRequest
import com.fireemblem.companion.content.WikiDatabaseRepository
import com.fireemblem.companion.content.WikiPageRequest
import com.fireemblem.companion.engine.BuddyCampaignLine
import com.fireemblem.companion.personal.PersonalStore
import com.fireemblem.companion.personal.PersonalTierList
import com.fireemblem.companion.personal.RouteMergeCharacter
import com.fireemblem.companion.personal.RouteMergeSnapshot
import com.fireemblem.companion.ui.theme.FireEmblemTheme
import com.fireemblem.companion.update.AppUpdateCoordinator
import com.fireemblem.companion.update.AppUpdateSettings
import com.fireemblem.companion.update.AppUpdateStage
import com.fireemblem.companion.update.AppUpdaterUiState
import com.fireemblem.companion.update.ConnectivityProbeReport
import com.fireemblem.companion.update.MetadataProvenance
import com.fireemblem.companion.update.ReleaseVersion
import com.fireemblem.companion.update.UpdateCandidate
import com.fireemblem.companion.update.UpdateSettingsStore
import com.fireemblem.companion.update.UpdateSourceUrlBuilder
import com.fireemblem.companion.update.UpdateTransportMode
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class V035VisualAcceptanceTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var root: File
    private lateinit var context: Context

    private val dummyRegistryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <Input, Output> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<Input, Output>,
                input: Input,
                options: ActivityOptionsCompat?,
            ) = Unit
        }
    }

    @Before
    fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        root = Files.createTempDirectory(target.cacheDir.toPath(), "v035-visual-").toFile()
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
    private fun VisualSurface(
        appearance: AppAppearanceMode = AppAppearanceMode.LIGHT,
        fontScale: Float = 1f,
        widthLimit: Dp? = null,
        content: @Composable () -> Unit,
    ) {
        val cur = LocalDensity.current
        FireEmblemTheme(appearanceOverride = appearance) {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalActivityResultRegistryOwner provides dummyRegistryOwner,
                LocalDensity provides Density(cur.density, fontScale),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        val containerMod = if (widthLimit != null) {
                            Modifier.width(widthLimit).fillMaxHeight().padding(8.dp)
                        } else {
                            Modifier.fillMaxSize().padding(12.dp)
                        }
                        Box(containerMod) {
                            content()
                        }
                    }
                }
            }
        }
    }

    private fun capture(filename: String) {
        compose.waitForIdle()
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("capture_v035_shots") != "true") return
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(target.getExternalFilesDir(null), "v035_accept").apply { mkdirs() }
        Thread.sleep(600)
        compose.waitForIdle()
        val bitmap = requireNotNull(
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot(),
        ) { "Device screenshot unavailable for $filename" }
        File(dir, filename).outputStream().use { out ->
            assertTrue("Failed to write $filename", bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        }
        bitmap.recycle()
    }

    private fun waitForTag(tag: String, timeoutMs: Long = 15_000L, useUnmergedTree: Boolean = false) {
        try {
            compose.waitUntil(timeoutMs) {
                compose.onAllNodesWithTag(tag, useUnmergedTree = useUnmergedTree).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (err: Throwable) {
            val probeTags = listOf(
                "wiki-support-pair-dialog",
                "engage-support-pair-dialog",
                "support-transcript-card",
                "support-open-sequential",
                "support-transcript-toggle",
                "support-unified-reader",
                "dialogue-mode:sequential",
                "dialogue-mode:fulltext",
                "dialogue-advance-surface",
                "dialogue-fulltext-list",
            )
            val present = probeTags.filter {
                compose.onAllNodesWithTag(it, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            throw AssertionError("Timed out waiting for tag='$tag'; presentTags=$present", err)
        }
    }

    @Test
    fun captureFortunesWeaveV035Gallery() {
        WikiDatabaseRepository.open(context).use { repo ->
            val dante = repo.page(WikiPageRequest(categoryId = "characters", query = "丹提"))
                .entries.first { it.title == "丹提" }
            val pair = requireNotNull(repo.supportPairs(SupportPairRequest(characterName = "丹提", limit = 100)))
                .entries.first {
                    it.dialogueCount > 0 &&
                        listOf(it.first, it.second).all { p -> p.wikiCharacterId != null } &&
                        repo.supportDialogueForPair(it.pairId).isNotEmpty()
                }
            val partner = if (pair.first.wikiCharacterId == dante.id) pair.second else pair.first
            val firstBird = requireNotNull(repo.birdDialogues(BirdDialogueRequest(limit = 10))).entries.first()

            CharacterDetailLayoutStore.write(
                context,
                CompanionGame.FORTUNES_WEAVE.id,
                CharacterLayoutOrderConfig(
                    tabOrder = listOf("social", "all", "overview", "skills", "archive"),
                    sectionOrders = mapOf("social" to listOf("quotes", "supports", "gifts", "meals")),
                ),
            )

            val screenMode = mutableStateOf("wiki")
            compose.setContent {
                VisualSurface {
                    when (screenMode.value) {
                        "wiki" -> WikiCatalogScreen(
                            repository = repo,
                            query = "",
                            selectedCategoryId = "characters",
                            selectedEntryId = dante.id,
                            onQueryChange = {},
                            onOpenCategory = {},
                            onOpenEntry = {},
                            onBackToCategories = {},
                            onCloseEntry = {},
                        )
                        else -> BirdDialoguesGuideScreen(
                            repository = repo,
                            onBack = { screenMode.value = "wiki" },
                        )
                    }
                }
            }

            waitForTag("wiki-hub-tab:social")
            compose.onNodeWithTag("wiki-hub-tab:social").performScrollTo().performClick()
            waitForTag("wiki-character-actor-quotes")
            compose.onNodeWithTag("wiki-character-actor-quotes").performScrollTo().assertIsDisplayed()
            capture("01_fw_character_quotes_and_supports_tablet.png")

            // Open support partner grid & pair dialog -> Launch Unified Sequential Reader -> Toggle Illustrated Full-Text
            waitForTag("wiki-character-supports")
            compose.onNodeWithTag("wiki-character-supports").performScrollTo().performClick()
            waitForTag("wiki-support-partner:${partner.displayName}")
            compose.onNodeWithTag("wiki-support-partner:${partner.displayName}").performScrollTo()
            capture("01b_fw_support_partner_grid_tablet.png")
            compose.onNodeWithTag("wiki-support-partner:${partner.displayName}").performClick()
            waitForTag("wiki-support-pair-dialog")
            waitForTag("dialogue-advance-surface")
            compose.onNodeWithTag("dialogue-advance-surface").performScrollTo()
            compose.onNodeWithTag("dialogue-prev-btn").performScrollTo()
            capture("02_fw_support_sequential_stage_tablet.png")

            // Step to the first verified choice point if present to capture the unselected waiting state
            var steppedToChoice = false
            repeat(10) {
                if (!steppedToChoice &&
                    compose.onAllNodesWithTag("dialogue-choice-options:6").fetchSemanticsNodes().isEmpty()
                ) {
                    val nextNodes = compose.onAllNodesWithTag("dialogue-next-btn").fetchSemanticsNodes()
                    if (nextNodes.isNotEmpty() &&
                        compose.onAllNodesWithText("请在下方选择回应", substring = true).fetchSemanticsNodes().isEmpty()
                    ) {
                        runCatching {
                            compose.onNodeWithTag("dialogue-next-btn").performScrollTo().performClick()
                            compose.waitForIdle()
                        }
                    }
                }
                if (compose.onAllNodesWithText("请在下方选择回应", substring = true).fetchSemanticsNodes().isNotEmpty()) {
                    steppedToChoice = true
                }
            }
            if (steppedToChoice) {
                compose.onNodeWithTag("dialogue-advance-surface").performScrollTo()
                capture("02b_fw_branch_choice_waiting_tablet.png")
            }

            compose.onNodeWithTag("dialogue-mode:fulltext").performScrollTo().performClick()
            waitForTag("dialogue-fulltext-list")
            capture("03_fw_support_fulltext_avatars_tablet.png")

            // Switch cleanly from WikiCatalogScreen + dialogs to FW Bird Dialogues inside the same setContent
            compose.runOnIdle { screenMode.value = "birds" }
            waitForTag("bird-dialogues-grid")
            compose.onNodeWithTag("bird-dialogues-grid")
                .performScrollToNode(hasTestTag("bird-dialogue-card-${firstBird.entryId}"))
            compose.onNodeWithTag("bird-dialogue-card-${firstBird.entryId}").performClick()
            waitForTag("bird-dialogue-detail-back")
            capture("04_fw_bird_dialogue_detail_tablet.png")
        }
    }

    @Test
    fun captureThreeHousesAndEngageV035Gallery() {
        GameDataV1Repository.open(context, CompanionGame.THREE_HOUSES.id).use { thRepo ->
            GameDataV1Repository.open(context, CompanionGame.ENGAGE.id).use { engageRepo ->
                val thChars = thRepo.page(GamePackPageRequest(categoryId = "characters", limit = 60)).entries
                val edelgard = thChars.firstOrNull { charEntry ->
                    val detail = thRepo.entry(charEntry.id)?.characterWiki
                    detail != null &&
                        thRepo.reactionQuotesForCharacter(charEntry.id).isNotEmpty() &&
                        detail.lectureQuestions.isNotEmpty() &&
                        detail.adviceQuestions.isNotEmpty() &&
                        detail.supportPartners.any { it.supportEntryId != null }
                } ?: thChars.first { it.title.contains("艾黛尔贾特") }
                val wiki = requireNotNull(thRepo.entry(edelgard.id)?.characterWiki)
                val thPartner = wiki.supportPartners.first { it.supportEntryId != null }

                CharacterDetailLayoutStore.write(
                    context,
                    CompanionGame.THREE_HOUSES.id,
                    CharacterLayoutOrderConfig(
                        tabOrder = listOf("social", "academy", "all", "overview", "skills", "archive"),
                        sectionOrders = mapOf(
                            "social" to listOf("quotes", "supports", "gifts", "meals", "lost_items"),
                            "academy" to listOf("lecture_questions", "advice_box", "tea_party"),
                        ),
                    ),
                )

                val engageChars = engageRepo.page(GamePackPageRequest(categoryId = "characters", limit = 60)).entries
                val alear = engageChars.firstOrNull { charEntry ->
                    val w = engageRepo.entry(charEntry.id)?.characterWiki
                    w != null &&
                        engageRepo.reactionQuotesForCharacter(charEntry.id).isNotEmpty() &&
                        w.supportPartners.any { p ->
                            p.targetEntryId != null &&
                                engageRepo.supportDialogueForCharacters(charEntry.id, requireNotNull(p.targetEntryId)).isNotEmpty()
                        }
                } ?: engageChars.first { it.title.contains("琉尔") }
                val alearWiki = requireNotNull(engageRepo.entry(alear.id)?.characterWiki)
                val engPartner = alearWiki.supportPartners.first { p ->
                    p.targetEntryId != null &&
                        engageRepo.supportDialogueForCharacters(alear.id, requireNotNull(p.targetEntryId)).isNotEmpty()
                }

                CharacterDetailLayoutStore.write(
                    context,
                    CompanionGame.ENGAGE.id,
                    CharacterLayoutOrderConfig(
                        tabOrder = listOf("social", "all", "overview", "skills", "archive"),
                        sectionOrders = mapOf("social" to listOf("quotes", "supports", "gifts", "meals")),
                    ),
                )

                val gameStep = mutableIntStateOf(0)
                val thCategory = mutableStateOf("characters")
                val thSelected = mutableStateOf<String?>(edelgard.id)
                val thQuery = mutableStateOf("")
                val engSelected = mutableStateOf<String?>(null)
                val engQuery = mutableStateOf("拉法尔")

                compose.setContent {
                    VisualSurface {
                        if (gameStep.intValue == 0) {
                            GamePackCatalogScreen(
                                game = CompanionGame.THREE_HOUSES,
                                repository = thRepo,
                                query = thQuery.value,
                                selectedCategoryId = thCategory.value,
                                selectedEntryId = thSelected.value,
                                onQueryChange = { thQuery.value = it },
                                onOpenCategory = {},
                                onOpenEntry = { thSelected.value = it },
                                onBackToCategories = {},
                                onCloseEntry = { thSelected.value = null },
                            )
                        } else {
                            GamePackCatalogScreen(
                                game = CompanionGame.ENGAGE,
                                repository = engageRepo,
                                query = engQuery.value,
                                selectedCategoryId = "characters",
                                selectedEntryId = engSelected.value,
                                onQueryChange = { engQuery.value = it },
                                onOpenCategory = {},
                                onOpenEntry = { engSelected.value = it },
                                onBackToCategories = {},
                                onCloseEntry = { engSelected.value = null },
                            )
                        }
                    }
                }

                // 1) Three Houses showcases
                waitForTag("character-wiki-hub")
                compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag("game-pack-actor-quotes"))
                waitForTag("game-pack-actor-quotes")
                compose.onNodeWithTag("game-pack-actor-quotes").performScrollTo().assertIsDisplayed()
                capture("05_th_character_dining_quotes_tablet.png")

                compose.onNodeWithTag("wiki-hub-tab:academy").performScrollTo().performClick()
                waitForTag("character-lecture-questions")
                compose.onNodeWithTag("character-lecture-questions").assertIsDisplayed()
                capture("08_th_lecture_question_avatars_tablet.png")
                compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag("character-advice-box"))
                waitForTag("character-advice-box")
                compose.onNodeWithTag("character-advice-box").assertIsDisplayed()
                capture("09_th_advice_box_dialogue_tablet.png")

                compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag("wiki-hub-tab:social"))
                compose.onNodeWithTag("wiki-hub-tab:social").performClick()
                compose.onNodeWithTag("character-wiki-hub")
                    .performScrollToNode(hasTestTag("game-pack-support-partner:${thPartner.name}"))
                compose.onNodeWithTag("game-pack-support-partner:${thPartner.name}").performScrollTo().performClick()
                compose.waitUntil(15_000) { thSelected.value == thPartner.supportEntryId }
                waitForTag("support-dialogue-card")
                waitForTag("dialogue-advance-surface")
                compose.onNodeWithTag("dialogue-advance-surface").performScrollTo()
                capture("06_th_support_sequential_stage_tablet.png")

                compose.onNodeWithTag("dialogue-mode:fulltext").performScrollTo().performClick()
                waitForTag("dialogue-fulltext-list")
                compose.onNodeWithTag("dialogue-fulltext-group:0").performScrollTo()
                capture("07_th_support_fulltext_avatars_tablet.png")

                val rheaSupport = requireNotNull(
                    thRepo.page(GamePackPageRequest(categoryId = "supports", query = "蕾雅", limit = 10))
                        .entries.firstOrNull { it.title.contains("蕾雅") },
                ) { "Missing Three Houses Rhea support entry for visual acceptance" }
                compose.runOnIdle {
                    thCategory.value = "supports"
                    thQuery.value = ""
                    thSelected.value = rheaSupport.id
                }
                compose.waitUntil(15_000) {
                    compose.onAllNodesWithText("蕾雅", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                waitForTag("support-dialogue-card")
                waitForTag("dialogue-advance-surface")
                compose.onNodeWithTag("dialogue-advance-surface").performScrollTo()
                capture("10_th_rhea_portrait_grid_tablet.png")

                repeat(3) {
                    compose.onNodeWithTag("dialogue-next-btn").performScrollTo().performClick()
                    compose.waitForIdle()
                }
                waitForTag("stage-portrait:protagonist-choice")
                compose.onNodeWithTag("dialogue-advance-surface").performScrollTo()
                capture("10b_th_choice_protagonist_duo_tablet.png")

                // 2) Switch cleanly to Engage inside the same setContent
                compose.runOnIdle { gameStep.intValue = 1 }
                compose.waitUntil(15_000) {
                    compose.onAllNodesWithText("拉法尔", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                capture("11_engage_dlc_rafal_portrait_tablet.png")

                compose.runOnIdle {
                    engQuery.value = ""
                    engSelected.value = alear.id
                }
                waitForTag("character-wiki-hub")
                compose.onNodeWithTag("character-wiki-hub").performScrollToNode(hasTestTag("game-pack-actor-quotes"))
                waitForTag("game-pack-actor-quotes")
                compose.onNodeWithTag("game-pack-actor-quotes").performScrollTo().assertIsDisplayed()
                waitForTag("game-pack-actor-quotes-toggle")
                compose.onNodeWithTag("game-pack-actor-quotes-toggle").performClick()
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText("展开 ▼", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag("game-pack-actor-quotes-toggle").performClick()
                compose.waitForIdle()
                capture("12_engage_character_dining_quotes_tablet.png")

                compose.onNodeWithTag("character-wiki-hub")
                    .performScrollToNode(hasTestTag("game-pack-support-partner:${engPartner.name}"))
                compose.onNodeWithTag("game-pack-support-partner:${engPartner.name}").performScrollTo().performClick()
                waitForTag("engage-support-pair-dialog")
                waitForTag("dialogue-advance-surface")
                compose.onNodeWithTag("dialogue-prev-btn").performScrollTo()
                capture("13_engage_support_sequential_stage_tablet.png")

                compose.onNodeWithTag("dialogue-mode:fulltext").performClick()
                waitForTag("dialogue-fulltext-list")
                capture("14_engage_support_fulltext_avatars_tablet.png")
            }
        }
    }

    @Test
    fun capturePersonalAvatarsUpdaterAndNarrowDarkV035Gallery() {
        WikiDatabaseRepository.open(context).use { repo ->
            val store = PersonalStore(context)
            val chars = repo.page(WikiPageRequest(categoryId = "characters", limit = 6)).entries
            val kai = chars.firstOrNull { it.title.contains("凯伊") } ?: chars[0]
            val alexandra = repo.page(WikiPageRequest(categoryId = "characters", query = "亚历珊德拉", limit = 5))
                .entries.firstOrNull { it.title == "亚历珊德拉" } ?: chars[1]
            val companionIds = chars.take(4).map { it.id }

            store.edit(
                UUID.randomUUID().toString(),
                "bookmark",
                buildJsonObject {
                    put("profileId", "global")
                    put("name", kai.title)
                    put("wikiId", kai.id)
                    put("favorite", true)
                    put("completed", false)
                    put("note", "主力培养记录")
                },
                deleted = false,
                expectedParents = emptySet(),
            )
            val rm = RouteMergeCharacter(
                profileId = "global",
                characterId = alexandra.id,
                characterName = alexandra.title,
            ).withSnapshot(
                RouteMergeSnapshot(BuddyCampaignLine.KAI, 20, "天翼兵", listOf(42, 24, 10, 22, 18, 19, 20, 14, 15)),
            )
            val rmEntityId = RouteMergeCharacter.entityId("global", rm.characterId)
            store.edit(
                rmEntityId,
                RouteMergeCharacter.KIND,
                rm.payload(),
                deleted = false,
                expectedParents = emptySet(),
            )
            var tier = PersonalTierList(profileId = "global", name = "开荒主力梯度榜")
            companionIds.forEachIndexed { idx, cid ->
                tier = tier.assign(cid, if (idx < 2) "tier-s" else "tier-a", "主力")
            }
            store.edit(
                UUID.randomUUID().toString(),
                PersonalTierList.KIND,
                tier.payload(),
                deleted = false,
                expectedParents = emptySet(),
            )

            val sha = "8".repeat(64)
            val fakeCandidate = UpdateCandidate(
                repository = UpdateSourceUrlBuilder.DEFAULT_REPOSITORY,
                version = ReleaseVersion(0, 3, 6),
                releaseId = 9001L,
                assetId = 9002L,
                assetName = "fireemblem-companion-0.3.6-release.apk",
                expectedSizeBytes = 43_500_000L,
                expectedSha256 = sha,
                assetDigestSha256 = sha,
                officialApkUrl = "https://github.com/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/download/v0.3.6/fireemblem-companion-0.3.6-release.apk",
                officialChecksumUrl = "https://github.com/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/download/v0.3.6/SHA256SUMS.txt",
                htmlUrl = "https://github.com/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/tag/v0.3.6",
                cleanReleaseNotesMarkdown = "### v0.3.6 测试预览\n- 支持应用内安全更新、代理加速与包体校验\n- 持续优化三作头像框选与对话阅读器",
                rawReleaseNotes = "raw",
                provenance = MetadataProvenance.OFFICIAL_DIRECT,
                fetchedAtMs = System.currentTimeMillis(),
            )
            UpdateSettingsStore(context).update {
                it.copy(
                    autoCheckEnabled = true,
                    lastSuccessfulCheckAtMs = System.currentTimeMillis(),
                    lastAutomaticAttemptAtMs = System.currentTimeMillis(),
                    cachedCandidate = fakeCandidate,
                )
            }

            val pairs = requireNotNull(repo.supportPairs(SupportPairRequest(limit = 30))).entries
            val dantePair = pairs.first {
                it.dialogueCount > 0 && repo.supportDialogueForPair(it.pairId).isNotEmpty()
            }
            val transcripts = repo.supportDialogueForPair(dantePair.pairId)
            val editions = transcripts.map { tr ->
                DialogueEditionOption(
                    languageTag = tr.languageTag,
                    shortLabel = if (tr.languageTag.startsWith("zh")) "中" else "原",
                    languageLabel = tr.languageLabel,
                    sourceTitle = tr.sourceTitle,
                    sourceUrl = tr.sourceUrl,
                    sourceRevision = tr.sourceRevision,
                    conversations = tr.conversations,
                )
            }

            val slide = mutableIntStateOf(0)
            compose.setContent {
                when (slide.intValue) {
                    0 -> VisualSurface {
                        LaunchedEffect(Unit) {
                            AppUpdateCoordinator.refreshStateFromDisk(context)
                        }
                        FireEmblemCompanionApp()
                    }
                    1 -> VisualSurface {
                        val state = AppUpdaterUiState(
                            installedVersionName = "0.3.5",
                            installedVersionCode = 115L,
                            settings = AppUpdateSettings(
                                autoCheckEnabled = true,
                                transportMode = UpdateTransportMode.DIRECT_API_PROXY_APK,
                                customProxyPrefix = "https://gh-proxy.example.com/",
                                lastSuccessfulCheckAtMs = System.currentTimeMillis(),
                            ),
                            candidate = fakeCandidate,
                            stage = AppUpdateStage.AVAILABLE,
                            connectivityReport = ConnectivityProbeReport(
                                apiReachable = true,
                                apiMessage = "版本接口直连正常（HTTP 200）",
                                apkReachable = true,
                                apkMessage = "代理下载节点可达（HTTP 206）",
                            ),
                            cacheBytes = 4_200_000L,
                            showNavBadge = true,
                            showBanner = true,
                        )
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            AppUpdateSettingsCardContent(
                                state = state,
                                externalOpenSignal = 1,
                                onCheckNow = {},
                                onProbeConnectivity = {},
                                onDownload = { _, _ -> },
                                onDismissMeteredPrompt = {},
                                onCancelDownload = {},
                                onInstall = {},
                                onIgnoreVersion = {},
                                onClearCache = {},
                                onUpdateSettings = { _, _, _ -> },
                            )
                        }
                    }
                    2 -> VisualSurface(appearance = AppAppearanceMode.DARK, fontScale = 1.3f, widthLimit = 360.dp) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            UnifiedDialogueReader(
                                gameId = CompanionGame.FORTUNES_WEAVE.id,
                                pairOrSourceId = dantePair.pairId,
                                editions = editions,
                                resolveActors = { refs -> withContext(Dispatchers.IO) { repo.resolveActors(refs) } },
                                confirmedPairParticipants = listOfNotNull(
                                    dantePair.first.wikiCharacterId?.let {
                                        ActorRef(CompanionGame.FORTUNES_WEAVE.id, it, displayName = dantePair.first.displayName)
                                    },
                                    dantePair.second.wikiCharacterId?.let {
                                        ActorRef(CompanionGame.FORTUNES_WEAVE.id, it, displayName = dantePair.second.displayName)
                                    },
                                ),
                            )
                        }
                    }
                    else -> VisualSurface(appearance = AppAppearanceMode.DARK, fontScale = 1.3f, widthLimit = 360.dp) {
                        val state = AppUpdaterUiState(
                            installedVersionName = "0.3.5",
                            installedVersionCode = 115L,
                            settings = AppUpdateSettings(
                                autoCheckEnabled = true,
                                transportMode = UpdateTransportMode.AUTO,
                                customProxyPrefix = "https://gh-proxy.example.com/",
                                lastSuccessfulCheckAtMs = System.currentTimeMillis(),
                            ),
                            candidate = fakeCandidate,
                            stage = AppUpdateStage.AVAILABLE,
                            showNavBadge = true,
                            showBanner = true,
                        )
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            UpdateAvailableBanner(state = state, onViewUpdate = {}, onIgnoreVersion = {})
                            AppUpdateSettingsCardContent(
                                state = state,
                                externalOpenSignal = 1,
                                onCheckNow = {},
                                onProbeConnectivity = {},
                                onDownload = { _, _ -> },
                                onDismissMeteredPrompt = {},
                                onCancelDownload = {},
                                onInstall = {},
                                onIgnoreVersion = {},
                                onClearCache = {},
                                onUpdateSettings = { _, _, _ -> },
                            )
                        }
                    }
                }
            }

            waitForTag("updater-banner")
            waitForTag("personal-nav-update-badge", useUnmergedTree = true)
            capture("15_home_updater_banner_nav_badge_tablet.png")

            compose.onNodeWithTag("updater-banner-view").performClick()
            waitForTag("updater-settings-card")
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("主力培养记录", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodesWithText("主力培养记录", substring = true)[0].performScrollTo()
            capture("16_personal_avatars_cluster_and_banner_tablet.png")
            compose.onAllNodesWithText("展开名单 ▼", substring = true)[0].performScrollTo().performClick()
            waitForTag("personal-record-avatar:$rmEntityId")
            compose.onAllNodesWithText("开荒主力梯度榜", substring = true)[0].performScrollTo()
            capture("16b_personal_tier_cluster_tablet.png")

            compose.runOnIdle { slide.intValue = 1 }
            waitForTag("updater-integrity-toggle")
            compose.onNodeWithTag("updater-integrity-toggle").performScrollTo().performClick()
            waitForTag("updater-integrity-details")
            compose.onNodeWithTag("updater-proxy-preview").performScrollTo().assertIsDisplayed()
            capture("17_updater_settings_notes_checksum_proxy_tablet.png")

            compose.runOnIdle { slide.intValue = 2 }
            waitForTag("dialogue-advance-surface")
            capture("18_narrow_dark_dialogue_sequential.png")

            compose.onNodeWithTag("dialogue-mode:fulltext").performScrollTo().performClick()
            waitForTag("dialogue-fulltext-list")
            capture("19_narrow_dark_dialogue_fulltext.png")

            compose.runOnIdle { slide.intValue = 3 }
            waitForTag("updater-banner")
            waitForTag("updater-release-notes")
            capture("20_narrow_dark_updater_panel.png")
        }
    }
}
