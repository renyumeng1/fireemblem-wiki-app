package com.fireemblem.companion.update

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Environment
import android.os.StatFs
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class CachedCandidatePayload(
    val repository: String,
    val versionName: String,
    val releaseId: Long,
    val assetId: Long,
    val assetName: String,
    val expectedSizeBytes: Long,
    val expectedSha256: String,
    val assetDigestSha256: String? = null,
    val officialApkUrl: String,
    val officialChecksumUrl: String? = null,
    val htmlUrl: String,
    val cleanReleaseNotesMarkdown: String,
    val rawReleaseNotes: String,
    val provenanceName: String,
    val fetchedAtMs: Long,
    val publishedAtIso: String? = null,
) {
    fun toDomain(): UpdateCandidate? {
        val ver = ReleaseVersion.parse(versionName) ?: return null
        val prov = runCatching { MetadataProvenance.valueOf(provenanceName) }
            .getOrDefault(MetadataProvenance.CACHED_OFFICIAL)
        return UpdateCandidate(
            repository = repository,
            version = ver,
            releaseId = releaseId,
            assetId = assetId,
            assetName = assetName,
            expectedSizeBytes = expectedSizeBytes,
            expectedSha256 = expectedSha256,
            assetDigestSha256 = assetDigestSha256,
            officialApkUrl = officialApkUrl,
            officialChecksumUrl = officialChecksumUrl,
            htmlUrl = htmlUrl,
            cleanReleaseNotesMarkdown = cleanReleaseNotesMarkdown,
            rawReleaseNotes = rawReleaseNotes,
            provenance = prov,
            fetchedAtMs = fetchedAtMs,
            publishedAtIso = publishedAtIso,
        )
    }

    companion object {
        fun fromDomain(candidate: UpdateCandidate): CachedCandidatePayload = CachedCandidatePayload(
            repository = candidate.repository,
            versionName = candidate.version.versionName,
            releaseId = candidate.releaseId,
            assetId = candidate.assetId,
            assetName = candidate.assetName,
            expectedSizeBytes = candidate.expectedSizeBytes,
            expectedSha256 = candidate.expectedSha256,
            assetDigestSha256 = candidate.assetDigestSha256,
            officialApkUrl = candidate.officialApkUrl,
            officialChecksumUrl = candidate.officialChecksumUrl,
            htmlUrl = candidate.htmlUrl,
            cleanReleaseNotesMarkdown = candidate.cleanReleaseNotesMarkdown,
            rawReleaseNotes = candidate.rawReleaseNotes,
            provenanceName = candidate.provenance.name,
            fetchedAtMs = candidate.fetchedAtMs,
            publishedAtIso = candidate.publishedAtIso,
        )
    }
}

internal data class AppUpdateSettings(
    val autoCheckEnabled: Boolean = true,
    val transportMode: UpdateTransportMode = UpdateTransportMode.AUTO,
    val customProxyPrefix: String = "",
    val ignoredVersionName: String? = null,
    val lastAutomaticAttemptAtMs: Long = 0L,
    val lastSuccessfulCheckAtMs: Long = 0L,
    val retryAfterUntilMs: Long = 0L,
    val lastEtag: String? = null,
    val cachedCandidate: UpdateCandidate? = null,
)

internal class UpdateSettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun read(): AppUpdateSettings {
        val rawCandidate = prefs.getString(KEY_CACHED_CANDIDATE, null)
        val cached = rawCandidate?.let {
            runCatching { json.decodeFromString<CachedCandidatePayload>(it).toDomain() }.getOrNull()
        }
        return AppUpdateSettings(
            autoCheckEnabled = prefs.getBoolean(KEY_AUTO_CHECK, true),
            transportMode = UpdateTransportMode.fromId(prefs.getString(KEY_TRANSPORT_MODE, null)),
            customProxyPrefix = prefs.getString(KEY_PROXY_PREFIX, "").orEmpty(),
            ignoredVersionName = prefs.getString(KEY_IGNORED_VERSION, null)?.takeIf { it.isNotBlank() },
            lastAutomaticAttemptAtMs = prefs.getLong(KEY_LAST_AUTO_ATTEMPT, 0L),
            lastSuccessfulCheckAtMs = prefs.getLong(KEY_LAST_SUCCESS_CHECK, 0L),
            retryAfterUntilMs = prefs.getLong(KEY_RETRY_AFTER_UNTIL, 0L),
            lastEtag = prefs.getString(KEY_LAST_ETAG, null)?.takeIf { it.isNotBlank() },
            cachedCandidate = cached,
        )
    }

    @Synchronized
    @SuppressLint("ApplySharedPref", "UseKtx")
    fun update(transform: (AppUpdateSettings) -> AppUpdateSettings): AppUpdateSettings {
        val next = transform(read())
        val editor = prefs.edit()
            .putBoolean(KEY_AUTO_CHECK, next.autoCheckEnabled)
            .putString(KEY_TRANSPORT_MODE, next.transportMode.id)
            .putString(KEY_PROXY_PREFIX, next.customProxyPrefix)
            .putString(KEY_IGNORED_VERSION, next.ignoredVersionName)
            .putLong(KEY_LAST_AUTO_ATTEMPT, next.lastAutomaticAttemptAtMs)
            .putLong(KEY_LAST_SUCCESS_CHECK, next.lastSuccessfulCheckAtMs)
            .putLong(KEY_RETRY_AFTER_UNTIL, next.retryAfterUntilMs)
            .putString(KEY_LAST_ETAG, next.lastEtag)
        if (next.cachedCandidate != null) {
            editor.putString(
                KEY_CACHED_CANDIDATE,
                json.encodeToString(CachedCandidatePayload.fromDomain(next.cachedCandidate)),
            )
        } else {
            editor.remove(KEY_CACHED_CANDIDATE)
        }
        editor.commit()
        return next
    }

    companion object {
        private const val PREFS_NAME = "app_updater_settings_v1"
        private const val KEY_AUTO_CHECK = "auto_check_enabled"
        private const val KEY_TRANSPORT_MODE = "transport_mode"
        private const val KEY_PROXY_PREFIX = "custom_proxy_prefix"
        private const val KEY_IGNORED_VERSION = "ignored_version_name"
        private const val KEY_LAST_AUTO_ATTEMPT = "last_auto_attempt_at_ms"
        private const val KEY_LAST_SUCCESS_CHECK = "last_success_check_at_ms"
        private const val KEY_RETRY_AFTER_UNTIL = "retry_after_until_ms"
        private const val KEY_LAST_ETAG = "last_etag"
        private const val KEY_CACHED_CANDIDATE = "cached_candidate_json"
    }
}

@Serializable
internal data class PersistedUpdateJob(
    val jobId: String,
    val releaseId: Long,
    val assetId: Long,
    val versionName: String,
    val assetName: String,
    val expectedSizeBytes: Long,
    val expectedSha256: String,
    val assetDigestSha256: String? = null,
    val provenanceName: String,
    val officialApkUrl: String,
    val downloadManagerId: Long = -1L,
    val sourceSequence: List<String> = emptyList(),
    val attemptIndex: Int = 0,
    val activeSourceLabel: String = "",
    val allowMetered: Boolean = false,
    val externalSubPath: String? = null,
    val stagedApkPath: String? = null,
    val stagedVersionCode: Long = 0L,
    val installerSessionId: Int = -1,
    val stageName: String = AppUpdateStage.IDLE.name,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val verificationSummary: String? = null,
    val errorMessage: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val stage: AppUpdateStage
        get() = runCatching { AppUpdateStage.valueOf(stageName) }.getOrDefault(AppUpdateStage.IDLE)
}

internal class UpdateJobStore(context: Context) {
    private val baseDir: File = File(context.applicationContext.noBackupFilesDir, "updater").apply { mkdirs() }
    private val jobFile: File = File(baseDir, "active_job.json")
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun read(): PersistedUpdateJob? {
        if (!jobFile.isFile) return null
        return runCatching {
            json.decodeFromString<PersistedUpdateJob>(jobFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    @Synchronized
    fun write(job: PersistedUpdateJob) {
        baseDir.mkdirs()
        val tmp = File(baseDir, "active_job.json.tmp")
        tmp.writeText(json.encodeToString(job.copy(updatedAtMs = System.currentTimeMillis())), Charsets.UTF_8)
        if (!tmp.renameTo(jobFile)) {
            jobFile.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
            tmp.delete()
        }
    }

    @Synchronized
    fun clear() {
        runCatching { jobFile.delete() }
        runCatching { File(baseDir, "active_job.json.tmp").delete() }
    }
}

internal object UpdateStorageHelper {
    const val EXTERNAL_SUBDIR = "fe-updates"

    fun stagedDir(context: Context): File =
        File(context.applicationContext.noBackupFilesDir, "updater/staged").apply { mkdirs() }

    fun externalDownloadDir(context: Context): File? =
        context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { root ->
            File(root, EXTERNAL_SUBDIR).apply { mkdirs() }
        }

    fun availableInternalBytes(context: Context): Long =
        runCatching { StatFs(stagedDir(context).absolutePath).availableBytes }.getOrDefault(0L)

    fun calculateCacheBytes(context: Context): Long {
        var total = 0L
        stagedDir(context).walkTopDown().filter { it.isFile }.forEach { total += it.length() }
        externalDownloadDir(context)?.walkTopDown()?.filter { it.isFile }?.forEach { total += it.length() }
        return total
    }

    fun clearUpdateCache(context: Context, preserveStagedPath: String? = null) {
        val preserved = preserveStagedPath?.let { File(it).canonicalPath }
        stagedDir(context).walkTopDown().filter { it.isFile }.forEach { f ->
            if (preserved == null || f.canonicalPath != preserved) {
                runCatching { f.delete() }
            }
        }
        externalDownloadDir(context)?.walkTopDown()?.filter { it.isFile }?.forEach { f ->
            runCatching { f.delete() }
        }
    }

    fun sha256AndSize(file: File): Pair<String, Long> {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        val buffer = ByteArray(16 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                total += read
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return hex to total
    }
}
