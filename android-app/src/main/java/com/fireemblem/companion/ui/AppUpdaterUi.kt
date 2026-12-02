package com.fireemblem.companion.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fireemblem.companion.ui.theme.tabularNumbers
import com.fireemblem.companion.update.AppUpdateCoordinator
import com.fireemblem.companion.update.AppUpdateStage
import com.fireemblem.companion.update.AppUpdaterUiState
import com.fireemblem.companion.update.ProxyPrefixValidation
import com.fireemblem.companion.update.ReleaseVersion
import com.fireemblem.companion.update.UpdateCandidate
import com.fireemblem.companion.update.UpdateSourceUrlBuilder
import com.fireemblem.companion.update.UpdateTransportMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun formatByteCount(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    if (bytes < 1024L) return "$bytes B"
    if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

private fun formatTimestampMillis(millis: Long): String {
    if (millis <= 0L) return "尚未检查"
    return runCatching {
        DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.CHINA)
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(millis))
    }.getOrDefault("刚刚")
}

private fun stageHeadline(stage: AppUpdateStage, installedVersion: String): String = when (stage) {
    AppUpdateStage.IDLE -> "v$installedVersion"
    AppUpdateStage.CHECKING -> "正在检查…"
    AppUpdateStage.AVAILABLE -> "发现新版本"
    AppUpdateStage.UP_TO_DATE -> "已是最新"
    AppUpdateStage.CHECK_FAILED -> "检查失败"
    AppUpdateStage.QUEUED -> "正在准备下载"
    AppUpdateStage.DOWNLOADING -> "正在下载"
    AppUpdateStage.WAITING_FOR_NETWORK -> "等待网络恢复"
    AppUpdateStage.VERIFYING -> "正在校验 SHA-256 与签名"
    AppUpdateStage.DOWNLOAD_FAILED -> "下载失败"
    AppUpdateStage.VERIFICATION_FAILED -> "安全校验未通过"
    AppUpdateStage.READY_TO_INSTALL -> "待安装"
    AppUpdateStage.NEEDS_INSTALL_PERMISSION -> "需要安装权限"
    AppUpdateStage.INSTALLER_PENDING -> "系统安装中"
    AppUpdateStage.USER_CANCELLED -> "已取消"
    AppUpdateStage.INSTALL_FAILED -> "安装未完成"
    AppUpdateStage.INSTALLED -> "已安装"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UpdateAvailableBanner(
    state: AppUpdaterUiState,
    onViewUpdate: () -> Unit,
    onIgnoreVersion: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val candidate = state.candidate ?: return
    if (!state.showBanner) return
    val readyToInstall = state.stage == AppUpdateStage.READY_TO_INSTALL ||
        state.stage == AppUpdateStage.NEEDS_INSTALL_PERMISSION

    Card(
        modifier = modifier.fillMaxWidth().testTag("updater-banner"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (readyToInstall) {
                            "新版本 ${candidate.version.normalizedTag} 已就绪"
                        } else {
                            "发现新版本 ${candidate.version.normalizedTag}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "安装包 ${formatByteCount(candidate.expectedSizeBytes)} · ${candidate.provenance.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = onViewUpdate,
                    modifier = Modifier.testTag("updater-banner-view"),
                ) {
                    Text(if (readyToInstall) "立即安装" else "立即查看")
                }
                TextButton(
                    onClick = { onIgnoreVersion(candidate.version.versionName) },
                    modifier = Modifier.testTag("updater-banner-ignore"),
                ) {
                    Text("忽略此版本")
                }
            }
        }
    }
}

@Composable
internal fun AppUpdateSettingsCard(
    state: AppUpdaterUiState,
    modifier: Modifier = Modifier,
    externalOpenSignal: Int = 0,
) {
    val context = LocalContext.current
    AppUpdateSettingsCardContent(
        state = state,
        externalOpenSignal = externalOpenSignal,
        onCheckNow = { AppUpdateCoordinator.triggerManualCheck(context) },
        onProbeConnectivity = { AppUpdateCoordinator.runConnectivityProbe(context) },
        onDownload = { candidate, bypassMetered ->
            AppUpdateCoordinator.requestDownload(context, candidate, forceMeteredConfirmBypass = bypassMetered)
        },
        onDismissMeteredPrompt = { AppUpdateCoordinator.dismissMeteredPrompt() },
        onCancelDownload = { AppUpdateCoordinator.cancelActiveDownload(context) },
        onInstall = { AppUpdateCoordinator.startInstallOrRequestPermission(context) },
        onIgnoreVersion = { ver -> AppUpdateCoordinator.ignoreVersion(context, ver) },
        onClearCache = { AppUpdateCoordinator.clearUpdateCache(context) },
        onUpdateSettings = { auto, mode, proxy ->
            AppUpdateCoordinator.updateSettings(
                context = context,
                autoCheckEnabled = auto,
                transportMode = mode,
                customProxyPrefix = proxy,
            )
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppUpdateSettingsCardContent(
    state: AppUpdaterUiState,
    onCheckNow: () -> Unit,
    onProbeConnectivity: () -> Unit,
    onDownload: (UpdateCandidate, Boolean) -> Unit,
    onDismissMeteredPrompt: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onIgnoreVersion: (String?) -> Unit,
    onClearCache: () -> Unit,
    onUpdateSettings: (Boolean?, UpdateTransportMode?, String?) -> Unit,
    modifier: Modifier = Modifier,
    externalOpenSignal: Int = 0,
) {
    val uriHandler = LocalUriHandler.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val activeJob = state.activeJob
    val hasActiveTransfer = activeJob != null && activeJob.stage in setOf(
        AppUpdateStage.QUEUED,
        AppUpdateStage.DOWNLOADING,
        AppUpdateStage.WAITING_FOR_NETWORK,
        AppUpdateStage.VERIFYING,
        AppUpdateStage.READY_TO_INSTALL,
        AppUpdateStage.NEEDS_INSTALL_PERMISSION,
        AppUpdateStage.INSTALLER_PENDING,
    )
    var expanded by rememberSaveable {
        mutableStateOf(state.showNavBadge || hasActiveTransfer)
    }
    var integrityExpanded by rememberSaveable { mutableStateOf(false) }
    var proxyDraft by rememberSaveable(state.settings.customProxyPrefix) {
        mutableStateOf(state.settings.customProxyPrefix)
    }

    LaunchedEffect(externalOpenSignal) {
        if (externalOpenSignal > 0) {
            expanded = true
            bringIntoViewRequester.bringIntoView()
        }
    }
    LaunchedEffect(hasActiveTransfer) {
        if (hasActiveTransfer) expanded = true
    }

    val meteredPrompt = state.pendingMeteredPrompt
    if (meteredPrompt != null) {
        AlertDialog(
            onDismissRequest = onDismissMeteredPrompt,
            modifier = Modifier.testTag("updater-metered-dialog"),
            title = { Text("当前处于按流量计费网络") },
            text = {
                Text(
                    "检测到当前正在使用移动数据 / 按流量计费网络。即将下载 ${meteredPrompt.candidate.version.normalizedTag} 安装包，预计消耗流量 ${formatByteCount(meteredPrompt.sizeBytes)}。是否继续？",
                )
            },
            confirmButton = {
                Button(
                    onClick = { onDownload(meteredPrompt.candidate, true) },
                    modifier = Modifier.testTag("updater-metered-confirm"),
                ) {
                    Text("继续下载（${formatByteCount(meteredPrompt.sizeBytes)}）")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissMeteredPrompt,
                    modifier = Modifier.testTag("updater-metered-cancel"),
                ) {
                    Text("取消")
                }
            },
        )
    }

    val candidate = state.candidate
    val installedVer = remember(state.installedVersionName) { ReleaseVersion.parse(state.installedVersionName) }
    val hasNewerCandidate = candidate != null && (installedVer == null || candidate.version > installedVer)
    val isIgnored = candidate != null && state.settings.ignoredVersionName == candidate.version.versionName

    Card(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .testTag("updater-settings-card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (state.showNavBadge) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = if (expanded) "收起应用更新" else "展开应用更新") {
                        expanded = !expanded
                    }
                    .testTag("updater-settings-header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = if (state.showNavBadge) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (state.showNavBadge) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("应用更新", style = MaterialTheme.typography.titleMedium)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (hasNewerCandidate || hasActiveTransfer) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        ) {
                            Text(
                                text = when {
                                    hasNewerCandidate && !hasActiveTransfer -> "可更新 ${candidate.version.normalizedTag}"
                                    else -> stageHeadline(state.stage, state.installedVersionName)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasNewerCandidate || hasActiveTransfer) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = "当前 v${state.installedVersionName}（build ${state.installedVersionCode}）· 上次检查：${formatTimestampMillis(state.settings.lastSuccessfulCheckAtMs)}",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (expanded) "收起" else "展开",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                state.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("updater-error-box"),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                state.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("updater-status-box"),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Active transfer / ready-to-install progress & actions
                val transferInProgress = state.stage in setOf(
                    AppUpdateStage.QUEUED,
                    AppUpdateStage.DOWNLOADING,
                    AppUpdateStage.WAITING_FOR_NETWORK,
                    AppUpdateStage.VERIFYING,
                )
                val readyForInstall = state.stage in setOf(
                    AppUpdateStage.READY_TO_INSTALL,
                    AppUpdateStage.NEEDS_INSTALL_PERMISSION,
                    AppUpdateStage.USER_CANCELLED,
                    AppUpdateStage.INSTALL_FAILED,
                ) && activeJob?.stagedApkPath != null

                if (transferInProgress && activeJob != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("updater-progress-panel"),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${stageHeadline(state.stage, state.installedVersionName)} v${activeJob.versionName}",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(
                                    text = "${formatByteCount(activeJob.downloadedBytes)} / ${formatByteCount(activeJob.expectedSizeBytes)}",
                                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (activeJob.totalBytes > 0L && state.stage == AppUpdateStage.DOWNLOADING) {
                                LinearProgressIndicator(
                                    progress = {
                                        (activeJob.downloadedBytes.toFloat() / activeJob.totalBytes.toFloat()).coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "当前通道：${activeJob.activeSourceLabel.ifBlank { "默认" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = onCancelDownload,
                                    modifier = Modifier.testTag("updater-cancel-btn"),
                                ) {
                                    Text("取消下载")
                                }
                            }
                        }
                    }
                } else if (state.stage == AppUpdateStage.INSTALLER_PENDING) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("正在调起系统安装器并写入更新包，请在系统弹窗中确认完成安装。", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                // Candidate overview + notes + collapsible security block
                if (hasNewerCandidate) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().testTag("updater-candidate-panel"),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "目标版本 ${candidate.version.normalizedTag}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = formatByteCount(candidate.expectedSizeBytes),
                                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                when {
                                    readyForInstall -> {
                                        Button(
                                            onClick = onInstall,
                                            modifier = Modifier.testTag("updater-install-btn"),
                                        ) {
                                            Text(
                                                if (state.stage == AppUpdateStage.NEEDS_INSTALL_PERMISSION) {
                                                    "去授权并继续安装"
                                                } else {
                                                    "立即安装更新"
                                                },
                                            )
                                        }
                                        OutlinedButton(onClick = { onDownload(candidate, false) }) {
                                            Text("重新下载")
                                        }
                                    }
                                    !transferInProgress && state.stage != AppUpdateStage.INSTALLER_PENDING -> {
                                        Button(
                                            onClick = { onDownload(candidate, false) },
                                            modifier = Modifier.testTag("updater-download-btn"),
                                        ) {
                                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("下载更新（${formatByteCount(candidate.expectedSizeBytes)}）")
                                        }
                                    }
                                }

                                if (isIgnored) {
                                    OutlinedButton(onClick = { onIgnoreVersion(null) }) {
                                        Text("恢复此版本提示")
                                    }
                                } else {
                                    TextButton(
                                        onClick = { onIgnoreVersion(candidate.version.versionName) },
                                        modifier = Modifier.testTag("updater-card-ignore-btn"),
                                    ) {
                                        Text("忽略此版本")
                                    }
                                }
                            }

                            if (candidate.cleanReleaseNotesMarkdown.isNotBlank()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MarkdownText(
                                    markdown = candidate.cleanReleaseNotesMarkdown,
                                    baseStyle = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.fillMaxWidth().testTag("updater-release-notes"),
                                )
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable(
                                                onClickLabel = if (integrityExpanded) "收起校验信息" else "查看校验信息",
                                            ) { integrityExpanded = !integrityExpanded }
                                            .testTag("updater-integrity-toggle"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Security,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            "版本与安全校验信息",
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            if (integrityExpanded) "收起" else "查看",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (integrityExpanded) {
                                        Column(
                                            Modifier.fillMaxWidth().testTag("updater-integrity-details"),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                "安装包：${candidate.assetName}（${candidate.expectedSizeBytes} B）",
                                                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                "预期 SHA-256：${candidate.expectedSha256}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            candidate.assetDigestSha256?.let { digestHex ->
                                                Text(
                                                    "Asset Digest：$digestHex",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(
                                                "元数据来源：${candidate.provenance.label}（安装前始终强制二次核验包名、版本号、SHA-256 与同签证书）",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            TextButton(
                                                onClick = { uriHandler.openUri(candidate.htmlUrl) },
                                            ) {
                                                Text("在浏览器打开 GitHub Release 页")
                                                Spacer(Modifier.width(4.dp))
                                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Manual check + connectivity check buttons
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onCheckNow,
                        enabled = !state.isChecking,
                        modifier = Modifier.testTag("updater-check-btn"),
                    ) {
                        if (state.isChecking) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("正在检查…")
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("检查更新")
                        }
                    }
                    OutlinedButton(
                        onClick = onProbeConnectivity,
                        enabled = !state.isProbingConnectivity,
                        modifier = Modifier.testTag("updater-probe-btn"),
                    ) {
                        if (state.isProbingConnectivity) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("测速中…")
                        } else {
                            Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("测试连通性")
                        }
                    }
                }

                state.connectivityReport?.let { report ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().testTag("updater-connectivity-report"),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("双通路连通性诊断", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = "${if (report.apiReachable) "✓" else "✕"} GitHub 版本 API：${report.apiMessage}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (report.apiReachable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = "${if (report.apkReachable) "✓" else "✕"} APK 下载通道：${report.apkMessage}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (report.apkReachable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Auto check + transport mode + custom HTTPS proxy preview
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("启动时自动检查更新", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "每 24 小时最多自动联网检查 1 次（离线或未联网不计数）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.settings.autoCheckEnabled,
                        onCheckedChange = { enabled -> onUpdateSettings(enabled, null, null) },
                        modifier = Modifier.testTag("updater-autocheck-switch"),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("网络传输模式", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        UpdateTransportMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.transportMode == mode,
                                onClick = { onUpdateSettings(null, mode, null) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("updater-mode-${mode.id}"),
                            )
                        }
                    }
                    Text(
                        text = state.settings.transportMode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val proxyValidation = remember(proxyDraft) {
                    UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix(proxyDraft)
                }
                val urlPreview = remember(proxyDraft, candidate?.version) {
                    UpdateSourceUrlBuilder.buildPreview(
                        rawProxyPrefix = proxyDraft,
                        previewVersion = candidate?.version ?: ReleaseVersion(0, 3, 5),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = proxyDraft,
                        onValueChange = { next ->
                            proxyDraft = next
                            when (val check = UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix(next)) {
                                ProxyPrefixValidation.Empty -> onUpdateSettings(null, null, "")
                                is ProxyPrefixValidation.Valid -> onUpdateSettings(null, null, check.normalizedPrefix)
                                is ProxyPrefixValidation.Invalid -> Unit
                            }
                        },
                        label = { Text("自定义 HTTPS 代理前缀（可选）") },
                        placeholder = { Text("https://gh-proxy.example.com/") },
                        singleLine = true,
                        isError = proxyValidation is ProxyPrefixValidation.Invalid,
                        trailingIcon = {
                            if (proxyDraft.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        proxyDraft = ""
                                        onUpdateSettings(null, null, "")
                                    },
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "清空代理前缀")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("updater-proxy-input"),
                    )

                    if (urlPreview.validationError != null) {
                        Text(
                            text = urlPreview.validationError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("updater-proxy-error"),
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("updater-proxy-preview"),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (urlPreview.isConfigured && urlPreview.isValid) {
                                    "双链接代理预览（规范化前缀：${urlPreview.normalizedPrefix}）"
                                } else {
                                    "当前默认官方直连地址预览"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "API: ${urlPreview.metadataUrlPreview}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "APK: ${urlPreview.apkUrlPreview}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Cache management row
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "更新缓存：${formatByteCount(state.cacheBytes)}",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onClearCache,
                        enabled = state.cacheBytes > 0L || activeJob != null,
                        modifier = Modifier.testTag("updater-clear-cache-btn"),
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("清理更新缓存")
                    }
                }
            }
        }
    }
}
