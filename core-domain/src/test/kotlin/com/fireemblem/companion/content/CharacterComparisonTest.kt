package com.fireemblem.companion.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterComparisonTest {

    @Test
    fun selectionInvariantsSupportFivePlusCharactersDuplicateReplaceRemoveClearAndMixedGame() {
        val empty = ComparisonSelection(gameId = "engage")
        assertNull(empty.baselineId)

        // Mixed game rejected
        val mixed = empty.add("three-houses", "characters:a")
        assertEquals(ComparisonSelectionEvent.MIXED_GAME_REJECTED, mixed.event)
        assertTrue(mixed.selection.orderedIds.isEmpty())

        // Adding first sets baseline
        val first = empty.add("engage", "characters:a")
        assertEquals(ComparisonSelectionEvent.ADDED, first.event)
        assertEquals(listOf("characters:a"), first.selection.orderedIds)
        assertEquals("characters:a", first.selection.baselineId)

        // Duplicate rejected
        val dup = first.selection.add("engage", "characters:a")
        assertEquals(ComparisonSelectionEvent.ALREADY_SELECTED, dup.event)

        // Add 2nd, 3rd, 4th, and 5th preserving baseline (arbitrary N characters)
        val second = first.selection.add("engage", "characters:b").selection
        val third = second.add("engage", "characters:c").selection
        val fourthMut = third.add("engage", "characters:d")
        assertEquals(ComparisonSelectionEvent.ADDED, fourthMut.event)
        val fifthMut = fourthMut.selection.add("engage", "characters:e")
        assertEquals(ComparisonSelectionEvent.ADDED, fifthMut.event)
        val fifth = fifthMut.selection
        assertEquals(
            listOf("characters:a", "characters:b", "characters:c", "characters:d", "characters:e"),
            fifth.orderedIds,
        )
        assertEquals("characters:a", fifth.baselineId)

        // Replacing baseline resets baseline to first remaining
        val replacedBase = third.replace("characters:a", "engage", "characters:d")
        assertEquals(ComparisonSelectionEvent.REPLACED, replacedBase.event)
        assertEquals(listOf("characters:d", "characters:b", "characters:c"), replacedBase.selection.orderedIds)
        assertEquals("characters:d", replacedBase.selection.baselineId)

        // Switching baseline manually and removing it resets to first remaining
        val switched = replacedBase.selection.setBaseline("characters:b").selection
        assertEquals("characters:b", switched.baselineId)
        val removedBase = switched.remove("characters:b")
        assertEquals(ComparisonSelectionEvent.REMOVED, removedBase.event)
        assertEquals(listOf("characters:d", "characters:c"), removedBase.selection.orderedIds)
        assertEquals("characters:d", removedBase.selection.baselineId)

        // Clear resets to empty with null baseline; re-adding sets new baseline
        val cleared = removedBase.selection.clear().selection
        assertTrue(cleared.orderedIds.isEmpty())
        assertNull(cleared.baselineId)
        val readded = cleared.add("engage", "characters:e").selection
        assertEquals("characters:e", readded.baselineId)
    }

    @Test
    fun numericProjectionDecouplesBaselineFromRowMaxHandlesZeroNegativeMissingAndPercentagePoints() {
        val gameId = CompanionGame.ENGAGE.id
        val selection = ComparisonSelection(
            gameId = gameId,
            orderedIds = listOf("characters:a", "characters:b", "characters:c"),
            baselineId = "characters:a",
        )
        val profiles = listOf(
            profile(
                gameId = gameId,
                id = "characters:a",
                title = "角色甲",
                initialStats = mapOf("HP" to 40.0, "力量" to 12.0, "魔力" to 0.0),
                growths = mapOf("力量" to 30.0, "速度" to 45.0),
                caps = mapOf("速度" to 2.0, "魔防" to -2.0),
            ),
            profile(
                gameId = gameId,
                id = "characters:b",
                title = "角色乙",
                initialStats = mapOf("HP" to 35.0, "力量" to 15.0, "魔力" to 0.0),
                growths = mapOf("力量" to 45.0, "速度" to 45.0),
                caps = mapOf("速度" to -1.0, "魔防" to 0.0),
            ),
            profile(
                gameId = gameId,
                id = "characters:c",
                title = "角色丙",
                initialStats = mapOf("HP" to 35.0, "力量" to 15.0, "魔力" to null),
                growths = mapOf("力量" to 30.0, "速度" to Double.NaN),
                caps = mapOf("速度" to 0.0, "魔防" to null),
            ),
        )

        val initialProj = CharacterComparisonProjector.project(
            gameId = gameId,
            selection = selection,
            profiles = profiles,
            requestedGroup = ComparisonMetricGroup.INITIAL,
        )

        // HP: baseline (角色甲 = 40) leads row -> isBaseline AND isRowMax!
        val hpRow = initialProj.metricRows.first { it.key.statKey == "HP" }
        assertTrue(hpRow.hasDifference)
        assertTrue(hpRow.cells[0].isBaseline)
        assertTrue(hpRow.cells[0].isRowMax)
        assertFalse(hpRow.cells[0].isRowTiedMax)
        assertEquals("-5", hpRow.cells[1].formattedDelta)

        // 力量: 角色乙 & 角色丙 tied at 15 -> both isRowTiedMax
        val strRow = initialProj.metricRows.first { it.key.statKey == "力量" }
        assertFalse(strRow.cells[0].isRowMax)
        assertTrue(strRow.cells[1].isRowTiedMax)
        assertTrue(strRow.cells[2].isRowTiedMax)
        assertEquals("+3", strRow.cells[1].formattedDelta)

        // 魔力: zero vs missing -> missing stays 未收录, never coerced to 0
        val magRow = initialProj.metricRows.first { it.key.statKey == "魔力" }
        assertFalse(magRow.hasDifference)
        assertTrue(magRow.hasMissing)
        assertEquals("0", magRow.cells[0].rawText)
        assertEquals("未收录", magRow.cells[2].rawText)
        assertEquals(ComparisonValueAvailability.MISSING, magRow.cells[2].availability)
        assertNull(magRow.cells[2].deltaFromBaseline)

        // differencesOnly keeps missing rows!
        val diffOnlyProj = CharacterComparisonProjector.project(
            gameId = gameId,
            selection = selection,
            profiles = profiles,
            requestedGroup = ComparisonMetricGroup.INITIAL,
            differencesOnly = true,
        )
        assertTrue(diffOnlyProj.visibleMetricRows.any { it.key.statKey == "魔力" })

        // Personal growth: percentage point deltas
        val growthProj = CharacterComparisonProjector.project(
            gameId = gameId,
            selection = selection,
            profiles = profiles,
            requestedGroup = ComparisonMetricGroup.PERSONAL_GROWTH,
        )
        val growthStr = growthProj.metricRows.first { it.key.statKey == "力量" }
        assertEquals("+15 个百分点", growthStr.cells[1].formattedDelta)
        assertEquals("=", growthStr.cells[2].formattedDelta)
        val growthSpd = growthProj.metricRows.first { it.key.statKey == "速度" }
        assertEquals("未收录", growthSpd.cells[2].rawText) // NaN sanitized to MISSING

        // Cap modifiers: signed negatives preserved and relative ratio handles negative range safely
        val capProj = CharacterComparisonProjector.project(
            gameId = gameId,
            selection = selection,
            profiles = profiles,
            requestedGroup = ComparisonMetricGroup.CAP_MODIFIER,
        )
        assertNull(capProj.groupTotalRow) // Never aggregate cap modifiers
        val capSpd = capProj.metricRows.first { it.key.statKey == "速度" }
        assertEquals("-3", capSpd.cells[1].formattedDelta)
        assertEquals(1.0f, capSpd.cells[0].relativeRatio!!, 1e-4f)
        assertTrue(capSpd.cells[1].relativeRatio!! < capSpd.cells[2].relativeRatio!!)
    }

    @Test
    fun groupTotalAndFocusedOverviewRespectStrictScopeAndTruthfulStates() {
        val gameId = CompanionGame.THREE_HOUSES.id
        val allStats = CharacterComparisonProjector.standardStatOrder(gameId)
        val fullStatsA = allStats.associateWith { 10.0 }
        val fullStatsB = allStats.associateWith { if (it == "速度") 14.0 else 10.0 }
        val partialStatsC = allStats.dropLast(1).associateWith { 10.0 } // missing 魅力

        val selection = ComparisonSelection(gameId, listOf("a", "b", "c"), "a")
        val profiles = listOf(
            profile(gameId, "a", "甲", initialStats = fullStatsA),
            profile(gameId, "b", "乙", initialStats = fullStatsB),
            profile(gameId, "c", "丙", initialStats = partialStatsC),
        )

        val hpEncoded = ComparisonMetricKey(ComparisonMetricGroup.INITIAL, "HP", ComparisonMetricUnit.INTEGER).encode()
        val spdEncoded = ComparisonMetricKey(ComparisonMetricGroup.INITIAL, "速度", ComparisonMetricUnit.INTEGER).encode()

        // Default overview: only 速度 differs -> 1 item with leaderActorIds & deltaText
        val defaultProj = CharacterComparisonProjector.project(
            gameId = gameId,
            selection = selection,
            profiles = profiles,
            requestedGroup = ComparisonMetricGroup.INITIAL,
        )
        assertEquals(1, defaultProj.overview.items.size)
        val spdOverview = defaultProj.overview.items.first()
        assertEquals("速度", spdOverview.label)
        assertEquals(listOf("b"), spdOverview.leaderActorIds)
        assertEquals("14", spdOverview.leaderValueText)
        assertEquals("+4", spdOverview.deltaText)
        assertFalse(spdOverview.isTied)
        assertFalse(defaultProj.overview.hasExplicitFocus)

        // Group total row: 甲=90, 乙=94 (+4, 最高), 丙="资料不全" (never substitutes 0)
        val total = defaultProj.groupTotalRow
        assertNotNull(total)
        assertEquals("90", total!!.cells[0].rawText)
        assertEquals("94", total.cells[1].rawText)
        assertEquals("+4", total.cells[1].formattedDelta)
        assertTrue(total.cells[1].isRowMax)
        assertTrue(total.hasMissing)
        assertEquals("资料不全", total.cells[2].rawText)
        assertNull(total.cells[2].deltaFromBaseline)

        // Explicit focus on HP (all equal) must NOT be silently replaced by 速度
        val focusedProj = CharacterComparisonProjector.project(
            gameId = gameId,
            selection = selection,
            profiles = profiles,
            requestedGroup = ComparisonMetricGroup.INITIAL,
            focusedKeysByGroup = mapOf(ComparisonMetricGroup.INITIAL to listOf(hpEncoded)),
        )
        assertTrue(focusedProj.overview.hasExplicitFocus)
        assertEquals(1, focusedProj.overview.items.size)
        val hpOverview = focusedProj.overview.items.first()
        assertEquals(ComparisonOverviewItemStatus.ALL_EQUAL, hpOverview.status)
        assertTrue(hpOverview.summaryText.contains("相同"))
        assertTrue(hpOverview.leaderActorIds.isEmpty())
        assertEquals("10", hpOverview.leaderValueText)
        assertEquals("相同", hpOverview.deltaText)
        assertFalse(focusedProj.overview.items.any { it.encodedKey == spdEncoded })
    }

    @Test
    fun skillProjectionHandlesSubsetSharingSameNameDifferentIdDifferingConditionsAndUnknownCoverage() {
        val gameId = CompanionGame.FORTUNES_WEAVE.id
        val selection = ComparisonSelection(gameId, listOf("a", "b", "c"), "a")

        val sharedIdentical = ComparisonSkillRecord(
            identityKey = ComparisonSkillRecord.identityKeyFor(gameId, "skills:1", "剑术", "剑术 LV.1"),
            exactTargetId = "skills:1",
            name = "剑术 LV.1",
            trackKey = "剑术",
            trackLabel = "剑术",
            requirement = "E+",
            isUniversal = true,
            assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
        )
        val subsetSkill = ComparisonSkillRecord(
            identityKey = ComparisonSkillRecord.identityKeyFor(gameId, "skills:2", "剑术", "破风斩"),
            exactTargetId = "skills:2",
            name = "破风斩",
            trackKey = "剑术",
            trackLabel = "剑术",
            requirement = "B",
            isUniversal = false,
            assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
        )
        val diffCondA = ComparisonSkillRecord(
            identityKey = ComparisonSkillRecord.identityKeyFor(gameId, "skills:3", "枪术", "贯通"),
            exactTargetId = "skills:3",
            name = "贯通",
            trackKey = "枪术",
            trackLabel = "枪术",
            requirement = "C",
            assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
        )
        val diffCondB = diffCondA.copy(requirement = "C+")
        val diffCondC = diffCondA.copy(requirement = "B")

        val sameNameId1 = ComparisonSkillRecord(
            identityKey = ComparisonSkillRecord.identityKeyFor(gameId, "skills:10", "理学", "专注"),
            exactTargetId = "skills:10",
            name = "专注",
            trackKey = "理学",
            trackLabel = "理学",
            requirement = "C",
            assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
        )
        val sameNameId2 = ComparisonSkillRecord(
            identityKey = ComparisonSkillRecord.identityKeyFor(gameId, "skills:20", "理学", "专注"),
            exactTargetId = "skills:20",
            name = "专注",
            trackKey = "理学",
            trackLabel = "理学",
            requirement = "B",
            assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
        )

        val profiles = listOf(
            CharacterComparisonProfile(
                ref = CharacterComparisonRef(gameId, "a"),
                title = "甲",
                skillCoverage = ComparisonSkillCoverage.RECORDED,
                skills = listOf(sharedIdentical, subsetSkill, diffCondA, sameNameId1),
            ),
            CharacterComparisonProfile(
                ref = CharacterComparisonRef(gameId, "b"),
                title = "乙",
                skillCoverage = ComparisonSkillCoverage.RECORDED,
                skills = listOf(sharedIdentical, subsetSkill, diffCondB, sameNameId2),
            ),
            CharacterComparisonProfile(
                ref = CharacterComparisonRef(gameId, "c"),
                title = "丙",
                skillCoverage = ComparisonSkillCoverage.RECORDED,
                skills = listOf(sharedIdentical, diffCondC),
            ),
        )

        val proj = CharacterComparisonProjector.project(
            gameId = gameId,
            selection = selection,
            profiles = profiles,
            hideUniversalSkills = false,
        )
        val diffRows = proj.skillComparison.differenceGroups.flatMap { it.rows }
        val sharedRows = proj.skillComparison.sharedIdenticalGroups.flatMap { it.rows }

        // sharedIdentical goes to sharedIdenticalGroups
        assertEquals(1, sharedRows.size)
        assertEquals(ComparisonSkillMembership.ALL_SAME_REQUIREMENT, sharedRows.first().membership)

        // 2-of-3 subset must be SUBSET_SHARED, NEVER unique
        val subsetRow = diffRows.first { it.name == "破风斩" }
        assertEquals(ComparisonSkillMembership.SUBSET_SHARED, subsetRow.membership)
        assertEquals(2, subsetRow.ownerships.size)

        // Differing requirements
        val diffCondRow = diffRows.first { it.name == "贯通" }
        assertEquals(ComparisonSkillMembership.ALL_DIFFERING_REQUIREMENTS, diffCondRow.membership)

        // Same-name different exactTargetId stay separate rows
        val focusRows = diffRows.filter { it.name == "专注" }
        assertEquals(2, focusRows.size)
        assertEquals(ComparisonSkillMembership.UNIQUE_TO_ONE, focusRows[0].membership)
        assertEquals(ComparisonSkillMembership.UNIQUE_TO_ONE, focusRows[1].membership)

        // Hide universal filters sharedIdentical (剑术 LV.1)
        val hiddenUnivProj = CharacterComparisonProjector.project(
            gameId = gameId,
            selection = selection,
            profiles = profiles,
            hideUniversalSkills = true,
        )
        assertEquals(0, hiddenUnivProj.skillComparison.visibleSharedCount)

        // Unknown coverage suppresses UNIQUE_TO_ONE
        val unknownProfiles = profiles.mapIndexed { idx, p ->
            if (idx == 2) p.copy(skillCoverage = ComparisonSkillCoverage.UNKNOWN, skills = emptyList())
            else p
        }
        val unknownProj = CharacterComparisonProjector.project(
            gameId = gameId,
            selection = selection,
            profiles = unknownProfiles,
            hideUniversalSkills = true,
        )
        assertTrue(unknownProj.skillComparison.hasIncompleteCoverage)
        assertEquals(listOf("丙"), unknownProj.skillComparison.incompleteActorNames)
        val unknownDiffRows = unknownProj.skillComparison.differenceGroups.flatMap { it.rows }
        assertTrue(unknownDiffRows.none { it.membership == ComparisonSkillMembership.UNIQUE_TO_ONE })
        assertTrue(unknownDiffRows.any { it.membership == ComparisonSkillMembership.INCOMPLETE_COVERAGE })
        assertEquals(ComparisonSkillCoverage.RECORDED, unknownProj.skillComparison.actorSkillCoverage["a"])
        assertEquals(ComparisonSkillCoverage.UNKNOWN, unknownProj.skillComparison.actorSkillCoverage["c"])

        // 4-actor projection verifies 2-of-4 SUBSET_SHARED and tied overview leader
        val fourSel = ComparisonSelection(gameId, listOf("a", "b", "c", "d"), "a")
        val fourProfiles = profiles + CharacterComparisonProfile(
            ref = CharacterComparisonRef(gameId, "d"),
            title = "丁",
            skillCoverage = ComparisonSkillCoverage.RECORDED,
            skills = listOf(sharedIdentical),
        )
        val fourProj = CharacterComparisonProjector.project(gameId, fourSel, fourProfiles, hideUniversalSkills = false)
        val fourSubset = fourProj.skillComparison.differenceGroups.flatMap { it.rows }.first { it.name == "破风斩" }
        assertEquals(ComparisonSkillMembership.SUBSET_SHARED, fourSubset.membership)
        assertEquals("部分共有（2/4人）", fourSubset.summaryLabel)
    }

    private fun profile(
        gameId: String,
        id: String,
        title: String,
        initialStats: Map<String, Double?> = emptyMap(),
        growths: Map<String, Double?> = emptyMap(),
        caps: Map<String, Double?> = emptyMap(),
    ): CharacterComparisonProfile {
        val metrics = buildList {
            initialStats.forEach { (k, v) ->
                add(
                    ComparisonMetricInput(
                        key = ComparisonMetricKey(ComparisonMetricGroup.INITIAL, k, ComparisonMetricUnit.INTEGER),
                        displayLabel = k,
                        rawText = v?.toInt()?.toString() ?: "",
                        numericValue = v,
                        availability = if (v != null && v.isFinite()) ComparisonValueAvailability.KNOWN else ComparisonValueAvailability.MISSING,
                    ),
                )
            }
            growths.forEach { (k, v) ->
                add(
                    ComparisonMetricInput(
                        key = ComparisonMetricKey(ComparisonMetricGroup.PERSONAL_GROWTH, k, ComparisonMetricUnit.PERCENT_POINT),
                        displayLabel = k,
                        rawText = if (v != null && v.isFinite()) "${v.toInt()}%" else "",
                        numericValue = v,
                        availability = if (v != null && v.isFinite()) ComparisonValueAvailability.KNOWN else ComparisonValueAvailability.MISSING,
                    ),
                )
            }
            caps.forEach { (k, v) ->
                add(
                    ComparisonMetricInput(
                        key = ComparisonMetricKey(ComparisonMetricGroup.CAP_MODIFIER, k, ComparisonMetricUnit.SIGNED_MODIFIER),
                        displayLabel = k,
                        rawText = if (v != null && v.isFinite()) "${v.toInt()}" else "",
                        numericValue = v,
                        availability = if (v != null && v.isFinite()) ComparisonValueAvailability.KNOWN else ComparisonValueAvailability.MISSING,
                    ),
                )
            }
        }
        return CharacterComparisonProfile(
            ref = CharacterComparisonRef(gameId, id),
            title = title,
            groupAvailability = mapOf(
                ComparisonMetricGroup.INITIAL to ComparisonGroupSourceStatus.Recorded,
                ComparisonMetricGroup.PERSONAL_GROWTH to ComparisonGroupSourceStatus.Recorded,
                ComparisonMetricGroup.CAP_MODIFIER to if (caps.isNotEmpty()) {
                    ComparisonGroupSourceStatus.Recorded
                } else {
                    ComparisonGroupSourceStatus.Unavailable("未收录")
                },
            ),
            metrics = metrics,
        )
    }
}
