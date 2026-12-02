package com.fireemblem.companion.content

/**
 * Unique revision-qualified identity of a readable conversation sequence.
 * Rank or title alone is never unique across games, routes, variants or revisions.
 */
data class ConversationKey(
    val gameId: String,
    val pairOrSourceId: String,
    val rank: String = "",
    val variant: String = "",
    val sourceGroup: String = "",
    val sourceRevision: String = "",
) {
    val stableId: String
        get() = listOf(gameId, pairOrSourceId, rank, variant, sourceGroup, sourceRevision)
            .joinToString("|") { it.replace("|", "%7C") }

    fun matchesRevision(other: ConversationKey): Boolean =
        gameId == other.gameId &&
            pairOrSourceId == other.pairOrSourceId &&
            rank == other.rank &&
            variant == other.variant &&
            sourceGroup == other.sourceGroup &&
            sourceRevision == other.sourceRevision

    fun matchesSameConversationIgnoringRevision(other: ConversationKey): Boolean =
        gameId == other.gameId &&
            pairOrSourceId == other.pairOrSourceId &&
            rank == other.rank &&
            variant == other.variant &&
            sourceGroup == other.sourceGroup
}

enum class DialogueMode {
    SEQUENTIAL,
    ILLUSTRATED_FULL_TEXT,
}

enum class DialogueTurnKind {
    SPEECH,
    CHOICE,
    NARRATION,
    STAGE_DIRECTION,
}

data class DialogueTurn(
    val turnIndex: Int,
    val sourceLineId: String?,
    val speakerLabel: String,
    val actorRef: ActorRef?,
    val kind: DialogueTurnKind,
    val text: String,
    val originalText: String? = null,
    val branchTag: String? = null,
    val branchOption: String? = null,
    val branchPhase: String? = null,
    val badges: List<String> = emptyList(),
) {
    val stableBranchPathId: String?
        get() = if (!branchTag.isNullOrBlank() && !branchOption.isNullOrBlank()) {
            "$branchTag::$branchOption"
        } else {
            null
        }
}

data class VerifiedBranchSelection(
    val choiceTurnIndex: Int,
    val branchOption: String,
)

data class VerifiedDialogueBranchOption(
    val option: String,
    val choiceTurnIndex: Int,
    val replyTurnIndices: List<Int>,
)

/** A source-backed choice whose options each have a contiguous, identifiable reply range. */
data class VerifiedDialogueBranch(
    val choiceTurnIndex: Int,
    val choiceTurnIndices: List<Int>,
    val options: List<VerifiedDialogueBranchOption>,
) {
    val optionNames: List<String> get() = options.map { it.option }
}

/**
 * Consecutive same-speaker turn group for illustrated full-text mode.
 * Never merges across choices, branches, narration, or speaker changes.
 */
data class IllustratedTurnGroup(
    val groupIndex: Int,
    val speakerKey: String,
    val speakerLabel: String,
    val actorRef: ActorRef?,
    val kind: DialogueTurnKind,
    val speakerSlot: Int,
    val branchLabel: String?,
    val turns: List<DialogueTurn>,
) {
    val firstTurnIndex: Int get() = turns.first().turnIndex
    val lastTurnIndex: Int get() = turns.last().turnIndex
}

data class SupportRankTransition(
    val nextRank: String,
    val label: String,
)

/**
 * Lightweight device-local position snapshot for reopen/config-change restoration.
 */
data class SavedReaderPosition(
    val conversationKey: ConversationKey,
    val mode: DialogueMode,
    val turnIndex: Int,
    val verifiedBranches: Map<Int, String> = emptyMap(),
)

data class DialogueReaderState(
    val conversationKey: ConversationKey,
    val turns: List<DialogueTurn>,
    val groups: List<IllustratedTurnGroup>,
    val sourceTurnToGroupIndex: Map<Int, Int>,
    val verifiedBranches: List<VerifiedDialogueBranch>,
    val mode: DialogueMode = DialogueMode.SEQUENTIAL,
    val currentTurnIndex: Int = 0,
    val verifiedBranchSelections: Map<Int, String> = emptyMap(),
    val transcriptAnchorTurnIndex: Int = 0,
    val statusNotice: String? = null,
) {
    val activePathIndices: List<Int> = DialogueReaderEngine.computeActivePathIndices(
        turns = turns,
        verifiedBranches = verifiedBranches,
        selections = verifiedBranchSelections,
    )

    val currentTurn: DialogueTurn?
        get() = turns.getOrNull(currentTurnIndex)

    val activePathPositionZeroBased: Int
        get() = activePathIndices.indexOf(currentTurnIndex).let { idx ->
            if (idx >= 0) idx else 0
        }

    val progressOneBased: Int
        get() = if (activePathIndices.isEmpty()) 0 else activePathPositionZeroBased + 1

    val progressTotal: Int
        get() = activePathIndices.size

    val canGoPrevious: Boolean
        get() = activePathPositionZeroBased > 0

    val canGoNext: Boolean
        get() = activePathIndices.isNotEmpty() && activePathPositionZeroBased < activePathIndices.lastIndex

    val isAtFinalTurn: Boolean
        get() = activePathIndices.isNotEmpty() &&
            activePathPositionZeroBased == activePathIndices.lastIndex &&
            verifiedBranches.none { it.choiceTurnIndex == currentTurnIndex && verifiedBranchSelections[it.choiceTurnIndex] == null }

    val currentGroupIndex: Int
        get() = sourceTurnToGroupIndex[currentTurnIndex] ?: 0

    val verifiedBranchSelection: VerifiedBranchSelection?
        get() = verifiedBranches.firstOrNull { it.choiceTurnIndex == currentTurnIndex }
            ?.let { branch -> verifiedBranchSelections[branch.choiceTurnIndex]?.let { VerifiedBranchSelection(branch.choiceTurnIndex, it) } }
}

object DialogueReaderEngine {
    /**
     * Converts raw repository [SupportDialogueLine] entries into normalized [DialogueTurn] items
     * while strictly respecting choice/narration/generic markers and never inventing actors.
     */
    fun projectSupportDialogueTurns(
        gameId: String,
        lines: List<SupportDialogueLine>,
        fallbackActorsBySpeaker: Map<String, ActorRef> = emptyMap(),
        speakerVariantsBySpeaker: Map<String, String> = emptyMap(),
    ): List<DialogueTurn> {
        return lines.mapIndexed { index, line ->
            val trimmedSpeaker = line.speaker.trim()
            val kind = when {
                line.kind.equals("choice", ignoreCase = true) || trimmedSpeaker == "选项" ->
                    DialogueTurnKind.CHOICE
                line.kind.equals("narration", ignoreCase = true) || trimmedSpeaker.isBlank() ->
                    DialogueTurnKind.NARRATION
                line.kind.equals("direction", ignoreCase = true) ||
                    line.kind.equals("stage_direction", ignoreCase = true) ->
                    DialogueTurnKind.STAGE_DIRECTION
                else -> DialogueTurnKind.SPEECH
            }

            val resolvedActor: ActorRef? = when {
                kind != DialogueTurnKind.SPEECH -> null
                line.isGenericSpeaker -> ActorRef(
                    gameId = gameId,
                    canonicalId = null,
                    displayName = trimmedSpeaker,
                    isGenericNpc = true,
                )
                !line.speakerActorId.isNullOrBlank() -> ActorRef(
                    gameId = gameId,
                    canonicalId = line.speakerActorId,
                    variant = line.speakerVariant.ifBlank { speakerVariantsBySpeaker[trimmedSpeaker].orEmpty() },
                    displayName = trimmedSpeaker,
                    isGenericNpc = false,
                )
                else -> fallbackActorsBySpeaker[trimmedSpeaker]
                    ?: ActorRef(
                        gameId = gameId,
                        canonicalId = null,
                        variant = speakerVariantsBySpeaker[trimmedSpeaker].orEmpty(),
                        displayName = trimmedSpeaker,
                        isGenericNpc = false,
                    )
            }

            DialogueTurn(
                turnIndex = index,
                sourceLineId = line.sourceLineId,
                speakerLabel = when {
                    kind == DialogueTurnKind.CHOICE && trimmedSpeaker.isBlank() -> "选项"
                    kind == DialogueTurnKind.STAGE_DIRECTION && trimmedSpeaker.isBlank() -> "剧情条件"
                    else -> trimmedSpeaker
                },
                actorRef = resolvedActor,
                kind = kind,
                text = line.text,
                originalText = line.originalText,
                branchTag = line.branchTag?.takeIf { it.isNotBlank() },
                branchOption = line.branchOption?.takeIf { it.isNotBlank() },
                branchPhase = line.branchPhase?.takeIf { it.isNotBlank() },
            )
        }
    }

    /**
     * Collects all actors referenced across speech turns for batched IO resolution.
     */
    fun collectActorRefs(turns: List<DialogueTurn>): List<ActorRef> {
        val seen = linkedMapOf<String, ActorRef>()
        turns.forEach { turn ->
            val ref = turn.actorRef ?: return@forEach
            seen.putIfAbsent(ref.stableCacheKey, ref)
        }
        return seen.values.toList()
    }

    /**
     * Connects a consecutive source choice block to reply blocks only when every option has
     * exactly one contiguous, explicitly tagged reply range before the next choice. Tags identify
     * source phases (for example NCA/NCB prompts and ACA/ACB replies), so matching is based on the
     * source option label and position rather than assuming those phase tags are identical.
     */
    fun extractVerifiedBranches(turns: List<DialogueTurn>): List<VerifiedDialogueBranch> {
        val result = mutableListOf<VerifiedDialogueBranch>()
        var index = 0
        while (index < turns.size) {
            if (turns[index].kind != DialogueTurnKind.CHOICE) {
                index++
                continue
            }
            val choiceStart = index
            val choiceIndices = mutableListOf<Int>()
            while (index < turns.size && turns[index].kind == DialogueTurnKind.CHOICE) {
                choiceIndices += index++
            }
            if (choiceIndices.any { idx ->
                    turns[idx].branchOption.isNullOrBlank() ||
                        !turns[idx].branchPhase.equals("prompt", ignoreCase = true)
                }) continue
            val choicesByOption = choiceIndices
                .map { idx -> turns[idx].branchOption!! to idx }
                .groupBy({ it.first }, { it.second })
            if (choicesByOption.size < 2 || choicesByOption.values.any { it.size != 1 }) continue

            val nextChoice = (index until turns.size).firstOrNull { turns[it].kind == DialogueTurnKind.CHOICE } ?: turns.size
            val replyRuns = mutableListOf<Pair<String, MutableList<Int>>>()
            var cursor = index
            while (cursor < nextChoice && replyRuns.map { it.first }.toSet() != choicesByOption.keys) {
                val turn = turns[cursor]
                if (!turn.branchPhase.equals("reply", ignoreCase = true) || turn.branchOption.isNullOrBlank()) {
                    break
                }
                val option = turn.branchOption
                val run = mutableListOf<Int>()
                while (cursor < nextChoice && turns[cursor].branchPhase.equals("reply", ignoreCase = true) && turns[cursor].branchOption == option) {
                    run += cursor++
                }
                replyRuns += option to run
            }
            val requestedOptions = choicesByOption.keys
            val replyOptions = replyRuns.map { it.first }
            if (replyOptions.distinct().size != replyOptions.size || replyOptions.toSet() != requestedOptions) continue
            if ((cursor until nextChoice).any { turns[it].branchPhase.equals("reply", ignoreCase = true) }) continue

            result += VerifiedDialogueBranch(
                choiceTurnIndex = choiceStart,
                choiceTurnIndices = choiceIndices,
                options = choicesByOption.map { (option, promptIndices) ->
                    VerifiedDialogueBranchOption(
                        option = option,
                        choiceTurnIndex = promptIndices.single(),
                        replyTurnIndices = replyRuns.single { it.first == option }.second.toList(),
                    )
                },
            )
        }
        return result
    }

    fun computeActivePathIndices(
        turns: List<DialogueTurn>,
        verifiedBranches: List<VerifiedDialogueBranch>,
        selections: Map<Int, String>,
    ): List<Int> {
        if (turns.isEmpty()) return emptyList()
        if (verifiedBranches.isEmpty()) return turns.indices.toList()
        val path = mutableListOf<Int>()
        var sourceCursor = 0
        for (branch in verifiedBranches.sortedBy { it.choiceTurnIndex }) {
            if (branch.choiceTurnIndex < sourceCursor) continue
            path.addAll(sourceCursor until branch.choiceTurnIndex)
            path += branch.choiceTurnIndex
            val selectedOption = selections[branch.choiceTurnIndex]
            if (selectedOption == null) return path
            val option = branch.options.firstOrNull { it.option == selectedOption } ?: return path
            path.addAll(option.replyTurnIndices)
            val lastReply = branch.options.maxOf { it.replyTurnIndices.lastOrNull() ?: return path }
            val nextBranch = verifiedBranches.firstOrNull { it.choiceTurnIndex > branch.choiceTurnIndex }
            val nextChoice = nextBranch?.choiceTurnIndex ?: turns.size
            path.addAll((lastReply + 1) until nextChoice)
            sourceCursor = nextChoice
        }
        path.addAll(sourceCursor until turns.size)
        return path
    }

    fun defaultFullTextPath(state: DialogueReaderState): List<Int> {
        val defaults = state.verifiedBranches.associate { branch ->
            branch.choiceTurnIndex to (state.verifiedBranchSelections[branch.choiceTurnIndex] ?: branch.options.first().option)
        }
        return computeActivePathIndices(state.turns, state.verifiedBranches, defaults)
    }

    /** Makes a visible full-text turn reachable by resolving only the choices before it. */
    private fun selectionsToReachTurn(
        branches: List<VerifiedDialogueBranch>,
        existing: Map<Int, String>,
        turnIndex: Int,
    ): Map<Int, String> = buildMap {
        branches.filter { it.choiceTurnIndex < turnIndex }.forEach { branch ->
            val containingOption = branch.options.firstOrNull { turnIndex in it.replyTurnIndices }
            val selected = containingOption?.option
                ?: existing[branch.choiceTurnIndex]?.takeIf { it in branch.optionNames }
                ?: branch.options.first().option
            put(branch.choiceTurnIndex, selected)
        }
    }

    private fun safeSelections(
        branches: List<VerifiedDialogueBranch>,
        selections: Map<Int, String>,
    ): Map<Int, String> = selections.filter { (choiceIndex, option) ->
        branches.firstOrNull { it.choiceTurnIndex == choiceIndex }?.options?.any { it.option == option } == true
    }

    private fun safeBranchSelections(
        branches: List<VerifiedDialogueBranch>,
        saved: Map<Int, String>,
    ): Map<Int, String> = safeSelections(branches, saved)

    fun computeIllustratedTurnGroups(turns: List<DialogueTurn>): List<IllustratedTurnGroup> {
        if (turns.isEmpty()) return emptyList()
        val groups = mutableListOf<IllustratedTurnGroup>()
        val slotBySpeakerKey = linkedMapOf<String, Int>()
        val pending = mutableListOf<DialogueTurn>()

        fun speakerKeyFor(turn: DialogueTurn): String = when (turn.kind) {
            DialogueTurnKind.SPEECH -> turn.actorRef?.stableCacheKey ?: turn.speakerLabel
            DialogueTurnKind.CHOICE -> "__choice__"
            DialogueTurnKind.NARRATION -> "__narration__"
            DialogueTurnKind.STAGE_DIRECTION -> "__direction__"
        }

        fun branchBadgeFor(turn: DialogueTurn): String? {
            val opt = turn.branchOption?.takeIf { it.isNotBlank() }
            val phase = turn.branchPhase?.takeIf { it.isNotBlank() }
            return when {
                phase.equals("merge", ignoreCase = true) -> "共同回应"
                phase.equals("reply", ignoreCase = true) && opt != null -> "选项 $opt 的回应"
                phase.equals("prompt", ignoreCase = true) && opt != null -> "选项 $opt"
                opt != null -> "分支回应"
                else -> null
            }
        }

        fun flushPending() {
            if (pending.isEmpty()) return
            val first = pending.first()
            val key = speakerKeyFor(first)
            val slot = if (first.kind == DialogueTurnKind.SPEECH) {
                slotBySpeakerKey.getOrPut(key) { slotBySpeakerKey.size }
            } else {
                -1
            }
            groups += IllustratedTurnGroup(
                groupIndex = groups.size,
                speakerKey = key,
                speakerLabel = first.speakerLabel,
                actorRef = first.actorRef,
                kind = first.kind,
                speakerSlot = slot,
                branchLabel = branchBadgeFor(first),
                turns = pending.toList(),
            )
            pending.clear()
        }

        turns.forEach { turn ->
            val prev = pending.lastOrNull()
            val canCompactWithPrev = prev != null &&
                prev.kind == DialogueTurnKind.SPEECH &&
                turn.kind == DialogueTurnKind.SPEECH &&
                speakerKeyFor(prev) == speakerKeyFor(turn) &&
                speakerKeyFor(turn).isNotBlank() &&
                prev.branchTag == turn.branchTag &&
                prev.branchOption == turn.branchOption &&
                prev.branchPhase == turn.branchPhase
            if (!canCompactWithPrev) {
                flushPending()
            }
            pending += turn
        }
        flushPending()
        return groups
    }

    fun openConversation(
        key: ConversationKey,
        turns: List<DialogueTurn>,
        savedPosition: SavedReaderPosition? = null,
        initialMode: DialogueMode = DialogueMode.SEQUENTIAL,
        forceInitialMode: Boolean = false,
    ): DialogueReaderState {
        val groups = computeIllustratedTurnGroups(turns)
        val turnToGroup = buildMap {
            groups.forEach { group ->
                group.turns.forEach { turn -> put(turn.turnIndex, group.groupIndex) }
            }
        }
        val branches = extractVerifiedBranches(turns)

        if (turns.isEmpty()) {
            return DialogueReaderState(
                conversationKey = key,
                turns = emptyList(),
                groups = emptyList(),
                sourceTurnToGroupIndex = emptyMap(),
                verifiedBranches = emptyList(),
                mode = initialMode,
            )
        }

        if (savedPosition != null && savedPosition.conversationKey.matchesRevision(key)) {
            val safeIndex = savedPosition.turnIndex.coerceIn(turns.indices)
            val savedBranches = safeBranchSelections(branches, savedPosition.verifiedBranches)
            val candidate = DialogueReaderState(
                conversationKey = key,
                turns = turns,
                groups = groups,
                sourceTurnToGroupIndex = turnToGroup,
                verifiedBranches = branches,
                mode = if (forceInitialMode) initialMode else savedPosition.mode,
                currentTurnIndex = safeIndex,
                verifiedBranchSelections = savedBranches,
                transcriptAnchorTurnIndex = safeIndex,
            )
            val safePathIndex = if (safeIndex in candidate.activePathIndices) {
                safeIndex
            } else {
                candidate.activePathIndices.firstOrNull() ?: 0
            }
            return candidate.copy(
                currentTurnIndex = safePathIndex,
                transcriptAnchorTurnIndex = safePathIndex,
            )
        }

        val resetNotice = if (
            savedPosition != null &&
            savedPosition.conversationKey.matchesSameConversationIgnoringRevision(key) &&
            savedPosition.conversationKey.sourceRevision != key.sourceRevision
        ) {
            "对话文本版本已更新，已从第 1 句重新开始。"
        } else {
            null
        }

        return DialogueReaderState(
            conversationKey = key,
            turns = turns,
            groups = groups,
            sourceTurnToGroupIndex = turnToGroup,
            verifiedBranches = branches,
            mode = initialMode,
            currentTurnIndex = 0,
            verifiedBranchSelections = emptyMap(),
            transcriptAnchorTurnIndex = 0,
            statusNotice = resetNotice,
        )
    }

    fun stepNext(state: DialogueReaderState): DialogueReaderState {
        val path = state.activePathIndices
        val pos = path.indexOf(state.currentTurnIndex)
        if (pos < 0 || pos >= path.lastIndex) return state
        val nextIndex = path[pos + 1]
        return state.copy(
            currentTurnIndex = nextIndex,
            transcriptAnchorTurnIndex = nextIndex,
            statusNotice = null,
        )
    }

    fun stepPrevious(state: DialogueReaderState): DialogueReaderState {
        val path = state.activePathIndices
        val pos = path.indexOf(state.currentTurnIndex)
        if (pos <= 0) return state
        val prevIndex = path[pos - 1]
        return state.copy(
            currentTurnIndex = prevIndex,
            transcriptAnchorTurnIndex = prevIndex,
            statusNotice = null,
        )
    }

    fun switchMode(state: DialogueReaderState, targetMode: DialogueMode): DialogueReaderState {
        if (state.mode == targetMode) return state
        // Preserve every verified choice and the logical source cursor across reading modes.
        return state.copy(
            mode = targetMode,
            transcriptAnchorTurnIndex = state.currentTurnIndex,
        )
    }

    /**
     * Scrolls the full-text anchor without mutating the active cursor or committing any branch choice.
     */
    fun updateTranscriptScrollAnchor(state: DialogueReaderState, anchorTurnIndex: Int): DialogueReaderState {
        if (state.turns.isEmpty()) return state
        val safeAnchor = anchorTurnIndex.coerceIn(state.turns.indices)
        return state.copy(transcriptAnchorTurnIndex = safeAnchor)
    }

    /**
     * Atomically jumps from full-text (or any turn) into sequential reading at [turnIndex].
     * If the target belongs to a unique verified branch option, adopts that branch path atomically.
     * A shared continuation follows the currently displayed full-text route; a choice prompt
     * returns to its first option's choice point so the user can make a fresh selection.
     */
    fun jumpToSequential(state: DialogueReaderState, turnIndex: Int): DialogueReaderState {
        if (state.turns.isEmpty()) return state
        val safeIndex = turnIndex.coerceIn(state.turns.indices)
        val targetIndex = state.verifiedBranches.firstOrNull { safeIndex in it.choiceTurnIndices }
            ?.choiceTurnIndex ?: safeIndex
        val nextSelections = selectionsToReachTurn(
            state.verifiedBranches,
            state.verifiedBranchSelections,
            targetIndex,
        )
        return state.copy(
            mode = DialogueMode.SEQUENTIAL,
            verifiedBranchSelections = nextSelections,
            currentTurnIndex = targetIndex,
            transcriptAnchorTurnIndex = targetIndex,
            statusNotice = null,
        )
    }

    fun selectVerifiedBranch(state: DialogueReaderState, selection: VerifiedBranchSelection?): DialogueReaderState {
        if (selection == null) {
            val remaining = state.verifiedBranchSelections.filterKeys { it != state.currentTurnIndex }
            val cursor = state.verifiedBranches.firstOrNull { it.choiceTurnIndex == state.currentTurnIndex }
                ?.choiceTurnIndex ?: state.currentTurnIndex
            return state.copy(verifiedBranchSelections = remaining, currentTurnIndex = cursor, statusNotice = null)
        }
        val branch = state.verifiedBranches.firstOrNull { it.choiceTurnIndex == selection.choiceTurnIndex } ?: return state
        val option = branch.options.firstOrNull { it.option == selection.branchOption } ?: return state
        val nextSelections = state.verifiedBranchSelections.filterKeys { it < branch.choiceTurnIndex } +
            (branch.choiceTurnIndex to selection.branchOption)
        val nextCursor = option.replyTurnIndices.firstOrNull() ?: return state
        return state.copy(
            verifiedBranchSelections = nextSelections,
            currentTurnIndex = nextCursor,
            transcriptAnchorTurnIndex = nextCursor,
            statusNotice = null,
        )
    }

    /**
     * Switches to another language edition of the same conversation.
     * Preserves source position only when alignment is verified; otherwise starts from turn 0 cleanly.
     */
    fun switchLanguage(
        currentState: DialogueReaderState,
        targetKey: ConversationKey,
        targetTurns: List<DialogueTurn>,
    ): DialogueReaderState {
        if (targetTurns.isEmpty()) {
            return openConversation(targetKey, emptyList(), initialMode = currentState.mode)
        }
        val currentTurn = currentState.currentTurn
        val targetGroups = computeIllustratedTurnGroups(targetTurns)
        val targetTurnToGroup = buildMap {
            targetGroups.forEach { g -> g.turns.forEach { t -> put(t.turnIndex, g.groupIndex) } }
        }
        val targetBranches = extractVerifiedBranches(targetTurns)

        val currentLineId = currentTurn?.sourceLineId
        val byLineId = if (!currentLineId.isNullOrBlank()) {
            targetTurns.indexOfFirst { it.sourceLineId == currentLineId }
        } else {
            -1
        }
        val structurallyAligned = currentState.turns.size == targetTurns.size &&
            currentState.turns.zip(targetTurns).all { (a, b) ->
                a.kind == b.kind &&
                    (a.actorRef?.canonicalId ?: a.speakerLabel) == (b.actorRef?.canonicalId ?: b.speakerLabel)
            }

        val (alignedIndex, notice) = when {
            byLineId in targetTurns.indices -> byLineId to null
            structurallyAligned && currentState.currentTurnIndex in targetTurns.indices ->
                currentState.currentTurnIndex to null
            else -> 0 to "已切换语言版本（与原版分句结构不同，已从第 1 句开始）"
        }

        val targetIndex = targetBranches.firstOrNull { alignedIndex in it.choiceTurnIndices }
            ?.choiceTurnIndex ?: alignedIndex
        val alignedSelections = if (notice != null) {
            emptyMap()
        } else {
            val mappedSelections = targetBranches.mapNotNull { targetBranch ->
                val sourceId = targetTurns[targetBranch.choiceTurnIndex].sourceLineId
                val currentBranch = currentState.verifiedBranches.firstOrNull { currentBranch ->
                    if (!sourceId.isNullOrBlank()) {
                        currentState.turns[currentBranch.choiceTurnIndex].sourceLineId == sourceId
                    } else {
                        structurallyAligned && currentBranch.choiceTurnIndex == targetBranch.choiceTurnIndex
                    }
                } ?: return@mapNotNull null
                currentState.verifiedBranchSelections[currentBranch.choiceTurnIndex]
                    ?.let { targetBranch.choiceTurnIndex to it }
            }.toMap()
            val validMapped = safeSelections(targetBranches, mappedSelections)
            validMapped + selectionsToReachTurn(targetBranches, validMapped, targetIndex)
        }

        return DialogueReaderState(
            conversationKey = targetKey,
            turns = targetTurns,
            groups = targetGroups,
            sourceTurnToGroupIndex = targetTurnToGroup,
            verifiedBranches = targetBranches,
            mode = currentState.mode,
            currentTurnIndex = targetIndex,
            verifiedBranchSelections = alignedSelections,
            transcriptAnchorTurnIndex = targetIndex,
            statusNotice = notice,
        )
    }

    fun findNextSupportRank(
        availableRanks: List<String>,
        currentRank: String,
    ): SupportRankTransition? {
        val currentIndex = availableRanks.indexOf(currentRank)
        if (currentIndex < 0 || currentIndex >= availableRanks.lastIndex) return null
        val next = availableRanks[currentIndex + 1]
        return SupportRankTransition(
            nextRank = next,
            label = "继续下一阶：$next 级支援 →",
        )
    }
}
