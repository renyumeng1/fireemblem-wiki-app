package com.fireemblem.companion.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fireemblem.companion.maps.MapAccessResult
import com.fireemblem.companion.maps.MapIconAssets
import com.fireemblem.companion.maps.MapIconSet
import com.fireemblem.companion.maps.MapMaterialSummary
import com.fireemblem.companion.maps.MapPoint
import com.fireemblem.companion.maps.MapPointBookmark
import com.fireemblem.companion.maps.MapPointDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldMapPointDialog(
    detail: MapPointDetail,
    icons: MapIconSet?,
    accessResult: MapAccessResult?,
    isVisited: Boolean,
    progressBusy: Boolean,
    bookmark: MapPointBookmark?,
    confirmedStations: Set<String>,
    passageConfirmed: Boolean,
    pinnedMaterialId: String?,
    onToggleVisited: () -> Unit,
    onTogglePassageConfirm: (Boolean) -> Unit,
    onToggleStationConfirm: (String, Boolean) -> Unit,
    onSaveBookmark: (starred: Boolean, note: String) -> Unit,
    onSetAsStart: (MapPoint) -> Unit,
    onSetAsEnd: (MapPoint) -> Unit,
    onPinMaterial: (MapMaterialSummary) -> Unit,
    onAddMaterialToCollection: (MapMaterialSummary) -> Unit,
    onJumpToPointId: (String) -> Unit,
    onOpenCityMinimap: () -> Unit,
    onOpenWikiEntry: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val summary = detail.summary
    val point = summary.point
    val reasons = accessResult?.reasonsByPinId?.get(point.id).orEmpty()
    val isBlocked = point.id in accessResult?.blockedPins.orEmpty()
    val isAttention = point.id in accessResult?.attentionPins.orEmpty()
    val rule = detail.rule
    val hasManualGate = rule != null && (rule.kaiForbidden || !rule.kaiQuest.isNullOrBlank() || rule.flags.isNotEmpty() || rule.gateFlags.isNotEmpty() || !rule.forceFlag.isNullOrBlank() || rule.forbidden)

    var noteText by remember(point.id, bookmark?.note) { mutableStateOf(bookmark?.note.orEmpty()) }
    var starred by remember(point.id, bookmark?.starred) { mutableStateOf(bookmark?.starred == true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 640.dp)
                .heightIn(max = 740.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val iconImg = icons?.colorImages?.get(point.type)
                    if (iconImg != null) {
                        Image(
                            bitmap = iconImg,
                            contentDescription = point.typeTitle,
                            modifier = Modifier.size(38.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(point.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            buildString {
                                append(point.typeTitle)
                                if (point.nativeName.isNotBlank() && point.nativeName != point.title) append(" · ${point.nativeName}")
                                if (summary.fameNeed != null) append(" · 需名声 ${summary.fameNeed} 级")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        onClick = {
                            starred = !starred
                            onSaveBookmark(starred, noteText)
                        },
                    ) {
                        Icon(
                            imageVector = if (starred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (starred) "取消星标地点" else "星标地点",
                            tint = if (starred) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        onClick = onDismiss,
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭")
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Description (preserved exact test text)
                    Text(
                        point.description.ifBlank { "暂无已核实的地点说明。" },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (summary.supplementDescription.isNotBlank() && summary.supplementDescription != point.description) {
                        Text(
                            summary.supplementDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Progress & Navigation actions
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (isVisited) "探索进度：已探索" else "探索进度：未标记",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isVisited) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    enabled = !progressBusy,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    onClick = onToggleVisited,
                                ) {
                                    Text(if (isVisited) "取消探索标记" else "标记已探索")
                                }
                                if (point.node != null) {
                                    OutlinedButton(
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        onClick = { onSetAsStart(point); onDismiss() },
                                    ) {
                                        Text("设为起点")
                                    }
                                    OutlinedButton(
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        onClick = { onSetAsEnd(point); onDismiss() },
                                    ) {
                                        Text("设为终点")
                                    }
                                }
                                if (summary.hasCityMap) {
                                    OutlinedButton(
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        onClick = onOpenCityMinimap,
                                    ) {
                                        Text("打开王都内图")
                                    }
                                }
                            }
                        }
                    }

                    // Access & Lock Diagnostics
                    if (reasons.isNotEmpty() || hasManualGate || rule?.unlocks?.isNotEmpty() == true) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = when {
                                    isBlocked -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                                    isAttention -> Color(0xFFFEF3C7).copy(alpha = 0.55f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                },
                            ),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("通行条件与解锁线索", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                reasons.forEach { reason ->
                                    Text("• $reason", style = MaterialTheme.typography.bodySmall)
                                }
                                if (hasManualGate) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable { onTogglePassageConfirm(!passageConfirmed) },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text("我已在游戏中确认此处开通", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                        Switch(checked = passageConfirmed, onCheckedChange = onTogglePassageConfirm)
                                    }
                                }
                                if (rule?.gateFlagGroups?.isNotEmpty() == true) {
                                    rule.gateFlagGroups.forEachIndexed { idx, grp ->
                                        Text(
                                            "条件组 ${idx + 1}：${grp.joinToString("；")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (rule?.unlocks?.isNotEmpty() == true) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        rule.unlocks.forEach { unlock ->
                                            val targetId = unlock.linkedPointId
                                            if (targetId != null) {
                                                OutlinedButton(
                                                    modifier = Modifier.heightIn(min = 48.dp),
                                                    onClick = { onJumpToPointId(targetId) },
                                                ) {
                                                    Text("${unlock.kind}：${unlock.displayName} →", style = MaterialTheme.typography.labelSmall)
                                                }
                                            } else {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.surface,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                ) {
                                                    Text(
                                                        "${unlock.kind}：${unlock.displayName}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Gatherable Materials (from map mats + point_materials)
                    if (detail.materials.isNotEmpty()) {
                        SectionHeader("可采集素材（${detail.materials.size}）")
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            detail.materials.forEach { mat ->
                                val isPinned = mat.id == pinnedMaterialId
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isPinned) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        WikiAssetThumbnail(mat.wikiImageAsset, mat.title, Modifier.size(32.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(mat.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                listOf(mat.category, mat.effect).filter { it.isNotBlank() }.joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(
                                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                            onClick = { onPinMaterial(mat) },
                                        ) {
                                            Icon(
                                                Icons.Outlined.PushPin,
                                                contentDescription = "在地图高亮${mat.title}",
                                                tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        TextButton(
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            onClick = { onAddMaterialToCollection(mat) },
                                        ) {
                                            Text("+采集")
                                        }
                                        mat.wikiEntryId?.let { wid ->
                                            IconButton(
                                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                                onClick = { onOpenWikiEntry(wid) },
                                            ) {
                                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "查看${mat.title}图鉴")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Exploration Candidate Pools
                    if (detail.explorationItems.isNotEmpty()) {
                        SectionHeader("探索掉落候选池（${detail.explorationItems.size}）")
                        val grouped = detail.explorationItems.groupBy { it.groupId }
                        grouped.entries.forEachIndexed { idx, (_, entries) ->
                            val totalWeight = entries.sumOf { it.weight }.coerceAtLeast(1)
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("探索组 ${idx + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    entries.forEach { entry ->
                                        val pct = (entry.weight * 100f / totalWeight).let { String.format("%.0f%%", it) }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            WikiAssetThumbnail(entry.wikiImageAsset, entry.itemName, Modifier.size(24.dp))
                                            Text(entry.itemName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                            if (entry.isRare) SmallTag("稀有", Color(0xFFD97706))
                                            if (entry.isFirst) SmallTag("首次", Color(0xFF1D6F72))
                                            if (entry.conditions.isNotEmpty()) SmallTag("条件", Color(0xFF6D28D9))
                                            Text(pct, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            entry.wikiEntryId?.let { wid ->
                                                IconButton(
                                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                                    onClick = { onOpenWikiEntry(wid) },
                                                ) {
                                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "查看${entry.itemName}图鉴", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dungeon Loot Pools & Chests
                    if (detail.dungeonItems.isNotEmpty() || detail.chests.isNotEmpty() || summary.chestItems.isNotEmpty()) {
                        SectionHeader("迷宫掉落与宝箱")
                        if (summary.chestItems.isNotEmpty() || detail.chests.isNotEmpty()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("固定宝箱", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    if (summary.chestItems.isNotEmpty()) {
                                        Text(summary.chestItems.joinToString("、"), style = MaterialTheme.typography.bodySmall)
                                    }
                                    detail.chests.forEach { ch ->
                                        Text("• ${ch.items.joinToString("、")}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (summary.chestNote.isNotBlank()) {
                                        Text(summary.chestNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        detail.dungeonItems.groupBy { it.poolIndex }.forEach { (poolIdx, items) ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("迷宫采集池 ${poolIdx + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    items.forEach { item ->
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            WikiAssetThumbnail(item.wikiImageAsset, item.itemName, Modifier.size(22.dp))
                                            Text("${item.itemName} ×${item.count}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                            Text("权重 ${item.weight}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            item.wikiEntryId?.let { wid ->
                                                IconButton(
                                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                                    onClick = { onOpenWikiEntry(wid) },
                                                ) {
                                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "查看${item.itemName}", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Facilities: Shops / Restoration / Animals
                    if (detail.facilities.isNotEmpty()) {
                        SectionHeader("设施、商店与复兴委托")
                        detail.facilities.forEach { fac ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(fac.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    fac.rows.forEach { r ->
                                        Text(
                                            "${r.label}：${r.values.joinToString(" ") { it.text }}",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    if (fac.note.isNotBlank()) {
                                        Text(fac.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    // Recruitment
                    if (detail.recruitment.isNotEmpty()) {
                        SectionHeader("军团/骑士团招募")
                        detail.recruitment.groupBy { it.stage }.forEach { (stage, recs) ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("第 $stage 档招募", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    recs.forEach { rec ->
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                "${rec.legionName} (${rec.grade})${if (rec.suppressedBy.isNotEmpty()) " · 克制：${rec.suppressedBy.joinToString("/")}" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f),
                                            )
                                            rec.wikiEntryId?.let { wid ->
                                                IconButton(
                                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                                    onClick = { onOpenWikiEntry(wid) },
                                                ) {
                                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "查看${rec.legionName}图鉴", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Quests & Story & Forces
                    if (detail.quests.isNotEmpty() || point.quests.isNotBlank() || detail.storyOpenings.isNotEmpty() || detail.forces.isNotEmpty()) {
                        SectionHeader("关联任务、剧情与势力")
                        if (point.quests.isNotBlank() && detail.quests.isEmpty()) {
                            Text(point.quests, style = MaterialTheme.typography.bodySmall)
                        }
                        detail.quests.forEach { q ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(q.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        if (q.goal.isNotBlank()) Text("目标：${q.goal}", style = MaterialTheme.typography.bodySmall)
                                        if (q.rewards.isNotEmpty() || q.gold > 0) {
                                            Text(
                                                "奖励：${(q.rewards + if (q.gold > 0) listOf("${q.gold} G") else emptyList()).joinToString(" · ")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    q.wikiEntryId?.let { wid ->
                                        IconButton(
                                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                            onClick = { onOpenWikiEntry(wid) },
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "查看任务详情")
                                        }
                                    }
                                }
                            }
                        }
                        detail.storyOpenings.forEach { ev ->
                            Text(
                                "• 剧情开启（${ev.timeline}）：${ev.names.joinToString("、")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        detail.forces.forEach { f ->
                            Text(
                                "• 动态势力：${f.name}（${f.scope}）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Stations
                    if (detail.stations.isNotEmpty()) {
                        SectionHeader("共乘马车 / 车站班次（${detail.stations.size}）")
                        detail.stations.forEach { st ->
                            val isConfirmed = st.id in confirmedStations
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "${st.fromTitle ?: st.fromPlace} → ${st.toTitle ?: st.toPlace}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text("${st.fare} G", style = MaterialTheme.typography.labelLarge, color = Color(0xFF1D6F72))
                                    }
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = isConfirmed, onCheckedChange = { onToggleStationConfirm(st.id, it) })
                                            Text("已确认本篇可用（严格模式）", style = MaterialTheme.typography.bodySmall)
                                        }
                                        val destId = if (st.fromPointId == point.id) st.toPointId else st.fromPointId
                                        if (destId != null) {
                                            TextButton(
                                                modifier = Modifier.heightIn(min = 48.dp),
                                                onClick = { onJumpToPointId(destId) },
                                            ) {
                                                Text("查看目的地 →")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Personal Note / Bookmark
                    HorizontalDivider()
                    Text("个人地图备注（随账号存档同步）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            label = { Text("地点笔记（如刷材料/商店备忘）") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                        OutlinedButton(
                            modifier = Modifier.heightIn(min = 48.dp),
                            onClick = { onSaveBookmark(starred, noteText) },
                        ) {
                            Text("保存备注")
                        }
                    }

                    Text(
                        "资料来源：fireemblem.top",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("关闭")
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SmallTag(label: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun WikiAssetThumbnail(assetPath: String?, contentDescription: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(initialValue = null, assetPath) {
        value = if (assetPath.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            MapIconAssets.loadAssetBitmap(context, assetPath)
        }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp!!.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Fit,
        )
    } else {
        Spacer(modifier = modifier)
    }
}
