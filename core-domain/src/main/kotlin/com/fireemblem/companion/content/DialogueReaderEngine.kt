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
    val branchTag: String,
    val branchOption: String,
) {
    val pathId: String get() = "$branchTag::$branchOption"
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
    val verifiedBranch: VerifiedBranchSelection? = null,
)

data class DialogueReaderState(
    val conversationKey: ConversationKey,
    val turns: List<DialogueTurn>,
    val groups: List<IllustratedTurnGroup>,
    val sourceTurnToGroupIndex: Map<Int, Int>,
    val verifiedBranchOptionsByTag: Map<String, List<String>>,
    val mode: DialogueMode = DialogueMode.SEQUENTIAL,
    val currentTurnIndex: Int = 0,
    val verifiedBranchSelection: VerifiedBranchSelection? = null,
    val transcriptAnchorTurnIndex: Int = 0,
    val statusNotice: String? = null,
) {
    val activePathIndices: List<Int> = DialogueReaderEngine.computeActivePathIndices(
        turns = turns,
        verifiedBranchOptionsByTag = verifiedBranchOptionsByTag,
        selection = verifiedBranchSelection,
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
        get() = activePathIndices.isNotEmpty() && activePathPositionZeroBased == activePathIndices.lastIndex

    val currentGroupIndex: Int
        get() = sourceTurnToGroupIndex[currentTurnIndex] ?: 0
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
                speakerLabel = if (kind == DialogueTurnKind.CHOICE && trimmedSpeaker.isBlank()) "选项" else trimmedSpeaker,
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
     * Identifies only verified multi-option branch tags present cleanly in the source sequence.
     * Single-option or unlabeled tags stay linear without invented control flow.
     */
    fun extractVerifiedBranchOptions(turns: List<DialogueTurn>): Map<String, List<String>> {
        val optionsByTag = linkedMapOf<String, LinkedHashSet<String>>()
        turns.forEach { turn ->
            val tag = turn.branchTag ?: return@forEach
            val opt = turn.branchOption ?: return@forEach
            if (turn.branchPhase.equals("merge", ignoreCase = true)) return@forEach
            optionsByTag.getOrPut(tag) { linkedSetOf() }.add(opt)
        }
        return optionsByTag
            .filterValues { it.size >= 2 }
            .mapValues { (_, set) -> set.toList() }
    }

    fun computeActivePathIndices(
        turns: List<DialogueTurn>,
        verifiedBranchOptionsByTag: Map<String, List<String>>,
        selection: VerifiedBranchSelection?,
    ): List<Int> {
        if (turns.isEmpty()) return emptyList()
        if (selection == null) return turns.indices.toList()
        val knownOptions = verifiedBranchOptionsByTag[selection.branchTag].orEmpty()
        if (selection.branchOption !in knownOptions) {
            return turns.indices.toList()
        }
        val filtered = turns.mapIndexedNotNull { idx, turn ->
            val tag = turn.branchTag
            val opt = turn.branchOption
            when {
                tag == null || tag != selection.branchTag -> idx
                turn.branchPhase.equals("merge", ignoreCase = true) -> idx
                opt == null || opt == selection.branchOption -> idx
                else -> null
            }
        }
        return filtered.ifEmpty { turns.indices.toList() }
    }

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
            val tag = turn.branchTag?.takeIf { it.isNotBlank() }
            val opt = turn.branchOption?.takeIf { it.isNotBlank() }
            val phase = turn.branchPhase?.takeIf { it.isNotBlank() }
            return when {
                phase.equals("merge", ignoreCase = true) -> "汇合"
                tag != null && opt != null -> "$tag · $opt"
                opt != null -> opt
                tag != null -> tag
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
        val branchOptions = extractVerifiedBranchOptions(turns)

        if (turns.isEmpty()) {
            return DialogueReaderState(
                conversationKey = key,
                turns = emptyList(),
                groups = emptyList(),
                sourceTurnToGroupIndex = emptyMap(),
                verifiedBranchOptionsByTag = emptyMap(),
                mode = initialMode,
            )
        }

        if (savedPosition != null && savedPosition.conversationKey.matchesRevision(key)) {
            val safeIndex = savedPosition.turnIndex.coerceIn(turns.indices)
            val savedBranch = savedPosition.verifiedBranch?.takeIf { sel ->
                sel.branchOption in branchOptions[sel.branchTag].orEmpty()
            }
            val candidate = DialogueReaderState(
                conversationKey = key,
                turns = turns,
                groups = groups,
                sourceTurnToGroupIndex = turnToGroup,
                verifiedBranchOptionsByTag = branchOptions,
                mode = if (forceInitialMode) initialMode else savedPosition.mode,
                currentTurnIndex = safeIndex,
                verifiedBranchSelection = savedBranch,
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
            verifiedBranchOptionsByTag = branchOptions,
            mode = initialMode,
            currentTurnIndex = 0,
            verifiedBranchSelection = null,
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
        // Preserves verifiedBranchSelection and currentTurnIndex; merely entering full-text never mutates branches.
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
     * If it has no unique verified branch (trunk/merge/unverified), clears stale branch filters and resumes source-order reading.
     */
    fun jumpToSequential(state: DialogueReaderState, turnIndex: Int): DialogueReaderState {
        if (state.turns.isEmpty()) return state
        val safeIndex = turnIndex.coerceIn(state.turns.indices)
        val turn = state.turns[safeIndex]
        val tag = turn.branchTag
        val opt = turn.branchOption
        val nextBranch = if (
            tag != null &&
            opt != null &&
            !turn.branchPhase.equals("merge", ignoreCase = true) &&
            opt in state.verifiedBranchOptionsByTag[tag].orEmpty()
        ) {
            VerifiedBranchSelection(branchTag = tag, branchOption = opt)
        } else {
            null
        }
        return state.copy(
            mode = DialogueMode.SEQUENTIAL,
            verifiedBranchSelection = nextBranch,
            currentTurnIndex = safeIndex,
            transcriptAnchorTurnIndex = safeIndex,
            statusNotice = null,
        )
    }

    fun selectVerifiedBranch(state: DialogueReaderState, selection: VerifiedBranchSelection?): DialogueReaderState {
        if (selection == null) {
            return state.copy(verifiedBranchSelection = null, statusNotice = null)
        }
        val valid = selection.branchOption in state.verifiedBranchOptionsByTag[selection.branchTag].orEmpty()
        if (!valid) return state
        val nextPath = computeActivePathIndices(state.turns, state.verifiedBranchOptionsByTag, selection)
        val nextCursor = if (state.currentTurnIndex in nextPath) {
            state.currentTurnIndex
        } else {
            nextPath.firstOrNull { idx ->
                state.turns[idx].branchTag == selection.branchTag &&
                    state.turns[idx].branchOption == selection.branchOption
            } ?: nextPath.firstOrNull() ?: 0
        }
        return state.copy(
            verifiedBranchSelection = selection,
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
        val targetBranches = extractVerifiedBranchOptions(targetTurns)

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

        val alignedTurn = targetTurns[alignedIndex]
        val alignedBranch = if (
            alignedTurn.branchTag != null &&
            alignedTurn.branchOption != null &&
            !alignedTurn.branchPhase.equals("merge", ignoreCase = true) &&
            alignedTurn.branchOption in targetBranches[alignedTurn.branchTag].orEmpty()
        ) {
            VerifiedBranchSelection(alignedTurn.branchTag, alignedTurn.branchOption)
        } else {
            null
        }

        return DialogueReaderState(
            conversationKey = targetKey,
            turns = targetTurns,
            groups = targetGroups,
            sourceTurnToGroupIndex = targetTurnToGroup,
            verifiedBranchOptionsByTag = targetBranches,
            mode = currentState.mode,
            currentTurnIndex = alignedIndex,
            verifiedBranchSelection = alignedBranch,
            transcriptAnchorTurnIndex = alignedIndex,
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
