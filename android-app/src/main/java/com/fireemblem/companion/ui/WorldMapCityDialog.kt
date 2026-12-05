package com.fireemblem.companion.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fireemblem.companion.maps.MapCityData
import com.fireemblem.companion.maps.MapCityPoint
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WorldMapCityDialog(
    cityData: MapCityData,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cityBitmap by produceState<ImageBitmap?>(initialValue = null, cityData.imageAsset) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("world-map/${cityData.imageAsset.trimStart('/')}").use(BitmapFactory::decodeStream)?.asImageBitmap()
            }.getOrNull()
        }
    }

    var selectedPoint by remember { mutableStateOf(cityData.points.firstOrNull()) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 680.dp)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("加尔古·玛库 / 王都内图", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "共 ${cityData.points.size} 个快速传送锚点 · 拖动缩放点击地点",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row {
                        IconButton(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            onClick = { zoom = 1f; pan = Offset.Zero },
                        ) {
                            Icon(Icons.Outlined.CenterFocusStrong, contentDescription = "重置内图缩放")
                        }
                        IconButton(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            onClick = onDismiss,
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "关闭王都内图")
                        }
                    }
                }

                val vw = viewport.width.toFloat().coerceAtLeast(1f)
                val vh = viewport.height.toFloat().coerceAtLeast(1f)
                val cw = cityData.width.toFloat().coerceAtLeast(1f)
                val ch = cityData.height.toFloat().coerceAtLeast(1f)
                val scale = min(vw / cw, vh / ch) * zoom
                fun mapPt(px: Float, py: Float): Offset = Offset(
                    vw * 0.5f + pan.x + (px - cw * 0.5f) * scale,
                    vh * 0.5f + pan.y + (py - ch * 0.5f) * scale,
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .clipToBounds()
                            .background(Color(0xFF1A202C))
                            .onSizeChanged { viewport = it }
                            .pointerInput(Unit) {
                                detectTransformGestures { _, dPan, dZoom, _ ->
                                    val nextZ = (zoom * dZoom).coerceIn(1f, 4f)
                                    zoom = nextZ
                                    pan += dPan
                                }
                            }
                            .pointerInput(cityData.points, zoom, pan, viewport) {
                                detectTapGestures { tap ->
                                    val hit = cityData.points.minByOrNull { cp ->
                                        val s = mapPt(cp.x.toFloat(), cp.y.toFloat())
                                        hypot(s.x - tap.x, s.y - tap.y)
                                    }
                                    if (hit != null) {
                                        val s = mapPt(hit.x.toFloat(), hit.y.toFloat())
                                        if (hypot(s.x - tap.x, s.y - tap.y) <= 28.dp.toPx()) {
                                            selectedPoint = hit
                                        }
                                    }
                                }
                            },
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            cityBitmap?.let { bmp ->
                                val tl = mapPt(0f, 0f)
                                val br = mapPt(cw, ch)
                                drawImage(
                                    image = bmp,
                                    dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                                    dstSize = IntSize((br.x - tl.x).roundToInt().coerceAtLeast(1), (br.y - tl.y).roundToInt().coerceAtLeast(1)),
                                )
                            }
                            cityData.points.forEach { cp ->
                                val sc = mapPt(cp.x.toFloat(), cp.y.toFloat())
                                val isSel = cp.id == selectedPoint?.id
                                val r = if (isSel) 9.dp.toPx() else 6.5.dp.toPx()
                                drawCircle(Color.White, radius = r + 2.dp.toPx(), center = sc)
                                drawCircle(if (isSel) Color(0xFFB34E35) else Color(0xFF1D6F72), radius = r, center = sc)
                                if (isSel) {
                                    drawCircle(Color(0xFFF59E0B), radius = r + 4.dp.toPx(), center = sc, style = Stroke(width = 2.dp.toPx()))
                                }
                            }
                        }
                    }
                }

                selectedPoint?.let { sp ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(sp.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("游戏定位标识：${sp.locator}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "画布坐标：(${sp.x.roundToInt()}, ${sp.y.roundToInt()}) · 3D坐标：(${String.format("%.1f", sp.worldX)}, ${String.format("%.1f", sp.worldY)}, ${String.format("%.1f", sp.worldZ)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false).heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(cityData.points, key = MapCityPoint::id) { cp ->
                        val active = cp.id == selectedPoint?.id
                        Card(
                            onClick = {
                                selectedPoint = cp
                                zoom = 2f
                                val sc = min(vw / cw, vh / ch) * 2f
                                pan = Offset((cw * 0.5f - cp.x.toFloat()) * sc, (ch * 0.5f - cp.y.toFloat()) * sc)
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(cp.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(cp.locator, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("关闭")
                    }
                }
            }
        }
    }
}
