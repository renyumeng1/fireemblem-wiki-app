package com.fireemblem.companion.update

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal sealed interface ReleaseCheckOutcome {
    data class Available(
        val candidate: UpdateCandidate,
        val etag: String?,
    ) : ReleaseCheckOutcome

    data class UpToDate(
        val latestCandidate: UpdateCandidate?,
        val etag: String?,
        val checkedAtMs: Long,
    ) : ReleaseCheckOutcome

    data class RateLimited(
        val retryAfterUntilMs: Long,
        val message: String,
    ) : ReleaseCheckOutcome

    data class Failed(
        val message: String,
    ) : ReleaseCheckOutcome
}

internal data class ConnectivityProbeReport(
    val apiReachable: Boolean,
    val apiMessage: String,
    val apkReachable: Boolean,
    val apkMessage: String,
) {
    val allOk: Boolean get() = apiReachable && apkReachable
}

internal class OkHttpReleaseClient(
    private val client: OkHttpClient = defaultHttpClient(),
    private val repository: String = UpdateSourceUrlBuilder.DEFAULT_REPOSITORY,
    private val apiOrigin: String = UpdateSourceUrlBuilder.DEFAULT_API_ORIGIN,
    private val webOrigin: String = UpdateSourceUrlBuilder.DEFAULT_WEB_ORIGIN,
    private val allowedAssetHosts: Set<String> = DEFAULT_ALLOWED_HOSTS,
    private val buildVariant: String = "release",
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun checkForUpdate(
        settings: AppUpdateSettings,
        installedVersion: ReleaseVersion,
        nowMs: Long = System.currentTimeMillis(),
        allowConditionalEtag: Boolean = true,
    ): ReleaseCheckOutcome {
        val proxyValidation = UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix(settings.customProxyPrefix)
        val validProxy = (proxyValidation as? ProxyPrefixValidation.Valid)?.normalizedPrefix

        val metadataAttempts: List<Pair<MetadataProvenance, String?>> = when (settings.transportMode) {
            UpdateTransportMode.DIRECT_ONLY, UpdateTransportMode.DIRECT_API_PROXY_APK ->
                listOf(MetadataProvenance.OFFICIAL_DIRECT to null)
            UpdateTransportMode.AUTO ->
                listOfNotNull(
                    MetadataProvenance.OFFICIAL_DIRECT to null,
                    validProxy?.let { MetadataProvenance.PROXIED_UNTRUSTED to it },
                )
            UpdateTransportMode.PROXY_FIRST ->
                listOfNotNull(
                    validProxy?.let { MetadataProvenance.PROXIED_UNTRUSTED to it },
                    MetadataProvenance.OFFICIAL_DIRECT to null,
                )
        }

        val errors = mutableListOf<String>()
        for ((provenance, proxyPrefix) in metadataAttempts) {
            val result = tryFetchFromEndpoint(
                provenance = provenance,
                proxyPrefix = proxyPrefix,
                settings = settings,
                installedVersion = installedVersion,
                nowMs = nowMs,
                allowConditionalEtag = allowConditionalEtag && proxyPrefix == null,
            )
            when (result) {
                is ReleaseCheckOutcome.Available,
                is ReleaseCheckOutcome.UpToDate,
                is ReleaseCheckOutcome.RateLimited -> return result
                is ReleaseCheckOutcome.Failed -> errors += result.message
            }
        }
        return ReleaseCheckOutcome.Failed(
            if (errors.isEmpty()) "检查版本失败（GitHub API 不可达）"
            else "检查版本失败（GitHub API 不可达）：${errors.joinToString("；")}",
        )
    }

    private fun tryFetchFromEndpoint(
        provenance: MetadataProvenance,
        proxyPrefix: String?,
        settings: AppUpdateSettings,
        installedVersion: ReleaseVersion,
        nowMs: Long,
        allowConditionalEtag: Boolean,
    ): ReleaseCheckOutcome {
        val officialLatestUrl = UpdateSourceUrlBuilder.officialLatestReleaseApiUrl(repository, apiOrigin)
        val requestLatestUrl = if (proxyPrefix != null) {
            UpdateSourceUrlBuilder.applyProxyPrefix(proxyPrefix, officialLatestUrl)
        } else {
            officialLatestUrl
        }
        val latestReq = Request.Builder()
            .url(requestLatestUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "FireEmblemCompanion-Updater")
            .apply {
                if (allowConditionalEtag && !settings.lastEtag.isNullOrBlank()) {
                    header("If-None-Match", settings.lastEtag)
                }
            }
            .build()

        val releases = mutableListOf<RemoteReleaseRecord>()
        var responseEtag: String? = settings.lastEtag
        try {
            client.newCall(latestReq).execute().use { resp ->
                if (resp.code == 304 && settings.cachedCandidate != null) {
                    val cached = settings.cachedCandidate
                    return if (cached.version > installedVersion) {
                        ReleaseCheckOutcome.Available(cached, resp.header("ETag") ?: settings.lastEtag)
                    } else {
                        ReleaseCheckOutcome.UpToDate(cached, resp.header("ETag") ?: settings.lastEtag, nowMs)
                    }
                }
                if (resp.code == 429 || (resp.code == 403 && resp.header("X-RateLimit-Remaining") == "0")) {
                    return rateLimitOutcome(resp, nowMs)
                }
                if (resp.isSuccessful) {
                    responseEtag = resp.header("ETag") ?: responseEtag
                    val body = readBoundedText(resp, MAX_METADATA_BYTES)
                    parseSingleRelease(json.parseToJsonElement(body))?.let { releases += it }
                }
            }
        } catch (e: IOException) {
            return ReleaseCheckOutcome.Failed("${provenance.label} 连接超时或失败 (${e.javaClass.simpleName})")
        } catch (e: Exception) {
            return ReleaseCheckOutcome.Failed("${provenance.label} 元数据解析异常 (${e.message ?: "invalid"})")
        }

        // Evaluate /releases/latest first; if latest was literal alias/prerelease/lacks asset, query bounded list
        val directChecksums = fetchChecksumsFor(releases, proxyPrefix)
        val initialSelection = GitHubReleaseSelector.selectBestCandidate(
            releases = releases,
            checksumsByReleaseId = directChecksums,
            repository = repository,
            provenance = provenance,
            fetchedAtMs = nowMs,
            allowedAssetHosts = allowedAssetHosts,
            buildVariant = buildVariant,
        )
        val finalSelection = if (initialSelection is CandidateResolutionResult.Selected) {
            initialSelection
        } else {
            val officialListUrl = UpdateSourceUrlBuilder.officialReleasesListApiUrl(repository, apiOrigin)
            val requestListUrl = if (proxyPrefix != null) {
                UpdateSourceUrlBuilder.applyProxyPrefix(proxyPrefix, officialListUrl)
            } else {
                officialListUrl
            }
            val listReq = Request.Builder()
                .url(requestListUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "FireEmblemCompanion-Updater")
                .build()
            val listReleases = try {
                client.newCall(listReq).execute().use { resp ->
                    if (resp.code == 429 || (resp.code == 403 && resp.header("X-RateLimit-Remaining") == "0")) {
                        return rateLimitOutcome(resp, nowMs)
                    }
                    if (!resp.isSuccessful) {
                        return ReleaseCheckOutcome.Failed("${provenance.label} HTTP ${resp.code}")
                    }
                    val body = readBoundedText(resp, MAX_METADATA_BYTES)
                    parseReleaseList(json.parseToJsonElement(body))
                }
            } catch (e: IOException) {
                return ReleaseCheckOutcome.Failed("${provenance.label} 列表查询失败 (${e.javaClass.simpleName})")
            } catch (e: Exception) {
                return ReleaseCheckOutcome.Failed("${provenance.label} 列表解析异常")
            }
            val listChecksums = fetchChecksumsFor(listReleases, proxyPrefix)
            GitHubReleaseSelector.selectBestCandidate(
                releases = listReleases,
                checksumsByReleaseId = listChecksums,
                repository = repository,
                provenance = provenance,
                fetchedAtMs = nowMs,
                allowedAssetHosts = allowedAssetHosts,
                buildVariant = buildVariant,
            )
        }

        return when (finalSelection) {
            is CandidateResolutionResult.Selected -> {
                val cand = finalSelection.candidate
                if (cand.version > installedVersion) {
                    ReleaseCheckOutcome.Available(cand, responseEtag)
                } else {
                    ReleaseCheckOutcome.UpToDate(cand, responseEtag, nowMs)
                }
            }
            CandidateResolutionResult.NoEligibleStableRelease ->
                ReleaseCheckOutcome.UpToDate(null, responseEtag, nowMs)
            is CandidateResolutionResult.Rejected ->
                ReleaseCheckOutcome.Failed(finalSelection.reason)
        }
    }

    fun probeConnectivity(
        settings: AppUpdateSettings,
        knownCandidate: UpdateCandidate? = null,
        probeVersion: ReleaseVersion = ReleaseVersion(0, 3, 5),
    ): ConnectivityProbeReport {
        val proxyVal = UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix(settings.customProxyPrefix)
        val validProxy = (proxyVal as? ProxyPrefixValidation.Valid)?.normalizedPrefix
        if (settings.transportMode == UpdateTransportMode.PROXY_FIRST && validProxy == null) {
            return ConnectivityProbeReport(
                apiReachable = false,
                apiMessage = "检查版本失败：已选择优先代理，但尚未配置有效的 HTTPS 代理前缀",
                apkReachable = false,
                apkMessage = "下载 APK 失败：缺少有效代理前缀",
            )
        }

        val officialApi = UpdateSourceUrlBuilder.officialLatestReleaseApiUrl(repository, apiOrigin)
        val apiUrl = when (settings.transportMode) {
            UpdateTransportMode.PROXY_FIRST -> if (validProxy != null) UpdateSourceUrlBuilder.applyProxyPrefix(validProxy, officialApi) else officialApi
            else -> officialApi
        }
        var apiOk = false
        var apiMsg = "检查版本失败（GitHub API 不可达）"
        try {
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "FireEmblemCompanion-Updater")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 404) {
                    apiOk = true
                    apiMsg = "版本接口连通正常（HTTP ${resp.code}）"
                } else {
                    apiMsg = "检查版本失败（GitHub API 返回 HTTP ${resp.code}）"
                }
            }
        } catch (e: IOException) {
            apiMsg = "检查版本失败（GitHub API 不可达：${e.javaClass.simpleName}）"
        }

        val sampleOfficialApk = knownCandidate?.officialApkUrl
            ?: UpdateSourceUrlBuilder.officialApkDownloadUrl(probeVersion, repository = repository, webOrigin = webOrigin)
        val apkUrl = when (settings.transportMode) {
            UpdateTransportMode.DIRECT_API_PROXY_APK, UpdateTransportMode.PROXY_FIRST ->
                if (validProxy != null) UpdateSourceUrlBuilder.applyProxyPrefix(validProxy, sampleOfficialApk) else sampleOfficialApk
            else -> sampleOfficialApk
        }
        var apkOk = false
        var apkMsg = "下载 APK 失败（节点未响应）"
        try {
            val req = Request.Builder()
                .url(apkUrl)
                .header("Range", "bytes=0-0")
                .header("User-Agent", "FireEmblemCompanion-Updater")
                .build()
            client.newCall(req).execute().use { resp ->
                when {
                    resp.code in 200..299 || resp.code == 416 -> {
                        apkOk = true
                        apkMsg = "APK 下载通道可达（HTTP ${resp.code}）"
                    }
                    resp.code == 404 -> {
                        apkOk = true
                        apkMsg = "下载域名可连通（测试地址暂未发布文件：HTTP 404）"
                    }
                    else -> {
                        apkMsg = "下载 APK 失败（节点返回 HTTP ${resp.code}）"
                    }
                }
            }
        } catch (e: IOException) {
            apkMsg = "下载 APK 失败（下载节点不可达：${e.javaClass.simpleName}）"
        }

        return ConnectivityProbeReport(
            apiReachable = apiOk,
            apiMessage = apiMsg,
            apkReachable = apkOk,
            apkMessage = apkMsg,
        )
    }

    private fun rateLimitOutcome(resp: Response, nowMs: Long): ReleaseCheckOutcome.RateLimited {
        val retrySec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(30L, 3600L) ?: 300L
        return ReleaseCheckOutcome.RateLimited(
            retryAfterUntilMs = nowMs + retrySec * 1000L,
            message = "GitHub 请求频率受限，请在 ${retrySec} 秒后重试",
        )
    }

    private fun fetchChecksumsFor(
        releases: List<RemoteReleaseRecord>,
        proxyPrefix: String?,
    ): Map<Long, String> {
        val result = linkedMapOf<Long, String>()
        for (rel in releases) {
            if (rel.isDraft || rel.isPrerelease) continue
            val parsedVer = ReleaseVersion.parse(rel.tagName) ?: continue
            val expectedApk = UpdateSourceUrlBuilder.expectedApkAssetName(parsedVer, buildVariant)
            if (rel.assets.none { it.name == expectedApk }) continue
            val sumAsset = rel.assets.firstOrNull { it.name == "SHA256SUMS.txt" } ?: continue
            if (!UpdateSourceUrlBuilder.isTrustedOfficialAssetUrl(sumAsset.downloadUrl, allowedAssetHosts)) continue
            val reqUrl = if (proxyPrefix != null) {
                UpdateSourceUrlBuilder.applyProxyPrefix(proxyPrefix, sumAsset.downloadUrl)
            } else {
                sumAsset.downloadUrl
            }
            val req = Request.Builder()
                .url(reqUrl)
                .header("User-Agent", "FireEmblemCompanion-Updater")
                .build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        result[rel.id] = readBoundedText(resp, MAX_CHECKSUMS_BYTES)
                    }
                }
            }
            if (rel.id in result) break
        }
        return result
    }

    private fun readBoundedText(resp: Response, maxBytes: Int): String {
        val source = resp.body?.source() ?: return ""
        val buffer = okio.Buffer()
        var remaining = maxBytes.toLong()
        while (remaining > 0L) {
            val read = source.read(buffer, minOf(remaining, 16384L))
            if (read == -1L) break
            remaining -= read
        }
        return buffer.readUtf8()
    }

    private fun parseSingleRelease(element: JsonElement): RemoteReleaseRecord? {
        val obj = element as? JsonObject ?: return null
        val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return null
        val tagName = obj["tag_name"]?.jsonPrimitive?.content.orEmpty()
        val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
        val htmlUrl = obj["html_url"]?.jsonPrimitive?.content.orEmpty()
        val body = obj["body"]?.jsonPrimitive?.content.orEmpty()
        val isDraft = obj["draft"]?.jsonPrimitive?.booleanOrNull ?: false
        val isPrerelease = obj["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false
        val publishedAt = obj["published_at"]?.jsonPrimitive?.content
        val assets = (obj["assets"] as? JsonArray)?.mapNotNull { item ->
            val a = item as? JsonObject ?: return@mapNotNull null
            val aid = a["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val aname = a["name"]?.jsonPrimitive?.content.orEmpty()
            val url = a["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
            val size = a["size"]?.jsonPrimitive?.longOrNull ?: 0L
            val digest = a["digest"]?.jsonPrimitive?.content
            RemoteReleaseAsset(aid, aname, url, size, digest)
        }.orEmpty()
        return RemoteReleaseRecord(
            id = id,
            tagName = tagName,
            name = name,
            htmlUrl = htmlUrl,
            body = body,
            isDraft = isDraft,
            isPrerelease = isPrerelease,
            publishedAtIso = publishedAt,
            assets = assets,
        )
    }

    private fun parseReleaseList(element: JsonElement): List<RemoteReleaseRecord> {
        val arr = element as? JsonArray ?: return emptyList()
        return arr.mapNotNull(::parseSingleRelease)
    }

    companion object {
        private const val MAX_METADATA_BYTES = 2 * 1024 * 1024
        private const val MAX_CHECKSUMS_BYTES = 256 * 1024
        val DEFAULT_ALLOWED_HOSTS = setOf(
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
        )

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
