package com.fireemblem.companion.update

import java.net.URI

enum class UpdateTransportMode(
    val id: String,
    val label: String,
    val description: String,
) {
    AUTO(
        id = "auto",
        label = "自动（直连优先，失败走代理）",
        description = "优先连接 GitHub 官方接口；直连超时或受阻时按顺序尝试配置的代理前缀。",
    ),
    DIRECT_ONLY(
        id = "direct-only",
        label = "仅官方直连",
        description = "仅通过 GitHub 官方节点发现版本与下载 APK，绝不转发请求至任何第三方前缀。",
    ),
    DIRECT_API_PROXY_APK(
        id = "direct-api-proxy-apk",
        label = "版本直连 · 代理下载 APK",
        description = "版本列表与 SHA-256 由 GitHub 官方直连确认（不可篡改），仅大文件 APK 走代理加速下载。",
    ),
    PROXY_FIRST(
        id = "proxy-first",
        label = "优先使用代理",
        description = "优先通过自定义代理访问元数据与 APK；APK 仍强制比对本机已安装应用签名与哈希。",
    ),
    ;

    companion object {
        fun fromId(raw: String?): UpdateTransportMode =
            entries.firstOrNull { it.id == raw } ?: AUTO
    }
}

enum class MetadataProvenance(val label: String, val isDirectOfficial: Boolean) {
    OFFICIAL_DIRECT("GitHub 官方直连", true),
    CACHED_OFFICIAL("已缓存官方直连结果", true),
    PROXIED_UNTRUSTED("经自定义代理发现（由应用签名验签）", false),
}

sealed interface ProxyPrefixValidation {
    data class Valid(val normalizedPrefix: String) : ProxyPrefixValidation
    data class Invalid(val reason: String) : ProxyPrefixValidation
    data object Empty : ProxyPrefixValidation
}

data class ProxyUrlPreview(
    val isConfigured: Boolean,
    val isValid: Boolean,
    val normalizedPrefix: String,
    val metadataUrlPreview: String,
    val apkUrlPreview: String,
    val validationError: String? = null,
)

object UpdateSourceUrlBuilder {
    const val DEFAULT_REPOSITORY = "renyumeng1/fireemblem-wiki-app"
    const val DEFAULT_API_ORIGIN = "https://api.github.com"
    const val DEFAULT_WEB_ORIGIN = "https://github.com"

    fun expectedApkAssetName(version: ReleaseVersion, buildVariant: String = "release"): String =
        "fireemblem-companion-${version.versionName}-${buildVariant}.apk"

    fun officialLatestReleaseApiUrl(
        repository: String = DEFAULT_REPOSITORY,
        apiOrigin: String = DEFAULT_API_ORIGIN,
    ): String = "${apiOrigin.trimEnd('/')}/repos/$repository/releases/latest"

    fun officialReleasesListApiUrl(
        repository: String = DEFAULT_REPOSITORY,
        apiOrigin: String = DEFAULT_API_ORIGIN,
        perPage: Int = 10,
    ): String = "${apiOrigin.trimEnd('/')}/repos/$repository/releases?per_page=$perPage"

    fun officialReleaseWebUrl(
        version: ReleaseVersion,
        repository: String = DEFAULT_REPOSITORY,
        webOrigin: String = DEFAULT_WEB_ORIGIN,
    ): String = "${webOrigin.trimEnd('/')}/$repository/releases/tag/${version.normalizedTag}"

    fun officialApkDownloadUrl(
        version: ReleaseVersion,
        assetName: String = expectedApkAssetName(version),
        repository: String = DEFAULT_REPOSITORY,
        webOrigin: String = DEFAULT_WEB_ORIGIN,
    ): String = "${webOrigin.trimEnd('/')}/$repository/releases/download/${version.normalizedTag}/$assetName"

    fun validateAndNormalizeProxyPrefix(raw: String?): ProxyPrefixValidation {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ProxyPrefixValidation.Empty
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) {
            return ProxyPrefixValidation.Invalid("代理前缀不能包含空格或控制字符")
        }
        val parsed = runCatching { URI(trimmed) }.getOrNull()
            ?: return ProxyPrefixValidation.Invalid("请输入合法的 HTTPS 网址前缀")
        if (!parsed.scheme.equals("https", ignoreCase = true)) {
            return ProxyPrefixValidation.Invalid("出于安全校验要求，代理前缀必须使用 https://")
        }
        if (parsed.rawUserInfo != null) {
            return ProxyPrefixValidation.Invalid("代理前缀不允许内嵌账号或密码")
        }
        if (parsed.rawFragment != null) {
            return ProxyPrefixValidation.Invalid("代理前缀不允许包含 # 锚点片段")
        }
        val host = parsed.host?.trim().orEmpty()
        if (host.isEmpty()) {
            return ProxyPrefixValidation.Invalid("代理前缀缺少有效的服务器域名")
        }
        if (!parsed.rawQuery.isNullOrEmpty()) {
            return ProxyPrefixValidation.Invalid("请提供纯路径前缀（无需附带 ? 查询参数）")
        }
        // Collapse accidental multiple trailing slashes down to exactly one `/`
        val normalized = trimmed.replace(Regex("/+$"), "") + "/"
        return ProxyPrefixValidation.Valid(normalized)
    }

    fun applyProxyPrefix(normalizedPrefix: String, officialHttpsUrl: String): String {
        val cleanPrefix = normalizedPrefix.replace(Regex("/+$"), "") + "/"
        val cleanTarget = officialHttpsUrl.trimStart('/')
        return cleanPrefix + cleanTarget
    }

    fun buildPreview(
        rawProxyPrefix: String,
        previewVersion: ReleaseVersion = ReleaseVersion(0, 3, 5),
        repository: String = DEFAULT_REPOSITORY,
    ): ProxyUrlPreview {
        val sampleApi = officialLatestReleaseApiUrl(repository)
        val sampleApk = officialApkDownloadUrl(previewVersion, repository = repository)
        return when (val check = validateAndNormalizeProxyPrefix(rawProxyPrefix)) {
            ProxyPrefixValidation.Empty -> ProxyUrlPreview(
                isConfigured = false,
                isValid = false,
                normalizedPrefix = "",
                metadataUrlPreview = sampleApi,
                apkUrlPreview = sampleApk,
            )
            is ProxyPrefixValidation.Invalid -> ProxyUrlPreview(
                isConfigured = true,
                isValid = false,
                normalizedPrefix = rawProxyPrefix.trim(),
                metadataUrlPreview = sampleApi,
                apkUrlPreview = sampleApk,
                validationError = check.reason,
            )
            is ProxyPrefixValidation.Valid -> ProxyUrlPreview(
                isConfigured = true,
                isValid = true,
                normalizedPrefix = check.normalizedPrefix,
                metadataUrlPreview = applyProxyPrefix(check.normalizedPrefix, sampleApi),
                apkUrlPreview = applyProxyPrefix(check.normalizedPrefix, sampleApk),
            )
        }
    }

    /**
     * Checks that an asset download URL points back strictly to official GitHub releases hosts
     * (never an arbitrary external executable host injected into metadata).
     */
    fun isTrustedOfficialAssetUrl(url: String, allowedHosts: Set<String> = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host in allowedHosts
    }
}
