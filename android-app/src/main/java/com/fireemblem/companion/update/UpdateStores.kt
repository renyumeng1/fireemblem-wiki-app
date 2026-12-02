package com.fireemblem.companion.update

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Environment
import android.os.StatFs
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.lng(key: String): Long? =
    (this[key] as? JsonPrimitive)?.longOrNull

private fun JsonObject.intVal(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull

private fun JsonObject.boolVal(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull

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

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("repository", repository)
        put("versionName", versionName)
        put("releaseId", releaseId)
        put("assetId", assetId)
        put("assetName", assetName)
        put("expectedSizeBytes", expectedSizeBytes)
        put("expectedSha256", expectedSha256)
        assetDigestSha256?.let { put("assetDigestSha256", it) }
        put("officialApkUrl", officialApkUrl)
        officialChecksumUrl?.let { put("officialChecksumUrl", it) }
        put("htmlUrl", htmlUrl)
        put("cleanReleaseNotesMarkdown", cleanReleaseNotesMarkdown)
        put("rawReleaseNotes", rawReleaseNotes)
        put("provenanceName", provenanceName)
        put("fetchedAtMs", fetchedAtMs)
        publishedAtIso?.let { put("publishedAtIso", it) }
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

        fun fromJsonObject(obj: JsonObject): CachedCandidatePayload? {
            val repo = obj.str("repository") ?: return null
            val versionName = obj.str("versionName") ?: return null
            val assetName = obj.str("assetName") ?: return null
            val expectedSha256 = obj.str("expectedSha256") ?: return null
            val officialApkUrl = obj.str("officialApkUrl") ?: return null
            return CachedCandidatePayload(
                repository = repo,
                versionName = versionName,
                releaseId = obj.lng("releaseId") ?: 0L,
                assetId = obj.lng("assetId") ?: 0L,
                assetName = assetName,
                expectedSizeBytes = obj.lng("expectedSizeBytes") ?: 0L,
                expectedSha256 = expectedSha256,
                assetDigestSha256 = obj.str("assetDigestSha256"),
                officialApkUrl = officialApkUrl,
                officialChecksumUrl = obj.str("officialChecksumUrl"),
                htmlUrl = obj.str("htmlUrl").orEmpty(),
                cleanReleaseNotesMarkdown = obj.str("cleanReleaseNotesMarkdown").orEmpty(),
                rawReleaseNotes = obj.str("rawReleaseNotes").orEmpty(),
                provenanceName = obj.str("provenanceName") ?: MetadataProvenance.CACHED_OFFICIAL.name,
                fetchedAtMs = obj.lng("fetchedAtMs") ?: 0L,
                publishedAtIso = obj.str("publishedAtIso"),
            )
        }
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

    @Synchronized
    fun read(): AppUpdateSettings {
        val rawCandidate = prefs.getString(KEY_CACHED_CANDIDATE, null)
        val cached = rawCandidate?.let { raw ->
            runCatching {
                val obj = Json.parseToJsonElement(raw).jsonObject
                CachedCandidatePayload.fromJsonObject(obj)?.toDomain()
            }.getOrNull()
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
                CachedCandidatePayload.fromDomain(next.cachedCandidate).toJsonObject().toString(),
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

    fun toJsonObject(): JsonObject = buildJsonObject {
        put("jobId", jobId)
        put("releaseId", releaseId)
        put("assetId", assetId)
        put("versionName", versionName)
        put("assetName", assetName)
        put("expectedSizeBytes", expectedSizeBytes)
        put("expectedSha256", expectedSha256)
        assetDigestSha256?.let { put("assetDigestSha256", it) }
        put("provenanceName", provenanceName)
        put("officialApkUrl", officialApkUrl)
        put("downloadManagerId", downloadManagerId)
        put("sourceSequence", buildJsonArray { sourceSequence.forEach { add(JsonPrimitive(it)) } })
        put("attemptIndex", attemptIndex)
        put("activeSourceLabel", activeSourceLabel)
        put("allowMetered", allowMetered)
        externalSubPath?.let { put("externalSubPath", it) }
        stagedApkPath?.let { put("stagedApkPath", it) }
        put("stagedVersionCode", stagedVersionCode)
        put("installerSessionId", installerSessionId)
        put("stageName", stageName)
        put("downloadedBytes", downloadedBytes)
        put("totalBytes", totalBytes)
        verificationSummary?.let { put("verificationSummary", it) }
        errorMessage?.let { put("errorMessage", it) }
        put("updatedAtMs", updatedAtMs)
    }

    companion object {
        fun fromJsonObject(obj: JsonObject): PersistedUpdateJob? {
            val jobId = obj.str("jobId") ?: return null
            val versionName = obj.str("versionName") ?: return null
            val assetName = obj.str("assetName") ?: return null
            val expectedSha256 = obj.str("expectedSha256") ?: return null
            val officialApkUrl = obj.str("officialApkUrl") ?: return null
            val seq = (obj["sourceSequence"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                .orEmpty()
            return PersistedUpdateJob(
                jobId = jobId,
                releaseId = obj.lng("releaseId") ?: 0L,
                assetId = obj.lng("assetId") ?: 0L,
                versionName = versionName,
                assetName = assetName,
                expectedSizeBytes = obj.lng("expectedSizeBytes") ?: 0L,
                expectedSha256 = expectedSha256,
                assetDigestSha256 = obj.str("assetDigestSha256"),
                provenanceName = obj.str("provenanceName") ?: MetadataProvenance.CACHED_OFFICIAL.name,
                officialApkUrl = officialApkUrl,
                downloadManagerId = obj.lng("downloadManagerId") ?: -1L,
                sourceSequence = seq,
                attemptIndex = obj.intVal("attemptIndex") ?: 0,
                activeSourceLabel = obj.str("activeSourceLabel").orEmpty(),
                allowMetered = obj.boolVal("allowMetered") ?: false,
                externalSubPath = obj.str("externalSubPath"),
                stagedApkPath = obj.str("stagedApkPath"),
                stagedVersionCode = obj.lng("stagedVersionCode") ?: 0L,
                installerSessionId = obj.intVal("installerSessionId") ?: -1,
                stageName = obj.str("stageName") ?: AppUpdateStage.IDLE.name,
                downloadedBytes = obj.lng("downloadedBytes") ?: 0L,
                totalBytes = obj.lng("totalBytes") ?: 0L,
                verificationSummary = obj.str("verificationSummary"),
                errorMessage = obj.str("errorMessage"),
                updatedAtMs = obj.lng("updatedAtMs") ?: System.currentTimeMillis(),
            )
        }
    }
}

internal class UpdateJobStore(context: Context) {
    private val baseDir: File = File(context.applicationContext.noBackupFilesDir, "updater").apply { mkdirs() }
    private val jobFile: File = File(baseDir, "active_job.json")

    @Synchronized
    fun read(): PersistedUpdateJob? {
        if (!jobFile.isFile) return null
        return runCatching {
            val obj = Json.parseToJsonElement(jobFile.readText(Charsets.UTF_8)).jsonObject
            PersistedUpdateJob.fromJsonObject(obj)
        }.getOrNull()
    }

    @Synchronized
    fun write(job: PersistedUpdateJob) {
        baseDir.mkdirs()
        val stamped = job.copy(updatedAtMs = System.currentTimeMillis())
        val tmp = File(baseDir, "active_job.json.tmp")
        tmp.writeText(stamped.toJsonObject().toString(), Charsets.UTF_8)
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
