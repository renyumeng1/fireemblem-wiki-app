package com.fireemblem.companion.update

sealed interface AutomaticCheckDecision {
    data object Run : AutomaticCheckDecision
    data object SkipDisabled : AutomaticCheckDecision
    data object SkipOffline : AutomaticCheckDecision
    data class NormalizeClockRollback(val normalizedTimestampMs: Long) : AutomaticCheckDecision
    data class SkipWithinInterval(val nextEligibleAtMs: Long) : AutomaticCheckDecision
    data class SkipRetryAfter(val retryAfterDeadlineMs: Long) : AutomaticCheckDecision
}

data class UpdateBadgeVisibility(
    val hasNewerRelease: Boolean,
    val isIgnoredVersion: Boolean,
) {
    val showNavigationBadge: Boolean
        get() = hasNewerRelease && !isIgnoredVersion

    val showHomeAndPersonalBanner: Boolean
        get() = hasNewerRelease && !isIgnoredVersion
}

data class StoragePreflightResult(
    val sufficient: Boolean,
    val requiredBytes: Long,
    val availableBytes: Long,
) {
    val message: String?
        get() = if (sufficient) {
            null
        } else {
            val reqMb = (requiredBytes / (1024L * 1024L)).coerceAtLeast(1L)
            val availMb = availableBytes / (1024L * 1024L)
            "设备可用存储不足：本次更新需要至少约 $reqMb MB（含下载与安装临时缓冲），当前仅剩 $availMb MB，请清理空间后重试。"
        }
}

data class InstalledPackageIdentity(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val signerSha256Digests: Set<String>,
)

data class ApkValidationInput(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sha256Hex: String,
    val fileSizeBytes: Long,
    val signerSha256Digests: Set<String>,
    val pastSignerSha256Digests: Set<String> = emptySet(),
)

sealed interface ApkPreflightResult {
    data class Verified(val summaryMessage: String) : ApkPreflightResult
    data class Rejected(val reason: String) : ApkPreflightResult
}

object UpdateCheckPolicy {
    const val DEFAULT_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

    fun evaluateAutomaticCheck(
        autoCheckEnabled: Boolean,
        isNetworkOnline: Boolean,
        nowMs: Long,
        lastAttemptAtMs: Long,
        retryAfterUntilMs: Long,
        intervalMs: Long = DEFAULT_INTERVAL_MS,
    ): AutomaticCheckDecision {
        if (!autoCheckEnabled) return AutomaticCheckDecision.SkipDisabled
        // Never spend the 24-hour slot when clearly offline; wait until connectivity resumes.
        if (!isNetworkOnline) return AutomaticCheckDecision.SkipOffline
        if (lastAttemptAtMs > nowMs) {
            // Clock rolled back: clamp impossible future timestamp without firing an immediate loop.
            return AutomaticCheckDecision.NormalizeClockRollback(nowMs)
        }
        if (retryAfterUntilMs > nowMs) {
            return AutomaticCheckDecision.SkipRetryAfter(retryAfterUntilMs)
        }
        if (lastAttemptAtMs > 0L && (nowMs - lastAttemptAtMs) < intervalMs) {
            return AutomaticCheckDecision.SkipWithinInterval(lastAttemptAtMs + intervalMs)
        }
        return AutomaticCheckDecision.Run
    }

    fun evaluateBadgeAndBanner(
        installedVersion: ReleaseVersion?,
        candidate: UpdateCandidate?,
        ignoredVersionName: String?,
    ): UpdateBadgeVisibility {
        if (installedVersion == null || candidate == null) {
            return UpdateBadgeVisibility(hasNewerRelease = false, isIgnoredVersion = false)
        }
        val newer = candidate.version > installedVersion
        val ignored = newer && candidate.version.versionName == ignoredVersionName?.trim()
        return UpdateBadgeVisibility(hasNewerRelease = newer, isIgnoredVersion = ignored)
    }

    fun evaluateStoragePreflight(
        expectedApkBytes: Long,
        availableBytes: Long,
        transientMultiplier: Int = 3,
        safetyBufferBytes: Long = 8L * 1024L * 1024L,
    ): StoragePreflightResult {
        val safeSize = expectedApkBytes.coerceAtLeast(1L)
        val required = safeSize * transientMultiplier.coerceIn(2, 4) + safetyBufferBytes
        return StoragePreflightResult(
            sufficient = availableBytes >= required,
            requiredBytes = required,
            availableBytes = availableBytes,
        )
    }

    fun validateApkIdentity(
        candidate: UpdateCandidate,
        installed: InstalledPackageIdentity,
        downloadedApk: ApkValidationInput,
    ): ApkPreflightResult {
        if (downloadedApk.fileSizeBytes != candidate.expectedSizeBytes) {
            return ApkPreflightResult.Rejected(
                "安装包体积不匹配（预期 ${candidate.expectedSizeBytes} 字节，实测 ${downloadedApk.fileSizeBytes} 字节），已删除临时文件。",
            )
        }
        if (!downloadedApk.sha256Hex.equals(candidate.expectedSha256, ignoreCase = true)) {
            return ApkPreflightResult.Rejected("安装包 SHA-256 校验失败，内容可能被篡改或损坏，已删除临时文件。")
        }
        val digestHex = candidate.assetDigestSha256
        if (digestHex != null && !downloadedApk.sha256Hex.equals(digestHex, ignoreCase = true)) {
            return ApkPreflightResult.Rejected("安装包哈希与 GitHub Release Digest 不一致，已拒绝安装。")
        }
        if (downloadedApk.packageName != installed.packageName) {
            return ApkPreflightResult.Rejected(
                "包名不一致（安装包为 ${downloadedApk.packageName}，当前应用为 ${installed.packageName}），已阻止安装。",
            )
        }
        if (downloadedApk.versionCode <= installed.versionCode) {
            return ApkPreflightResult.Rejected(
                "该安装包版本代码 (${downloadedApk.versionCode}) 不高于当前已安装版本 (${installed.versionCode})，禁止同级或降级安装。",
            )
        }
        if (installed.signerSha256Digests.isNotEmpty()) {
            if (downloadedApk.signerSha256Digests.isEmpty()) {
                return ApkPreflightResult.Rejected("无法读取下载安装包的签名证书，已拒绝安装。")
            }
            val directMatch = downloadedApk.signerSha256Digests.any { it in installed.signerSha256Digests }
            val lineageMatch = downloadedApk.pastSignerSha256Digests.any { it in installed.signerSha256Digests }
            if (!directMatch && !lineageMatch) {
                return ApkPreflightResult.Rejected("安装包签名指纹与当前应用不一致，无法覆盖安装。")
            }
        }
        return ApkPreflightResult.Verified(
            "SHA-256、包名、versionCode (${downloadedApk.versionCode} > ${installed.versionCode}) 及签名证书指纹预检通过；最终将由系统 PackageInstaller 验签安装。",
        )
    }
}

enum class AppUpdateStage {
    IDLE,
    CHECKING,
    AVAILABLE,
    UP_TO_DATE,
    CHECK_FAILED,
    QUEUED,
    DOWNLOADING,
    WAITING_FOR_NETWORK,
    VERIFYING,
    DOWNLOAD_FAILED,
    VERIFICATION_FAILED,
    READY_TO_INSTALL,
    NEEDS_INSTALL_PERMISSION,
    INSTALLER_PENDING,
    USER_CANCELLED,
    INSTALL_FAILED,
    INSTALLED,
}
