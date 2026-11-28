package com.fireemblem.companion.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.fireemblem.companion.content.CompanionGame
import com.fireemblem.companion.content.GameDataV1Repository
import com.fireemblem.companion.content.GamePackPageRequest
import com.fireemblem.companion.ui.theme.FireEmblemTheme
import java.io.File
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

class EngageOverhaulUiTest {
    @get:Rule
    val rule = createComposeRule()

    private fun captureIfEnabled(name: String) {
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("capture_engage_shots") != "true") return
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(target.getExternalFilesDir(null), "engage_overhaul_accept").apply { mkdirs() }
        rule.waitForIdle()
        Thread.sleep(650)
        val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        if (bmp != null) {
            File(dir, "$name.png").outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()
        }
    }

    private fun waitForTag(tag: String, timeoutMs: Long = 10_000) {
        rule.waitUntil(timeoutMs) {
            rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForText(text: String, substring: Boolean = false, timeoutMs: Long = 10_000) {
        rule.waitUntil(timeoutMs) {
            rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun engageOverhauledListsAndDetailHubsRenderAndSwitchCleanly() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        GameDataV1Repository.open(target, CompanionGame.ENGAGE.id).use { repo ->
            val bondRingS4 = repo.page(
                GamePackPageRequest(categoryId = "bond-rings", filterGroup = "br:s_skill", limit = 100),
            ).entries.firstOrNull { summary ->
                val detail = repo.entry(summary.id)
                val br = detail?.bondRing
                br != null && br.rank == "S" && br.skillName != null && br.variants.size >= 4
            }
            assertNotNull("Expected at least one S-rank bond ring with skill and 4 variants", bondRingS4)
            val sRingSummary = requireNotNull(bondRingS4)

            val marth = repo.page(GamePackPageRequest(categoryId = "emblems", query = "马尔斯")).entries.first()
            val paralogue = repo.page(GamePackPageRequest(categoryId = "paralogues", query = "先祖神龙")).entries.firstOrNull()
                ?: repo.page(GamePackPageRequest(categoryId = "paralogues")).entries.first()
            val mealChef = repo.page(GamePackPageRequest(categoryId = "meals", filterGroup = "atype:主厨指南", query = "路易")).entries.first()
            val mealPrefix = repo.page(GamePackPageRequest(categoryId = "meals", filterGroup = "atype:品质前缀")).entries.first()
            val engraving = repo.page(GamePackPageRequest(categoryId = "engravings")).entries.first()
            val investment = repo.page(GamePackPageRequest(categoryId = "country-investment")).entries.first()
            val dlcChapter = repo.page(GamePackPageRequest(categoryId = "dlc-chapters")).entries.first()

            val categoryState = mutableStateOf<String?>(null)
            val entryState = mutableStateOf<String?>(null)
            val queryState = mutableStateOf("")

            fun navigate(categoryId: String?, entryId: String?) {
                rule.runOnIdle {
                    queryState.value = ""
                    categoryState.value = categoryId
                    entryState.value = entryId
                }
            }

            rule.setContent {
                var query by remember { queryState }
                var selectedCategory by remember { categoryState }
                var selectedEntry by remember { entryState }
                FireEmblemTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                            GamePackCatalogScreen(
                                game = CompanionGame.ENGAGE,
                                repository = repo,
                                query = query,
                                selectedCategoryId = selectedCategory,
                                selectedEntryId = selectedEntry,
                                onQueryChange = { query = it },
                                onOpenCategory = { selectedCategory = it; selectedEntry = null },
                                onOpenEntry = { selectedEntry = it },
                                onBackToCategories = { selectedCategory = null; selectedEntry = null },
                                onCloseEntry = { selectedEntry = null },
                            )
                        }
                    }
                }
            }

            // 01: Engage catalog home
            waitForText("纹章士", substring = true)
            captureIfEnabled("01_engage_catalog_home")

            // 02: Bond rings list with filters
            navigate("bond-rings", null)
            waitForText("S 级专属特技", substring = true)
            captureIfEnabled("02_engage_bond_rings_list")

            // 03: Bond ring detail (S rank active + S skill highlight)
            navigate("bond-rings", sRingSummary.id)
            waitForTag("bond-ring-hub")
            waitForText("S 级特技激活")
            captureIfEnabled("03_engage_bond_ring_detail_s_rank")

            // 04: Switch rank to A -> stat-only state
            rule.onAllNodesWithText("A 级").onFirst().performClick()
            waitForText("仅属性补正")
            captureIfEnabled("04_engage_bond_ring_detail_a_rank")

            // 05: Emblems list
            navigate("emblems", null)
            waitForText("主线纹章士", substring = true)
            captureIfEnabled("05_engage_emblems_list")

            // 06: Emblem Marth detail - Combat tab
            navigate("emblems", marth.id)
            waitForTag("emblem-wiki-hub")
            waitForText("结合实战")
            captureIfEnabled("06_engage_emblem_marth_combat_tab")

            // 07: Emblem Marth detail - Inherit & Bond tab
            rule.onAllNodesWithText("继承与牵绊").onFirst().performClick()
            waitForText("可继承特技", substring = true)
            captureIfEnabled("07_engage_emblem_marth_inherit_tab")

            // 08: Emblem Marth detail - Engraving & Links tab
            rule.onAllNodesWithText("刻印与关联").onFirst().performClick()
            waitForText("纹章刻印", substring = true)
            captureIfEnabled("08_engage_emblem_marth_links_tab")

            // 09: Paralogues list
            navigate("paralogues", null)
            waitForText("纹章士外传", substring = true)
            captureIfEnabled("09_engage_paralogues_list")

            // 10: Paralogue detail hub
            navigate("paralogues", paralogue.id)
            waitForTag("chapter-guide-hub")
            captureIfEnabled("10_engage_paralogue_detail")

            // 11: Meals list (Chef Guide + Prefix filters)
            navigate("meals", null)
            waitForText("主厨指南", substring = true)
            captureIfEnabled("11_engage_meals_list")

            // 12: Meal Chef detail hub (Louis)
            navigate("meals", mealChef.id)
            waitForTag("meal-guide-hub")
            waitForText("烹饪熟练度梯度")
            captureIfEnabled("12_engage_meal_chef_detail")

            // 13: Meal Prefix detail hub
            navigate("meals", mealPrefix.id)
            waitForTag("meal-guide-hub")
            waitForText("级特性", substring = true)
            captureIfEnabled("13_engage_meal_prefix_detail")

            // 14: Engraving detail card
            navigate("engravings", engraving.id)
            waitForText(engraving.title, substring = true)
            captureIfEnabled("14_engage_engraving_detail")

            // 15: Country Investment detail hub
            navigate("country-investment", investment.id)
            waitForTag("investment-hub")
            captureIfEnabled("15_engage_country_investment_detail")

            // 16: DLC Chapter detail hub
            navigate("dlc-chapters", dlcChapter.id)
            waitForTag("chapter-guide-hub")
            captureIfEnabled("16_engage_dlc_chapter_detail")
        }
    }
}
