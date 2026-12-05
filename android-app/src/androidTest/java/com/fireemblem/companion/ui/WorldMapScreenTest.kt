package com.fireemblem.companion.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.fireemblem.companion.maps.MapChapter
import com.fireemblem.companion.maps.MapPoint
import com.fireemblem.companion.maps.MapRepository
import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class WorldMapScreenTest {
    @get:Rule val compose = createComposeRule()

    private val registryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <Input, Output> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<Input, Output>,
                input: Input,
                options: ActivityOptionsCompat?,
            ) = Unit
        }
    }

    private lateinit var root: File
    private lateinit var context: Context
    private lateinit var profilePreferences: SharedPreferences
    private lateinit var chapters: List<MapChapter>
    private lateinit var kaiPoints: List<MapPoint>
    private val compositionRevision = mutableIntStateOf(0)

    @Before fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        root = Files.createTempDirectory(target.cacheDir.toPath(), "world-map-ui-").toFile()
        profilePreferences = target.getSharedPreferences("world-map-ui-${UUID.randomUUID()}", Context.MODE_PRIVATE)
        context = object : ContextWrapper(target) {
            override fun getNoBackupFilesDir(): File = root
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                if (name == "personal-view") profilePreferences else super.getSharedPreferences(name, mode)
        }
        profilePreferences.edit().putString("profile", "profile-a").commit()
        MapRepository.open(context).use { repository ->
            chapters = repository.chapters
            kaiPoints = repository.points("kai")
        }
        assertEquals(setOf("kai", "dietrich", "theodora", "leda", "salvation"), chapters.map(MapChapter::id).toSet())
        assertTrue(kaiPoints.isNotEmpty())
    }

    @After fun tearDown() {
        profilePreferences.edit().clear().commit()
        root.deleteRecursively()
    }

    @Test fun selectsAllOfflineChaptersAndShowsAccessiblePointDetails() {
        showScreen()
        waitForMap()

        chapters.forEach { chapter ->
            compose.onNodeWithText(chapter.title).performScrollTo().performClick()
            waitForMap()
            compose.onNodeWithText(chapter.title).assertIsSelected()
        }

        val kai = chapters.single { it.id == "kai" }
        compose.onNodeWithText(kai.title).performScrollTo().performClick()
        waitForMap()
        compose.waitUntil(30000) {
            compose.onAllNodesWithContentDescription(MAP_CONTENT_DESCRIPTION).fetchSemanticsNodes().isNotEmpty()
        }

        assertTrue("The loaded map should expose its complete game-road network",
            compose.onAllNodesWithContentDescription(MAP_CONTENT_DESCRIPTION).fetchSemanticsNodes().isNotEmpty())

        val firstPoint = kaiPoints.first()
        openPoint(firstPoint)
        compose.onNodeWithText("标记已探索").assertIsDisplayed()
        compose.onNodeWithText(firstPoint.description.ifBlank { "暂无已核实的地点说明。" }).fetchSemanticsNode()
        compose.onNodeWithText("资料来源：fireemblem.top").fetchSemanticsNode()
    }

    @Test fun explorationMarkersRemainIsolatedBetweenProfiles() {
        showScreen()
        waitForMap()
        val firstPoint = kaiPoints.first()

        openPoint(firstPoint)
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("标记已探索").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("标记已探索").performClick()
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("取消探索标记").fetchSemanticsNodes().isNotEmpty()
        }

        switchProfile("profile-b")
        compose.onNodeWithText("关闭").performClick()
        openPoint(firstPoint)
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("标记已探索").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("标记已探索").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("取消探索标记").fetchSemanticsNodes().isEmpty())
    }

    @Test fun opensTheRequestedChapterAndExactMapPoint() {
        val chapterId = "salvation"
        val point = MapRepository.open(context).use { it.points(chapterId).first() }
        val chapter = chapters.single { it.id == chapterId }
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalActivityResultRegistryOwner provides registryOwner,
            ) {
                MaterialTheme {
                    WorldMapScreen(onBack = {}, initialChapterId = chapterId, initialPointId = point.id)
                }
            }
        }

        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("资料来源：fireemblem.top").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(chapter.title).assertIsSelected()
        compose.onNodeWithText(point.title).assertIsDisplayed()
        compose.onNodeWithText(point.description.ifBlank { "暂无已核实的地点说明。" }).assertIsDisplayed()
    }

    @Test
    fun supportsMaterialPinCollectionRouteAndCityMinimap() {
        val sampleMaterial = MapRepository.open(context).use { repo ->
            val routedMatIds = repo.richPoints("kai")
                .filter { it.point.node != null && it.materialIds.isNotEmpty() }
                .flatMap { it.materialIds }
                .toSet()
            repo.materials().first { it.id in routedMatIds }
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalActivityResultRegistryOwner provides registryOwner,
            ) {
                MaterialTheme {
                    WorldMapScreen(
                        onBack = {},
                        initialChapterId = "kai",
                        initialMaterialQuery = sampleMaterial.title,
                    )
                }
            }
        }

        waitForMap()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("正在定位素材：${sampleMaterial.title}", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("加入采集路线").tryScrollTo().performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("路线规划"))
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("路线已计算").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("王都内图"))
        compose.onNodeWithText("王都内图").tryScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("加尔古·玛库 / 王都内图").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(compose.onAllNodesWithText("大斗技场前 广场").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithContentDescription("关闭王都内图").performClick()
    }

    @Test
    fun savesPersonalPointBookmarkNoteAcrossReopen() {
        val point = MapRepository.open(context).use { it.points("kai").first() }
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalActivityResultRegistryOwner provides registryOwner,
            ) {
                MaterialTheme {
                    WorldMapScreen(onBack = {}, initialChapterId = "kai", initialPointId = point.id)
                }
            }
        }

        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("资料来源：fireemblem.top").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("地点笔记（如刷材料/商店备忘）").performScrollTo().performTextReplacement("测试重点采样")
        compose.onNodeWithText("保存备注").performScrollTo().performClick()
        compose.onNodeWithText("关闭").performClick()

        // Reopen same point and verify persisted note
        openPoint(point)
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("测试重点采样").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun supportsCarriageExpressModesAndGoldBudgetTurnPlanning() {
        val targetTitles = listOf("艾基纳水晶", "阿加尔金属", "欧多梦竺")
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalActivityResultRegistryOwner provides registryOwner,
            ) {
                MaterialTheme {
                    WorldMapScreen(
                        onBack = {},
                        initialChapterId = "kai",
                        initialCollectionMaterials = targetTitles,
                    )
                }
            }
        }

        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("较纯步行省", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("共乘马车速行与金币预算：").tryScrollTo().assertIsDisplayed()
        compose.onNodeWithText("较纯步行省", substring = true).tryScrollTo().assertIsDisplayed()

        // Switch to walk-only mode -> carriage summary clears cleanly
        compose.onNodeWithText("仅步行").tryScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("已乘马车速行", substring = true).fetchSemanticsNodes().isEmpty()
        }

        // Switch back to auto carriage + cap gold budget at 300G
        compose.onNodeWithText("自动算入马车").tryScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("300G").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("300G").tryScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("当前预算内已最优", substring = true).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText("已乘马车速行", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun entersAndExitsFullscreenMapModeCleanly() {
        showScreen()
        waitForMap()

        compose.onNodeWithText("全屏显示").tryScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("退出全屏").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("退出全屏").assertIsDisplayed()
        compose.onNodeWithContentDescription("全屏找素材").assertIsDisplayed()
        compose.onNodeWithText("退出全屏").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("退出全屏").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("全屏显示").tryScrollTo().assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.tryScrollTo() = apply {
        runCatching { performScrollTo() }
    }

    private fun showScreen() {
        compose.setContent {
            val revision = compositionRevision.intValue
            CompositionLocalProvider(
                LocalContext provides context,
                LocalActivityResultRegistryOwner provides registryOwner,
            ) {
                if (revision >= 0) MaterialTheme { WorldMapScreen(onBack = {}) }
            }
        }
    }

    private fun switchProfile(profile: String) {
        assertTrue(profilePreferences.edit().putString("profile", profile).commit())
        compose.runOnIdle { compositionRevision.intValue++ }
    }

    private fun waitForMap() {
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("全部地点").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openPoint(point: MapPoint) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(point.title))
        compose.onNodeWithText(point.title).performClick()
    }

    private companion object {
        const val MAP_CONTENT_DESCRIPTION = "世界地图，已显示游戏道路，可拖动缩放，地点也可从下方列表选择"
    }
}
