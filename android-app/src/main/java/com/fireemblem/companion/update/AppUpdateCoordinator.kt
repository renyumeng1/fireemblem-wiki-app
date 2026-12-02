package com.fireemblem.companion.update

import android.app.DownloadManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import androidx.work.ExistingWorkPolicy
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class MeteredDownloadPrompt(
    val candidate: UpdateCandidate,
    val sizeBytes: Long,
)

internal data class AppUpdaterUiState(
    val installedVersionName: String = "0.0.0",
    val installedVersionCode: Long = 0L,
    val settings: AppUpdateSettings = AppUpdateSettings(),
    val candidate: UpdateCandidate? = null,
    val stage: AppUpdateStage = AppUpdateStage.IDLE,
    val activeJob: PersistedUpdateJob? = null,
    val isChecking: Boolean = false,
    val isOffline: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val connectivityReport: ConnectivityProbeReport? = null,
    val isProbingConnectivity: Boolean = false,
    val cacheBytes: Long = 0L,
    val pendingMeteredPrompt: MeteredDownloadPrompt? = null,
    val showNavBadge: Boolean = false,
    val showBanner: Boolean = false,
)

internal object AppUpdateCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkMutex = Mutex()
    private val _state = MutableStateFlow(AppUpdaterUiState())
    val state: StateFlow<AppUpdaterUiState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        val appCtx = context.applicationContext
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    initialized = true
                    scope.launch {
                        reconcileAndCheckOnLaunch(appCtx)
                    }
                    return
                }
            }
        }
        scope.launch {
            refreshStateFromDiskInternal(appCtx)
        }
    }

    fun refreshStateFromDisk(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            refreshStateFromDiskInternal(appCtx)
        }
    }

    internal fun publishJobUpdate(context: Context, job: PersistedUpdateJob?) {
        val appCtx = context.applicationContext
        val current = _state.value
        val installedVer = ReleaseVersion.parse(current.installedVersionName)
        val settings = UpdateSettingsStore(appCtx).read()
        val candidate = current.candidate ?: settings.cachedCandidate
        val visibility = UpdateCheckPolicy.evaluateBadgeAndBanner(installedVer, candidate, settings.ignoredVersionName)
        val stage = job?.stage ?: if (visibility.hasNewerRelease) AppUpdateStage.AVAILABLE else current.stage
        _state.value = current.copy(
            settings = settings,
            candidate = candidate,
            activeJob = job,
            stage = stage,
            errorMessage = job?.errorMessage ?: current.errorMessage,
            cacheBytes = UpdateStorageHelper.calculateCacheBytes(appCtx),
            showNavBadge = visibility.showNavigationBadge,
            showBanner = visibility.showHomeAndPersonalBanner && job?.stage != AppUpdateStage.INSTALLED,
        )
    }

    private suspend fun refreshStateFromDiskInternal(context: Context) {
        val installed = UpdateInstaller.reconcileInstalledVersionOnLaunch(context)
        val settings = UpdateSettingsStore(context).read()
        val job = UpdateReconcileWorker.reconcileActiveJob(context)
        val candidate = settings.cachedCandidate
        val installedVer = ReleaseVersion.parse(installed.versionName)
        val visibility = UpdateCheckPolicy.evaluateBadgeAndBanner(installedVer, candidate, settings.ignoredVersionName)
        val stage = when {
            job != null -> job.stage
            visibility.hasNewerRelease -> AppUpdateStage.AVAILABLE
            settings.lastSuccessfulCheckAtMs > 0L -> AppUpdateStage.UP_TO_DATE
            else -> AppUpdateStage.IDLE
        }
        _state.value = _state.value.copy(
            installedVersionName = installed.versionName,
            installedVersionCode = installed.versionCode,
            settings = settings,
            candidate = candidate,
            activeJob = job,
            stage = stage,
            isOffline = !isNetworkOnline(context),
            cacheBytes = UpdateStorageHelper.calculateCacheBytes(context),
            showNavBadge = visibility.showNavigationBadge,
            showBanner = visibility.showHomeAndPersonalBanner && stage != AppUpdateStage.INSTALLED,
        )
    }

    private suspend fun reconcileAndCheckOnLaunch(context: Context) {
        refreshStateFromDiskInternal(context)
        val settings = _state.value.settings
        val now = System.currentTimeMillis()
        val online = isNetworkOnline(context)
        when (val decision = UpdateCheckPolicy.evaluateAutomaticCheck(
            autoCheckEnabled = settings.autoCheckEnabled,
            isNetworkOnline = online,
            nowMs = now,
            lastAttemptAtMs = settings.lastAutomaticAttemptAtMs,
            retryAfterUntilMs = settings.retryAfterUntilMs,
        )) {
            AutomaticCheckDecision.SkipDisabled -> Unit
            AutomaticCheckDecision.SkipOffline -> {
                _state.value = _state.value.copy(
                    isOffline = true,
                    statusMessage = "当前离线：已保留上次版本信息（未消耗今日自动检查名额）",
                )
            }
            is AutomaticCheckDecision.NormalizeClockRollback -> {
                val updated = UpdateSettingsStore(context).update {
                    it.copy(lastAutomaticAttemptAtMs = decision.normalizedTimestampMs)
                }
                _state.value = _state.value.copy(settings = updated)
            }
            is AutomaticCheckDecision.SkipRetryAfter,
            is AutomaticCheckDecision.SkipWithinInterval -> Unit
            AutomaticCheckDecision.Run -> {
                performCheck(context, isAutomatic = true)
            }
        }
    }

    fun triggerManualCheck(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            performCheck(appCtx, isAutomatic = false)
        }
    }

    private suspend fun performCheck(context: Context, isAutomatic: Boolean) {
        if (checkMutex.isLocked) {
            // Join in-flight check rather than firing duplicate requests
            checkMutex.withLock { }
            return
        }
        checkMutex.withLock {
            val online = isNetworkOnline(context)
            val now = System.currentTimeMillis()
            val settingsStore = UpdateSettingsStore(context)
            val currentSettings = settingsStore.read()
            val installed = UpdateInstaller.reconcileInstalledVersionOnLaunch(context)
            val installedVer = ReleaseVersion.parse(installed.versionName) ?: ReleaseVersion(0, 3, 5)

            if (!online) {
                _state.value = _state.value.copy(
                    isOffline = true,
                    isChecking = false,
                    statusMessage = if (isAutomatic) {
                        "当前处于离线状态（未消耗自动检查次数）"
                    } else {
                        "当前未连接网络，请联网后再检查版本更新"
                    },
                )
                return
            }

            if (isAutomatic && currentSettings.retryAfterUntilMs > now) return

            // Record lastAutomaticAttemptAt BEFORE issuing network request so failures cannot loop
            val stampedSettings = if (isAutomatic) {
                settingsStore.update { it.copy(lastAutomaticAttemptAtMs = now) }
            } else {
                currentSettings
            }

            _state.value = _state.value.copy(
                settings = stampedSettings,
                isChecking = true,
                isOffline = false,
                stage = if (_state.value.activeJob == null) AppUpdateStage.CHECKING else _state.value.stage,
                errorMessage = null,
                statusMessage = "正在从发布渠道检查最新版本…",
            )

            val client = OkHttpReleaseClient()
            val outcome = withContext(Dispatchers.IO) {
                client.checkForUpdate(
                    settings = stampedSettings,
                    installedVersion = installedVer,
                    nowMs = now,
                    allowConditionalEtag = isAutomatic,
                )
            }

            when (outcome) {
                is ReleaseCheckOutcome.Available -> {
                    val saved = settingsStore.update {
                        it.copy(
                            cachedCandidate = outcome.candidate,
                            lastEtag = outcome.etag ?: it.lastEtag,
                            lastSuccessfulCheckAtMs = now,
                        )
                    }
                    val vis = UpdateCheckPolicy.evaluateBadgeAndBanner(installedVer, outcome.candidate, saved.ignoredVersionName)
                    val curJob = UpdateJobStore(context).read()
                    _state.value = _state.value.copy(
                        installedVersionName = installed.versionName,
                        installedVersionCode = installed.versionCode,
                        settings = saved,
                        candidate = outcome.candidate,
                        isChecking = false,
                        stage = curJob?.stage ?: AppUpdateStage.AVAILABLE,
                        statusMessage = "发现新版本 ${outcome.candidate.version.normalizedTag}",
                        errorMessage = null,
                        showNavBadge = vis.showNavigationBadge,
                        showBanner = vis.showHomeAndPersonalBanner,
                    )
                }
                is ReleaseCheckOutcome.UpToDate -> {
                    val saved = settingsStore.update {
                        it.copy(
                            cachedCandidate = outcome.latestCandidate ?: it.cachedCandidate,
                            lastEtag = outcome.etag ?: it.lastEtag,
                            lastSuccessfulCheckAtMs = outcome.checkedAtMs,
                        )
                    }
                    val vis = UpdateCheckPolicy.evaluateBadgeAndBanner(installedVer, saved.cachedCandidate, saved.ignoredVersionName)
                    _state.value = _state.value.copy(
                        installedVersionName = installed.versionName,
                        installedVersionCode = installed.versionCode,
                        settings = saved,
                        candidate = saved.cachedCandidate,
                        isChecking = false,
                        stage = _state.value.activeJob?.stage ?: AppUpdateStage.UP_TO_DATE,
                        statusMessage = "当前已是最新稳定版 ${installedVer.normalizedTag}",
                        errorMessage = null,
                        showNavBadge = vis.showNavigationBadge,
                        showBanner = vis.showHomeAndPersonalBanner,
                    )
                }
                is ReleaseCheckOutcome.RateLimited -> {
                    val saved = settingsStore.update { it.copy(retryAfterUntilMs = outcome.retryAfterUntilMs) }
                    _state.value = _state.value.copy(
                        settings = saved,
                        isChecking = false,
                        stage = _state.value.activeJob?.stage ?: AppUpdateStage.CHECK_FAILED,
                        errorMessage = outcome.message,
                        statusMessage = null,
                    )
                }
                is ReleaseCheckOutcome.Failed -> {
                    _state.value = _state.value.copy(
                        isChecking = false,
                        stage = _state.value.activeJob?.stage ?: AppUpdateStage.CHECK_FAILED,
                        errorMessage = outcome.message,
                        statusMessage = null,
                    )
                }
            }
        }
    }

    fun updateSettings(
        context: Context,
        autoCheckEnabled: Boolean? = null,
        transportMode: UpdateTransportMode? = null,
        customProxyPrefix: String? = null,
    ) {
        val appCtx = context.applicationContext
        val saved = UpdateSettingsStore(appCtx).update { cur ->
            cur.copy(
                autoCheckEnabled = autoCheckEnabled ?: cur.autoCheckEnabled,
                transportMode = transportMode ?: cur.transportMode,
                customProxyPrefix = customProxyPrefix ?: cur.customProxyPrefix,
            )
        }
        val installedVer = ReleaseVersion.parse(_state.value.installedVersionName)
        val vis = UpdateCheckPolicy.evaluateBadgeAndBanner(installedVer, saved.cachedCandidate, saved.ignoredVersionName)
        _state.value = _state.value.copy(
            settings = saved,
            showNavBadge = vis.showNavigationBadge,
            showBanner = vis.showHomeAndPersonalBanner,
        )
    }

    fun ignoreVersion(context: Context, versionName: String?) {
        val appCtx = context.applicationContext
        val saved = UpdateSettingsStore(appCtx).update { it.copy(ignoredVersionName = versionName) }
        val installedVer = ReleaseVersion.parse(_state.value.installedVersionName)
        val vis = UpdateCheckPolicy.evaluateBadgeAndBanner(installedVer, saved.cachedCandidate, saved.ignoredVersionName)
        _state.value = _state.value.copy(
            settings = saved,
            showNavBadge = vis.showNavigationBadge,
            showBanner = vis.showHomeAndPersonalBanner,
        )
    }

    fun runConnectivityProbe(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            _state.value = _state.value.copy(isProbingConnectivity = true)
            val report = OkHttpReleaseClient().probeConnectivity(
                settings = UpdateSettingsStore(appCtx).read(),
                knownCandidate = _state.value.candidate,
            )
            _state.value = _state.value.copy(
                isProbingConnectivity = false,
                connectivityReport = report,
            )
        }
    }

    fun requestDownload(context: Context, candidate: UpdateCandidate, forceMeteredConfirmBypass: Boolean = false) {
        val appCtx = context.applicationContext
        if (!forceMeteredConfirmBypass && isNetworkMetered(appCtx)) {
            _state.value = _state.value.copy(
                pendingMeteredPrompt = MeteredDownloadPrompt(candidate, candidate.expectedSizeBytes),
            )
            return
        }
        _state.value = _state.value.copy(pendingMeteredPrompt = null)

        scope.launch {
            // Preflight free storage BEFORE queuing DownloadManager transfer
            val avail = UpdateStorageHelper.availableInternalBytes(appCtx)
            val spaceCheck = UpdateCheckPolicy.evaluateStoragePreflight(candidate.expectedSizeBytes, avail, transientMultiplier = 3)
            if (!spaceCheck.sufficient) {
                _state.value = _state.value.copy(
                    stage = AppUpdateStage.VERIFICATION_FAILED,
                    errorMessage = spaceCheck.message,
                )
                return@launch
            }

            val settings = UpdateSettingsStore(appCtx).read()
            val proxyVal = UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix(settings.customProxyPrefix)
            val validProxy = (proxyVal as? ProxyPrefixValidation.Valid)?.normalizedPrefix
            val sources = when (settings.transportMode) {
                UpdateTransportMode.DIRECT_ONLY -> listOf(candidate.officialApkUrl)
                UpdateTransportMode.DIRECT_API_PROXY_APK, UpdateTransportMode.PROXY_FIRST ->
                    listOfNotNull(
                        validProxy?.let { UpdateSourceUrlBuilder.applyProxyPrefix(it, candidate.officialApkUrl) },
                        candidate.officialApkUrl,
                    )
                UpdateTransportMode.AUTO ->
                    listOfNotNull(
                        candidate.officialApkUrl,
                        validProxy?.let { UpdateSourceUrlBuilder.applyProxyPrefix(it, candidate.officialApkUrl) },
                    )
            }
            if (sources.isEmpty()) {
                _state.value = _state.value.copy(
                    stage = AppUpdateStage.DOWNLOAD_FAILED,
                    errorMessage = "当前传输模式未配置可用的下载地址",
                )
                return@launch
            }

            // Cancel previous incomplete DM task if any
            val jobStore = UpdateJobStore(appCtx)
            jobStore.read()?.takeIf { it.downloadManagerId > 0L }?.let { prev ->
                val dm = appCtx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                runCatching { dm.remove(prev.downloadManagerId) }
            }
            UpdateStorageHelper.clearUpdateCache(appCtx)

            val subPath = "${UpdateStorageHelper.EXTERNAL_SUBDIR}/${candidate.assetName}.part"
            val firstUrl = sources.first()
            val dmId = UpdateReconcileWorker.enqueueDownloadManagerRequest(
                context = appCtx,
                downloadUrl = firstUrl,
                assetName = candidate.assetName,
                versionName = candidate.version.versionName,
                subPath = subPath,
                allowMetered = forceMeteredConfirmBypass,
            )
            if (dmId <= 0L) {
                _state.value = _state.value.copy(
                    stage = AppUpdateStage.DOWNLOAD_FAILED,
                    errorMessage = "下载 APK 失败：无法启动系统下载管理器",
                )
                return@launch
            }

            val job = PersistedUpdateJob(
                jobId = UUID.randomUUID().toString(),
                releaseId = candidate.releaseId,
                assetId = candidate.assetId,
                versionName = candidate.version.versionName,
                assetName = candidate.assetName,
                expectedSizeBytes = candidate.expectedSizeBytes,
                expectedSha256 = candidate.expectedSha256,
                assetDigestSha256 = candidate.assetDigestSha256,
                provenanceName = candidate.provenance.name,
                officialApkUrl = candidate.officialApkUrl,
                downloadManagerId = dmId,
                sourceSequence = sources,
                attemptIndex = 0,
                activeSourceLabel = if (firstUrl == candidate.officialApkUrl) "GitHub 官方直连" else "自定义代理加速",
                allowMetered = forceMeteredConfirmBypass,
                externalSubPath = subPath,
                stageName = AppUpdateStage.QUEUED.name,
                totalBytes = candidate.expectedSizeBytes,
            )
            jobStore.write(job)
            UpdateReconcileWorker.enqueueUnique(appCtx, ExistingWorkPolicy.REPLACE)
            publishJobUpdate(appCtx, job)
            monitorDownloadProgressLoop(appCtx, job.jobId)
        }
    }

    fun dismissMeteredPrompt() {
        _state.value = _state.value.copy(pendingMeteredPrompt = null)
    }

    private fun monitorDownloadProgressLoop(context: Context, jobId: String) {
        scope.launch {
            while (true) {
                val active = UpdateJobStore(context).read() ?: break
                if (active.jobId != jobId) break
                val st = active.stage
                if (st != AppUpdateStage.QUEUED && st != AppUpdateStage.DOWNLOADING && st != AppUpdateStage.WAITING_FOR_NETWORK && st != AppUpdateStage.VERIFYING) {
                    break
                }
                UpdateReconcileWorker.reconcileActiveJob(context)
                delay(900L)
            }
        }
    }

    fun cancelActiveDownload(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            val jobStore = UpdateJobStore(appCtx)
            val current = jobStore.read()
            if (current != null && current.downloadManagerId > 0L) {
                val dm = appCtx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                runCatching { dm.remove(current.downloadManagerId) }
            }
            UpdateStorageHelper.clearUpdateCache(appCtx)
            jobStore.clear()
            refreshStateFromDiskInternal(appCtx)
            _state.value = _state.value.copy(
                errorMessage = null,
                statusMessage = "已取消下载并清理本次临时文件",
            )
        }
    }

    fun clearUpdateCache(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            val jobStore = UpdateJobStore(appCtx)
            val current = jobStore.read()
            if (current != null && current.stage in setOf(AppUpdateStage.QUEUED, AppUpdateStage.DOWNLOADING, AppUpdateStage.WAITING_FOR_NETWORK)) {
                val dm = appCtx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                if (current.downloadManagerId > 0L) runCatching { dm.remove(current.downloadManagerId) }
                jobStore.clear()
            } else if (current?.stagedApkPath != null) {
                jobStore.clear()
            }
            UpdateStorageHelper.clearUpdateCache(appCtx)
            refreshStateFromDiskInternal(appCtx)
            _state.value = _state.value.copy(statusMessage = "已清理全部更新临时文件与安装包缓存")
        }
    }

    fun startInstallOrRequestPermission(context: Context): Boolean {
        val appCtx = context.applicationContext
        val currentJob = UpdateJobStore(appCtx).read() ?: return false
        if (!UpdateInstaller.canRequestPackageInstalls(appCtx)) {
            val updated = currentJob.copy(
                stageName = AppUpdateStage.NEEDS_INSTALL_PERMISSION.name,
                errorMessage = "请允许火纹个人助手安装应用更新，返回后可继续完成安装。",
            )
            UpdateJobStore(appCtx).write(updated)
            publishJobUpdate(appCtx, updated)
            runCatching {
                context.startActivity(UpdateInstaller.buildManageUnknownSourcesIntent(appCtx))
            }
            return false
        }
        scope.launch {
            val res = UpdateInstaller.installStagedApk(appCtx, currentJob)
            publishJobUpdate(appCtx, res)
        }
        return true
    }

    private fun isNetworkOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
    }

    private fun isNetworkMetered(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.isActiveNetworkMetered
    }
}
