package com.fireemblem.companion.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogueReaderEngineTest {
    private fun key(
        gameId: String = "three-houses",
        pairId: String = "byleth-edelgard",
        rank: String = "C",
        variant: String = "male",
        group: String = "zh-Hans",
        rev: String = "rev1",
    ) = ConversationKey(gameId, pairId, rank, variant, group, rev)

    @Test
    fun projectsChoiceNarrationGenericAndResolvedActorsWithoutInventingIdentities() {
        val lines = listOf(
            SupportDialogueLine(
                speaker = "贝雷特",
                text = "一起喝茶吧。",
                speakerActorId = "characters:fda81c8a",
                speakerVariant = "male",
            ),
            SupportDialogueLine(
                speaker = "选项",
                text = "询问帝国的未来",
                kind = "choice",
            ),
            SupportDialogueLine(
                speaker = "帝国兵",
                text = "报！前方有敌袭！",
                isGenericSpeaker = true,
            ),
            SupportDialogueLine(
                speaker = "",
                text = "（窗外传来钟声）",
                kind = "narration",
            ),
        )
        val turns = DialogueReaderEngine.projectSupportDialogueTurns("three-houses", lines)
        assertEquals(4, turns.size)

        assertEquals(DialogueTurnKind.SPEECH, turns[0].kind)
        assertEquals("three-houses:characters:fda81c8a:male", turns[0].actorRef?.stableCacheKey)

        assertEquals(DialogueTurnKind.CHOICE, turns[1].kind)
        assertNull(turns[1].actorRef)

        assertEquals(DialogueTurnKind.SPEECH, turns[2].kind)
        assertTrue(turns[2].actorRef?.isGenericNpc == true)

        assertEquals(DialogueTurnKind.NARRATION, turns[3].kind)
        assertNull(turns[3].actorRef)
    }

    @Test
    fun compactsConsecutiveSameSpeakerWithoutCrossingChoicesOrBranches() {
        val turns = DialogueReaderEngine.projectSupportDialogueTurns(
            gameId = "fortunes-weave",
            lines = listOf(
                SupportDialogueLine("凯伊", "第一句", speakerActorId = "c001"),
                SupportDialogueLine("凯伊", "第二句", speakerActorId = "c001"),
                SupportDialogueLine("选项", "分歧选择", kind = "choice", branchTag = "b1", branchOption = "A"),
                SupportDialogueLine("凯伊", "分支后第一句", speakerActorId = "c001", branchTag = "b1", branchOption = "A"),
                SupportDialogueLine("迪托利希", "对方回应", speakerActorId = "c002", branchTag = "b1", branchOption = "A"),
                SupportDialogueLine("凯伊", "再次接话", speakerActorId = "c001"),
            ),
        )
        val groups = DialogueReaderEngine.computeIllustratedTurnGroups(turns)
        assertEquals(5, groups.size)
        assertEquals(listOf(0, 1), groups[0].turns.map { it.turnIndex })
        assertEquals(DialogueTurnKind.CHOICE, groups[1].kind)
        assertEquals(listOf(3), groups[2].turns.map { it.turnIndex })
        assertEquals(listOf(4), groups[3].turns.map { it.turnIndex })
        assertEquals(listOf(5), groups[4].turns.map { it.turnIndex })
        // Actor slot consistency: 凯伊 keeps slot 0 across separated turns A -> B -> A
        assertEquals(0, groups[0].speakerSlot)
        assertEquals(1, groups[3].speakerSlot)
        assertEquals(0, groups[4].speakerSlot)
    }

    @Test
    fun atomicJumpFromFullTextAdoptsTargetBranchOrClearsStaleSelection() {
        val turns = DialogueReaderEngine.projectSupportDialogueTurns(
            gameId = "fortunes-weave",
            lines = listOf(
                SupportDialogueLine("凯伊", "开场", speakerActorId = "c001"),
                SupportDialogueLine("凯伊", "分支A台词", speakerActorId = "c001", branchTag = "q1", branchOption = "选A"),
                SupportDialogueLine("凯伊", "分支B台词", speakerActorId = "c001", branchTag = "q1", branchOption = "选B"),
                SupportDialogueLine("迪托利希", "汇合台词", speakerActorId = "c002", branchTag = "q1", branchPhase = "merge"),
                SupportDialogueLine("凯伊", "收尾", speakerActorId = "c001"),
            ),
        )
        var state = DialogueReaderEngine.openConversation(key(), turns)
        assertEquals(5, state.activePathIndices.size)

        // Select Branch A first
        state = DialogueReaderEngine.selectVerifiedBranch(state, VerifiedBranchSelection("q1", "选A"))
        assertEquals(listOf(0, 1, 3, 4), state.activePathIndices)

        // Switch to full-text and scroll to Branch B without mutating active branch
        state = DialogueReaderEngine.switchMode(state, DialogueMode.ILLUSTRATED_FULL_TEXT)
        state = DialogueReaderEngine.updateTranscriptScrollAnchor(state, 2)
        assertEquals("选A", state.verifiedBranchSelection?.branchOption)

        // Explicitly jump from Branch B turn -> atomically adopts Branch B
        state = DialogueReaderEngine.jumpToSequential(state, 2)
        assertEquals(DialogueMode.SEQUENTIAL, state.mode)
        assertEquals("选B", state.verifiedBranchSelection?.branchOption)
        assertEquals(2, state.currentTurnIndex)
        assertEquals(listOf(0, 2, 3, 4), state.activePathIndices)

        // Step next reaches merge turn 3 -> then jump from trunk turn 4 clears branch filter cleanly
        state = DialogueReaderEngine.stepNext(state)
        assertEquals(3, state.currentTurnIndex)
        state = DialogueReaderEngine.switchMode(state, DialogueMode.ILLUSTRATED_FULL_TEXT)
        state = DialogueReaderEngine.jumpToSequential(state, 4)
        assertNull(state.verifiedBranchSelection)
        assertEquals(4, state.currentTurnIndex)
    }

    @Test
    fun languageSwitchPreservesAlignedLinesAndResetsUnalignedEditionsSafely() {
        val zhAligned = DialogueReaderEngine.projectSupportDialogueTurns(
            "three-houses",
            listOf(
                SupportDialogueLine("艾黛尔贾特", "你好。", speakerActorId = "char:ed", sourceLineId = "L1"),
                SupportDialogueLine("贝雷特", "你好。", speakerActorId = "char:by", sourceLineId = "L2"),
            ),
        )
        val enAligned = DialogueReaderEngine.projectSupportDialogueTurns(
            "three-houses",
            listOf(
                SupportDialogueLine("Edelgard", "Hello.", speakerActorId = "char:ed", sourceLineId = "L1"),
                SupportDialogueLine("Byleth", "Hello.", speakerActorId = "char:by", sourceLineId = "L2"),
            ),
        )
        val state = DialogueReaderEngine.openConversation(key(group = "zh-Hans"), zhAligned)
        val stepped = DialogueReaderEngine.stepNext(state)
        assertEquals(1, stepped.currentTurnIndex)

        val switched = DialogueReaderEngine.switchLanguage(stepped, key(group = "en-US"), enAligned)
        assertEquals(1, switched.currentTurnIndex)
        assertNull(switched.statusNotice)

        // Unaligned edition (different turn structure) resets honestly to 0 with notice
        val enUnaligned = DialogueReaderEngine.projectSupportDialogueTurns(
            "three-houses",
            listOf(
                SupportDialogueLine("Edelgard", "Long opening...", speakerActorId = "char:ed"),
                SupportDialogueLine("Edelgard", "Part 2...", speakerActorId = "char:ed"),
                SupportDialogueLine("Byleth", "Reply", speakerActorId = "char:by"),
            ),
        )
        val unalignedSwitch = DialogueReaderEngine.switchLanguage(stepped, key(group = "en-US"), enUnaligned)
        assertEquals(0, unalignedSwitch.currentTurnIndex)
        assertNotNull(unalignedSwitch.statusNotice)
    }

    @Test
    fun reopenRestoresMatchingRevisionAndResetsOnChangedRevision() {
        val turns = DialogueReaderEngine.projectSupportDialogueTurns(
            "engage",
            listOf(
                SupportDialogueLine("阿尔弗雷德", "第一句", speakerActorId = "char:al"),
                SupportDialogueLine("琉尔", "第二句", speakerActorId = "char:alear"),
            ),
        )
        val rev1Key = key(gameId = "engage", pairId = "alear-alfred", rev = "rev1")
        val saved = SavedReaderPosition(rev1Key, DialogueMode.SEQUENTIAL, 1)

        val restored = DialogueReaderEngine.openConversation(rev1Key, turns, savedPosition = saved)
        assertEquals(1, restored.currentTurnIndex)
        assertNull(restored.statusNotice)

        val forcedSequential = DialogueReaderEngine.openConversation(
            rev1Key,
            turns,
            savedPosition = SavedReaderPosition(rev1Key, DialogueMode.ILLUSTRATED_FULL_TEXT, 1),
            initialMode = DialogueMode.SEQUENTIAL,
            forceInitialMode = true,
        )
        assertEquals(DialogueMode.SEQUENTIAL, forcedSequential.mode)
        assertEquals(1, forcedSequential.currentTurnIndex)

        val rev2Key = key(gameId = "engage", pairId = "alear-alfred", rev = "rev2")
        val resetOnRevChange = DialogueReaderEngine.openConversation(rev2Key, turns, savedPosition = saved)
        assertEquals(0, resetOnRevChange.currentTurnIndex)
        assertNotNull(resetOnRevChange.statusNotice)
    }

    @Test
    fun findsNextSupportRankContinuationCleanly() {
        val next = DialogueReaderEngine.findNextSupportRank(listOf("C", "B", "A", "S"), "C")
        assertEquals("B", next?.nextRank)
        assertNull(DialogueReaderEngine.findNextSupportRank(listOf("C", "B", "A", "S"), "S"))
        assertFalse(DialogueReaderEngine.openConversation(key(), emptyList()).canGoNext)
    }
}
