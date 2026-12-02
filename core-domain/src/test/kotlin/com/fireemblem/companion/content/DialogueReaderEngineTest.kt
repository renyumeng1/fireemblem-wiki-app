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
            SupportDialogueLine(
                speaker = "剧情条件",
                text = "条件分支：尚未完成战役「马格德雷多奇袭战」",
                kind = "stage_direction",
            ),
        )
        val turns = DialogueReaderEngine.projectSupportDialogueTurns("three-houses", lines)
        assertEquals(5, turns.size)

        assertEquals(DialogueTurnKind.SPEECH, turns[0].kind)
        assertEquals("three-houses:characters:fda81c8a:male", turns[0].actorRef?.stableCacheKey)

        assertEquals(DialogueTurnKind.CHOICE, turns[1].kind)
        assertNull(turns[1].actorRef)

        assertEquals(DialogueTurnKind.SPEECH, turns[2].kind)
        assertTrue(turns[2].actorRef?.isGenericNpc == true)

        assertEquals(DialogueTurnKind.NARRATION, turns[3].kind)
        assertNull(turns[3].actorRef)

        assertEquals(DialogueTurnKind.STAGE_DIRECTION, turns[4].kind)
        assertEquals("剧情条件", turns[4].speakerLabel)
        assertNull(turns[4].actorRef)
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
    fun verifiedChoicePausesPlaybackRoutesOnlySelectedReplyAndAllowsReselection() {
        val turns = DialogueReaderEngine.projectSupportDialogueTurns(
            gameId = "fortunes-weave",
            lines = listOf(
                SupportDialogueLine("凯伊", "开场", speakerActorId = "c001"),
                SupportDialogueLine("选项", "询问未来", kind = "choice", branchTag = "NCA", branchOption = "A", branchPhase = "PROMPT"),
                SupportDialogueLine("选项", "表达惋惜", kind = "choice", branchTag = "NCB", branchOption = "B", branchPhase = "PROMPT"),
                SupportDialogueLine("凯伊", "分支A第一句", speakerActorId = "c001", branchTag = "ACA", branchOption = "A", branchPhase = "REPLY"),
                SupportDialogueLine("凯伊", "分支A第二句", speakerActorId = "c001", branchTag = "ACA", branchOption = "A", branchPhase = "REPLY"),
                SupportDialogueLine("迪托利希", "分支B回应", speakerActorId = "c002", branchTag = "ACB", branchOption = "B", branchPhase = "REPLY"),
                SupportDialogueLine("迪托利希", "共同汇合", speakerActorId = "c002", branchPhase = "MERGE"),
                SupportDialogueLine("凯伊", "收尾", speakerActorId = "c001"),
                SupportDialogueLine("选项", "继续追问", kind = "choice", branchTag = "NCA", branchOption = "A", branchPhase = "PROMPT"),
                SupportDialogueLine("选项", "转而道歉", kind = "choice", branchTag = "NCB", branchOption = "B", branchPhase = "PROMPT"),
                SupportDialogueLine("凯伊", "第二组选A", speakerActorId = "c001", branchTag = "ACA", branchOption = "A", branchPhase = "REPLY"),
                SupportDialogueLine("凯伊", "第二组选B", speakerActorId = "c001", branchTag = "ACB", branchOption = "B", branchPhase = "REPLY"),
                SupportDialogueLine("凯伊", "第二组汇合", speakerActorId = "c001"),
            ),
        )
        var state = DialogueReaderEngine.openConversation(key(), turns)
        assertEquals(2, state.verifiedBranches.size)
        assertEquals(listOf(0, 1), state.activePathIndices)
        state = DialogueReaderEngine.stepNext(state)
        assertEquals(1, state.currentTurnIndex)
        assertFalse(state.canGoNext)
        assertFalse(state.isAtFinalTurn)

        state = DialogueReaderEngine.selectVerifiedBranch(state, VerifiedBranchSelection(1, "A"))
        assertEquals(3, state.currentTurnIndex)
        assertEquals(listOf(0, 1, 3, 4, 6, 7, 8), state.activePathIndices)

        // A full-text switch leaves the chosen route intact; an explicit alternate handoff changes it.
        state = DialogueReaderEngine.switchMode(state, DialogueMode.ILLUSTRATED_FULL_TEXT)
        assertEquals("A", state.verifiedBranchSelections[1])
        state = DialogueReaderEngine.jumpToSequential(state, 5)
        assertEquals(DialogueMode.SEQUENTIAL, state.mode)
        assertEquals("B", state.verifiedBranchSelections[1])
        assertEquals(5, state.currentTurnIndex)
        assertEquals(listOf(0, 1, 5, 6, 7, 8), state.activePathIndices)

        // Return to the second choice and make a separate selection.
        state = DialogueReaderEngine.stepNext(state)
        assertEquals(6, state.currentTurnIndex)
        state = DialogueReaderEngine.stepNext(state)
        assertEquals(7, state.currentTurnIndex)
        state = DialogueReaderEngine.stepNext(state)
        assertEquals(8, state.currentTurnIndex)
        assertFalse(state.canGoNext)
        state = DialogueReaderEngine.selectVerifiedBranch(state, VerifiedBranchSelection(8, "B"))
        assertEquals(11, state.currentTurnIndex)
        assertEquals("B", state.verifiedBranchSelections[8])
        assertTrue(10 !in state.activePathIndices)
        assertTrue(11 in state.activePathIndices)
        state = DialogueReaderEngine.stepNext(state)
        assertEquals(12, state.currentTurnIndex)
        assertTrue(state.isAtFinalTurn)
    }

    @Test
    fun fullTextUsesOneDefaultRouteAndIncompleteChoiceMetadataRemainsSourceOrdered() {
        val turns = DialogueReaderEngine.projectSupportDialogueTurns(
            "fortunes-weave",
            listOf(
                SupportDialogueLine("选项", "选A", kind = "choice", branchTag = "NCA", branchOption = "A", branchPhase = "PROMPT"),
                SupportDialogueLine("选项", "选B", kind = "choice", branchTag = "NCB", branchOption = "B", branchPhase = "PROMPT"),
                SupportDialogueLine("凯伊", "A回应", branchTag = "ACA", branchOption = "A", branchPhase = "REPLY"),
                SupportDialogueLine("凯伊", "B回应", branchTag = "ACB", branchOption = "B", branchPhase = "REPLY"),
                SupportDialogueLine("凯伊", "共同后续"),
            ),
        )
        val state = DialogueReaderEngine.openConversation(key(gameId = "fortunes-weave"), turns)
        assertEquals(listOf(0), state.activePathIndices)
        assertEquals(listOf(0, 2, 4), DialogueReaderEngine.defaultFullTextPath(state))

        val incomplete = turns.dropLast(2)
        val incompleteState = DialogueReaderEngine.openConversation(
            key(gameId = "fortunes-weave"),
            incomplete,
        )
        assertTrue(incompleteState.verifiedBranches.isEmpty())
        assertEquals(incomplete.indices.toList(), incompleteState.activePathIndices)
    }

    @Test
    fun fullTextHandoffToSharedContinuationKeepsCursorOnReachableRoute() {
        val turns = DialogueReaderEngine.projectSupportDialogueTurns(
            "fortunes-weave",
            listOf(
                SupportDialogueLine("选项", "询问", kind = "choice", branchOption = "A", branchPhase = "PROMPT"),
                SupportDialogueLine("选项", "道歉", kind = "choice", branchOption = "B", branchPhase = "PROMPT"),
                SupportDialogueLine("丹提", "A 回应", branchOption = "A", branchPhase = "REPLY"),
                SupportDialogueLine("丹提", "B 回应", branchOption = "B", branchPhase = "REPLY"),
                SupportDialogueLine("伊修玛尔", "共同后续", branchPhase = "MERGE"),
                SupportDialogueLine("丹提", "结尾"),
            ),
        )
        val fullText = DialogueReaderEngine.switchMode(
            DialogueReaderEngine.openConversation(key(gameId = "fortunes-weave"), turns),
            DialogueMode.ILLUSTRATED_FULL_TEXT,
        )
        val resumed = DialogueReaderEngine.jumpToSequential(fullText, 4)
        assertEquals(4, resumed.currentTurnIndex)
        assertEquals("A", resumed.verifiedBranchSelections[0])
        assertEquals(listOf(0, 2, 4, 5), resumed.activePathIndices)
        assertTrue(resumed.canGoNext)
        assertEquals(5, DialogueReaderEngine.stepNext(resumed).currentTurnIndex)
    }

    @Test
    fun incompletePromptOrExtraReplyNeverHidesRecordedSourceTurns() {
        val base = listOf(
            SupportDialogueLine("选项", "选 A", kind = "choice", branchOption = "A", branchPhase = "PROMPT"),
            SupportDialogueLine("选项", "选 B", kind = "choice", branchOption = "B", branchPhase = "PROMPT"),
            SupportDialogueLine("丹提", "A 回应", branchOption = "A", branchPhase = "REPLY"),
            SupportDialogueLine("丹提", "B 回应", branchOption = "B", branchPhase = "REPLY"),
            SupportDialogueLine("伊修玛尔", "共同后续", branchPhase = "MERGE"),
        )
        val withUnlabelledChoice = base.toMutableList().apply {
            add(2, SupportDialogueLine("选项", "资料缺失的选项", kind = "choice"))
        }
        val withExtraReply = base.toMutableList().apply {
            add(4, SupportDialogueLine("丹提", "无法归入单一分支的回应", branchOption = "A", branchPhase = "REPLY"))
        }
        for (lines in listOf(withUnlabelledChoice, withExtraReply)) {
            val turns = DialogueReaderEngine.projectSupportDialogueTurns("fortunes-weave", lines)
            val state = DialogueReaderEngine.openConversation(key(gameId = "fortunes-weave"), turns)
            assertTrue(state.verifiedBranches.isEmpty())
            assertEquals(turns.indices.toList(), state.activePathIndices)
        }
    }

    @Test
    fun languageSwitchPastChoiceRetainsReachableSharedContinuation() {
        fun lines(prefix: String) = listOf(
            SupportDialogueLine("选项", "$prefix A", kind = "choice", branchOption = "A", branchPhase = "PROMPT", sourceLineId = "L0"),
            SupportDialogueLine("选项", "$prefix B", kind = "choice", branchOption = "B", branchPhase = "PROMPT", sourceLineId = "L1"),
            SupportDialogueLine("丹提", "$prefix A 回应", branchOption = "A", branchPhase = "REPLY", sourceLineId = "L2"),
            SupportDialogueLine("丹提", "$prefix B 回应", branchOption = "B", branchPhase = "REPLY", sourceLineId = "L3"),
            SupportDialogueLine("伊修玛尔", "$prefix 汇合", branchPhase = "MERGE", sourceLineId = "L4"),
            SupportDialogueLine("丹提", "$prefix 结尾", sourceLineId = "L5"),
        )
        val zh = DialogueReaderEngine.projectSupportDialogueTurns("fortunes-weave", lines("中"))
        val en = DialogueReaderEngine.projectSupportDialogueTurns("fortunes-weave", lines("英"))
        val selected = DialogueReaderEngine.selectVerifiedBranch(
            DialogueReaderEngine.openConversation(key(gameId = "fortunes-weave", group = "zh"), zh),
            VerifiedBranchSelection(0, "B"),
        )
        val atMerge = DialogueReaderEngine.stepNext(selected)
        assertEquals(4, atMerge.currentTurnIndex)
        val switched = DialogueReaderEngine.switchLanguage(
            atMerge,
            key(gameId = "fortunes-weave", group = "en"),
            en,
        )
        assertEquals(4, switched.currentTurnIndex)
        assertEquals("B", switched.verifiedBranchSelections[0])
        assertEquals(listOf(0, 3, 4, 5), switched.activePathIndices)
        assertTrue(switched.canGoNext)

        // Stepping back to the choice turn and switching language keeps the mapped selection.
        val backAtChoice = DialogueReaderEngine.stepPrevious(selected)
        assertEquals(0, backAtChoice.currentTurnIndex)
        val switchedAtChoice = DialogueReaderEngine.switchLanguage(
            backAtChoice,
            key(gameId = "fortunes-weave", group = "en"),
            en,
        )
        assertEquals(0, switchedAtChoice.currentTurnIndex)
        assertEquals("B", switchedAtChoice.verifiedBranchSelections[0])
        assertNull(switchedAtChoice.statusNotice)

        // Switching to an unaligned edition clears stale branch selections and notices reset.
        val unalignedEn = DialogueReaderEngine.projectSupportDialogueTurns(
            "fortunes-weave",
            listOf(
                SupportDialogueLine("Dante", "Different intro", sourceLineId = "X0"),
                SupportDialogueLine("Dante", "Second line", sourceLineId = "X1"),
            ),
        )
        val unalignedSwitched = DialogueReaderEngine.switchLanguage(
            atMerge,
            key(gameId = "fortunes-weave", group = "en"),
            unalignedEn,
        )
        assertEquals(0, unalignedSwitched.currentTurnIndex)
        assertTrue(unalignedSwitched.verifiedBranchSelections.isEmpty())
        assertNotNull(unalignedSwitched.statusNotice)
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
