package com.fireemblem.companion.content

import android.content.Context
import com.fireemblem.companion.personal.PersonalStore
import com.fireemblem.companion.personal.PersonalTierList
import com.fireemblem.companion.ui.projectWikiLearningTracks

data class ComparisonPickerCandidate(
    val entryId: String,
    val title: String,
    val subtitle: String,
    val imageAsset: String?,
    val assetOrigin: ComparisonAssetOrigin,
)

data class ComparisonPickerPage(
    val items: List<ComparisonPickerCandidate>,
    val totalMatches: Int,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
)

internal fun loadPersonalTierBadges(
    context: Context,
    gameId: String,
    entryIds: List<String>,
): Map<String, String> {
    if (entryIds.isEmpty()) return emptyMap()
    val profileId = context.getSharedPreferences("personal-view", 0)
        .getString("profile", "global") ?: "global"
    val tierList = runCatching {
        PersonalTierList.readProfile(PersonalStore(context).snapshot(), profileId, gameId)
            .lists.firstOrNull()?.list
    }.getOrNull() ?: return emptyMap()

    return buildMap {
        entryIds.forEach { id ->
            val tierEntry = tierList.entryFor(id) ?: return@forEach
            val label = tierList.tiers.firstOrNull { it.id == tierEntry.tierId }?.label ?: return@forEach
            put(id, label)
        }
    }
}

internal fun loadFortunesWeaveComparisonProfile(
    repository: WikiRepository,
    entryId: String,
    tierLabel: String?,
): CharacterComparisonProfile {
    val entry = repository.entry(entryId) ?: return CharacterComparisonProfile(
        ref = CharacterComparisonRef(CompanionGame.FORTUNES_WEAVE.id, entryId),
        title = "已移除或不存在的条目",
        assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
        available = false,
        groupAvailability = mapOf(
            ComparisonMetricGroup.INITIAL to ComparisonGroupSourceStatus.Unavailable("未找到该角色资料"),
            ComparisonMetricGroup.PERSONAL_GROWTH to ComparisonGroupSourceStatus.Unavailable("未找到该角色资料"),
            ComparisonMetricGroup.CAP_MODIFIER to ComparisonGroupSourceStatus.Unavailable("《万缕千丝》未收录能力上限修正"),
        ),
        skillCoverage = ComparisonSkillCoverage.UNKNOWN,
    )

    val links = repository.links(entryId)
    val learning = repository.characterLearning(entryId)

    val fieldByLabel = entry.fields.associateBy { it.label }
    val pairedIcons = buildMap {
        entry.fields.forEach { field ->
            if (field.label.endsWith("图标") && !field.imageAsset.isNullOrBlank()) {
                put(field.label.removeSuffix("图标"), field.imageAsset)
            }
        }
    }

    val affiliation = fieldByLabel["所属势力"]?.value?.takeIf { it.isNotBlank() }
    val startingClass = fieldByLabel["初始兵种"]?.value?.takeIf { it.isNotBlank() }
    val initialLevel = fieldByLabel["初始等级"]?.value?.takeIf { it.isNotBlank() }

    val initialContextFacts = buildList {
        initialLevel?.let { add("初始等级" to it) }
        startingClass?.let { add("初始兵种" to it) }
        affiliation?.let { add("所属势力" to it) }
    }

    val metrics = mutableListOf<ComparisonMetricInput>()
    var hasInitialMetric = false
    var hasGrowthMetric = false

    entry.fields.forEach { field ->
        val raw = field.value.trim()
        when {
            field.label.startsWith("初始") && field.label.removePrefix("初始") in FW_COMBAT_STAT_NAMES -> {
                val statKey = normalizeStatKey(field.label.removePrefix("初始"))
                val parsed = parseStatNumeric(raw)
                val availability = if (parsed != null) ComparisonValueAvailability.KNOWN else ComparisonValueAvailability.MISSING
                if (parsed != null) hasInitialMetric = true
                metrics += ComparisonMetricInput(
                    key = ComparisonMetricKey(ComparisonMetricGroup.INITIAL, statKey, ComparisonMetricUnit.INTEGER),
                    displayLabel = statKey,
                    rawText = raw.ifBlank { "未收录" },
                    numericValue = parsed,
                    availability = availability,
                )
            }
            field.label.endsWith("成长率") -> {
                val statKey = normalizeStatKey(field.label.removeSuffix("成长率"))
                val parsed = parseStatNumeric(raw)
                val availability = if (parsed != null) ComparisonValueAvailability.KNOWN else ComparisonValueAvailability.MISSING
                if (parsed != null) hasGrowthMetric = true
                val displayText = when {
                    parsed == null -> raw.ifBlank { "未收录" }
                    raw.endsWith("%") -> raw
                    else -> "$raw%"
                }
                metrics += ComparisonMetricInput(
                    key = ComparisonMetricKey(ComparisonMetricGroup.PERSONAL_GROWTH, statKey, ComparisonMetricUnit.PERCENT_POINT),
                    displayLabel = statKey,
                    rawText = displayText,
                    numericValue = parsed,
                    availability = availability,
                )
            }
        }
    }

    val personalTraits = buildList {
        fieldByLabel["个人特技"]?.value?.trim()?.takeIf { it.isNotEmpty() && it != "无" && it != "—" }?.let { skillName ->
            val targetId = links.firstOrNull { link ->
                link.targetId.startsWith("skills:") &&
                    (link.title == skillName || link.label.contains("个人特技"))
            }?.targetId
            add(
                ComparisonPersonalTrait(
                    categoryLabel = "个人特技",
                    name = skillName,
                    description = fieldByLabel["特技效果"]?.value?.trim()?.takeIf { it.isNotEmpty() },
                    targetEntryId = targetId,
                    imageAsset = fieldByLabel["个人特技"]?.imageAsset ?: pairedIcons["个人特技"],
                    assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
                ),
            )
        }
        fieldByLabel["等级特技"]?.value?.trim()?.takeIf { it.isNotEmpty() && it != "无" && it != "—" }?.let { lvSkillName ->
            add(
                ComparisonPersonalTrait(
                    categoryLabel = "等级特技",
                    name = lvSkillName,
                    description = fieldByLabel["等级特技效果"]?.value?.trim()?.takeIf { it.isNotEmpty() },
                    targetEntryId = null,
                    imageAsset = fieldByLabel["等级特技"]?.imageAsset ?: pairedIcons["等级特技"],
                    assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
                ),
            )
        }
        fieldByLabel["血印"]?.value?.trim()?.takeIf { it.isNotEmpty() && it != "无" && it != "—" }?.let { crestName ->
            val targetId = links.firstOrNull { it.targetId.startsWith("crests:") }?.targetId
            add(
                ComparisonPersonalTrait(
                    categoryLabel = "血印",
                    name = crestName,
                    description = null,
                    targetEntryId = targetId,
                    imageAsset = fieldByLabel["血印"]?.imageAsset ?: pairedIcons["血印"],
                    assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
                ),
            )
        }
    }

    val tracks = if (learning.hasSourceData) projectWikiLearningTracks(learning) else emptyList()
    val skills = tracks.flatMap { track ->
        track.items.map { item ->
            ComparisonSkillRecord(
                identityKey = ComparisonSkillRecord.identityKeyFor(
                    gameId = CompanionGame.FORTUNES_WEAVE.id,
                    exactTargetId = item.targetEntryId,
                    trackKey = track.trackKey,
                    name = item.name,
                ),
                exactTargetId = item.targetEntryId,
                name = item.name,
                trackKey = track.trackKey,
                trackLabel = track.trackLabel,
                requirement = item.requirement,
                kind = item.kind,
                isUniversal = item.isUniversal,
                imageAsset = item.imageAsset,
                assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
                range = item.range,
            )
        }
    }

    val secondaryFacts = buildList {
        listOf("性别", "最早加入章节", "加入条件", "挖角条件").forEach { label ->
            fieldByLabel[label]?.value?.trim()?.takeIf { it.isNotEmpty() }?.let { value ->
                add(label to value)
            }
        }
    }

    val groupAvailability = mapOf(
        ComparisonMetricGroup.INITIAL to if (hasInitialMetric) {
            ComparisonGroupSourceStatus.Recorded
        } else {
            ComparisonGroupSourceStatus.Unavailable("未收录该角色的初始属性资料")
        },
        ComparisonMetricGroup.PERSONAL_GROWTH to if (hasGrowthMetric) {
            ComparisonGroupSourceStatus.Recorded
        } else {
            ComparisonGroupSourceStatus.Unavailable("未收录该角色的个人成长率资料")
        },
        ComparisonMetricGroup.CAP_MODIFIER to ComparisonGroupSourceStatus.Unavailable(
            "《万缕千丝》当前离线图鉴未收录能力上限修正资料",
        ),
    )

    return CharacterComparisonProfile(
        ref = CharacterComparisonRef(CompanionGame.FORTUNES_WEAVE.id, entry.id),
        title = entry.title,
        imageAsset = entry.imageAsset,
        assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
        available = true,
        affiliation = affiliation,
        startingClass = startingClass,
        initialLevel = initialLevel,
        personalTierBadge = tierLabel,
        initialContextFacts = initialContextFacts,
        personalTraits = personalTraits,
        weaponProficiencies = emptyList(),
        groupAvailability = groupAvailability,
        metrics = metrics,
        skillCoverage = if (learning.hasSourceData) ComparisonSkillCoverage.RECORDED else ComparisonSkillCoverage.UNKNOWN,
        skills = skills,
        secondaryFacts = secondaryFacts,
    )
}

internal fun loadGamePackComparisonProfile(
    game: CompanionGame,
    repository: GamePackRepository,
    entryId: String,
    tierLabel: String?,
): CharacterComparisonProfile {
    val detail = repository.entry(entryId) ?: return CharacterComparisonProfile(
        ref = CharacterComparisonRef(game.id, entryId),
        title = "已移除或不存在的角色",
        assetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
        available = false,
        groupAvailability = mapOf(
            ComparisonMetricGroup.INITIAL to ComparisonGroupSourceStatus.Unavailable("未找到该角色资料"),
            ComparisonMetricGroup.PERSONAL_GROWTH to ComparisonGroupSourceStatus.Unavailable("未找到该角色资料"),
            ComparisonMetricGroup.CAP_MODIFIER to ComparisonGroupSourceStatus.Unavailable("未找到该角色资料"),
        ),
        skillCoverage = ComparisonSkillCoverage.UNKNOWN,
    )

    val wiki = detail.characterWiki
    val baseSection = detail.sections.firstOrNull { it.title == "初始属性" }
    val growthSection = detail.sections.firstOrNull { it.title == "成长率" }
    val capSection = detail.sections.firstOrNull { it.title == "能力上限" }
    val bioSection = detail.sections.firstOrNull { it.title == "角色档案" }

    val initialContextFacts = mutableListOf<Pair<String, String>>()
    var initialLevel: String? = null
    baseSection?.fields.orEmpty().forEach { field ->
        if (field.label in GAMEPACK_META_STAT_LABELS && field.value.isNotBlank()) {
            if (field.label == "初始等级" || field.label == "等级") initialLevel = field.value
            initialContextFacts += field.label to field.value
        }
    }
    wiki?.startingClass?.let { initialContextFacts += "初始职业" to it }
    wiki?.affiliation?.let { initialContextFacts += "所属" to it }

    val metrics = mutableListOf<ComparisonMetricInput>()
    var hasInitialMetric = false
    var hasGrowthMetric = false
    var hasCapMetric = false

    baseSection?.fields.orEmpty().forEach { field ->
        if (field.label in GAMEPACK_META_STAT_LABELS) return@forEach
        val statKey = normalizeStatKey(field.label)
        val raw = field.value.trim()
        val parsed = parseStatNumeric(raw)
        if (parsed != null) hasInitialMetric = true
        metrics += ComparisonMetricInput(
            key = ComparisonMetricKey(ComparisonMetricGroup.INITIAL, statKey, ComparisonMetricUnit.INTEGER),
            displayLabel = statKey,
            rawText = raw.ifBlank { "未收录" },
            numericValue = parsed,
            availability = if (parsed != null) ComparisonValueAvailability.KNOWN else ComparisonValueAvailability.MISSING,
        )
    }

    growthSection?.fields.orEmpty().forEach { field ->
        if (field.label == "成长合计") return@forEach
        val statKey = normalizeStatKey(field.label)
        val raw = field.value.trim()
        val parsed = parseStatNumeric(raw)
        if (parsed != null) hasGrowthMetric = true
        val displayText = when {
            parsed == null -> raw.ifBlank { "未收录" }
            raw.endsWith("%") -> raw
            else -> "$raw%"
        }
        metrics += ComparisonMetricInput(
            key = ComparisonMetricKey(ComparisonMetricGroup.PERSONAL_GROWTH, statKey, ComparisonMetricUnit.PERCENT_POINT),
            displayLabel = statKey,
            rawText = displayText,
            numericValue = parsed,
            availability = if (parsed != null) ComparisonValueAvailability.KNOWN else ComparisonValueAvailability.MISSING,
        )
    }

    capSection?.fields.orEmpty().forEach { field ->
        val statKey = normalizeStatKey(field.label)
        val raw = field.value.trim()
        val parsed = parseStatNumeric(raw)
        if (parsed != null) hasCapMetric = true
        val displayText = if (parsed != null) {
            if (raw.startsWith("+") || raw.startsWith("-") || raw == "0") raw
            else CharacterComparisonProjector.formatScalar(parsed, ComparisonMetricUnit.SIGNED_MODIFIER)
        } else {
            raw.ifBlank { "未收录" }
        }
        metrics += ComparisonMetricInput(
            key = ComparisonMetricKey(ComparisonMetricGroup.CAP_MODIFIER, statKey, ComparisonMetricUnit.SIGNED_MODIFIER),
            displayLabel = statKey,
            rawText = displayText,
            numericValue = parsed,
            availability = if (parsed != null) ComparisonValueAvailability.KNOWN else ComparisonValueAvailability.MISSING,
        )
    }

    val personalTraits = buildList {
        wiki?.personalSkillName?.takeIf { it.isNotBlank() && it != "无" }?.let { skillName ->
            add(
                ComparisonPersonalTrait(
                    categoryLabel = "个人特技",
                    name = skillName,
                    description = wiki.personalSkillDescription,
                    targetEntryId = wiki.personalSkillEntryId,
                    imageAsset = wiki.personalSkillIconAsset,
                    assetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
                ),
            )
        }
        wiki?.crest?.takeIf { it.isNotBlank() && it != "无" }?.let { crestName ->
            val crestTargetId = detail.relations.firstOrNull {
                it.targetCategoryId == "crests" && it.targetTitle == crestName
            }?.targetId
            add(
                ComparisonPersonalTrait(
                    categoryLabel = "纹章",
                    name = crestName,
                    description = null,
                    targetEntryId = crestTargetId,
                    imageAsset = null,
                    assetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
                ),
            )
        }
    }

    val weaponProficiencies = wiki?.skillTracks.orEmpty()
        .filterNot { it.trackKey.equals("personal", ignoreCase = true) }
        .filter { track ->
            track.proficiency != SkillProficiency.NEUTRAL ||
                (track.initialRank != "—" && track.initialRank.isNotBlank()) ||
                !track.buddingSkillName.isNullOrBlank()
        }
        .map { track ->
            ComparisonWeaponProficiency(
                trackKey = track.trackKey,
                trackLabel = track.trackLabel,
                initialRank = track.initialRank,
                proficiency = track.proficiency,
                buddingSkillName = track.buddingSkillName,
            )
        }

    val skills = wiki?.skillTracks.orEmpty().flatMap { track ->
        track.items
            .filterNot { it.kind == "个人特技" }
            .map { item ->
                ComparisonSkillRecord(
                    identityKey = ComparisonSkillRecord.identityKeyFor(
                        gameId = game.id,
                        exactTargetId = item.targetEntryId,
                        trackKey = track.trackKey,
                        name = item.name,
                    ),
                    exactTargetId = item.targetEntryId,
                    name = item.name,
                    trackKey = track.trackKey,
                    trackLabel = track.trackLabel,
                    requirement = item.requirement,
                    kind = item.kind,
                    isUniversal = item.isUniversal,
                    imageAsset = item.imageAsset,
                    assetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
                    range = item.range,
                )
            }
    }

    val secondaryFacts = buildList {
        wiki?.routeAvailability?.takeIf { it.isNotBlank() }?.let { add("可用路线" to it) }
        wiki?.joinCondition?.takeIf { it.isNotBlank() }?.let { add("加入条件" to it) }
        if (wiki != null && wiki.startingWeapons.isNotEmpty()) {
            add("初始持有武器" to wiki.startingWeapons.joinToString("、"))
        }
        bioSection?.fields.orEmpty().forEach { field ->
            if (field.label in setOf("性别", "年龄") && field.value.isNotBlank()) {
                add(field.label to field.value)
            }
        }
    }

    val capStatus = when {
        game == CompanionGame.THREE_HOUSES ->
            ComparisonGroupSourceStatus.Unavailable("《风花雪月》当前离线包未收录能力上限资料")
        hasCapMetric -> ComparisonGroupSourceStatus.Recorded
        else -> ComparisonGroupSourceStatus.Unavailable("该角色当前未收录能力上限修正资料")
    }

    val groupAvailability = mapOf(
        ComparisonMetricGroup.INITIAL to if (hasInitialMetric) {
            ComparisonGroupSourceStatus.Recorded
        } else {
            ComparisonGroupSourceStatus.Unavailable("未收录该角色的初始属性资料")
        },
        ComparisonMetricGroup.PERSONAL_GROWTH to if (hasGrowthMetric) {
            ComparisonGroupSourceStatus.Recorded
        } else {
            ComparisonGroupSourceStatus.Unavailable("未收录该角色的个人成长率资料")
        },
        ComparisonMetricGroup.CAP_MODIFIER to capStatus,
    )

    val skillCoverage = if (wiki != null && wiki.skillTracks.isNotEmpty()) {
        ComparisonSkillCoverage.RECORDED
    } else {
        ComparisonSkillCoverage.UNKNOWN
    }

    return CharacterComparisonProfile(
        ref = CharacterComparisonRef(game.id, detail.summary.id),
        title = detail.summary.title,
        imageAsset = detail.summary.imageAsset,
        assetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
        available = true,
        affiliation = wiki?.affiliation,
        startingClass = wiki?.startingClass,
        initialLevel = initialLevel,
        personalTierBadge = tierLabel,
        initialContextFacts = initialContextFacts.distinctBy { it.first },
        personalTraits = personalTraits,
        weaponProficiencies = weaponProficiencies,
        groupAvailability = groupAvailability,
        metrics = metrics,
        skillCoverage = skillCoverage,
        skills = skills,
        secondaryFacts = secondaryFacts,
    )
}

internal fun loadComparisonPickerPage(
    game: CompanionGame,
    wikiRepository: WikiRepository?,
    gamePackRepository: GamePackRepository?,
    query: String,
    offset: Int,
    limit: Int = 30,
): ComparisonPickerPage = when (game) {
    CompanionGame.FORTUNES_WEAVE -> {
        val repo = wikiRepository ?: return ComparisonPickerPage(emptyList(), 0, hasPrevious = false, hasNext = false)
        val page = repo.page(
            WikiPageRequest(
                categoryId = "characters",
                query = query.trim(),
                offset = offset,
                limit = limit,
            ),
        )
        ComparisonPickerPage(
            items = page.entries.map { entry ->
                ComparisonPickerCandidate(
                    entryId = entry.id,
                    title = entry.title,
                    subtitle = entry.subtitle,
                    imageAsset = entry.imageAsset,
                    assetOrigin = ComparisonAssetOrigin.WIKI_RELATIVE,
                )
            },
            totalMatches = page.totalMatches,
            hasPrevious = page.hasPrevious,
            hasNext = page.hasNext,
        )
    }
    CompanionGame.THREE_HOUSES, CompanionGame.ENGAGE -> {
        val repo = gamePackRepository ?: return ComparisonPickerPage(emptyList(), 0, hasPrevious = false, hasNext = false)
        val page = repo.page(
            GamePackPageRequest(
                categoryId = "characters",
                query = query.trim(),
                offset = offset,
                limit = limit,
            ),
        )
        ComparisonPickerPage(
            items = page.entries.map { entry ->
                ComparisonPickerCandidate(
                    entryId = entry.id,
                    title = entry.title,
                    subtitle = entry.subtitle,
                    imageAsset = entry.imageAsset,
                    assetOrigin = ComparisonAssetOrigin.FULL_ASSET_PATH,
                )
            },
            totalMatches = page.totalMatches,
            hasPrevious = page.hasPrevious,
            hasNext = page.hasNext,
        )
    }
}

private val FW_COMBAT_STAT_NAMES = setOf("HP", "力量", "魔力", "速度", "技巧", "防守", "魔防", "幸运", "魅力")
private val GAMEPACK_META_STAT_LABELS = setOf("初始等级", "内置等级", "移动力", "初始SP", "等级", "SP")
