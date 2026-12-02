package com.fireemblem.companion.update

import android.app.DownloadManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fireemblem.companion.MainActivity
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val EXTRA_OPEN_UPDATER = "com.fireemblem.companion.EXTRA_OPEN_UPDATER"
internal const val EXTRA_INSTALL_JOB_ID = "com.fireemblem.companion.EXTRA_INSTALL_JOB_ID"

internal object ApkPackageReader {
    fun readInstalledIdentity(context: Context): InstalledPackageIdentity {
        val pm = context.packageManager
        val pkgName = context.packageName
        val info: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                pkgName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
        }
        val (signers, _) = extractSignerDigests(info)
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        return InstalledPackageIdentity(
            packageName = pkgName,
            versionName = info.versionName.orEmpty().removePrefix("v"),
            versionCode = versionCode,
            signerSha256Digests = signers,
        )
    }

    fun readArchiveIdentity(context: Context, apkFile: File, sha256Hex: String, fileSizeBytes: Long): ApkValidationInput? {
        val pm = context.packageManager
        val rawInfo: PackageInfo? = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            }
            else -> {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
            }
        }
        val info = rawInfo ?: return null

        val (currentSigners, historySigners) = extractSignerDigests(info)
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        return ApkValidationInput(
            packageName = info.packageName.orEmpty(),
            versionName = info.versionName.orEmpty().removePrefix("v"),
            versionCode = vCode,
            sha256Hex = sha256Hex,
            fileSizeBytes = fileSizeBytes,
            signerSha256Digests = currentSigners,
            pastSignerSha256Digests = historySigners,
        )
    }

    private fun extractSignerDigests(info: PackageInfo): Pair<Set<String>, Set<String>> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                val active = signingInfo.apkContentsSigners.orEmpty().map { digestCert(it.toByteArray()) }.toSet()
                val history = signingInfo.signingCertificateHistory.orEmpty().map { digestCert(it.toByteArray()) }.toSet()
                return active to history
            }
        }
        @Suppress("DEPRECATION")
        val legacy = info.signatures.orEmpty().map { digestCert(it.toByteArray()) }.toSet()
        return legacy to emptySet()
    }

    private fun digestCert(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

class DownloadCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            DownloadManager.ACTION_DOWNLOAD_COMPLETE -> {
                val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (completedId <= 0L) return
                val job = UpdateJobStore(context).read() ?: return
                if (job.downloadManagerId != completedId) return
                UpdateReconcileWorker.enqueueUnique(context, ExistingWorkPolicy.REPLACE)
            }
            DownloadManager.ACTION_NOTIFICATION_CLICKED -> {
                val launch = Intent(context, MainActivity::class.java).apply {
                    putExtra(EXTRA_OPEN_UPDATER, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                runCatching { context.startActivity(launch) }
            }
        }
    }
}

class PackageInstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        val statusMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        val store = UpdateJobStore(context)
        val current = store.read()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                if (current != null) {
                    store.write(
                        current.copy(
                            stageName = AppUpdateStage.INSTALLED.name,
                            stagedApkPath = null,
                            errorMessage = null,
                        ),
                    )
                }
                UpdateStorageHelper.clearUpdateCache(context)
                AppUpdateCoordinator.refreshStateFromDisk(context)
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                if (current != null) {
                    store.write(
                        current.copy(
                            stageName = AppUpdateStage.USER_CANCELLED.name,
                            errorMessage = "你已取消系统安装界面；若保留了已校验安装包，仍可随时点击安装。",
                        ),
                    )
                }
                AppUpdateCoordinator.refreshStateFromDisk(context)
            }
            else -> {
                if (current != null) {
                    val detail = statusMsg.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
                    store.write(
                        current.copy(
                            stageName = AppUpdateStage.INSTALL_FAILED.name,
                            errorMessage = "系统安装未完成：状态码 $status$detail。常见原因包括签名不一致或用户拒签。",
                        ),
                    )
                }
                AppUpdateCoordinator.refreshStateFromDisk(context)
            }
        }
    }
}

class UpdateReconcileWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        reconcileActiveJob(applicationContext)
        Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "fe_update_reconcile"

        fun enqueueUnique(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP) {
            val req = OneTimeWorkRequestBuilder<UpdateReconcileWorker>().build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, policy, req)
        }

        internal fun reconcileActiveJob(context: Context): PersistedUpdateJob? {
            val jobStore = UpdateJobStore(context)
            val job = jobStore.read() ?: return null

            if (job.stage in setOf(
                    AppUpdateStage.READY_TO_INSTALL,
                    AppUpdateStage.INSTALLED,
                    AppUpdateStage.USER_CANCELLED,
                    AppUpdateStage.DOWNLOAD_FAILED,
                    AppUpdateStage.VERIFICATION_FAILED,
                )
            ) {
                if (job.stage == AppUpdateStage.READY_TO_INSTALL || job.stage == AppUpdateStage.NEEDS_INSTALL_PERMISSION) {
                    val stagedFile = job.stagedApkPath?.let(::File)
                    if (stagedFile == null || !stagedFile.isFile) {
                        val failed = job.copy(
                            stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                            stagedApkPath = null,
                            errorMessage = "已暂存的安装包不存在或已被清理，请重新下载。",
                        )
                        jobStore.write(failed)
                        AppUpdateCoordinator.publishJobUpdate(context, failed)
                        return failed
                    }
                    if (job.stage == AppUpdateStage.NEEDS_INSTALL_PERMISSION && UpdateInstaller.canRequestPackageInstalls(context)) {
                        val granted = job.copy(
                            stageName = AppUpdateStage.READY_TO_INSTALL.name,
                            errorMessage = null,
                        )
                        jobStore.write(granted)
                        AppUpdateCoordinator.publishJobUpdate(context, granted)
                        return granted
                    }
                }
                AppUpdateCoordinator.publishJobUpdate(context, job)
                return job
            }

            if (job.downloadManagerId <= 0L) {
                AppUpdateCoordinator.publishJobUpdate(context, job)
                return job
            }

            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val query = DownloadManager.Query().setFilterById(job.downloadManagerId)
            val updated: PersistedUpdateJob = dm.query(query)?.use { cursor ->
                if (!cursor.moveToFirst()) {
                    return@use job.copy(
                        stageName = AppUpdateStage.DOWNLOAD_FAILED.name,
                        errorMessage = "系统下载任务已失效，请重试下载。",
                    ).also {
                        jobStore.write(it)
                        UpdateStorageHelper.clearUpdateCache(context)
                    }
                }
                val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))

                when (status) {
                    DownloadManager.STATUS_PENDING -> job.copy(
                        stageName = AppUpdateStage.QUEUED.name,
                        downloadedBytes = downloaded.coerceAtLeast(0L),
                        totalBytes = total.takeIf { it > 0L } ?: job.expectedSizeBytes,
                    )
                    DownloadManager.STATUS_RUNNING -> job.copy(
                        stageName = AppUpdateStage.DOWNLOADING.name,
                        downloadedBytes = downloaded.coerceAtLeast(0L),
                        totalBytes = total.takeIf { it > 0L } ?: job.expectedSizeBytes,
                    )
                    DownloadManager.STATUS_PAUSED -> job.copy(
                        stageName = AppUpdateStage.WAITING_FOR_NETWORK.name,
                        downloadedBytes = downloaded.coerceAtLeast(0L),
                        totalBytes = total.takeIf { it > 0L } ?: job.expectedSizeBytes,
                        errorMessage = "当前正在等待网络恢复…",
                    )
                    DownloadManager.STATUS_FAILED -> {
                        val nextIdx = job.attemptIndex + 1
                        runCatching { dm.remove(job.downloadManagerId) }
                        deleteExternalJobFile(context, job.externalSubPath)
                        if (nextIdx < job.sourceSequence.size) {
                            val nextUrl = job.sourceSequence[nextIdx]
                            val nextLabel = if (nextUrl == job.officialApkUrl) "官方直连节点" else "备用代理节点 #${nextIdx + 1}"
                            val newDmId = enqueueDownloadManagerRequest(
                                context = context,
                                downloadUrl = nextUrl,
                                assetName = job.assetName,
                                versionName = job.versionName,
                                subPath = job.externalSubPath ?: "${UpdateStorageHelper.EXTERNAL_SUBDIR}/${job.assetName}.part",
                                allowMetered = job.allowMetered,
                            )
                            if (newDmId > 0L) {
                                job.copy(
                                    downloadManagerId = newDmId,
                                    attemptIndex = nextIdx,
                                    activeSourceLabel = nextLabel,
                                    stageName = AppUpdateStage.QUEUED.name,
                                    downloadedBytes = 0L,
                                    errorMessage = null,
                                )
                            } else {
                                job.copy(
                                    stageName = AppUpdateStage.DOWNLOAD_FAILED.name,
                                    errorMessage = "下载 APK 失败（无法建立备用下载队列，错误码 $reason）",
                                )
                            }
                        } else {
                            job.copy(
                                stageName = AppUpdateStage.DOWNLOAD_FAILED.name,
                                errorMessage = "下载 APK 失败（全部配置源均未成功，系统错误码 $reason）",
                            )
                        }
                    }
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val verifying = job.copy(
                            stageName = AppUpdateStage.VERIFYING.name,
                            downloadedBytes = job.expectedSizeBytes,
                            totalBytes = job.expectedSizeBytes,
                            errorMessage = null,
                        )
                        jobStore.write(verifying)
                        AppUpdateCoordinator.publishJobUpdate(context, verifying)
                        verifyAndStageExternalDownload(context, dm, verifying)
                    }
                    else -> job
                }
            } ?: job

            jobStore.write(updated)
            AppUpdateCoordinator.publishJobUpdate(context, updated)
            return updated
        }

        internal fun enqueueDownloadManagerRequest(
            context: Context,
            downloadUrl: String,
            assetName: String,
            versionName: String,
            subPath: String,
            allowMetered: Boolean,
        ): Long {
            val targetDir = UpdateStorageHelper.externalDownloadDir(context) ?: return -1L
            targetDir.mkdirs()
            val file = File(context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), subPath)
            file.parentFile?.mkdirs()
            if (file.exists()) runCatching { file.delete() }

            val request = DownloadManager.Request(downloadUrl.toUri())
                .setTitle("火纹个人助手 v$versionName")
                .setDescription("正在下载安装包 $assetName")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(allowMetered)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(context.applicationContext, Environment.DIRECTORY_DOWNLOADS, subPath)
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            return dm.enqueue(request)
        }

        private fun deleteExternalJobFile(context: Context, subPath: String?) {
            if (subPath.isNullOrBlank()) return
            val root = context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return
            runCatching { File(root, subPath).delete() }
        }

        private fun verifyAndStageExternalDownload(
            context: Context,
            dm: DownloadManager,
            job: PersistedUpdateJob,
        ): PersistedUpdateJob {
            val externalRoot = context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            val externalFile = job.externalSubPath?.let { path ->
                externalRoot?.let { File(it, path) }
            }
            if (externalFile == null || !externalFile.isFile) {
                return job.copy(
                    stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                    errorMessage = "未找到已下载的安装包文件，请重新下载。",
                )
            }

            // 1. Storage preflight BEFORE copying bytes to private install staging
            val avail = UpdateStorageHelper.availableInternalBytes(context)
            val spaceCheck = UpdateCheckPolicy.evaluateStoragePreflight(job.expectedSizeBytes, avail, transientMultiplier = 2)
            if (!spaceCheck.sufficient) {
                runCatching { dm.remove(job.downloadManagerId) }
                runCatching { externalFile.delete() }
                return job.copy(
                    stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                    errorMessage = spaceCheck.message,
                )
            }

            // 2. Verify external download bytes
            val (extSha, extSize) = runCatching { UpdateStorageHelper.sha256AndSize(externalFile) }
                .getOrElse {
                    runCatching { dm.remove(job.downloadManagerId) }
                    runCatching { externalFile.delete() }
                    return job.copy(
                        stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                        errorMessage = "读取已下载安装包失败，已清理临时文件。",
                    )
                }
            if (extSize != job.expectedSizeBytes || !extSha.equals(job.expectedSha256, ignoreCase = true)) {
                runCatching { dm.remove(job.downloadManagerId) }
                runCatching { externalFile.delete() }
                return job.copy(
                    stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                    errorMessage = "下载包完整性校验失败（体积或 SHA-256 不一致），已删除临时文件。",
                )
            }

            // 3. Copy cleanly into private install staging
            val stagedDir = UpdateStorageHelper.stagedDir(context)
            val stagedName = "${job.versionName}-${job.expectedSha256.take(8)}.apk"
            val tmpStaged = File(stagedDir, "$stagedName.part")
            val finalStaged = File(stagedDir, stagedName)
            runCatching {
                externalFile.inputStream().use { input ->
                    tmpStaged.outputStream().use { output -> input.copyTo(output) }
                }
                if (finalStaged.exists()) finalStaged.delete()
                if (!tmpStaged.renameTo(finalStaged)) {
                    throw IllegalStateException("Rename staged APK failed")
                }
            }.onFailure {
                runCatching { tmpStaged.delete() }
                runCatching { finalStaged.delete() }
                return job.copy(
                    stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                    errorMessage = "暂存安装包失败：${it.message ?: "写入异常"}",
                )
            }

            // Remove external copy promptly after private staging copy
            runCatching { dm.remove(job.downloadManagerId) }
            runCatching { externalFile.delete() }

            // 4. Revalidate private file (TOCTOU guard) + PackageManager archive & signer check
            val (privSha, privSize) = runCatching { UpdateStorageHelper.sha256AndSize(finalStaged) }
                .getOrElse { "" to -1L }
            val installed = ApkPackageReader.readInstalledIdentity(context)
            val archive = ApkPackageReader.readArchiveIdentity(context, finalStaged, privSha, privSize)
            if (archive == null) {
                runCatching { finalStaged.delete() }
                return job.copy(
                    stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                    errorMessage = "无法解析 APK 包信息，安装包可能已损坏。",
                )
            }

            val candVersion = ReleaseVersion.parse(job.versionName) ?: installed.let { ReleaseVersion(0, 0, 0) }
            val candidateShim = UpdateCandidate(
                repository = UpdateSourceUrlBuilder.DEFAULT_REPOSITORY,
                version = candVersion,
                releaseId = job.releaseId,
                assetId = job.assetId,
                assetName = job.assetName,
                expectedSizeBytes = job.expectedSizeBytes,
                expectedSha256 = job.expectedSha256,
                assetDigestSha256 = job.assetDigestSha256,
                officialApkUrl = job.officialApkUrl,
                officialChecksumUrl = null,
                htmlUrl = "",
                cleanReleaseNotesMarkdown = "",
                rawReleaseNotes = "",
                provenance = runCatching { MetadataProvenance.valueOf(job.provenanceName) }
                    .getOrDefault(MetadataProvenance.PROXIED_UNTRUSTED),
                fetchedAtMs = job.updatedAtMs,
            )

            return when (val verdict = UpdateCheckPolicy.validateApkIdentity(candidateShim, installed, archive)) {
                is ApkPreflightResult.Rejected -> {
                    runCatching { finalStaged.delete() }
                    job.copy(
                        stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                        stagedApkPath = null,
                        errorMessage = verdict.reason,
                    )
                }
                is ApkPreflightResult.Verified -> {
                    job.copy(
                        stageName = AppUpdateStage.READY_TO_INSTALL.name,
                        stagedApkPath = finalStaged.absolutePath,
                        stagedVersionCode = archive.versionCode,
                        verificationSummary = verdict.summaryMessage,
                        errorMessage = null,
                    )
                }
            }
        }
    }
}

internal object UpdateInstaller {
    fun canRequestPackageInstalls(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun buildManageUnknownSourcesIntent(context: Context): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        "package:${context.packageName}".toUri(),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installStagedApk(context: Context, job: PersistedUpdateJob): PersistedUpdateJob {
        val store = UpdateJobStore(context)
        val stagedFile = job.stagedApkPath?.let(::File)
        if (stagedFile == null || !stagedFile.isFile) {
            val failed = job.copy(
                stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                stagedApkPath = null,
                errorMessage = "本地安装包缓存已失效，请重新下载。",
            )
            store.write(failed)
            return failed
        }

        if (!canRequestPackageInstalls(context)) {
            val waitingPerm = job.copy(
                stageName = AppUpdateStage.NEEDS_INSTALL_PERMISSION.name,
                errorMessage = "请先授予「允许安装来自此来源的应用」权限，返回后即可继续安装。",
            )
            store.write(waitingPerm)
            return waitingPerm
        }

        // Final integrity check immediately before streaming to PackageInstaller
        val (shaNow, sizeNow) = runCatching { UpdateStorageHelper.sha256AndSize(stagedFile) }
            .getOrElse { "" to -1L }
        if (sizeNow != job.expectedSizeBytes || !shaNow.equals(job.expectedSha256, ignoreCase = true)) {
            runCatching { stagedFile.delete() }
            val tampered = job.copy(
                stageName = AppUpdateStage.VERIFICATION_FAILED.name,
                stagedApkPath = null,
                errorMessage = "安装前二次校验失败，暂存文件已被篡改或损坏并已清除。",
            )
            store.write(tampered)
            return tampered
        }

        val packageInstaller = context.packageManager.packageInstaller
        return runCatching {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(sizeNow)
            }
            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)
            session.use { s ->
                s.openWrite("base.apk", 0L, sizeNow).use { out ->
                    stagedFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                    s.fsync(out)
                }
                val callbackIntent = Intent(context, PackageInstallResultReceiver::class.java).apply {
                    putExtra(EXTRA_INSTALL_JOB_ID, job.jobId)
                }
                val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    callbackIntent,
                    pendingIntentFlags,
                )
                s.commit(pendingIntent.intentSender)
            }
            job.copy(
                installerSessionId = sessionId,
                stageName = AppUpdateStage.INSTALLER_PENDING.name,
                errorMessage = null,
            ).also { store.write(it) }
        }.getOrElse { err ->
            job.copy(
                stageName = AppUpdateStage.INSTALL_FAILED.name,
                errorMessage = "无法拉起系统安装器：${err.message ?: err.javaClass.simpleName}",
            ).also { store.write(it) }
        }
    }

    fun reconcileInstalledVersionOnLaunch(context: Context): InstalledPackageIdentity {
        val installed = ApkPackageReader.readInstalledIdentity(context)
        val jobStore = UpdateJobStore(context)
        val job = jobStore.read()
        if (job != null && job.stagedVersionCode > 0L && installed.versionCode >= job.stagedVersionCode) {
            UpdateStorageHelper.clearUpdateCache(context)
            jobStore.write(
                job.copy(
                    stageName = AppUpdateStage.INSTALLED.name,
                    stagedApkPath = null,
                    errorMessage = null,
                ),
            )
        }
        return installed
    }
}
