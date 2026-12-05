package com.fireemblem.companion.ui

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fireemblem.companion.maps.MapRepository
import com.fireemblem.companion.ui.theme.FireEmblemTheme
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorldMapVisualAcceptanceTest {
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
        root = Files.createTempDirectory(target.cacheDir.toPath(), "world-map-accept-").toFile()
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
    private fun MapAcceptSurface(
        maxWidth: Dp = Dp.Unspecified,
        maxHeight: Dp = Dp.Unspecified,
        content: @Composable () -> Unit,
    ) {
        FireEmblemTheme(appearanceOverride = AppAppearanceMode.LIGHT) {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalActivityResultRegistryOwner provides dummyRegistryOwner,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val sizeMod = Modifier
                            .let { if (maxWidth != Dp.Unspecified) it.widthIn(max = maxWidth) else it }
                            .let { if (maxHeight != Dp.Unspecified) it.heightIn(max = maxHeight) else it }
                            .fillMaxSize()
                        Box(sizeMod) {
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
        if (args.getString("capture_world_map_shots") != "true") return
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(target.getExternalFilesDir(null), "world_map_accept").apply { mkdirs() }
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

    @Test
    fun capturePhoneOverhaulScreens() {
        val mats = MapRepository.open(context).use { repo ->
            val ids = repo.richPoints("kai").flatMap { it.materialIds }.distinct().take(3).toSet()
            repo.materials().filter { it.id in ids }
        }
        val richPoint = MapRepository.open(context).use { repo ->
            repo.richPoints("kai").first { it.primaryMaterials.isNotEmpty() && it.explorationCount > 0 }.point
        }

        // 1. Overview (forced to phone dimensions even when verified on iPA2693 tablet)
        compose.setContent {
            MapAcceptSurface(maxWidth = 412.dp, maxHeight = 880.dp) {
                WorldMapScreen(onBack = {}, initialChapterId = "kai")
            }
        }
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("全部地点").fetchSemanticsNodes().isNotEmpty()
        }
        capture("01_phone_kai_overview.png")

        // 2. Material PIN + zoomed canvas badges
        val matTitle = mats.first().title
        compose.onNodeWithText("找素材").performScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("素材定位与采集清单").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("搜索素材名称或分类（如 锻造石 / 食材）").performTextReplacement(matTitle)
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("图上定位").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("图上定位")[0].performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("正在定位素材：$matTitle", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("放大地图").performScrollTo().performClick()
        compose.onNodeWithContentDescription("放大地图").performClick()
        capture("02_phone_material_pin_zoom.png")

        // 3. Collection route itinerary + city minimap + point detail via dedicated launches
        compose.onNodeWithText("加入采集路线").performScrollTo().performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("路线规划"))
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("路线已计算").fetchSemanticsNodes().isNotEmpty()
        }
        capture("03_phone_collection_route.png")

        // 4. City minimap
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("王都内图"))
        compose.onNodeWithText("王都内图").performScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("加尔古·玛库 / 王都内图").fetchSemanticsNodes().isNotEmpty()
        }
        capture("04_phone_city_minimap.png")
        compose.onNodeWithContentDescription("关闭王都内图").performClick()

        // 5. Clear pin and open Rich Point Detail Dialog
        compose.onNodeWithContentDescription("取消定位素材").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("全部地点").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(richPoint.title))
        compose.onNodeWithText(richPoint.title).performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("资料来源：fireemblem.top").fetchSemanticsNodes().isNotEmpty()
        }
        capture("05_phone_point_detail.png")
        compose.onNodeWithText("关闭").performClick()
    }

    @Test
    fun captureTabletExpandedScreen() {
        val preferred = listOf("艾基纳水晶", "阿加尔金属", "欧多梦竺")
        val mats = MapRepository.open(context).use { repo ->
            val available = repo.materials().map { it.title }.toSet()
            if (preferred.all { it in available }) {
                preferred
            } else {
                val ids = repo.richPoints("kai").flatMap { it.materialIds }.distinct().take(3).toSet()
                repo.materials().filter { it.id in ids }.map { it.title }
            }
        }
        compose.setContent {
            MapAcceptSurface {
                WorldMapScreen(
                    onBack = {},
                    initialChapterId = "kai",
                    initialCollectionMaterials = mats,
                )
            }
        }
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("路线已计算").fetchSemanticsNodes().isNotEmpty()
        }
        capture("06_tablet_expanded_collection.png")

        compose.onNodeWithText("全屏显示").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("退出全屏").fetchSemanticsNodes().isNotEmpty()
        }
        capture("07_tablet_fullscreen_collection.png")
        compose.onNodeWithText("退出全屏").performClick()
    }
}
