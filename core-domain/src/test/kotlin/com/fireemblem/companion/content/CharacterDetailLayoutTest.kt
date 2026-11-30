package com.fireemblem.companion.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterDetailLayoutTest {
    @Test
    fun changedGroupsCompareRenderedOrdersRatherThanDefaultSerialization() {
        CompanionGame.entries.forEach { game ->
            val groups = CharacterDetailLayoutDefaults.groupsForGame(game.id)
            val normalized = CharacterLayoutOrderConfig(
                tabOrder = CharacterDetailLayoutDefaults.tabsForGame(game.id).map { it.key },
                sectionOrders = groups.associate { it.tabKey to it.cards.map { card -> card.key } },
            )
            assertTrue(CharacterDetailLayoutEngine.changedSectionGroups(game.id, CharacterLayoutOrderConfig(), normalized).isEmpty())
            val social = groups.single { it.tabKey == "social" }.cards.map { it.key }.reversed()
            val changed = normalized.copy(sectionOrders = normalized.sectionOrders + ("social" to social))
            assertEquals(listOf("social"), CharacterDetailLayoutEngine.changedSectionGroups(game.id, normalized, changed))
            assertEquals(social, CharacterDetailLayoutEngine.resolveSectionKeys("social", social.reversed(), changed))
        }
    }

    @Test
    fun allThreeGamesIncludeOverviewAllTabAndInnerCardGroups() {
        listOf(
            CompanionGame.FORTUNES_WEAVE.id,
            CompanionGame.THREE_HOUSES.id,
            CompanionGame.ENGAGE.id,
        ).forEach { gameId ->
            val tabs = CharacterDetailLayoutDefaults.tabsForGame(gameId)
            assertTrue("Expected tabs for $gameId", tabs.isNotEmpty())
            assertEquals("Expected 'all' tab first by default for $gameId", "all", tabs.first().key)
            assertEquals("全部总览", tabs.first().label)
            val groups = CharacterDetailLayoutDefaults.groupsForGame(gameId)
            assertTrue("Expected overview group for $gameId", groups.any { it.tabKey == "overview" && it.cards.size >= 3 })
            assertTrue("Expected social group for $gameId", groups.any { it.tabKey == "social" && it.cards.size >= 3 })
        }
    }

    @Test
    fun resolveTabsAndOverviewModulesPreserveCustomOrderAndAppendNewKeys() {
        val available = listOf(
            "all" to "全部总览",
            "overview" to "基础与属性",
            "skills" to "可学技能",
            "social" to "好感与支援",
            "stories" to "逗鸟与结局",
        )
        val config = CharacterLayoutOrderConfig(
            tabOrder = listOf("social", "all", "skills", "nonexistent"),
        )
        val resolved = CharacterDetailLayoutEngine.resolveTabs(available, config)
        assertEquals(
            listOf("social", "all", "skills", "overview", "stories"),
            resolved.map { it.first },
        )

        val overviewModules = CharacterDetailLayoutEngine.resolveOverviewModuleOrder(
            availableModules = listOf("overview", "skills", "social", "stories"),
            config = config,
        )
        assertEquals(listOf("social", "skills", "overview", "stories"), overviewModules)
    }

    @Test
    fun resolveSectionKeysOrdersInnerCardsAndMoveHelpersClampBounds() {
        val config = CharacterLayoutOrderConfig(
            sectionOrders = mapOf("social" to listOf("supports", "meals")),
        )
        val resolved = CharacterDetailLayoutEngine.resolveSectionKeys(
            tabKey = "social",
            availableKeys = listOf("gifts", "meals", "supports"),
            config = config,
        )
        assertEquals(listOf("supports", "meals", "gifts"), resolved)

        val base = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), CharacterDetailLayoutEngine.moveKey(base, 1, -1))
        assertEquals(listOf("a", "b", "c"), CharacterDetailLayoutEngine.moveKey(base, 0, -1))
        assertEquals(listOf("a", "c", "b"), CharacterDetailLayoutEngine.moveKey(base, 1, +1))
        assertEquals(listOf("c", "a", "b"), CharacterDetailLayoutEngine.moveKeyToTop(base, 2))
    }

    @Test
    fun codecRoundTripAndCorruptFallback() {
        val original = CharacterLayoutOrderConfig(
            tabOrder = listOf("social", "overview", "all"),
            sectionOrders = mapOf(
                "social" to listOf("supports", "gifts", "meals"),
                "overview" to listOf("starting", "growth"),
            ),
        )
        assertTrue(original.isCustomized)
        val encoded = CharacterDetailLayoutEngine.encodeJson(original)
        val decoded = CharacterDetailLayoutEngine.decodeJson(encoded)
        assertEquals(original, decoded)

        val empty = CharacterDetailLayoutEngine.decodeJson(null)
        assertFalse(empty.isCustomized)
        assertEquals(CharacterLayoutOrderConfig(), CharacterDetailLayoutEngine.decodeJson("{not-valid-json"))
    }

    @Test
    fun repeatedAndRemovedKeysDoNotDuplicateOrHideAvailableContent() {
        val config = CharacterDetailLayoutEngine.decodeJson(
            """{"tabOrder":["social","removed","social"],"sectionOrders":{"social":["supports","removed","supports"]}}""",
        )
        assertEquals(listOf("social", "removed"), config.tabOrder)
        assertEquals(
            listOf("social", "all", "overview"),
            CharacterDetailLayoutEngine.resolveTabs(
                listOf("all" to "全部总览", "overview" to "基础信息", "social" to "好感与支援"),
                config,
            ).map { it.first },
        )
        assertEquals(
            listOf("supports", "gifts", "meals", "new_card"),
            CharacterDetailLayoutEngine.resolveSectionKeys(
                "social", listOf("gifts", "meals", "supports", "new_card"), config,
            ),
        )
    }
}
