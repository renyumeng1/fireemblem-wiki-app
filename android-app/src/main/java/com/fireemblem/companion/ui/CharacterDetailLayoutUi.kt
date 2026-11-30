package com.fireemblem.companion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.fireemblem.companion.content.CharacterDetailLayoutDefaults
import com.fireemblem.companion.content.CharacterDetailLayoutEngine
import com.fireemblem.companion.content.CharacterLayoutOrderConfig
import kotlin.math.abs

internal enum class PreferenceIconKind { GIFT, MEAL }

@Composable
internal fun CharacterLayoutCustomizerDialog(
    gameId: String,
    gameTitle: String,
    currentConfig: CharacterLayoutOrderConfig,
    onSave: (CharacterLayoutOrderConfig) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val defaultTabs = remember(gameId) { CharacterDetailLayoutDefaults.tabsForGame(gameId) }
    val defaultGroups = remember(gameId) { CharacterDetailLayoutDefaults.groupsForGame(gameId) }
    val configSaver = remember {
        Saver<CharacterLayoutOrderConfig, String>(
            save = { CharacterDetailLayoutEngine.encodeJson(it) },
            restore = { CharacterDetailLayoutEngine.decodeJson(it) },
        )
    }
    var workingConfig by rememberSaveable(gameId, currentConfig, stateSaver = configSaver) {
        mutableStateOf(
            CharacterLayoutOrderConfig(
                tabOrder = CharacterDetailLayoutEngine.resolveTabs(
                    defaultTabs.map { it.key to it.label }, currentConfig,
                ).map { it.first },
                sectionOrders = defaultGroups.associate { group ->
                    group.tabKey to CharacterDetailLayoutEngine.resolveSectionKeys(
                        group.tabKey, group.cards.map { it.key }, currentConfig,
                    )
                },
            ),
        )
    }
    var mode by rememberSaveable(gameId) { mutableStateOf("tabs") }
    var activeGroupKey by rememberSaveable(gameId) {
        mutableStateOf(defaultGroups.firstOrNull()?.tabKey ?: "overview")
    }
    val activeGroup = defaultGroups.firstOrNull { it.tabKey == activeGroupKey } ?: defaultGroups.firstOrNull()
    val currentKeys = if (mode == "tabs") workingConfig.tabOrder else workingConfig.sectionOrders[activeGroup?.tabKey.orEmpty()].orEmpty()
    val labels = if (mode == "tabs") defaultTabs.associate { it.key to it.label }
        else activeGroup?.cards?.associate { it.key to it.label }.orEmpty()
    val tagPrefix = if (mode == "tabs") "tab:" else "sec:" + activeGroup?.tabKey.orEmpty() + ":"
    val scrollState = rememberScrollState()
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val applicationDensity = LocalDensity.current

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides applicationDensity) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("character-layout-order-dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .onGloballyPositioned {
                        viewport = Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))
                    }
                    .verticalScroll(scrollState).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("调整角色页顺序", style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.semantics { heading() })
                        Text("$gameTitle · 保存后适用于本游戏所有角色",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭排序设置")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("tabs" to "栏目顺序", "sections" to "内容顺序").forEach { (value, label) ->
                        val active = mode == value
                        Surface(
                            onClick = { mode = value },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics { selected = active }.testTag("layout-mode:$value"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        ) {
                            Box(Modifier.padding(horizontal = 10.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                                Text(label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (mode == "sections") {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        defaultGroups.forEach { group ->
                            val active = activeGroup?.tabKey == group.tabKey
                            Surface(
                                onClick = { activeGroupKey = group.tabKey },
                                modifier = Modifier.heightIn(min = 48.dp).semantics { selected = active }
                                    .testTag("layout-group:" + group.tabKey),
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Box(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(group.tabLabel, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
                Text("拖动调整顺序", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (mode == "tabs") "打开角色时默认显示第一栏；「全部总览」也按此顺序排列。"
                    else "调整「" + activeGroup?.tabLabel.orEmpty() + "」内容的显示顺序。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LayoutDragOrderList(
                    listKey = gameId + ":" + mode + ":" + activeGroup?.tabKey,
                    keys = currentKeys,
                    labels = labels,
                    tagPrefix = tagPrefix,
                    firstIsDefault = mode == "tabs",
                    scrollState = scrollState,
                    viewport = viewport,
                    onReorder = { updated ->
                        workingConfig = if (mode == "tabs") workingConfig.copy(tabOrder = updated)
                        else workingConfig.copy(sectionOrders = workingConfig.sectionOrders +
                            (requireNotNull(activeGroup).tabKey to updated))
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CharacterLayoutDialogActions(
                    onReset = { onReset(); onDismiss() },
                    onDismiss = onDismiss,
                    onSave = { onSave(workingConfig); onDismiss() },
                )
            }
        }
        }
    }
}

@Composable
private fun CharacterLayoutDialogActions(
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 360.dp || fontScale > 1.15f
        @Composable
        fun ResetAction(modifier: Modifier) {
            TextButton(
                onClick = onReset,
                modifier = modifier.heightIn(min = 48.dp).testTag("layout-reset-default"),
            ) {
                Text("恢复默认", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (stacked) ResetAction(Modifier.fillMaxWidth())
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!stacked) ResetAction(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text("取消", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("layout-save"),
                ) {
                    Text("保存排序", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun LayoutDragOrderList(
    listKey: String,
    keys: List<String>,
    labels: Map<String, String>,
    tagPrefix: String,
    firstIsDefault: Boolean,
    scrollState: ScrollState,
    viewport: Rect,
    onReorder: (List<String>) -> Unit,
) {
    val latestKeys = rememberUpdatedState(keys)
    val latestOnReorder = rememberUpdatedState(onReorder)
    val latestViewport = rememberUpdatedState(viewport)
    val rowBounds = remember(listKey) { mutableStateMapOf<String, Rect>() }
    val handleBounds = remember(listKey) { mutableStateMapOf<String, Rect>() }
    var draggingKey by remember(listKey) { mutableStateOf<String?>(null) }
    var pointerY by remember(listKey) { mutableFloatStateOf(0f) }
    var grabOffset by remember(listKey) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val edgeZone = with(density) { 56.dp.toPx() }
    val maxScrollPerFrame = with(density) { 12.dp.toPx() }

    fun moveDraggedItem() {
        val dragged = draggingKey ?: return
        val order = latestKeys.value
        val source = order.indexOf(dragged)
        val bounds = rowBounds[dragged] ?: return
        if (source < 0) return
        val center = pointerY - grabOffset + bounds.height / 2f
        val target = order.filter { it != dragged }.count { other ->
            rowBounds[other]?.center?.y?.let { it < center } == true
        }.coerceIn(0, order.lastIndex)
        if (source != target) {
            val reordered = order.toMutableList()
            reordered.removeAt(source)
            reordered.add(target, dragged)
            latestOnReorder.value(reordered)
        }
    }

    LaunchedEffect(draggingKey) {
        while (draggingKey != null) {
            withFrameNanos { }
            val visible = latestViewport.value
            if (visible.height <= 0f) continue
            val topDistance = pointerY - visible.top
            val bottomDistance = visible.bottom - pointerY
            val delta = when {
                topDistance < edgeZone -> -maxScrollPerFrame * (1f - topDistance / edgeZone).coerceIn(0f, 1f)
                bottomDistance < edgeZone -> maxScrollPerFrame * (1f - bottomDistance / edgeZone).coerceIn(0f, 1f)
                else -> 0f
            }
            if (abs(delta) > 0.1f) scrollState.scrollBy(delta)
            moveDraggedItem()
        }
    }

    Column(Modifier.fillMaxWidth().testTag("layout-drag-list"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.forEachIndexed { index, itemKey ->
            key(listKey, itemKey) {
                val title = labels[itemKey] ?: itemKey
                val active = draggingKey == itemKey
                val bounds = rowBounds[itemKey]
                val translation = if (active && bounds != null) pointerY - grabOffset - bounds.top else 0f
                val move: (Int) -> Boolean = { delta ->
                    val current = latestKeys.value
                    val position = current.indexOf(itemKey)
                    val updated = CharacterDetailLayoutEngine.moveKey(current, position, delta)
                    if (updated != current) latestOnReorder.value(updated)
                    updated != current
                }
                Box(
                    Modifier.fillMaxWidth().zIndex(if (active) 1f else 0f)
                        .onGloballyPositioned {
                            rowBounds[itemKey] = Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))
                        },
                ) {
                    if (active) {
                        Box(Modifier.matchParentSize().border(2.dp, MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(12.dp)))
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth().graphicsLayer { translationY = translation }
                            .testTag("layout-row:" + tagPrefix + itemKey)
                            .semantics {
                                contentDescription = title
                                stateDescription = "第 " + (index + 1) + " 项，共 " + keys.size + " 项"
                                selected = active
                                customActions = buildList {
                                    if (index > 0) {
                                        add(CustomAccessibilityAction("上移") { move(-1) })
                                        add(CustomAccessibilityAction("移到第一位") {
                                            val current = latestKeys.value
                                            latestOnReorder.value(CharacterDetailLayoutEngine.moveKeyToTop(current, current.indexOf(itemKey)))
                                            true
                                        })
                                    }
                                    if (index < keys.lastIndex) add(CustomAccessibilityAction("下移") { move(1) })
                                }
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(if (active) 2.dp else 1.dp,
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text((index + 1).toString(), Modifier.width(24.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                if (firstIsDefault && index == 0) {
                                    Text("默认打开页", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Box(
                                Modifier.size(48.dp).testTag("layout-drag:" + tagPrefix + itemKey)
                                    .semantics { contentDescription = "拖动" + title + "调整顺序" }
                                    .onGloballyPositioned {
                                        handleBounds[itemKey] = Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))
                                    }
                                    .pointerInput(listKey, itemKey) {
                                        detectDragGestures(
                                            onDragStart = { offset ->
                                                val row = rowBounds[itemKey]
                                                val handle = handleBounds[itemKey]
                                                if (row != null && handle != null) {
                                                    pointerY = handle.top + offset.y
                                                    grabOffset = pointerY - row.top
                                                    draggingKey = itemKey
                                                }
                                            },
                                            onDragEnd = { draggingKey = null },
                                            onDragCancel = { draggingKey = null },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                if (draggingKey == itemKey) {
                                                    pointerY += amount.y
                                                    moveDraggedItem()
                                                }
                                            },
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.DragHandle, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
