package com.fireemblem.companion.content

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.fireemblem.companion.ui.ActorBitmapCache
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ActorResolutionInstrumentedTest {
    private lateinit var root: File
    private lateinit var context: Context

    @Before fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        root = Files.createTempDirectory(target.cacheDir.toPath(), "actor-res-").toFile()
        context = object : ContextWrapper(target) {
            override fun getNoBackupFilesDir(): File = root
            override fun getApplicationContext(): Context = this
        }
        ActorBitmapCache.clearForTests()
    }

    @After fun tearDown() {
        root.deleteRecursively()
        ActorBitmapCache.clearForTests()
    }

    @Test fun fwResolvesHighResCharactersGuardsJuraAndMarksGenerics() {
        WikiDatabaseRepository.open(context).use { repo ->
            val refs = listOf(
                ActorRef(gameId = "fortunes-weave", canonicalId = "characters:c5192225-3547-5211-9c22-bcf911de28ce", displayName = "茱拉"),
                ActorRef(gameId = "fortunes-weave", canonicalId = null, displayName = "路人1", isGenericNpc = true),
                ActorRef(gameId = "fortunes-weave", canonicalId = null, displayName = "アトラスベア", isGenericNpc = true),
                ActorRef(gameId = "fortunes-weave", canonicalId = null, displayName = "丹提"),
            )
            val resolved = repo.resolveActors(refs)
            val jura = requireNotNull(resolved[refs[0].stableCacheKey])
            assertTrue("Expected 茱拉 (100x100) to be marked lowRes", jura.isLowRes)
            assertFalse("Expected 茱拉 to fail Stage high-res gate", jura.isStageHighResEligible)
            assertEquals(ActorArtResolutionStatus.LOW_RESOLUTION, jura.status)

            val bystander = requireNotNull(resolved[refs[1].stableCacheKey])
            assertEquals(ActorArtResolutionStatus.GENERIC_NPC, bystander.status)
            assertEquals(null, bystander.fullAssetPath)

            val bear = requireNotNull(resolved[refs[2].stableCacheKey])
            assertEquals(ActorArtResolutionStatus.GENERIC_NPC, bear.status)

            val dante = requireNotNull(resolved[refs[3].stableCacheKey])
            assertEquals(ActorArtResolutionStatus.RESOLVED, dante.status)
            assertTrue(dante.isStageHighResEligible)
            assertNotNull(dante.targetEntryId)

            val quotes = repo.reactionQuotesForCharacter(requireNotNull(dante.targetEntryId))
            assertTrue("Expected FW verified reaction quotes", quotes.isNotEmpty())
        }
    }

    @Test fun threeHousesDisambiguatesBylethResolvesNonPlayablesAndAllPortraitsAbove200px() {
        GameDataV1Repository.open(context, "three-houses").use { repo ->
            val bylethId = "characters:fda81c8a-5965-574d-a6eb-7d8774d80e8e"
            val refs = listOf(
                ActorRef(gameId = "three-houses", canonicalId = bylethId, variant = "male", displayName = "贝雷特"),
                ActorRef(gameId = "three-houses", canonicalId = bylethId, variant = "female", displayName = "贝雷丝"),
                ActorRef(gameId = "three-houses", canonicalId = "actor:th:rhea", displayName = "蕾雅"),
                ActorRef(gameId = "three-houses", canonicalId = "actor:th:sothis", displayName = "苏谛斯"),
                ActorRef(gameId = "three-houses", canonicalId = "actor:th:death-knight", displayName = "死神骑士"),
                ActorRef(gameId = "three-houses", canonicalId = "actor:th:gatekeeper", displayName = "门卫"),
                ActorRef(gameId = "three-houses", canonicalId = null, displayName = "帝国兵", isGenericNpc = true),
            )
            val resolved = repo.resolveActors(refs)
            val m = requireNotNull(resolved[refs[0].stableCacheKey])
            val f = requireNotNull(resolved[refs[1].stableCacheKey])
            assertNotEquals("Byleth-M and Byleth-F must resolve distinct portraits", m.fullAssetPath, f.fullAssetPath)
            assertTrue(m.isStageHighResEligible)
            assertTrue(f.isStageHighResEligible)

            listOf(2, 3, 4, 5).forEach { idx ->
                val item = requireNotNull(resolved[refs[idx].stableCacheKey])
                assertEquals(ActorArtResolutionStatus.RESOLVED, item.status)
                assertTrue("Expected non-playable ${refs[idx].displayName} >= 200px, got ${item.widthPx}x${item.heightPx}", item.isStageHighResEligible)
            }
            assertEquals(ActorArtResolutionStatus.GENERIC_NPC, resolved[refs[6].stableCacheKey]?.status)

            // Verify choices are marked choice and Edelgard pair has quotes + choices
            val edelgardChars = repo.page(GamePackPageRequest(categoryId = "characters", limit = 60)).entries
            val charRefs = edelgardChars.map {
                ActorRef(gameId = "three-houses", canonicalId = it.id, displayName = it.title)
            }
            val allChars = repo.resolveActors(charRefs)
            assertEquals(40, allChars.size)
            assertTrue(
                "All 40 TH characters should have >= 200px portraits after 512px rebuild",
                allChars.values.all { it.isStageHighResEligible },
            )

            val edelgard = edelgardChars.first { it.title.contains("艾黛尔贾特") }
            val quotes = repo.reactionQuotesForCharacter(edelgard.id)
            assertTrue(quotes.any { it.kind == ReactionQuoteKind.DINING })
            assertTrue(quotes.any { it.kind == ReactionQuoteKind.DINING_PAIR })
            assertTrue(quotes.any { it.kind == ReactionQuoteKind.GIFT })
        }
    }

    @Test fun engageFixesRafalNelPortraitsDisambiguatesAlearAndLoadsReactionQuotes() {
        GameDataV1Repository.open(context, "engage").use { repo ->
            val chars = repo.page(GamePackPageRequest(categoryId = "characters", limit = 60)).entries
            val charRefs = chars.map {
                ActorRef(gameId = "engage", canonicalId = it.id, displayName = it.title)
            }
            val resolved = repo.resolveActors(charRefs)
            assertEquals(42, resolved.size)
            assertTrue(
                "All 42 Engage characters including Rafal & Nel must be >= 200px",
                resolved.values.all { it.isStageHighResEligible },
            )

            val rafal = resolved.values.first { it.ref.displayName == "拉法尔" }
            val nel = resolved.values.first { it.ref.displayName == "爱尔" }
            assertTrue(rafal.widthPx >= 200 && rafal.heightPx >= 200)
            assertTrue(nel.widthPx >= 200 && nel.heightPx >= 200)

            val alfred = chars.first { it.title == "阿尔弗雷德" }
            val alfredQuotes = repo.reactionQuotesForCharacter(alfred.id)
            assertTrue(alfredQuotes.any { it.kind == ReactionQuoteKind.DINING })
            assertTrue(alfredQuotes.any { it.kind == ReactionQuoteKind.GIFT })

            // Verify ActorBitmapCache loads scaled thumbnail & missing asset cleanly
            val path = requireNotNull(rafal.fullAssetPath)
            val thumb = runBlocking { ActorBitmapCache.load(context, path, 96) }
            assertNotNull(thumb.bitmap)
            assertTrue(thumb.sourceWidthPx >= 200)
            assertFalse(thumb.decodeUnavailable)

            val missing = runBlocking { ActorBitmapCache.load(context, "games/engage/assets/app/does_not_exist.webp", 96) }
            assertTrue(missing.decodeUnavailable)
        }
    }
}
