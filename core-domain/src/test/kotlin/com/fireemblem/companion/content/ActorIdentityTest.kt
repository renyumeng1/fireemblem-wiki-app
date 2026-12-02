package com.fireemblem.companion.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActorIdentityTest {
    @Test
    fun stableCacheKeysIsolateProtagonistsByCanonicalIdAndVariant() {
        val maleAlear = ActorRef(
            gameId = "engage",
            canonicalId = "characters:193219b9-b170-54d0-84b2-e6c19e6c0db7",
            variant = "male",
            displayName = "琉尔",
        )
        val femaleAlear = ActorRef(
            gameId = "engage",
            canonicalId = "characters:63a33c75-ace0-59b1-9737-4fd3c0b8d3ee",
            variant = "female",
            displayName = "琉尔",
        )
        assertNotEquals(maleAlear.stableCacheKey, femaleAlear.stableCacheKey)

        val bylethMale = ActorRef(
            gameId = "three-houses",
            canonicalId = "characters:fda81c8a-5965-574d-a6eb-7d8774d80e8e",
            variant = "male",
            displayName = "贝雷特",
        )
        val bylethFemale = ActorRef(
            gameId = "three-houses",
            canonicalId = "characters:fda81c8a-5965-574d-a6eb-7d8774d80e8e",
            variant = "female",
            displayName = "贝雷丝",
        )
        assertNotEquals(bylethMale.stableCacheKey, bylethFemale.stableCacheKey)

        val genericSoldier = ActorRef(
            gameId = "three-houses",
            canonicalId = null,
            displayName = "帝国兵",
            isGenericNpc = true,
        )
        assertEquals("three-houses:帝国兵:", genericSoldier.stableCacheKey)
    }

    @Test
    fun lowResolutionGuardBlocksStageReadingArtBelow200px() {
        val jura = ActorPresentation(
            ref = ActorRef(gameId = "fortunes-weave", canonicalId = "characters:jura", displayName = "茱拉"),
            fullAssetPath = "wiki/assets/jura.webp",
            widthPx = 100,
            heightPx = 100,
            status = ActorArtResolutionStatus.LOW_RESOLUTION,
        )
        assertTrue(jura.isLowRes)
        assertFalse(jura.isStageHighResEligible)

        val portrait = ActorPresentation(
            ref = ActorRef(gameId = "engage", canonicalId = "characters:rafal", displayName = "拉法尔"),
            fullAssetPath = "games/engage/assets/app/native-portraits/rafal.webp",
            widthPx = 489,
            heightPx = 512,
            status = ActorArtResolutionStatus.RESOLVED,
        )
        assertFalse(portrait.isLowRes)
        assertTrue(portrait.isStageHighResEligible)

        val narrowTall = ActorPresentation(
            ref = ActorRef(gameId = "three-houses", canonicalId = "characters:ignatz", displayName = "伊古纳兹"),
            fullAssetPath = "games/three-houses/assets/app/ignatz.webp",
            widthPx = 168,
            heightPx = 256,
            status = ActorArtResolutionStatus.LOW_RESOLUTION,
        )
        assertTrue(narrowTall.isLowRes)
        assertFalse(narrowTall.isStageHighResEligible)
    }
}
