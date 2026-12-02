package com.fireemblem.companion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fireemblem.companion.content.CharacterReactionQuote
import com.fireemblem.companion.content.CompanionGame
import com.fireemblem.companion.content.GamePackBondRingData
import com.fireemblem.companion.content.GamePackChapterGuideData
import com.fireemblem.companion.content.GamePackDlcLoadoutData
import com.fireemblem.companion.content.GamePackEmblemAbility
import com.fireemblem.companion.content.GamePackEmblemWikiData
import com.fireemblem.companion.content.GamePackEngravingData
import com.fireemblem.companion.content.GamePackEntryDetail
import com.fireemblem.companion.content.GamePackInvestmentData
import com.fireemblem.companion.content.GamePackMealData
import com.fireemblem.companion.content.GamePackProficiencyData
import com.fireemblem.companion.content.GamePackRepository
import com.fireemblem.companion.content.GamePackSocialMatrixData
import com.fireemblem.companion.content.ReactionQuoteKind
import com.fireemblem.companion.content.StatRatingTier
import com.fireemblem.companion.ui.theme.tabularNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun GamePackEmblemWikiHub(
    detail: GamePackEntryDetail,
    wiki: GamePackEmblemWikiData,
    onOpenEntry: (String) -> Unit,
    onCloseEntry: () -> Unit,
    backLabel: String,
    modifier: Modifier = Modifier,
) {
    val tabs = remember {
        listOf(
            "combat" to "结合实战",
            "inherit" to "继承与牵绊",
            "links" to "刻印与关联",
        )
    }
    var selectedTab by rememberSaveable(detail.summary.id) { mutableStateOf("combat") }
    var skillSearch by rememberSaveable(detail.summary.id) { mutableStateOf("") }
    var bioExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(false) }

    val highPal = statTierPalette(StatRatingTier.HIGH)
    val medPal = statTierPalette(StatRatingTier.MEDIUM)

    LazyColumn(
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp).testTag("emblem-wiki-hub"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            OutlinedButton(onClick = onCloseEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(backLabel)
            }
        }
        item {
            EditorialCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        detail.summary.imageAsset?.let { path ->
                            FramedGamePackImage(path, wiki.name, size = 96.dp)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                wiki.name,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.semantics { heading() },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                EditorialBadge(
                                    text = if (wiki.isDlc) "DLC 纹章士" else "主线纹章士",
                                    containerColor = if (wiki.isDlc) medPal.container else MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = if (wiki.isDlc) medPal.content else MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                if (wiki.joinChapter.isNotBlank()) {
                                    EditorialBadge(text = wiki.joinChapter)
                                }
                            }
                            if (wiki.originGame.isNotBlank()) {
                                Text(
                                    wiki.originGame,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (wiki.voiceActor.isNotBlank()) {
                                Text(
                                    "CV：${wiki.voiceActor}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (wiki.maxBondStats.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("满级牵绊能力加成", style = MaterialTheme.typography.labelMedium, color = highPal.content)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                wiki.maxBondStats.forEach { (stat, value) ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = highPal.container,
                                        contentColor = highPal.content,
                                        border = BorderStroke(1.dp, highPal.bar.copy(alpha = 0.35f)),
                                    ) {
                                        Text(
                                            "$stat $value",
                                            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (wiki.joinCondition.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("加入条件", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(wiki.joinCondition, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (wiki.bio.isNotBlank()) {
                        CollapsibleEditorialCard(
                            title = "纹章士简介",
                            badge = "背景故事",
                            expanded = bioExpanded,
                            onToggle = { bioExpanded = !bioExpanded },
                        ) {
                            Text(wiki.bio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            WikiSectionTabBar(
                tabs = tabs,
                selectedKey = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.testTag("emblem-hub-tabs"),
            )
        }

        when (selectedTab) {
            "combat" -> {
                wiki.engageAttack?.let { atk ->
                    item(key = "emblem-engage-atk") {
                        EmblemAbilitySpotlightCard(
                            sectionTitle = "结合指令技",
                            badge = atk.level.ifBlank { "Lv.1" },
                            ability = atk,
                            highlighted = true,
                            onOpenEntry = onOpenEntry,
                        )
                    }
                }
                if (wiki.engageSkills.isNotEmpty()) {
                    item(key = "emblem-engage-skills") {
                        EmblemAbilityGroupCard(
                            title = "结合特技",
                            abilities = wiki.engageSkills,
                            onOpenEntry = onOpenEntry,
                        )
                    }
                }
                if (wiki.engageWeapons.isNotEmpty()) {
                    item(key = "emblem-engage-weapons") {
                        EmblemAbilityGroupCard(
                            title = "结合武器",
                            abilities = wiki.engageWeapons,
                            onOpenEntry = onOpenEntry,
                        )
                    }
                }
                if (wiki.syncSkills.isNotEmpty()) {
                    item(key = "emblem-sync-skills") {
                        EmblemAbilityGroupCard(
                            title = "同步特技",
                            abilities = wiki.syncSkills,
                            onOpenEntry = onOpenEntry,
                        )
                    }
                }
            }

            "inherit" -> {
                if (wiki.inheritedSkills.isNotEmpty()) {
                    item(key = "emblem-inherit-search") {
                        OutlinedTextField(
                            value = skillSearch,
                            onValueChange = { skillSearch = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            placeholder = { Text("搜索可继承特技、SP 或效果…") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        )
                    }
                    val q = skillSearch.trim()
                    val filteredInherit = if (q.isEmpty()) {
                        wiki.inheritedSkills
                    } else {
                        wiki.inheritedSkills.filter {
                            it.name.contains(q, true) || it.description.contains(q, true) || (it.sp?.contains(q) == true)
                        }
                    }
                    item(key = "emblem-inherit-list") {
                        EmblemAbilityGroupCard(
                            title = "可继承特技（${filteredInherit.size} 项）",
                            abilities = filteredInherit,
                            onOpenEntry = onOpenEntry,
                        )
                    }
                }
                if (wiki.bondMilestones.isNotEmpty()) {
                    item(key = "emblem-milestones") {
                        EditorialCard {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("牵绊等级解锁（资质与上限）", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                    EditorialBadge(text = "${wiki.bondMilestones.size} 项")
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                wiki.bondMilestones.forEach { ms ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                if (ms.level.isNotBlank()) EditorialBadge(text = ms.level)
                                                Text(ms.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            }
                                            if (ms.description.isNotBlank()) {
                                                Text(ms.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "links" -> {
                wiki.engraving?.let { eng ->
                    item(key = "emblem-engraving-link") {
                        EditorialCard {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("纹章刻印「${eng.name}」", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                    OutlinedButton(
                                        onClick = { onOpenEntry(eng.entryId) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("查看刻印")
                                    }
                                }
                                EngravingStatsGrid(
                                    might = eng.might,
                                    hit = eng.hit,
                                    crit = eng.crit,
                                    avoid = eng.avoid,
                                    dodge = eng.dodge,
                                    weight = eng.weight,
                                )
                            }
                        }
                    }
                }
                wiki.paralogue?.let { para ->
                    item(key = "emblem-paralogue-link") {
                        Surface(
                            onClick = { onOpenEntry(para.entryId) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("对应外传（解锁牵绊 Lv.20）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text("${para.code} ${para.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    if (para.location.isNotBlank()) {
                                        Text(para.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                EditorialBadge(text = "前往攻略 →")
                            }
                        }
                    }
                }
                if (wiki.sRankRings.isNotEmpty()) {
                    item(key = "emblem-s-rings") {
                        EditorialCard {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("专属 S 级牵绊戒指", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                    EditorialBadge(text = "${wiki.sRankRings.size} 枚")
                                }
                                wiki.sRankRings.forEach { ring ->
                                    Surface(
                                        onClick = { onOpenEntry(ring.entryId) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ring.imageAsset?.let { path ->
                                                FramedGamePackImage(path, ring.name, size = 52.dp)
                                            }
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text(ring.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                                    EditorialBadge(text = "S · ${ring.skillName}", containerColor = medPal.container, contentColor = medPal.content)
                                                }
                                                if (ring.skillEffect.isNotBlank()) {
                                                    Text(ring.skillEffect, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun EmblemAbilitySpotlightCard(
    sectionTitle: String,
    badge: String,
    ability: GamePackEmblemAbility,
    highlighted: Boolean,
    onOpenEntry: (String) -> Unit,
) {
    EditorialCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(sectionTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                EditorialBadge(
                    text = badge,
                    containerColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            EmblemAbilityRow(ability = ability, onOpenEntry = onOpenEntry)
        }
    }
}

@Composable
private fun EmblemAbilityGroupCard(
    title: String,
    abilities: List<GamePackEmblemAbility>,
    onOpenEntry: (String) -> Unit,
) {
    EditorialCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                EditorialBadge(text = "${abilities.size} 项")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            abilities.forEach { ab ->
                EmblemAbilityRow(ability = ab, onOpenEntry = onOpenEntry)
            }
        }
    }
}

@Composable
private fun EmblemAbilityRow(
    ability: GamePackEmblemAbility,
    onOpenEntry: (String) -> Unit,
) {
    val highPal = statTierPalette(StatRatingTier.HIGH)
    val weaponId = ability.weaponEntryId
    Surface(
        onClick = { if (weaponId != null) onOpenEntry(weaponId) },
        enabled = weaponId != null,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (weaponId != null) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (ability.level.isNotBlank()) EditorialBadge(text = ability.level)
                    Text(
                        ability.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (weaponId != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
                ability.sp?.let { sp ->
                    EditorialBadge(
                        text = "$sp SP",
                        containerColor = highPal.container,
                        contentColor = highPal.content,
                    )
                } ?: if (weaponId != null) {
                    EditorialBadge(text = "查看武器 →")
                } else Unit
            }
            if (ability.description.isNotBlank()) {
                Text(ability.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
            if (ability.styleBonuses.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ability.styleBonuses.forEach { sb ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                "【${sb.style}】${sb.effect}",
                                Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GamePackBondRingHub(
    detail: GamePackEntryDetail,
    ring: GamePackBondRingData,
    onOpenEntry: (String) -> Unit,
    onCloseEntry: () -> Unit,
    backLabel: String,
    modifier: Modifier = Modifier,
) {
    var activeRank by rememberSaveable(detail.summary.id) { mutableStateOf(ring.rank) }
    val activeVariant = ring.variants.firstOrNull { it.rank == activeRank }
    val shownStats = activeVariant?.statBonuses ?: ring.statBonuses
    val shownSkillName = activeVariant?.skillName ?: if (activeVariant == null) ring.skillName else null
    val shownSkillEffect = activeVariant?.skillEffect ?: if (activeVariant == null) ring.skillEffect else null

    val rankPalette = when (activeRank) {
        "S" -> statTierPalette(StatRatingTier.HIGH)
        "A" -> statTierPalette(StatRatingTier.MEDIUM)
        else -> null
    }

    LazyColumn(
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp).testTag("bond-ring-hub"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            OutlinedButton(onClick = onCloseEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(backLabel)
            }
        }
        item {
            EditorialCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        detail.summary.imageAsset?.let { path ->
                            FramedGamePackImage(path, ring.name, size = 88.dp)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    ring.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier.semantics { heading() },
                                )
                                EditorialBadge(
                                    text = "$activeRank 级",
                                    containerColor = rankPalette?.container ?: MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = rankPalette?.content ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (ring.emblemName.isNotBlank()) {
                                val embId = ring.emblemEntryId
                                Surface(
                                    onClick = { if (embId != null) onOpenEntry(embId) },
                                    enabled = embId != null,
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ring.emblemImageAsset?.let { ep ->
                                            GamePackAssetImage(ep, ring.emblemName, Modifier.size(22.dp))
                                        }
                                        Text(
                                            "所属纹章士：${ring.emblemName}${if (embId != null) " →" else ""}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (embId != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (ring.variants.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("切换戒指品级对照（S / A / B / C）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ring.variants.forEach { variant ->
                                    val selected = variant.rank == activeRank
                                    Surface(
                                        onClick = { activeRank = variant.rank },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(100.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                    ) {
                                        Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                if (variant.skillName != null) "${variant.rank} 级 ★" else "${variant.rank} 级",
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Skill Spotlight Card
        item {
            val highPal = statTierPalette(StatRatingTier.HIGH)
            EditorialCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("戒指专属特技", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        if (shownSkillName != null) {
                            EditorialBadge(text = "S 级特技激活", containerColor = highPal.container, contentColor = highPal.content)
                        } else {
                            EditorialBadge(text = "仅属性补正")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (shownSkillName != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = highPal.container,
                            border = BorderStroke(1.dp, highPal.bar.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(shownSkillName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = highPal.content)
                                if (!shownSkillEffect.isNullOrBlank()) {
                                    Text(shownSkillEffect, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    } else {
                        val sVariant = ring.variants.firstOrNull { it.rank == "S" && it.skillName != null }
                        Text(
                            if (sVariant != null) {
                                "当前处于「$activeRank 级」，仅提供面板补正。升至「S 级」将解锁专属特技【${sVariant.skillName}】，可点击上方「S 级 ★」预览。"
                            } else {
                                "该牵绊戒指没有专属被动特技，主要提供基础能力补正与精炼素材用途。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Stat Bonuses Card
        if (shownStats.isNotEmpty()) {
            item {
                val highPal = statTierPalette(StatRatingTier.HIGH)
                EditorialCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("$activeRank 级属性补正", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val cols = if (maxWidth >= 520.dp) 4 else 3
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                shownStats.chunked(cols).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { (stat, valStr) ->
                                            Surface(
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                                color = highPal.container,
                                                border = BorderStroke(1.dp, highPal.bar.copy(alpha = 0.35f)),
                                            ) {
                                                Column(
                                                    Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(stat, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(
                                                        valStr,
                                                        style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                                                        fontWeight = FontWeight.Bold,
                                                        color = highPal.content,
                                                    )
                                                }
                                            }
                                        }
                                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (ring.synthesisTip.isNotBlank()) {
            item {
                EditorialCard {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("精炼与合成贴士", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(ring.synthesisTip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
internal fun GamePackChapterGuideHub(
    game: CompanionGame,
    detail: GamePackEntryDetail,
    guide: GamePackChapterGuideData,
    onOpenEntry: (String) -> Unit,
    onCloseEntry: () -> Unit,
    backLabel: String,
    modifier: Modifier = Modifier,
) {
    val highPal = statTierPalette(StatRatingTier.HIGH)
    var unlockExpanded by rememberSaveable(detail.summary.id) { mutableStateOf(guide.unlockCondition.length <= 90) }

    LazyColumn(
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp).testTag("chapter-guide-hub"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            OutlinedButton(onClick = onCloseEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(backLabel)
            }
        }
        item {
            EditorialCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val imgPath = guide.relatedImageAsset ?: detail.summary.imageAsset
                        if (imgPath != null) {
                            FramedGamePackImage(imgPath, detail.summary.title, size = 84.dp)
                        } else {
                            GamePackSemanticBadgeTile(
                                gameId = game.id,
                                categoryId = detail.summary.categoryId,
                                title = detail.summary.title,
                                subtitle = guide.code.ifBlank { guide.group },
                                size = 80.dp,
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                detail.summary.title,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.semantics { heading() },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (guide.code.isNotBlank()) EditorialBadge(text = guide.code)
                                if (guide.group.isNotBlank()) EditorialBadge(text = guide.group)
                                if (guide.recommendedLevel.isNotBlank()) EditorialBadge(text = "推荐 ${guide.recommendedLevel}")
                            }
                            if (guide.location.isNotBlank()) {
                                Text("战场地点：${guide.location}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (guide.relatedName.isNotBlank()) {
                                val relId = guide.relatedEntryId
                                Surface(
                                    onClick = { if (relId != null) onOpenEntry(relId) },
                                    enabled = relId != null,
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Text(
                                        "关联角色 / 纹章士：${guide.relatedName}${if (relId != null) " →" else ""}",
                                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (relId != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    if (guide.keyReward.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = highPal.container,
                            border = BorderStroke(1.dp, highPal.bar.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("核心解锁与通关关键收益", style = MaterialTheme.typography.labelMedium, color = highPal.content)
                                Text(guide.keyReward, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    if (guide.recoveredBracelets.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("本章回收手镯", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                guide.recoveredBracelets.forEach { b ->
                                    EditorialBadge(text = b, containerColor = highPal.container, contentColor = highPal.content)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (guide.objective.isNotBlank() || guide.defeatCondition.isNotBlank() ||
            guide.newEmblems.isNotBlank() || guide.newUnits.isNotBlank() || guide.bosses.isNotBlank()
        ) {
            item {
                EditorialCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("战况与出战情报", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        listOf(
                            "胜利条件" to guide.objective,
                            "败北条件" to guide.defeatCondition,
                            "新登场纹章士" to guide.newEmblems,
                            "新加入伙伴" to guide.newUnits,
                            "主要头目" to guide.bosses,
                        ).filter { it.second.isNotBlank() }.forEach { (label, value) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(104.dp))
                                    Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (guide.guestUnits.isNotEmpty()) {
            item {
                EditorialCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("本章暂借出战单位（${guide.guestUnits.size} 位）", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        guide.guestUnits.forEach { unit ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(unit.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        if (unit.className.isNotBlank()) EditorialBadge(text = unit.className)
                                        if (unit.personalSkill.isNotBlank()) EditorialBadge(text = unit.personalSkill)
                                    }
                                    if (unit.personalSkillDesc.isNotBlank()) {
                                        Text(unit.personalSkillDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    unit.specialWeapons.forEach { (wn, wd) ->
                                        Text("专属/特殊武器「$wn」：$wd", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (guide.rewards.isNotEmpty()) {
            item {
                EditorialCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("报酬、宝箱与掉落明细", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            EditorialBadge(text = "${guide.rewards.size} 条")
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        guide.rewards.forEach { rw ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (rw.source.isNotBlank()) {
                                        if (rw.source.length <= 14) {
                                            EditorialBadge(text = rw.source)
                                        } else {
                                            Text(
                                                rw.source,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Text(rw.detail, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (guide.unlockCondition.isNotBlank()) {
            item {
                CollapsibleEditorialCard(
                    title = "触发时机与前置解锁说明",
                    badge = "触发条件",
                    expanded = unlockExpanded,
                    onToggle = { unlockExpanded = !unlockExpanded },
                ) {
                    Text(guide.unlockCondition, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
internal fun GamePackMealHub(
    detail: GamePackEntryDetail,
    meal: GamePackMealData,
    repository: GamePackRepository? = null,
    onOpenEntry: (String) -> Unit,
    onCloseEntry: () -> Unit,
    backLabel: String,
    modifier: Modifier = Modifier,
) {
    val highPal = statTierPalette(StatRatingTier.HIGH)
    val medPal = statTierPalette(StatRatingTier.MEDIUM)
    val lowPal = statTierPalette(StatRatingTier.LOW)
    var dishQuery by rememberSaveable(detail.summary.id) { mutableStateOf("") }
    var showAllLiked by rememberSaveable(detail.summary.id) { mutableStateOf(false) }
    val chefQuotes by produceState<List<CharacterReactionQuote>>(
        initialValue = emptyList(),
        repository,
        meal.characterEntryId,
    ) {
        val cid = meal.characterEntryId
        value = if (repository != null && cid != null) {
            withContext(Dispatchers.IO) {
                repository.reactionQuotesForCharacter(cid).filter {
                    it.kind == ReactionQuoteKind.DINING || it.kind == ReactionQuoteKind.COOKING
                }
            }
        } else {
            emptyList()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp).testTag("meal-guide-hub"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            OutlinedButton(onClick = onCloseEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(backLabel)
            }
        }

        if (meal.mode == "prefix") {
            item {
                EditorialCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EditorialBadge(
                                text = "${meal.grade} 级特性",
                                containerColor = if (meal.grade in setOf("SS", "S", "A")) highPal.container else medPal.container,
                                contentColor = if (meal.grade in setOf("SS", "S", "A")) highPal.content else medPal.content,
                            )
                            Text(
                                meal.prefix.ifBlank { detail.summary.title },
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        if (!meal.allEffect.isNullOrBlank()) {
                            Surface(shape = RoundedCornerShape(12.dp), color = highPal.container, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("我方全员效果", style = MaterialTheme.typography.labelMedium, color = highPal.content)
                                    Text(meal.allEffect!!, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        if (!meal.conditionEffect.isNullOrBlank()) {
                            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("满足对应前缀条件时额外加成", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Text(meal.conditionEffect!!, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
            if (meal.chefs.isNotEmpty()) {
                item {
                    EditorialCard {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("可触发该前缀的主厨（${meal.chefs.size} 位）", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                meal.chefs.forEach { chef ->
                                    Surface(
                                        onClick = { onOpenEntry(chef.entryId) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ActorAvatar(
                                                fullAssetPath = chef.imageAsset,
                                                displayName = chef.name,
                                                tier = ActorAvatarTier.XS,
                                                sizeOverride = 28.dp,
                                            )
                                            Text(chef.name, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Chef mode
            item {
                EditorialCard {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val imgPath = meal.characterImageAsset ?: detail.summary.imageAsset
                        ActorAvatar(fullAssetPath = imgPath, displayName = meal.name, tier = ActorAvatarTier.MD, sizeOverride = 84.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(meal.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                            Text("第 3 章解锁索拉涅尔咖啡厅后可担任当值主厨。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            meal.characterEntryId?.let { ceid ->
                                OutlinedButton(onClick = { onOpenEntry(ceid) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("查看角色完整档案 →")
                                }
                            }
                        }
                    }
                }
            }

            // Mastery Ladder
            val masteryRows = listOfNotNull(
                meal.veryGoodDish.takeIf { it.isNotBlank() }?.let { Triple("非常拿手（最易出 S / SS）", it, StatRatingTier.HIGH) },
                meal.goodDish.takeIf { it.isNotBlank() }?.let { Triple("拿手菜品", it, StatRatingTier.HIGH) },
                meal.experiencedDishes.takeIf { it.isNotEmpty() }?.let { Triple("有经验菜品", it.joinToString("、"), StatRatingTier.MEDIUM) },
                meal.challengingDish.takeIf { it.isNotBlank() }?.let { Triple("具挑战性（易翻车）", it, StatRatingTier.LOW) },
            )
            if (masteryRows.isNotEmpty()) {
                item {
                    EditorialCard {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("烹饪熟练度梯度", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text("点单时选择越拿手的料理，越容易产出更高品质前缀。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            masteryRows.forEach { (label, dish, tier) ->
                                val pal = statTierPalette(tier)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = pal.container,
                                    border = BorderStroke(1.dp, pal.bar.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(label, style = MaterialTheme.typography.labelMedium, color = pal.content)
                                        Spacer(Modifier.width(8.dp))
                                        Text(dish, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Triggerable Prefixes
            if (meal.prefixes.isNotEmpty()) {
                item {
                    EditorialCard {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("可触发品质前缀与效果", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            meal.prefixes.forEach { pref ->
                                val eff = pref.allEffect ?: pref.conditionEffect ?: "查看前缀详情"
                                Surface(
                                    onClick = { pref.entryId?.let(onOpenEntry) },
                                    enabled = pref.entryId != null,
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            EditorialBadge(
                                                text = "${pref.grade} 级",
                                                containerColor = if (pref.grade in setOf("SS", "S", "A")) highPal.container else medPal.container,
                                                contentColor = if (pref.grade in setOf("SS", "S", "A")) highPal.content else medPal.content,
                                            )
                                            Text(pref.prefix, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        }
                                        Text(eff, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Searchable Liked / Disliked dishes
            if (meal.likedDishes.isNotEmpty() || meal.dislikedDishes.isNotEmpty()) {
                item {
                    val q = dishQuery.trim()
                    val filteredLiked = remember(meal.likedDishes, q) {
                        if (q.isEmpty()) meal.likedDishes else meal.likedDishes.filter { it.contains(q, true) }
                    }
                    val filteredDisliked = remember(meal.dislikedDishes, q) {
                        if (q.isEmpty()) meal.dislikedDishes else meal.dislikedDishes.filter { it.contains(q, true) }
                    }
                    EditorialCard {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("擅长与不擅长菜谱筛选", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            OutlinedTextField(
                                value = dishQuery,
                                onValueChange = { dishQuery = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                placeholder = { Text("输入菜名快速排查是否喜欢 / 讨厌…") },
                            )
                            if (filteredLiked.isNotEmpty()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("喜欢 / 擅长（${filteredLiked.size} 道）", style = MaterialTheme.typography.labelLarge, color = highPal.content)
                                    if (filteredLiked.size > 16 && q.isEmpty()) {
                                        TextButton(onClick = { showAllLiked = !showAllLiked }, modifier = Modifier.heightIn(min = 48.dp)) {
                                            Text(if (showAllLiked) "收起" else "展开全部 ${filteredLiked.size} 道")
                                        }
                                    }
                                }
                                val shown = if (showAllLiked || q.isNotEmpty()) filteredLiked else filteredLiked.take(16)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    shown.forEach { d ->
                                        Surface(
                                            shape = RoundedCornerShape(100.dp),
                                            color = highPal.container,
                                            contentColor = highPal.content,
                                            border = BorderStroke(1.dp, highPal.bar.copy(alpha = 0.35f)),
                                        ) {
                                            Text(d, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                            if (filteredDisliked.isNotEmpty()) {
                                Text("讨厌 / 不擅长（${filteredDisliked.size} 道）", style = MaterialTheme.typography.labelLarge, color = lowPal.content)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    filteredDisliked.forEach { d ->
                                        Surface(
                                            shape = RoundedCornerShape(100.dp),
                                            color = lowPal.container,
                                            contentColor = lowPal.content,
                                            border = BorderStroke(1.dp, lowPal.bar.copy(alpha = 0.35f)),
                                        ) {
                                            Text(d, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (chefQuotes.isNotEmpty() && repository != null) {
                item {
                    ActorQuoteShowcaseCard(
                        gameId = "engage",
                        quotes = chefQuotes,
                        resolveActors = { refs -> withContext(Dispatchers.IO) { repository.resolveActors(refs) } },
                        title = "料理与咖啡厅台词实录",
                        testTagPrefix = "engage-chef-quotes",
                    )
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
internal fun GamePackEngravingCard(
    engraving: GamePackEngravingData,
    onOpenEntry: (String) -> Unit,
) {
    EditorialCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("刻印武器六维补正", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                engraving.emblemEntryId?.let { embId ->
                    Surface(
                        onClick = { onOpenEntry(embId) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            engraving.emblemImageAsset?.let { GamePackAssetImage(it, engraving.emblemName, Modifier.size(20.dp)) }
                            Text("${engraving.emblemName} →", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            EngravingStatsGrid(
                might = engraving.might,
                hit = engraving.hit,
                crit = engraving.crit,
                avoid = engraving.avoid,
                dodge = engraving.dodge,
                weight = engraving.weight,
            )
        }
    }
}

@Composable
private fun EngravingStatsGrid(
    might: String,
    hit: String,
    crit: String,
    avoid: String,
    dodge: String,
    weight: String,
) {
    val highPal = statTierPalette(StatRatingTier.HIGH)
    val lowPal = statTierPalette(StatRatingTier.LOW)
    val items = listOf(
        "威力" to might,
        "命中" to hit,
        "必杀" to crit,
        "回避" to avoid,
        "必避" to dodge,
        "重量" to weight,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, raw) ->
                    val isWeight = label == "重量"
                    val isPos = raw.startsWith("+") && raw != "+0"
                    val isNeg = raw.startsWith("-") && raw != "-0"
                    val favorable = if (isWeight) isNeg else isPos
                    val unfavorable = if (isWeight) isPos else isNeg
                    val pal = when {
                        favorable -> highPal
                        unfavorable -> lowPal
                        else -> null
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = pal?.container ?: MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, pal?.bar?.copy(alpha = 0.35f) ?: MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                raw,
                                style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                                fontWeight = FontWeight.Bold,
                                color = pal?.content ?: MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GamePackCountryInvestmentHub(
    detail: GamePackEntryDetail,
    investment: GamePackInvestmentData,
    onCloseEntry: () -> Unit,
    backLabel: String,
    modifier: Modifier = Modifier,
) {
    var selectedLv by rememberSaveable(detail.summary.id) {
        mutableStateOf(investment.tiers.getOrNull(1)?.level ?: investment.tiers.firstOrNull()?.level ?: "Lv.2")
    }
    val activeTier = investment.tiers.firstOrNull { it.level == selectedLv } ?: investment.tiers.firstOrNull()

    LazyColumn(
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp).testTag("investment-hub"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            OutlinedButton(onClick = onCloseEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(backLabel)
            }
        }
        item {
            EditorialCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${investment.nation} · 国家投资", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                        if (investment.maxTotalGold.isNotBlank()) EditorialBadge(text = "满级 ${investment.maxTotalGold}")
                    }
                    if (investment.overview.isNotBlank()) {
                        Text(investment.overview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        investment.tiers.forEach { tier ->
                            val selected = tier.level == selectedLv
                            Surface(
                                onClick = { selectedLv = tier.level },
                                modifier = Modifier.heightIn(min = 48.dp),
                                shape = RoundedCornerShape(100.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(tier.level, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
        activeTier?.let { tier ->
            item {
                EditorialCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("当前档位花费", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(tier.cost, style = MaterialTheme.typography.titleMedium.tabularNumbers(), fontWeight = FontWeight.Bold)
                                }
                            }
                            Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("累计投入总计", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(tier.totalCost, style = MaterialTheme.typography.titleMedium.tabularNumbers(), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        listOf(
                            "升级礼物与特典" to tier.rewards,
                            "散步晶石/食材拾取" to tier.exploration,
                            "遭遇战金/银异形兵" to tier.encounters,
                        ).filter { !it.second.isNullOrBlank() }.forEach { (title, body) ->
                            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(body!!, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
internal fun GamePackProficiencyCard(
    proficiency: GamePackProficiencyData,
    onOpenEntry: (String) -> Unit,
) {
    EditorialCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("可传授纹章士一览", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                EditorialBadge(text = "${proficiency.mentors.size} 位")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            proficiency.mentors.forEach { m ->
                Surface(
                    onClick = { m.emblemEntryId?.let(onOpenEntry) },
                    enabled = m.emblemEntryId != null,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        m.emblemImageAsset?.let { p -> FramedGamePackImage(p, m.emblemName, size = 48.dp) }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(m.emblemName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (m.bondLevel.isNotBlank()) EditorialBadge(text = m.bondLevel)
                            }
                            if (m.chapters.isNotBlank()) {
                                Text("可习得章节：${m.chapters}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GamePackSocialMatrixHub(
    detail: GamePackEntryDetail,
    social: GamePackSocialMatrixData,
    repository: GamePackRepository? = null,
    onOpenEntry: (String) -> Unit,
    onCloseEntry: () -> Unit,
    backLabel: String,
    modifier: Modifier = Modifier,
) {
    val highPal = statTierPalette(StatRatingTier.HIGH)
    val lowPal = statTierPalette(StatRatingTier.LOW)
    val socialQuotes by produceState<List<CharacterReactionQuote>>(
        initialValue = emptyList(),
        repository,
        social.characterEntryId,
        social.kind,
    ) {
        val cid = social.characterEntryId
        value = if (repository != null && cid != null && social.kind == "gifts") {
            withContext(Dispatchers.IO) {
                repository.reactionQuotesForCharacter(cid).filter { it.kind == ReactionQuoteKind.GIFT }
            }
        } else {
            emptyList()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp).testTag("social-matrix-hub"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            OutlinedButton(onClick = onCloseEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(backLabel)
            }
        }
        item {
            EditorialCard {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ActorAvatar(
                        fullAssetPath = detail.summary.imageAsset,
                        displayName = social.characterName,
                        tier = ActorAvatarTier.MD,
                        sizeOverride = 84.dp,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${social.characterName} · ${if (social.kind == "gifts") "索拉涅尔赠礼偏好" else "支援补正与对象"}",
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.semantics { heading() },
                        )
                        social.characterEntryId?.let { cid ->
                            OutlinedButton(onClick = { onOpenEntry(cid) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("查看角色完整档案 →")
                            }
                        }
                    }
                }
            }
        }

        if (social.kind == "gifts") {
            if (social.likedItems.isNotEmpty()) {
                item {
                    EditorialCard {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("喜欢的赠礼（${social.likedItems.size} 件）", style = MaterialTheme.typography.titleMedium, color = highPal.content)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                social.likedItems.forEach { g ->
                                    Surface(shape = RoundedCornerShape(100.dp), color = highPal.container, contentColor = highPal.content, border = BorderStroke(1.dp, highPal.bar.copy(alpha = 0.35f))) {
                                        Text(g, Modifier.padding(horizontal = 11.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (social.dislikedItems.isNotEmpty()) {
                item {
                    EditorialCard {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("讨厌的赠礼（${social.dislikedItems.size} 件）", style = MaterialTheme.typography.titleMedium, color = lowPal.content)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                social.dislikedItems.forEach { g ->
                                    Surface(shape = RoundedCornerShape(100.dp), color = lowPal.container, contentColor = lowPal.content, border = BorderStroke(1.dp, lowPal.bar.copy(alpha = 0.35f))) {
                                        Text(g, Modifier.padding(horizontal = 11.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (socialQuotes.isNotEmpty() && repository != null) {
                item {
                    ActorQuoteShowcaseCard(
                        gameId = "engage",
                        quotes = socialQuotes,
                        resolveActors = { refs -> withContext(Dispatchers.IO) { repository.resolveActors(refs) } },
                        title = "赠礼台词实录",
                        testTagPrefix = "engage-gift-quotes",
                    )
                }
            }
        } else {
            if (social.supportTiers.isNotEmpty()) {
                item {
                    EditorialCard {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("支援属性补正", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            social.supportTiers.forEach { (rk, bonus) ->
                                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        EditorialBadge(text = "$rk 支援")
                                        Text(bonus, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (social.partners.isNotEmpty()) {
                item {
                    EditorialCard {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("可支援伙伴（${social.partners.size} 位）", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                social.partners.forEach { p ->
                                    Surface(
                                        onClick = { p.targetEntryId?.let(onOpenEntry) },
                                        enabled = p.targetEntryId != null,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            ActorAvatar(
                                                fullAssetPath = p.imageAsset,
                                                displayName = p.name,
                                                tier = ActorAvatarTier.XS,
                                                sizeOverride = 28.dp,
                                            )
                                            Text(p.name, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
internal fun GamePackDlcLoadoutHub(
    detail: GamePackEntryDetail,
    loadout: GamePackDlcLoadoutData,
    onOpenEntry: (String) -> Unit,
    onCloseEntry: () -> Unit,
    backLabel: String,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxHeight().padding(horizontal = 16.dp).testTag("dlc-loadout-hub"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            OutlinedButton(onClick = onCloseEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(backLabel)
            }
        }
        item {
            EditorialCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val imgPath = loadout.characterImageAsset ?: detail.summary.imageAsset
                        imgPath?.let { FramedGamePackImage(it, loadout.characterName, size = 84.dp) }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${loadout.characterName} · 邪龙之章配置", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (loadout.className.isNotBlank()) EditorialBadge(text = loadout.className)
                                if (loadout.joinChapter.isNotBlank()) EditorialBadge(text = "本篇 ${loadout.joinChapter}")
                                if (loadout.weaponRanks.isNotBlank()) EditorialBadge(text = loadout.weaponRanks)
                            }
                            loadout.characterEntryId?.let { cid ->
                                OutlinedButton(onClick = { onOpenEntry(cid) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("查看本篇完整档案 →")
                                }
                            }
                        }
                    }
                    if (loadout.personalSkill.isNotBlank() || loadout.classSkill.isNotBlank()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (loadout.personalSkill.isNotBlank()) {
                                Surface(Modifier.weight(1f), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("个人特技", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(loadout.personalSkill, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            if (loadout.classSkill.isNotBlank()) {
                                Surface(Modifier.weight(1f), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("兵种特技", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(loadout.classSkill, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (loadout.stats.isNotEmpty()) {
            item {
                CompactNumericGridCard(
                    title = "《邪龙之章》固定能力面板",
                    items = loadout.stats,
                )
            }
        }
        if (loadout.items.isNotEmpty()) {
            item {
                EditorialCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("初始持有武装与道具（可战前互换）", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            loadout.items.forEach { itName -> EditorialBadge(text = itName) }
                        }
                        if (loadout.detailNote.isNotBlank()) {
                            Text(loadout.detailNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
