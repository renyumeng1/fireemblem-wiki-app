package com.fireemblem.companion.content

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Exact same-game character identity for comparison.
 */
data class CharacterComparisonRef(
    val gameId: String,
    val entryId: String,
)

enum class ComparisonSelectionEvent {
    ADDED,
    ALREADY_SELECTED,
    MIXED_GAME_REJECTED,
    REPLACED,
    REMOVED,
    CLEARED,
    BASELINE_UPDATED,
    NO_OP,
}

data class ComparisonSelectionMutation(
    val selection: ComparisonSelection,
    val event: ComparisonSelectionEvent,
)

/**
 * Ordered 0..N same-game character selection with explicit baseline invariant.
 * Empty roster has null baseline; non-empty roster always has a baseline in [orderedIds].
 */
data class ComparisonSelection(
    val gameId: String,
    val orderedIds: List<String> = emptyList(),
    val baselineId: String? = null,
) {
    init {
        require(gameId.isNotBlank()) { "Comparison gameId must not be blank" }
        require(orderedIds.all { it.isNotBlank() } && orderedIds.distinct().size == orderedIds.size) {
            "Selected character IDs must be non-blank and unique"
        }
        if (orderedIds.isEmpty()) {
            require(baselineId == null) { "Empty comparison selection must have null baseline" }
        } else {
            require(baselineId in orderedIds) { "Baseline character must belong to orderedIds" }
        }
    }

    fun normalized(): ComparisonSelection {
        val clean = orderedIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val resolvedBaseline = when {
            clean.isEmpty() -> null
            baselineId != null && baselineId in clean -> baselineId
            else -> clean.first()
        }
        return ComparisonSelection(gameId = gameId, orderedIds = clean, baselineId = resolvedBaseline)
    }

    fun add(candidateGameId: String, entryId: String): ComparisonSelectionMutation {
        if (candidateGameId != gameId) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.MIXED_GAME_REJECTED)
        }
        val cleanId = entryId.trim()
        if (cleanId.isEmpty()) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.NO_OP)
        }
        if (cleanId in orderedIds) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.ALREADY_SELECTED)
        }
        val nextIds = orderedIds + cleanId
        val nextBaseline = baselineId?.takeIf { it in nextIds } ?: cleanId
        return ComparisonSelectionMutation(
            selection = ComparisonSelection(gameId = gameId, orderedIds = nextIds, baselineId = nextBaseline),
            event = ComparisonSelectionEvent.ADDED,
        )
    }

    fun replace(targetId: String, replacementGameId: String, replacementId: String): ComparisonSelectionMutation {
        if (replacementGameId != gameId) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.MIXED_GAME_REJECTED)
        }
        val cleanReplacement = replacementId.trim()
        if (cleanReplacement.isEmpty() || targetId !in orderedIds) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.NO_OP)
        }
        if (cleanReplacement == targetId) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.ALREADY_SELECTED)
        }
        if (cleanReplacement in orderedIds) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.ALREADY_SELECTED)
        }
        val nextIds = orderedIds.map { if (it == targetId) cleanReplacement else it }
        val nextBaseline = if (baselineId == targetId) nextIds.first() else baselineId
        return ComparisonSelectionMutation(
            selection = ComparisonSelection(gameId = gameId, orderedIds = nextIds, baselineId = nextBaseline),
            event = ComparisonSelectionEvent.REPLACED,
        )
    }

    fun remove(entryId: String): ComparisonSelectionMutation {
        if (entryId !in orderedIds) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.NO_OP)
        }
        val nextIds = orderedIds.filterNot { it == entryId }
        val nextBaseline = when {
            nextIds.isEmpty() -> null
            baselineId == entryId -> nextIds.first()
            else -> baselineId
        }
        return ComparisonSelectionMutation(
            selection = ComparisonSelection(gameId = gameId, orderedIds = nextIds, baselineId = nextBaseline),
            event = ComparisonSelectionEvent.REMOVED,
        )
    }

    fun clear(): ComparisonSelectionMutation =
        if (orderedIds.isEmpty()) {
            ComparisonSelectionMutation(this, ComparisonSelectionEvent.NO_OP)
        } else {
            ComparisonSelectionMutation(
                selection = ComparisonSelection(gameId = gameId, orderedIds = emptyList(), baselineId = null),
                event = ComparisonSelectionEvent.CLEARED,
            )
        }

    fun setBaseline(entryId: String): ComparisonSelectionMutation {
        if (entryId !in orderedIds) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.NO_OP)
        }
        if (baselineId == entryId) {
            return ComparisonSelectionMutation(this, ComparisonSelectionEvent.NO_OP)
        }
        return ComparisonSelectionMutation(
            selection = copy(baselineId = entryId),
            event = ComparisonSelectionEvent.BASELINE_UPDATED,
        )
    }

    companion object {
        const val MAX_FOCUSED_METRICS_PER_GROUP = 3

        fun fromRaw(gameId: String, orderedIds: List<String>, baselineId: String?): ComparisonSelection {
            val clean = orderedIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            val resolvedBaseline = when {
                clean.isEmpty() -> null
                baselineId != null && baselineId in clean -> baselineId
                else -> clean.first()
            }
            return ComparisonSelection(gameId = gameId, orderedIds = clean, baselineId = resolvedBaseline)
        }
    }
}

enum class ComparisonMetricGroup(
    val key: String,
    val label: String,
    val scopeNote: String,
) {
    INITIAL(
        key = "initial",
        label = "初始属性",
        scopeNote = "口径：入队面板（含初始职业），初始等级与兵种见表头角色列",
    ),
    PERSONAL_GROWTH(
        key = "growth",
        label = "个人成长",
        scopeNote = "口径：角色个人成长率（不含职业补正），差值单位为百分点",
    ),
    CAP_MODIFIER(
        key = "cap",
        label = "上限修正",
        scopeNote = "口径：角色能力上限正负修正值（非绝对能力上限）",
    ),
    ;

    companion object {
        fun fromKey(key: String?): ComparisonMetricGroup =
            entries.firstOrNull { it.key == key } ?: INITIAL
    }
}

enum class ComparisonMetricUnit {
    INTEGER,
    PERCENT_POINT,
    SIGNED_MODIFIER,
}

data class ComparisonMetricKey(
    val group: ComparisonMetricGroup,
    val statKey: String,
    val unit: ComparisonMetricUnit,
) {
    fun encode(): String = "${group.key}|$statKey|${unit.name}"

    companion object {
        fun decode(raw: String): ComparisonMetricKey? {
            val parts = raw.split('|')
            if (parts.size != 3) return null
            val group = ComparisonMetricGroup.entries.firstOrNull { it.key == parts[0] } ?: return null
            val statKey = parts[1].trim().takeIf { it.isNotEmpty() } ?: return null
            val unit = ComparisonMetricUnit.entries.firstOrNull { it.name == parts[2] } ?: return null
            return ComparisonMetricKey(group = group, statKey = statKey, unit = unit)
        }
    }
}

enum class ComparisonValueAvailability {
    KNOWN,
    MISSING,
    INAPPLICABLE,
}

data class ComparisonMetricInput(
    val key: ComparisonMetricKey,
    val displayLabel: String,
    val rawText: String,
    val numericValue: Double?,
    val availability: ComparisonValueAvailability,
) {
    val sanitizedNumeric: Double?
        get() = numericValue?.takeIf { it.isFinite() }

    val effectiveAvailability: ComparisonValueAvailability
        get() = if (availability == ComparisonValueAvailability.KNOWN && sanitizedNumeric != null) {
            ComparisonValueAvailability.KNOWN
        } else if (availability == ComparisonValueAvailability.INAPPLICABLE) {
            ComparisonValueAvailability.INAPPLICABLE
        } else {
            ComparisonValueAvailability.MISSING
        }
}

enum class ComparisonAssetOrigin {
    WIKI_RELATIVE,
    FULL_ASSET_PATH,
}

enum class ComparisonSkillCoverage {
    RECORDED,
    UNKNOWN,
}

sealed interface ComparisonGroupSourceStatus {
    data object Recorded : ComparisonGroupSourceStatus
    data class Unavailable(val reason: String) : ComparisonGroupSourceStatus
}

data class ComparisonPersonalTrait(
    val categoryLabel: String,
    val name: String,
    val description: String? = null,
    val targetEntryId: String? = null,
    val imageAsset: String? = null,
    val assetOrigin: ComparisonAssetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
)

data class ComparisonWeaponProficiency(
    val trackKey: String,
    val trackLabel: String,
    val initialRank: String = "—",
    val proficiency: SkillProficiency = SkillProficiency.NEUTRAL,
    val buddingSkillName: String? = null,
)

data class ComparisonSkillRecord(
    val identityKey: String,
    val exactTargetId: String?,
    val name: String,
    val trackKey: String,
    val trackLabel: String,
    val requirement: String,
    val kind: String = "",
    val isUniversal: Boolean = false,
    val imageAsset: String? = null,
    val assetOrigin: ComparisonAssetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
    val range: String? = null,
) {
    companion object {
        fun identityKeyFor(
            gameId: String,
            exactTargetId: String?,
            trackKey: String,
            name: String,
        ): String = if (!exactTargetId.isNullOrBlank()) {
            "id:${exactTargetId.trim()}"
        } else {
            "unlinked:$gameId:${trackKey.trim()}:${name.trim()}"
        }
    }
}

data class CharacterComparisonProfile(
    val ref: CharacterComparisonRef,
    val title: String,
    val imageAsset: String? = null,
    val assetOrigin: ComparisonAssetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
    val available: Boolean = true,
    val affiliation: String? = null,
    val startingClass: String? = null,
    val initialLevel: String? = null,
    val personalTierBadge: String? = null,
    val initialContextFacts: List<Pair<String, String>> = emptyList(),
    val personalTraits: List<ComparisonPersonalTrait> = emptyList(),
    val weaponProficiencies: List<ComparisonWeaponProficiency> = emptyList(),
    val groupAvailability: Map<ComparisonMetricGroup, ComparisonGroupSourceStatus> = emptyMap(),
    val metrics: List<ComparisonMetricInput> = emptyList(),
    val skillCoverage: ComparisonSkillCoverage = ComparisonSkillCoverage.UNKNOWN,
    val skills: List<ComparisonSkillRecord> = emptyList(),
    val secondaryFacts: List<Pair<String, String>> = emptyList(),
)

data class ComparisonActorHeader(
    val entryId: String,
    val title: String,
    val imageAsset: String?,
    val assetOrigin: ComparisonAssetOrigin,
    val available: Boolean,
    val isBaseline: Boolean,
    val affiliation: String?,
    val startingClass: String?,
    val initialLevel: String?,
    val personalTierBadge: String?,
    val initialContextFacts: List<Pair<String, String>>,
    val secondaryFacts: List<Pair<String, String>>,
)

data class ComparisonGroupTab(
    val group: ComparisonMetricGroup,
    val isAvailable: Boolean,
    val unavailableReason: String? = null,
)

data class ComparisonMetricCell(
    val actorId: String,
    val rawText: String,
    val numericValue: Double?,
    val availability: ComparisonValueAvailability,
    val isBaseline: Boolean,
    val deltaFromBaseline: Double?,
    val formattedDelta: String?,
    val isRowMax: Boolean,
    val isRowTiedMax: Boolean,
    val relativeRatio: Float?,
)

data class ComparisonMetricRow(
    val key: ComparisonMetricKey,
    val encodedKey: String,
    val label: String,
    val cells: List<ComparisonMetricCell>,
    val hasDifference: Boolean,
    val isAllEqual: Boolean,
    val hasMissing: Boolean,
    val hasIncompleteExtrema: Boolean,
    val isFocused: Boolean,
)

data class ComparisonGroupTotalRow(
    val group: ComparisonMetricGroup,
    val scopeLabel: String,
    val cells: List<ComparisonMetricCell>,
    val hasDifference: Boolean,
    val isAllEqual: Boolean,
    val hasMissing: Boolean,
    val hasIncompleteExtrema: Boolean,
)

enum class ComparisonOverviewItemStatus {
    DIFFERING,
    ALL_EQUAL,
    INCOMPLETE,
}

data class ComparisonOverviewItem(
    val metricKey: ComparisonMetricKey,
    val encodedKey: String,
    val label: String,
    val summaryText: String,
    val status: ComparisonOverviewItemStatus,
    val leaderActorIds: List<String> = emptyList(),
    val leaderValueText: String? = null,
    val deltaText: String? = null,
    val isTied: Boolean = false,
)

data class ComparisonDifferenceOverview(
    val items: List<ComparisonOverviewItem>,
    val hasExplicitFocus: Boolean,
    val emptyMessage: String? = null,
)

data class ComparisonActorTraits(
    val actorId: String,
    val actorName: String,
    val traits: List<ComparisonPersonalTrait>,
)

data class ComparisonWeaponProficiencyRow(
    val trackKey: String,
    val trackLabel: String,
    val byActorId: Map<String, ComparisonWeaponProficiency>,
)

data class ComparisonPinnedTraits(
    val actorTraits: List<ComparisonActorTraits>,
    val weaponProficiencyRows: List<ComparisonWeaponProficiencyRow>,
) {
    val hasAnyContent: Boolean
        get() = actorTraits.any { it.traits.isNotEmpty() } || weaponProficiencyRows.isNotEmpty()
}

enum class ComparisonSkillMembership {
    ALL_SAME_REQUIREMENT,
    ALL_DIFFERING_REQUIREMENTS,
    SUBSET_SHARED,
    UNIQUE_TO_ONE,
    INCOMPLETE_COVERAGE,
}

data class ComparisonSkillOwnership(
    val actorId: String,
    val actorName: String,
    val requirement: String,
    val range: String? = null,
    val kind: String = "",
)

data class ComparisonSkillRow(
    val identityKey: String,
    val exactTargetId: String?,
    val name: String,
    val trackKey: String,
    val trackLabel: String,
    val isUniversal: Boolean,
    val imageAsset: String?,
    val assetOrigin: ComparisonAssetOrigin,
    val membership: ComparisonSkillMembership,
    val summaryLabel: String,
    val ownerships: List<ComparisonSkillOwnership>,
)

data class ComparisonSkillTrackGroup(
    val trackKey: String,
    val trackLabel: String,
    val rows: List<ComparisonSkillRow>,
)

data class ComparisonSkillProjection(
    val hasIncompleteCoverage: Boolean,
    val incompleteActorNames: List<String>,
    val differenceGroups: List<ComparisonSkillTrackGroup>,
    val sharedIdenticalGroups: List<ComparisonSkillTrackGroup>,
    val totalRecordedCount: Int,
    val visibleDifferenceCount: Int,
    val visibleSharedCount: Int,
    val hasUniversalSkills: Boolean,
    val actorSkillCoverage: Map<String, ComparisonSkillCoverage> = emptyMap(),
)

data class CharacterComparisonProjection(
    val gameId: String,
    val actors: List<ComparisonActorHeader>,
    val baselineId: String?,
    val groupTabs: List<ComparisonGroupTab>,
    val activeGroup: ComparisonMetricGroup,
    val activeGroupUnavailableReason: String?,
    val metricRows: List<ComparisonMetricRow>,
    val visibleMetricRows: List<ComparisonMetricRow>,
    val groupTotalRow: ComparisonGroupTotalRow?,
    val overview: ComparisonDifferenceOverview,
    val pinnedTraits: ComparisonPinnedTraits,
    val skillComparison: ComparisonSkillProjection,
)

/**
 * Pure projection engine for 2+ same-game character comparisons across
 * Fortunes Weave, Three Houses, and Engage.
 */
object CharacterComparisonProjector {

    private val STANDARD_STATS_BY_GAME = mapOf(
        CompanionGame.FORTUNES_WEAVE.id to listOf("HP", "力量", "魔力", "技巧", "速度", "幸运", "防守", "魔防", "魅力"),
        CompanionGame.THREE_HOUSES.id to listOf("HP", "力量", "魔力", "技巧", "速度", "幸运", "防守", "魔防", "魅力"),
        CompanionGame.ENGAGE.id to listOf("HP", "力量", "魔力", "技巧", "速度", "幸运", "防守", "魔防", "体格"),
    )

    fun standardStatOrder(gameId: String): List<String> =
        STANDARD_STATS_BY_GAME[gameId]
            ?: listOf("HP", "力量", "魔力", "技巧", "速度", "幸运", "防守", "魔防", "魅力")

    fun defaultAvailableGroup(profiles: List<CharacterComparisonProfile>): ComparisonMetricGroup {
        for (group in ComparisonMetricGroup.entries) {
            if (isGroupAvailable(group, profiles).first) return group
        }
        return ComparisonMetricGroup.INITIAL
    }

    fun project(
        gameId: String,
        selection: ComparisonSelection,
        profiles: List<CharacterComparisonProfile>,
        requestedGroup: ComparisonMetricGroup = ComparisonMetricGroup.INITIAL,
        focusedKeysByGroup: Map<ComparisonMetricGroup, List<String>> = emptyMap(),
        differencesOnly: Boolean = false,
        hideUniversalSkills: Boolean = false,
        skillQuery: String = "",
    ): CharacterComparisonProjection {
        val normalizedSelection = selection.normalized()
        val profilesById = profiles.associateBy { it.ref.entryId }
        val orderedProfiles = normalizedSelection.orderedIds.map { id ->
            profilesById[id] ?: CharacterComparisonProfile(
                ref = CharacterComparisonRef(gameId, id),
                title = "未找到角色",
                available = false,
            )
        }
        val baselineId = normalizedSelection.baselineId

        val actorHeaders = orderedProfiles.map { profile ->
            ComparisonActorHeader(
                entryId = profile.ref.entryId,
                title = profile.title,
                imageAsset = profile.imageAsset,
                assetOrigin = profile.assetOrigin,
                available = profile.available,
                isBaseline = profile.ref.entryId == baselineId,
                affiliation = profile.affiliation,
                startingClass = profile.startingClass,
                initialLevel = profile.initialLevel,
                personalTierBadge = profile.personalTierBadge,
                initialContextFacts = profile.initialContextFacts,
                secondaryFacts = profile.secondaryFacts,
            )
        }

        val groupTabs = ComparisonMetricGroup.entries.map { group ->
            val (avail, reason) = isGroupAvailable(group, orderedProfiles)
            ComparisonGroupTab(group = group, isAvailable = avail, unavailableReason = reason)
        }

        val activeGroupTab = groupTabs.first { it.group == requestedGroup }
        val activeGroup = requestedGroup
        val focusedKeys = focusedKeysByGroup[activeGroup].orEmpty()
            .distinct()
            .take(ComparisonSelection.MAX_FOCUSED_METRICS_PER_GROUP)

        val metricRows = if (activeGroupTab.isAvailable) {
            projectMetricRows(
                gameId = gameId,
                orderedProfiles = orderedProfiles,
                baselineId = baselineId,
                activeGroup = activeGroup,
                focusedKeys = focusedKeys,
            )
        } else {
            emptyList()
        }

        val visibleMetricRows = if (differencesOnly) {
            metricRows.filter { it.hasDifference || it.hasMissing }
        } else {
            metricRows
        }

        val groupTotalRow = if (activeGroupTab.isAvailable) {
            projectGroupTotalRow(
                gameId = gameId,
                orderedProfiles = orderedProfiles,
                baselineId = baselineId,
                activeGroup = activeGroup,
            )
        } else {
            null
        }

        val overview = projectOverview(
            actors = actorHeaders,
            metricRows = metricRows,
            focusedKeys = focusedKeys,
            activeGroupAvailable = activeGroupTab.isAvailable,
            unavailableReason = activeGroupTab.unavailableReason,
        )

        val pinnedTraits = projectPinnedTraits(orderedProfiles)

        val skillComparison = projectSkills(
            orderedProfiles = orderedProfiles,
            hideUniversalSkills = hideUniversalSkills,
            skillQuery = skillQuery,
        )

        return CharacterComparisonProjection(
            gameId = gameId,
            actors = actorHeaders,
            baselineId = baselineId,
            groupTabs = groupTabs,
            activeGroup = activeGroup,
            activeGroupUnavailableReason = if (activeGroupTab.isAvailable) null else activeGroupTab.unavailableReason,
            metricRows = metricRows,
            visibleMetricRows = visibleMetricRows,
            groupTotalRow = groupTotalRow,
            overview = overview,
            pinnedTraits = pinnedTraits,
            skillComparison = skillComparison,
        )
    }

    private fun isGroupAvailable(
        group: ComparisonMetricGroup,
        profiles: List<CharacterComparisonProfile>,
    ): Pair<Boolean, String?> {
        val availableProfiles = profiles.filter { it.available }
        if (availableProfiles.isEmpty()) {
            return false to "当前未加载到可对比的角色资料"
        }
        val hasKnownMetric = availableProfiles.any { p ->
            p.metrics.any { it.key.group == group && it.effectiveAvailability == ComparisonValueAvailability.KNOWN }
        }
        val hasRecordedStatus = availableProfiles.any { p ->
            p.groupAvailability[group] is ComparisonGroupSourceStatus.Recorded
        }
        if (hasKnownMetric || hasRecordedStatus) {
            return true to null
        }
        val reason = availableProfiles.firstNotNullOfOrNull { p ->
            (p.groupAvailability[group] as? ComparisonGroupSourceStatus.Unavailable)?.reason
        } ?: "当前作品未收录${group.label}资料"
        return false to reason
    }

    private fun projectMetricRows(
        gameId: String,
        orderedProfiles: List<CharacterComparisonProfile>,
        baselineId: String?,
        activeGroup: ComparisonMetricGroup,
        focusedKeys: List<String>,
    ): List<ComparisonMetricRow> {
        val statOrder = standardStatOrder(gameId)
        val orderIndex = statOrder.withIndex().associate { it.value to it.index }

        val distinctKeys = linkedMapOf<ComparisonMetricKey, String>()
        orderedProfiles.forEach { profile ->
            profile.metrics
                .filter { it.key.group == activeGroup }
                .forEach { input ->
                    distinctKeys.putIfAbsent(input.key, input.displayLabel.ifBlank { input.key.statKey })
                }
        }

        val sortedKeys = distinctKeys.entries.sortedWith(
            compareBy<Map.Entry<ComparisonMetricKey, String>>(
                { orderIndex[it.key.statKey] ?: Int.MAX_VALUE },
                { it.key.unit.ordinal },
            ),
        )

        return sortedKeys.map { (metricKey, displayLabel) ->
            val encodedKey = metricKey.encode()
            val inputsByActor = orderedProfiles.map { profile ->
                profile.ref.entryId to profile.metrics.firstOrNull { it.key == metricKey }
            }
            val baselineInput = inputsByActor.firstOrNull { it.first == baselineId }?.second
            val baselineNumeric = baselineInput
                ?.takeIf { it.effectiveAvailability == ComparisonValueAvailability.KNOWN }
                ?.sanitizedNumeric

            val knownPairs = inputsByActor.mapNotNull { (actorId, input) ->
                val v = input
                    ?.takeIf { it.effectiveAvailability == ComparisonValueAvailability.KNOWN }
                    ?.sanitizedNumeric
                    ?: return@mapNotNull null
                actorId to v
            }
            val knownValues = knownPairs.map { it.second }
            val knownCount = knownValues.size
            val minVal = knownValues.minOrNull()
            val maxVal = knownValues.maxOrNull()
            val hasDifference = knownCount >= 2 && minVal != null && maxVal != null && (maxVal - minVal) > EPSILON
            val isAllEqual = knownCount >= 2 && !hasDifference && knownCount == orderedProfiles.size
            val hasMissing = knownCount < orderedProfiles.size

            val maxActorIds = if (hasDifference) {
                val targetMax = maxVal
                knownPairs.filter { abs(it.second - targetMax) <= EPSILON }.map { it.first }.toSet()
            } else {
                emptySet()
            }
            val anyNegative = knownValues.any { it < 0.0 }

            val cells = inputsByActor.map { (actorId, input) ->
                val avail = input?.effectiveAvailability ?: ComparisonValueAvailability.MISSING
                val value = if (avail == ComparisonValueAvailability.KNOWN) input?.sanitizedNumeric else null
                val isBase = actorId == baselineId
                val rawText = when (avail) {
                    ComparisonValueAvailability.KNOWN -> input?.rawText?.ifBlank { formatScalar(value ?: 0.0, metricKey.unit) }
                        ?: "未收录"
                    ComparisonValueAvailability.INAPPLICABLE -> input?.rawText?.ifBlank { "不适用" } ?: "不适用"
                    ComparisonValueAvailability.MISSING -> "未收录"
                }
                val delta = if (!isBase && value != null && baselineNumeric != null) {
                    value - baselineNumeric
                } else {
                    null
                }
                val formattedDelta = delta?.let { formatDelta(it, metricKey.unit) }
                val isMax = actorId in maxActorIds && maxActorIds.size == 1
                val isTiedMax = actorId in maxActorIds && maxActorIds.size > 1
                val ratio = computeRelativeRatio(value, minVal, maxVal, anyNegative)

                ComparisonMetricCell(
                    actorId = actorId,
                    rawText = rawText,
                    numericValue = value,
                    availability = avail,
                    isBaseline = isBase,
                    deltaFromBaseline = delta,
                    formattedDelta = formattedDelta,
                    isRowMax = isMax,
                    isRowTiedMax = isTiedMax,
                    relativeRatio = ratio,
                )
            }

            ComparisonMetricRow(
                key = metricKey,
                encodedKey = encodedKey,
                label = displayLabel,
                cells = cells,
                hasDifference = hasDifference,
                isAllEqual = isAllEqual,
                hasMissing = hasMissing,
                hasIncompleteExtrema = hasMissing && maxActorIds.isNotEmpty(),
                isFocused = encodedKey in focusedKeys,
            )
        }
    }

    private fun projectGroupTotalRow(
        gameId: String,
        orderedProfiles: List<CharacterComparisonProfile>,
        baselineId: String?,
        activeGroup: ComparisonMetricGroup,
    ): ComparisonGroupTotalRow? {
        if (activeGroup == ComparisonMetricGroup.CAP_MODIFIER) return null
        val standardStats = standardStatOrder(gameId)
        val expectedUnit = when (activeGroup) {
            ComparisonMetricGroup.INITIAL -> ComparisonMetricUnit.INTEGER
            ComparisonMetricGroup.PERSONAL_GROWTH -> ComparisonMetricUnit.PERCENT_POINT
            ComparisonMetricGroup.CAP_MODIFIER -> return null
        }

        val totalsByActor = orderedProfiles.map { profile ->
            if (!profile.available) {
                profile.ref.entryId to null
            } else {
                val values = standardStats.mapNotNull { statKey ->
                    profile.metrics.firstOrNull {
                        it.key.group == activeGroup &&
                            it.key.statKey == statKey &&
                            it.key.unit == expectedUnit &&
                            it.effectiveAvailability == ComparisonValueAvailability.KNOWN
                    }?.sanitizedNumeric
                }
                if (values.size == standardStats.size) {
                    profile.ref.entryId to values.sum()
                } else {
                    profile.ref.entryId to null
                }
            }
        }

        val knownTotals = totalsByActor.mapNotNull { (id, sum) -> sum?.let { id to it } }
        if (knownTotals.isEmpty()) return null

        val baselineSum = totalsByActor.firstOrNull { it.first == baselineId }?.second
        val minSum = knownTotals.minOfOrNull { it.second }
        val maxSum = knownTotals.maxOfOrNull { it.second }
        val hasDifference = knownTotals.size >= 2 && minSum != null && maxSum != null && (maxSum - minSum) > EPSILON
        val isAllEqual = knownTotals.size == orderedProfiles.size && knownTotals.size >= 2 && !hasDifference
        val hasMissing = knownTotals.size < orderedProfiles.size

        val maxIds = if (hasDifference) {
            val targetMax = maxSum
            knownTotals.filter { abs(it.second - targetMax) <= EPSILON }.map { it.first }.toSet()
        } else {
            emptySet()
        }

        val cells = totalsByActor.map { (actorId, sum) ->
            val isBase = actorId == baselineId
            if (sum == null) {
                ComparisonMetricCell(
                    actorId = actorId,
                    rawText = "资料不全",
                    numericValue = null,
                    availability = ComparisonValueAvailability.MISSING,
                    isBaseline = isBase,
                    deltaFromBaseline = null,
                    formattedDelta = null,
                    isRowMax = false,
                    isRowTiedMax = false,
                    relativeRatio = null,
                )
            } else {
                val delta = if (!isBase && baselineSum != null) sum - baselineSum else null
                ComparisonMetricCell(
                    actorId = actorId,
                    rawText = formatScalar(sum, expectedUnit),
                    numericValue = sum,
                    availability = ComparisonValueAvailability.KNOWN,
                    isBaseline = isBase,
                    deltaFromBaseline = delta,
                    formattedDelta = delta?.let { formatDelta(it, expectedUnit) },
                    isRowMax = actorId in maxIds && maxIds.size == 1,
                    isRowTiedMax = actorId in maxIds && maxIds.size > 1,
                    relativeRatio = computeRelativeRatio(sum, minSum, maxSum, anyNegative = false),
                )
            }
        }

        val scopeLabel = when (activeGroup) {
            ComparisonMetricGroup.INITIAL -> "${standardStats.size} 项初始属性合计"
            ComparisonMetricGroup.PERSONAL_GROWTH -> "${standardStats.size} 项个人成长率合计"
            ComparisonMetricGroup.CAP_MODIFIER -> ""
        }

        return ComparisonGroupTotalRow(
            group = activeGroup,
            scopeLabel = scopeLabel,
            cells = cells,
            hasDifference = hasDifference,
            isAllEqual = isAllEqual,
            hasMissing = hasMissing,
            hasIncompleteExtrema = hasMissing && maxIds.isNotEmpty(),
        )
    }

    private fun projectOverview(
        actors: List<ComparisonActorHeader>,
        metricRows: List<ComparisonMetricRow>,
        focusedKeys: List<String>,
        activeGroupAvailable: Boolean,
        unavailableReason: String?,
    ): ComparisonDifferenceOverview {
        if (!activeGroupAvailable) {
            return ComparisonDifferenceOverview(
                items = emptyList(),
                hasExplicitFocus = focusedKeys.isNotEmpty(),
                emptyMessage = unavailableReason ?: "当前分组暂无可对比资料",
            )
        }
        val actorsById = actors.associateBy { it.entryId }
        val rowsByEncoded = metricRows.associateBy { it.encodedKey }

        if (focusedKeys.isNotEmpty()) {
            val items = focusedKeys.mapNotNull { encoded ->
                val row = rowsByEncoded[encoded] ?: return@mapNotNull null
                buildOverviewItem(row, actorsById)
            }
            return ComparisonDifferenceOverview(
                items = items,
                hasExplicitFocus = true,
                emptyMessage = if (items.isEmpty()) "当前分组未收录所选关注属性" else null,
            )
        }

        val differingItems = metricRows
            .filter { it.hasDifference }
            .take(ComparisonSelection.MAX_FOCUSED_METRICS_PER_GROUP)
            .map { row -> buildOverviewItem(row, actorsById) }

        val emptyMessage = if (differingItems.isEmpty()) {
            val hasAnyAllEqual = metricRows.any { it.isAllEqual }
            if (hasAnyAllEqual) "当前属性组已收录项全部相同"
            else "当前属性组缺少可对比的差异数据"
        } else null

        return ComparisonDifferenceOverview(
            items = differingItems,
            hasExplicitFocus = false,
            emptyMessage = emptyMessage,
        )
    }

    private fun buildOverviewItem(
        row: ComparisonMetricRow,
        actorsById: Map<String, ComparisonActorHeader>,
    ): ComparisonOverviewItem {
        val knownCells = row.cells.filter { it.availability == ComparisonValueAvailability.KNOWN && it.numericValue != null }
        return when {
            row.hasDifference -> {
                val maxCells = row.cells.filter { it.isRowMax || it.isRowTiedMax }
                val leaderIds = maxCells.map { it.actorId }
                val leaderValueText = maxCells.firstOrNull()?.rawText.orEmpty()
                val isTied = maxCells.size > 1
                var compactDelta = ""
                val summary = if (!isTied) {
                    val leader = maxCells.first()
                    val leaderName = actorsById[leader.actorId]?.title ?: ""
                    val deltaNote = when {
                        leader.isBaseline -> {
                            val runnerUp = row.cells
                                .filter { !it.isBaseline && it.numericValue != null && it.deltaFromBaseline != null }
                                .maxByOrNull { it.numericValue ?: Double.NEGATIVE_INFINITY }
                            runnerUp?.let {
                                val diff = (leader.numericValue ?: 0.0) - (it.numericValue ?: 0.0)
                                val diffText = formatMagnitude(diff, row.key.unit)
                                compactDelta = "+$diffText"
                                "（高出 $diffText）"
                            }.orEmpty()
                        }
                        leader.formattedDelta != null -> {
                            compactDelta = leader.formattedDelta
                            "（较基准 ${leader.formattedDelta}）"
                        }
                        else -> ""
                    }
                    "${row.label}：$leaderName ${leader.rawText}$deltaNote"
                } else {
                    val leaderNames = maxCells.mapNotNull { actorsById[it.actorId]?.title }.joinToString(" / ")
                    compactDelta = "并列"
                    "${row.label}：$leaderNames 并列 $leaderValueText"
                }
                ComparisonOverviewItem(
                    metricKey = row.key,
                    encodedKey = row.encodedKey,
                    label = row.label,
                    summaryText = summary,
                    status = ComparisonOverviewItemStatus.DIFFERING,
                    leaderActorIds = leaderIds,
                    leaderValueText = leaderValueText.ifBlank { null },
                    deltaText = compactDelta.ifBlank { null },
                    isTied = isTied,
                )
            }
            row.isAllEqual -> {
                val eqText = knownCells.firstOrNull()?.rawText ?: "—"
                ComparisonOverviewItem(
                    metricKey = row.key,
                    encodedKey = row.encodedKey,
                    label = row.label,
                    summaryText = "${row.label}：相同（均 $eqText）",
                    status = ComparisonOverviewItemStatus.ALL_EQUAL,
                    leaderActorIds = emptyList(),
                    leaderValueText = eqText,
                    deltaText = "相同",
                    isTied = false,
                )
            }
            else -> {
                ComparisonOverviewItem(
                    metricKey = row.key,
                    encodedKey = row.encodedKey,
                    label = row.label,
                    summaryText = "${row.label}：含未收录项",
                    status = ComparisonOverviewItemStatus.INCOMPLETE,
                    leaderActorIds = emptyList(),
                    leaderValueText = null,
                    deltaText = "含未收录",
                    isTied = false,
                )
            }
        }
    }

    private fun projectPinnedTraits(orderedProfiles: List<CharacterComparisonProfile>): ComparisonPinnedTraits {
        val actorTraits = orderedProfiles.map { profile ->
            ComparisonActorTraits(
                actorId = profile.ref.entryId,
                actorName = profile.title,
                traits = profile.personalTraits,
            )
        }
        val trackOrder = linkedMapOf<String, String>()
        orderedProfiles.forEach { profile ->
            profile.weaponProficiencies.forEach { prof ->
                trackOrder.putIfAbsent(prof.trackKey, prof.trackLabel)
            }
        }
        val rows = trackOrder.map { (trackKey, trackLabel) ->
            val map = buildMap {
                orderedProfiles.forEach { profile ->
                    profile.weaponProficiencies.firstOrNull { it.trackKey == trackKey }?.let { prof ->
                        put(profile.ref.entryId, prof)
                    }
                }
            }
            ComparisonWeaponProficiencyRow(
                trackKey = trackKey,
                trackLabel = trackLabel,
                byActorId = map,
            )
        }
        return ComparisonPinnedTraits(actorTraits = actorTraits, weaponProficiencyRows = rows)
    }

    private fun projectSkills(
        orderedProfiles: List<CharacterComparisonProfile>,
        hideUniversalSkills: Boolean,
        skillQuery: String,
    ): ComparisonSkillProjection {
        val availableProfiles = orderedProfiles.filter { it.available }
        val incompleteProfiles = availableProfiles.filter { it.skillCoverage == ComparisonSkillCoverage.UNKNOWN }
        val hasIncompleteCoverage = incompleteProfiles.isNotEmpty()
        val incompleteNames = incompleteProfiles.map { it.title }
        val availableCount = availableProfiles.size

        // Group skills by track preserving first-seen track order, then deduplicate exact identityKey within track.
        val trackLabels = linkedMapOf<String, String>()
        val recordsByTrackAndKey = linkedMapOf<String, LinkedHashMap<String, MutableList<Pair<CharacterComparisonProfile, ComparisonSkillRecord>>>>()

        availableProfiles.forEach { profile ->
            profile.skills.forEach { record ->
                trackLabels.putIfAbsent(record.trackKey, record.trackLabel)
                val byKey = recordsByTrackAndKey.getOrPut(record.trackKey) { linkedMapOf() }
                val list = byKey.getOrPut(record.identityKey) { mutableListOf() }
                list += profile to record
            }
        }

        val allRowsByTrack = linkedMapOf<String, List<ComparisonSkillRow>>()
        var totalRecordedCount = 0
        var hasUniversal = false

        recordsByTrackAndKey.forEach { (trackKey, byKey) ->
            val trackLabel = trackLabels[trackKey] ?: trackKey
            val rows = byKey.map { (identityKey, pairs) ->
                val sample = pairs.first().second
                if (sample.isUniversal) hasUniversal = true
                // Per-actor ownership (dedup same actor/identity by joining distinct requirements if multiple)
                val ownerships = pairs
                    .groupBy { it.first.ref.entryId }
                    .map { (actorId, actorPairs) ->
                        val actorName = actorPairs.first().first.title
                        val req = actorPairs.map { it.second.requirement.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .joinToString(" / ")
                        val range = actorPairs.firstNotNullOfOrNull { it.second.range }
                        val kind = actorPairs.firstNotNullOfOrNull { it.second.kind.takeIf(String::isNotBlank) }.orEmpty()
                        ComparisonSkillOwnership(
                            actorId = actorId,
                            actorName = actorName,
                            requirement = req,
                            range = range,
                            kind = kind,
                        )
                    }

                val normalizedReqs = ownerships.map { normalizeRequirement(it.requirement) }.distinct()
                val ownerCount = ownerships.size
                val membership = when {
                    availableCount >= 2 && ownerCount == availableCount && normalizedReqs.size <= 1 ->
                        ComparisonSkillMembership.ALL_SAME_REQUIREMENT
                    availableCount >= 2 && ownerCount == availableCount ->
                        ComparisonSkillMembership.ALL_DIFFERING_REQUIREMENTS
                    ownerCount in 2 until availableCount ->
                        ComparisonSkillMembership.SUBSET_SHARED
                    ownerCount == 1 && !hasIncompleteCoverage ->
                        ComparisonSkillMembership.UNIQUE_TO_ONE
                    else ->
                        ComparisonSkillMembership.INCOMPLETE_COVERAGE
                }
                val summaryLabel = when (membership) {
                    ComparisonSkillMembership.ALL_SAME_REQUIREMENT -> "全部共有（条件一致）"
                    ComparisonSkillMembership.ALL_DIFFERING_REQUIREMENTS -> "全部共有 · 条件不同"
                    ComparisonSkillMembership.SUBSET_SHARED -> "部分共有（${ownerCount}/${availableCount}人）"
                    ComparisonSkillMembership.UNIQUE_TO_ONE -> "仅 ${ownerships.first().actorName} 可学"
                    ComparisonSkillMembership.INCOMPLETE_COVERAGE -> "仅已录角色（比较依据不足）"
                }

                ComparisonSkillRow(
                    identityKey = identityKey,
                    exactTargetId = pairs.firstNotNullOfOrNull { it.second.exactTargetId },
                    name = sample.name,
                    trackKey = trackKey,
                    trackLabel = trackLabel,
                    isUniversal = pairs.any { it.second.isUniversal },
                    imageAsset = pairs.firstNotNullOfOrNull { it.second.imageAsset },
                    assetOrigin = sample.assetOrigin,
                    membership = membership,
                    summaryLabel = summaryLabel,
                    ownerships = ownerships,
                )
            }
            totalRecordedCount += rows.size
            allRowsByTrack[trackKey] = rows
        }

        val cleanQuery = skillQuery.trim()
        val diffGroups = mutableListOf<ComparisonSkillTrackGroup>()
        val sharedGroups = mutableListOf<ComparisonSkillTrackGroup>()
        var visibleDiffCount = 0
        var visibleSharedCount = 0

        allRowsByTrack.forEach { (trackKey, rows) ->
            val trackLabel = trackLabels[trackKey] ?: trackKey
            val filtered = rows.filter { row ->
                val passUniversal = !hideUniversalSkills || !row.isUniversal
                val passQuery = cleanQuery.isEmpty() ||
                    row.name.contains(cleanQuery, ignoreCase = true) ||
                    row.trackLabel.contains(cleanQuery, ignoreCase = true) ||
                    row.ownerships.any {
                        it.requirement.contains(cleanQuery, ignoreCase = true) ||
                            it.actorName.contains(cleanQuery, ignoreCase = true)
                    }
                passUniversal && passQuery
            }
            val diffRows = filtered.filter { it.membership != ComparisonSkillMembership.ALL_SAME_REQUIREMENT }
            val sharedRows = filtered.filter { it.membership == ComparisonSkillMembership.ALL_SAME_REQUIREMENT }
            if (diffRows.isNotEmpty()) {
                diffGroups += ComparisonSkillTrackGroup(trackKey, trackLabel, diffRows)
                visibleDiffCount += diffRows.size
            }
            if (sharedRows.isNotEmpty()) {
                sharedGroups += ComparisonSkillTrackGroup(trackKey, trackLabel, sharedRows)
                visibleSharedCount += sharedRows.size
            }
        }

        return ComparisonSkillProjection(
            hasIncompleteCoverage = hasIncompleteCoverage,
            incompleteActorNames = incompleteNames,
            differenceGroups = diffGroups,
            sharedIdenticalGroups = sharedGroups,
            totalRecordedCount = totalRecordedCount,
            visibleDifferenceCount = visibleDiffCount,
            visibleSharedCount = visibleSharedCount,
            hasUniversalSkills = hasUniversal,
            actorSkillCoverage = orderedProfiles.associate { it.ref.entryId to it.skillCoverage },
        )
    }

    private fun computeRelativeRatio(
        value: Double?,
        minVal: Double?,
        maxVal: Double?,
        anyNegative: Boolean,
    ): Float? {
        if (value == null || minVal == null || maxVal == null) return null
        return if (anyNegative) {
            if (maxVal - minVal < EPSILON) 0.5f
            else ((value - minVal) / (maxVal - minVal)).toFloat().coerceIn(0.08f, 1.0f)
        } else {
            when {
                maxVal <= EPSILON -> 0f
                value <= EPSILON -> 0f
                else -> (value / maxVal).toFloat().coerceIn(0.08f, 1.0f)
            }
        }
    }

    private fun normalizeRequirement(raw: String): String =
        raw.trim().uppercase().replace('＋', '+').replace(Regex("\\s+"), "")

    fun formatDelta(delta: Double, unit: ComparisonMetricUnit): String {
        if (abs(delta) < EPSILON) return "="
        val numberText = formatSignedNumber(delta)
        return when (unit) {
            ComparisonMetricUnit.PERCENT_POINT -> "$numberText 个百分点"
            ComparisonMetricUnit.INTEGER, ComparisonMetricUnit.SIGNED_MODIFIER -> numberText
        }
    }

    private fun formatMagnitude(delta: Double, unit: ComparisonMetricUnit): String {
        val absVal = abs(delta)
        val rounded = absVal.roundToInt()
        val numText = if (abs(absVal - rounded) < EPSILON) rounded.toString() else "%.1f".format(absVal)
        return when (unit) {
            ComparisonMetricUnit.PERCENT_POINT -> "$numText 个百分点"
            ComparisonMetricUnit.INTEGER, ComparisonMetricUnit.SIGNED_MODIFIER -> numText
        }
    }

    private fun formatSignedNumber(value: Double): String {
        val rounded = value.roundToInt()
        return if (abs(value - rounded) < EPSILON) {
            if (rounded > 0) "+$rounded" else "$rounded"
        } else {
            if (value > 0) "+${"%.1f".format(value)}" else "%.1f".format(value)
        }
    }

    fun formatScalar(value: Double, unit: ComparisonMetricUnit): String {
        val rounded = value.roundToInt()
        val base = if (abs(value - rounded) < EPSILON) {
            when {
                unit == ComparisonMetricUnit.SIGNED_MODIFIER && rounded > 0 -> "+$rounded"
                else -> rounded.toString()
            }
        } else {
            when {
                unit == ComparisonMetricUnit.SIGNED_MODIFIER && value > 0 -> "+${"%.1f".format(value)}"
                else -> "%.1f".format(value)
            }
        }
        return if (unit == ComparisonMetricUnit.PERCENT_POINT) "$base%" else base
    }

    private const val EPSILON = 1e-6
}
