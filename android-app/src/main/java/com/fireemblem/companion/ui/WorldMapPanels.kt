package com.fireemblem.companion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fireemblem.companion.maps.CarriageUseMode
import com.fireemblem.companion.maps.MapAccessResult
import com.fireemblem.companion.maps.MapChapter
import com.fireemblem.companion.maps.MapCollectionStop
import com.fireemblem.companion.maps.MapFacets
import com.fireemblem.companion.maps.MapIconSet
import com.fireemblem.companion.maps.MapMaterialSummary
import com.fireemblem.companion.maps.MapPlannedItinerary
import com.fireemblem.companion.maps.MapPoint
import com.fireemblem.companion.maps.MapPointBookmark
import com.fireemblem.companion.maps.MapPointRichSummary
import com.fireemblem.companion.maps.MapPointType
import com.fireemblem.companion.maps.MapRouteLeg
import com.fireemblem.companion.maps.SavedMapRouteRecord
import kotlin.math.roundToInt

enum class MapPlannerMode(val label: String) {
    POINT_TO_POINT("A→B 路径"),
    COLLECTION("素材采集路线"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapFilterSection(
    types: List<MapPointType>,
    selectedType: String?,
    selectedFacet: String?,
    pinnedMaterial: MapMaterialSummary?,
    pinnedSourceCount: Int,
    icons: MapIconSet?,
    onSelectType: (String?) -> Unit,
    onSelectFacet: (String?) -> Unit,
    onCyclePinnedSource: () -> Unit,
    onAddPinnedToCollection: () -> Unit,
    onClearPin: () -> Unit,
    onOpenMaterialPicker: () -> Unit,
    onOpenCityMinimap: () -> Unit,
) {
    var typesExpanded by remember { mutableStateOf(false) }
    var facetsExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Active Material PIN banner (compact height so planner stays visible on narrow windows)
        if (pinnedMaterial != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WikiAssetThumbnail(pinnedMaterial.wikiImageAsset, pinnedMaterial.title, Modifier.size(22.dp))
                    Text(
                        "正在定位素材：${pinnedMaterial.title}（${pinnedSourceCount}处）",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (pinnedSourceCount > 0) {
                        TextButton(modifier = Modifier.heightIn(min = 48.dp), onClick = onCyclePinnedSource) {
                            Text("下一处")
                        }
                    }
                    TextButton(modifier = Modifier.heightIn(min = 48.dp), onClick = onAddPinnedToCollection) {
                        Text("加入采集路线")
                    }
                    IconButton(
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        onClick = onClearPin,
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "取消定位素材")
                    }
                }
            }
        }

        // Game Location Types ("全部地点" + expandable 18 real game icon chips + 21-facet + material pin)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(
                selected = selectedType == null && selectedFacet == null && pinnedMaterial == null,
                onClick = { onSelectType(null); onSelectFacet(null) },
                label = { Text("全部地点") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            OutlinedButton(
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = { typesExpanded = !typesExpanded },
            ) {
                val activeTitle = types.firstOrNull { it.id == selectedType }?.title
                Icon(if (typesExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
                Text(if (activeTitle != null) "类别:$activeTitle" else "18类筛选")
            }
            OutlinedButton(
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = { facetsExpanded = !facetsExpanded },
            ) {
                Text(if (facetsExpanded) "收起专项" else "专项筛选")
            }
            OutlinedButton(
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = onOpenMaterialPicker,
            ) {
                Icon(Icons.Outlined.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("找素材")
            }
            OutlinedButton(
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = onOpenCityMinimap,
            ) {
                Icon(Icons.Outlined.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("王都内图")
            }
        }

        if (typesExpanded) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                types.forEach { t ->
                    val active = selectedType == t.id
                    FilterChip(
                        selected = active,
                        onClick = { onSelectType(if (active) null else t.id) },
                        leadingIcon = icons?.colorImages?.get(t.id)?.let { bmp ->
                            { Image(bmp, contentDescription = null, modifier = Modifier.size(18.dp), contentScale = ContentScale.Fit) }
                        },
                        label = { Text(t.title) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        if (facetsExpanded) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MapFacets.GROUPS.forEach { grp ->
                        val items = MapFacets.ALL.filter { it.group == grp }
                        Text(grp, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items.forEach { f ->
                                val active = selectedFacet == f.id
                                FilterChip(
                                    selected = active,
                                    onClick = { onSelectFacet(if (active) null else f.id) },
                                    label = { Text(f.label, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapMarkerAndAccessBar(
    chapter: MapChapter,
    fameLevel: Int?,
    strictMode: Boolean,
    showUnlinkedRoads: Boolean,
    dimExplored: Boolean,
    hideExplored: Boolean,
    visitedCount: Int,
    totalCount: Int,
    visibleUnvisitedCount: Int,
    onSelectFame: (Int?) -> Unit,
    onToggleStrictMode: (Boolean) -> Unit,
    onToggleUnlinkedRoads: (Boolean) -> Unit,
    onToggleDimExplored: (Boolean) -> Unit,
    onToggleHideExplored: (Boolean) -> Unit,
    onBatchMarkVisibleVisited: () -> Unit,
    onResetChapterVisited: () -> Unit,
    onExportImage: () -> Unit,
) {
    var toolsExpanded by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = { toolsExpanded = !toolsExpanded },
            ) {
                Text(if (toolsExpanded) "收起名声与标注" else "名声筛选 · 标注($visitedCount/$totalCount)")
            }
            OutlinedButton(
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = onExportImage,
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("导出图")
            }
        }

        if (toolsExpanded) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (chapter.id != "salvation") {
                        Text(
                            "名声等级上限（用于关隘/道路限制）：${fameLevel?.let { "${it}级" } ?: "不限（全部通行）"}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = fameLevel == null,
                                onClick = { onSelectFame(null) },
                                label = { Text("不限") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                            (1..6).forEach { lvl ->
                                FilterChip(
                                    selected = fameLevel == lvl,
                                    onClick = { onSelectFame(lvl) },
                                    label = { Text("${lvl}级") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    } else {
                        Text("救世篇不使用剧情名声等级封锁。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("严格按任务/通行标志锁定路网", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = strictMode, onCheckedChange = onToggleStrictMode)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("显示未连通路段参考线（虚线）", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = showUnlinkedRoads, onCheckedChange = onToggleUnlinkedRoads)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("淡化已探索图标", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = dimExplored, onCheckedChange = onToggleDimExplored)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("仅看未探索点位", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = hideExplored, onCheckedChange = onToggleHideExplored)
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (visibleUnvisitedCount > 0) {
                            OutlinedButton(modifier = Modifier.heightIn(min = 48.dp), onClick = onBatchMarkVisibleVisited) {
                                Text("标记当前可见($visibleUnvisitedCount)为已探索")
                            }
                        }
                        if (visitedCount > 0) {
                            OutlinedButton(modifier = Modifier.heightIn(min = 48.dp), onClick = { confirmReset = true }) {
                                Text("重置本章已探索")
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("确认重置本章探索记录？") },
            text = { Text("将清除「${chapter.title}」的 $visitedCount 处已探索标记（可通过新建修订恢复，不会影响其他篇章）。") },
            confirmButton = {
                Button(onClick = { confirmReset = false; onResetChapterVisited() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("确认重置")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("取消")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapUnifiedRoutePlannerCard(
    chapter: MapChapter,
    points: List<MapPointRichSummary>,
    accessResult: MapAccessResult?,
    plannerMode: MapPlannerMode,
    carriageMode: CarriageUseMode,
    goldBudget: Int?,
    countCarriageCycleTurn: Boolean,
    startPoint: MapPoint?,
    endPoint: MapPoint?,
    collectionTargets: List<MapMaterialSummary>,
    allMaterials: List<MapMaterialSummary>,
    itinerary: MapPlannedItinerary?,
    routeError: String?,
    savedRoutes: List<SavedMapRouteRecord>,
    onChangeMode: (MapPlannerMode) -> Unit,
    onChangeCarriageMode: (CarriageUseMode) -> Unit,
    onChangeGoldBudget: (Int?) -> Unit,
    onToggleCarriageCycleTurn: (Boolean) -> Unit,
    onSelectStart: (MapPoint) -> Unit,
    onSelectEnd: (MapPoint) -> Unit,
    onSwapEndpoints: () -> Unit,
    onClearRoute: () -> Unit,
    onSaveRoute: () -> Unit,
    onToggleCollectionMaterial: (MapMaterialSummary) -> Unit,
    onClearCollectionMaterials: () -> Unit,
    onOpenMaterialPicker: () -> Unit,
    onJumpToStop: (MapCollectionStop) -> Unit,
    onLoadSavedRoute: (SavedMapRouteRecord) -> Unit,
    onDeleteSavedRoute: (SavedMapRouteRecord) -> Unit,
) {
    var pickingEndpoint by remember { mutableStateOf<String?>(null) }
    var savedExpanded by remember { mutableStateOf(false) }
    val presetBudgets = remember { listOf<Int?>(null, 300, 500, 800, 1200) }
    var customBudgetExpanded by remember(goldBudget) {
        mutableStateOf(goldBudget != null && goldBudget !in presetBudgets)
    }
    var customBudgetInput by remember(goldBudget) {
        mutableStateOf(goldBudget?.toString().orEmpty())
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("路线规划", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                if (itinerary != null && itinerary.stops.isNotEmpty()) {
                    Text("路线已计算", style = MaterialTheme.typography.labelLarge, color = Color(0xFF15803D), fontWeight = FontWeight.SemiBold)
                }
            }

            // Mode toggle
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MapPlannerMode.entries.forEach { mode ->
                    FilterChip(
                        selected = plannerMode == mode,
                        onClick = { onChangeMode(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            // Express carriage strategy & gold budget
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "共乘马车速行与金币预算：",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CarriageUseMode.entries.forEach { mode ->
                        FilterChip(
                            selected = carriageMode == mode,
                            onClick = { onChangeCarriageMode(mode) },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                if (carriageMode != CarriageUseMode.WALK_ONLY) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        presetBudgets.forEach { preset ->
                            val isSelected = !customBudgetExpanded && goldBudget == preset
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    customBudgetExpanded = false
                                    onChangeGoldBudget(preset)
                                },
                                label = { Text(preset?.let { "${it}G" } ?: "不限金币", style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                        FilterChip(
                            selected = customBudgetExpanded,
                            onClick = { customBudgetExpanded = !customBudgetExpanded },
                            label = {
                                Text(
                                    if (customBudgetExpanded && goldBudget != null) "自定 ${goldBudget}G" else "自定预算",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                    if (customBudgetExpanded) {
                        OutlinedTextField(
                            value = customBudgetInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(6)
                                customBudgetInput = digits
                                onChangeGoldBudget(digits.toIntOrNull())
                            },
                            label = { Text("可用金币上限 G（留空则不限）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = !countCarriageCycleTurn,
                            onClick = { onToggleCarriageCycleTurn(false) },
                            label = { Text("马车速行 0回合", style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = countCarriageCycleTurn,
                            onClick = { onToggleCarriageCycleTurn(true) },
                            label = { Text("乘车每趟 +1回合", style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            if (plannerMode == MapPlannerMode.POINT_TO_POINT) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        onClick = { pickingEndpoint = "start" },
                    ) {
                        Text(startPoint?.title ?: "选择起点", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        onClick = { pickingEndpoint = "end" },
                    ) {
                        Text(endPoint?.title ?: "选择终点", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                // Collection mode: select start + target materials
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    onClick = { pickingEndpoint = "start" },
                ) {
                    Text("采集出发点：${startPoint?.title ?: "${chapter.title}默认起点"}")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "目标素材（已选 ${collectionTargets.size} 项，总 ${allMaterials.size} 项）：",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(modifier = Modifier.heightIn(min = 48.dp), onClick = onOpenMaterialPicker) {
                        Text("选择素材")
                    }
                }
                if (collectionTargets.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        collectionTargets.forEach { mat ->
                            FilterChip(
                                selected = true,
                                onClick = { onToggleCollectionMaterial(mat) },
                                label = { Text("${mat.title} ×") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                } else {
                    Text(
                        "可从复兴委托缺口一键导入，或在Wiki图鉴/上方“找素材”添加想采集的材料，将自动规划最短巡回顺序（含2-opt优化与车站换乘）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (routeError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(routeError, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(10.dp))
                }
            }

            if (itinerary != null && itinerary.stops.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val fareText = if (itinerary.totalFare > 0) " · 马车 ${itinerary.carriageRideCount}趟 ${itinerary.totalFare}G" else ""
                        Text(
                            "共 ${itinerary.stops.size} 站 · ${itinerary.totalCells} 格 · ${itinerary.totalTurns} 回合（${itinerary.totalHours.roundToInt()}小时）$fareText",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (itinerary.carriageRideCount > 0) {
                            val savedTurns = itinerary.walkOnlyTurns?.let { it - itinerary.totalTurns }?.takeIf { it > 0 }
                            val savingsText = if (savedTurns != null) {
                                "已乘马车速行 ${itinerary.carriageRideCount} 趟（${itinerary.totalFare}G），较纯步行省 $savedTurns 回合（步行需 ${itinerary.walkOnlyTurns} 回合）"
                            } else {
                                "已包含马车速行 ${itinerary.carriageRideCount} 趟（车费 ${itinerary.totalFare}G）"
                            }
                            Surface(
                                color = Color(0xFF0F766E).copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = savingsText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF0F766E),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                                )
                            }
                        }
                        val unlimTurns = itinerary.unlimitedCarriageTurns
                        val unlimFare = itinerary.unlimitedCarriageFare
                        if (unlimTurns != null && unlimTurns < itinerary.totalTurns && unlimFare != null) {
                            val extraSavings = itinerary.totalTurns - unlimTurns
                            Surface(
                                color = Color(0xFFB45309).copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = "当前预算内已最优；若预算备足 ${unlimFare}G 可坐马车降至 ${unlimTurns} 回合（再省 $extraSavings 回合）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF92400E),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                                )
                            }
                        }
                        if (itinerary.missingMaterials.isNotEmpty()) {
                            val budgetPrefix = if (goldBudget != null) "受限于通路或 ${goldBudget}G 预算" else "本章未达/受阻"
                            Text(
                                "${budgetPrefix}素材：${itinerary.missingMaterials.joinToString("、")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        HorizontalDivider()
                        itinerary.stops.forEach { stop ->
                            val carriageLegs = stop.legs.filter { it.mode == MapRouteLeg.Mode.STATION }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJumpToStop(stop) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF9A3412),
                                ) {
                                    Text(
                                        "${stop.order}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(stop.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    if (stop.coveredMaterials.isNotEmpty()) {
                                        Text(
                                            "采集：${stop.coveredMaterials.joinToString("、")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    carriageLegs.forEach { leg ->
                                        val note = leg.advisoryNote?.let { " · $it" }.orEmpty()
                                        Text(
                                            "乘马车：${leg.fromTitle ?: "驿站"} → ${leg.toTitle ?: "驿站"}（${leg.fare}G$note）",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF0F766E),
                                        )
                                    }
                                }
                                Text(
                                    buildString {
                                        append("${stop.cells}格/${stop.turns}回合")
                                        if (stop.fare > 0) append("·${stop.fare}G")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Action row
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (itinerary != null && itinerary.stops.isNotEmpty()) {
                    Button(modifier = Modifier.heightIn(min = 48.dp), onClick = onSaveRoute) {
                        Text("保存路线")
                    }
                }
                if (plannerMode == MapPlannerMode.POINT_TO_POINT && startPoint != null && endPoint != null) {
                    OutlinedButton(modifier = Modifier.heightIn(min = 48.dp), onClick = onSwapEndpoints) {
                        Text("对调起终点")
                    }
                }
                if (startPoint != null || endPoint != null || collectionTargets.isNotEmpty()) {
                    OutlinedButton(
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = {
                            onClearRoute()
                            onClearCollectionMaterials()
                        },
                    ) {
                        Text("清除起终点")
                    }
                }
            }

            if (savedRoutes.isNotEmpty()) {
                TextButton(
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { savedExpanded = !savedExpanded },
                ) {
                    Text("${if (savedExpanded) "收起" else "查看"}已保存路线（${savedRoutes.size}）")
                }
                if (savedExpanded) {
                    savedRoutes.forEach { saved ->
                        Card(
                            onClick = { onLoadSavedRoute(saved) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(saved.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    if (saved.summary.isNotBlank()) {
                                        Text(saved.summary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                IconButton(
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    onClick = { onDeleteSavedRoute(saved) },
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除已保存路线")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pickingEndpoint?.let { role ->
        MapEndpointPickerDialog(
            title = if (role == "start") "选择起点" else "选择终点",
            points = points,
            blockedPins = accessResult?.blockedPins.orEmpty(),
            onSelect = { selectedPt ->
                if (role == "start") onSelectStart(selectedPt) else onSelectEnd(selectedPt)
                pickingEndpoint = null
            },
            onDismiss = { pickingEndpoint = null },
        )
    }
}

@Composable
private fun MapEndpointPickerDialog(
    title: String,
    points: List<MapPointRichSummary>,
    blockedPins: Set<String>,
    onSelect: (MapPoint) -> Unit,
    onDismiss: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(points, search) {
        val q = search.trim()
        points.filter { item ->
            item.point.node != null && (q.isEmpty() || item.point.title.contains(q, ignoreCase = true) || item.point.typeTitle.contains(q, ignoreCase = true))
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 520.dp).heightIn(max = 600.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("搜索可通行地点") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false).heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.point.id }) { item ->
                        val isBlocked = item.point.id in blockedPins
                        Card(
                            onClick = { onSelect(item.point) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isBlocked) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(item.point.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(
                                    if (isBlocked) "${item.point.typeTitle} · 受限" else item.point.typeTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("关闭") }
                }
            }
        }
    }
}

@Composable
fun MapMaterialPickerDialog(
    materials: List<MapMaterialSummary>,
    chapterPinIds: Set<String>,
    selectedCollectionIds: Set<String>,
    onPinMaterial: (MapMaterialSummary) -> Unit,
    onToggleCollectionMaterial: (MapMaterialSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var onlyInChapter by remember { mutableStateOf(true) }
    val filtered = remember(materials, query, onlyInChapter, chapterPinIds) {
        val q = query.trim()
        materials.filter { mat ->
            val inCh = mat.pinIds.any { it in chapterPinIds }
            (!onlyInChapter || inCh) &&
                (q.isBlank() || mat.title.contains(q, ignoreCase = true) || mat.category.contains(q, ignoreCase = true))
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 580.dp).heightIn(max = 680.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("素材定位与采集清单", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭素材选择器")
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("搜索素材名称或分类（如 锻造石 / 食材）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("只显示当前篇章可采集", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = onlyInChapter, onCheckedChange = { onlyInChapter = it })
                }
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false).heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = MapMaterialSummary::id) { mat ->
                        val chCount = mat.pinIds.count { it in chapterPinIds }
                        val inList = mat.id in selectedCollectionIds
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Checkbox(checked = inList, onCheckedChange = { onToggleCollectionMaterial(mat) })
                                WikiAssetThumbnail(mat.wikiImageAsset, mat.title, Modifier.size(30.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mat.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${mat.category} · 本章 $chCount 处采集", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                OutlinedButton(
                                    enabled = chCount > 0,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    onClick = { onPinMaterial(mat); onDismiss() },
                                ) {
                                    Text("图上定位")
                                }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("完成") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapPointRichCard(
    summary: MapPointRichSummary,
    icons: MapIconSet?,
    isVisited: Boolean,
    isBlocked: Boolean,
    isAttention: Boolean,
    bookmark: MapPointBookmark?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val point = summary.point
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isVisited) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val bmp = if (isBlocked) icons?.mutedImages?.get(point.type) ?: icons?.colorImages?.get(point.type)
                else icons?.colorImages?.get(point.type)
                if (bmp != null) {
                    Image(bmp, contentDescription = point.typeTitle, modifier = Modifier.size(30.dp), contentScale = ContentScale.Fit)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(point.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (bookmark?.starred == true) {
                            Icon(Icons.Filled.Star, contentDescription = "已星标", tint = Color(0xFFD97706), modifier = Modifier.size(16.dp))
                        }
                        if (isVisited) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = "已探索", tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                        }
                        if (isBlocked) {
                            Icon(Icons.Outlined.Lock, contentDescription = "通行受限", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        buildString {
                            append(point.typeTitle)
                            if (summary.fameNeed != null) append(" · 需名声${summary.fameNeed}")
                            if (isAttention && !isBlocked) append(" · 需核对条件")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (summary.stationCount > 0) {
                    Icon(Icons.Outlined.Train, contentDescription = "车站换乘", tint = Color(0xFF1D6F72), modifier = Modifier.size(18.dp))
                }
            }

            if (summary.primaryMaterials.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    summary.primaryMaterials.take(4).forEachIndexed { idx, matTitle ->
                        val iconAsset = summary.primaryMaterialIcons.getOrNull(idx)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (!iconAsset.isNullOrBlank()) {
                                    WikiAssetThumbnail(iconAsset, matTitle, Modifier.size(16.dp))
                                }
                                Text(matTitle, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (summary.primaryMaterials.size > 4) {
                        Text("+${summary.primaryMaterials.size - 4} 项素材", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                val ecologyTags = buildList {
                    if (summary.stationCount > 0) add("车站班次 ${summary.stationCount}条")
                    if (summary.dungeonCount > 0) add("迷宫掉落 ${summary.dungeonCount}项")
                    if (summary.explorationCount > 0) add("探索候选 ${summary.explorationCount}项")
                    if (summary.recruitmentCount > 0) add("军团招募 ${summary.recruitmentCount}档")
                    if (summary.questCount > 0) add("关联任务 ${summary.questCount}项")
                    if (summary.hasCityMap) add("含王都内图")
                }
                if (ecologyTags.isNotEmpty()) {
                    Text(
                        ecologyTags.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
