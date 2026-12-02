package com.fireemblem.companion.update

data class RemoteReleaseAsset(
    val id: Long,
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val digest: String? = null,
)

data class RemoteReleaseRecord(
    val id: Long,
    val tagName: String,
    val name: String,
    val htmlUrl: String,
    val body: String,
    val isDraft: Boolean,
    val isPrerelease: Boolean,
    val publishedAtIso: String? = null,
    val assets: List<RemoteReleaseAsset>,
)

data class UpdateCandidate(
    val repository: String,
    val version: ReleaseVersion,
    val releaseId: Long,
    val assetId: Long,
    val assetName: String,
    val expectedSizeBytes: Long,
    val expectedSha256: String,
    val assetDigestSha256: String?,
    val officialApkUrl: String,
    val officialChecksumUrl: String?,
    val htmlUrl: String,
    val cleanReleaseNotesMarkdown: String,
    val rawReleaseNotes: String,
    val provenance: MetadataProvenance,
    val fetchedAtMs: Long,
    val publishedAtIso: String? = null,
)

sealed interface CandidateResolutionResult {
    data class Selected(val candidate: UpdateCandidate) : CandidateResolutionResult
    data object NoEligibleStableRelease : CandidateResolutionResult
    data class Rejected(val reason: String) : CandidateResolutionResult
}

object ReleaseNotesSanitizer {
    private val HTML_COMMENT_REGEX = Regex("""<!--.*?-->""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val PREVIEW_GALLERY_SECTION_REGEX = Regex(
        """(?m)^#{1,4}\s*实机界面预览\s*\n(?:(?!^#{1,4}\s+).)*""",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )
    private val HTML_TABLE_REGEX = Regex("""<table\b[^>]*>.*?</table>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val MARKDOWN_IMAGE_LINE_REGEX = Regex("""(?m)^\s*!\[[^\]]*]\([^)\n]+\)\s*$""")
    private val TRAILING_SHA_SECTION_REGEX = Regex(
        """(?m)^#{1,3}\s*安装包\s*SHA-?256\s*校验\s*\n```[^\n]*\n.*?\n```\s*""",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )
    private val MULTI_BLANK_LINES_REGEX = Regex("""\n{3,}""")

    /**
     * Removes machine-readable HTML comments (such as `<!-- build-inputs: ... -->`),
     * HTML screenshot preview tables meant for GitHub Release web pages, and raw SHA256SUMS dumps
     * duplicating the dedicated collapsible verification block.
     */
    fun sanitize(rawBody: String?): String {
        if (rawBody.isNullOrBlank()) return ""
        val withoutComments = HTML_COMMENT_REGEX.replace(rawBody.replace("\r\n", "\n"), "")
        val withoutPreviewGallery = PREVIEW_GALLERY_SECTION_REGEX.replace(withoutComments, "")
        val withoutHtmlTables = HTML_TABLE_REGEX.replace(withoutPreviewGallery, "")
        val withoutStandaloneImages = MARKDOWN_IMAGE_LINE_REGEX.replace(withoutHtmlTables, "")
        val withoutShaDump = TRAILING_SHA_SECTION_REGEX.replace(withoutStandaloneImages, "")
        return MULTI_BLANK_LINES_REGEX.replace(withoutShaDump, "\n\n").trim()
    }
}

object ChecksumsParser {
    private val HEX_64_REGEX = Regex("""^[0-9a-f]{64}$""")
    private val LINE_REGEX = Regex("""^\s*([0-9a-fA-F]{64})\s+\*?(.+?)\s*$""")

    fun parseSha256Sums(text: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        text.lines().forEach { line ->
            val match = LINE_REGEX.matchEntire(line) ?: return@forEach
            val hex = match.groupValues[1].lowercase()
            val file = match.groupValues[2].substringAfterLast('/').trim()
            if (file.isNotEmpty() && file !in result) {
                result[file] = hex
            }
        }
        return result
    }

    fun parseAssetDigestSha256(digest: String?): String? {
        val clean = digest?.trim().orEmpty()
        if (!clean.startsWith("sha256:", ignoreCase = true)) return null
        val hex = clean.substringAfter(':').trim().lowercase()
        return hex.takeIf { HEX_64_REGEX.matches(it) }
    }
}

object GitHubReleaseSelector {
    fun selectBestCandidate(
        releases: List<RemoteReleaseRecord>,
        checksumsByReleaseId: Map<Long, String>,
        repository: String,
        provenance: MetadataProvenance,
        fetchedAtMs: Long,
        allowedAssetHosts: Set<String> = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com"),
        buildVariant: String = "release",
    ): CandidateResolutionResult {
        val eligible = releases.mapNotNull { rel ->
            if (rel.isDraft || rel.isPrerelease) return@mapNotNull null
            val version = ReleaseVersion.parse(rel.tagName) ?: return@mapNotNull null
            version to rel
        }.sortedByDescending { it.first }

        if (eligible.isEmpty()) {
            return CandidateResolutionResult.NoEligibleStableRelease
        }

        var lastRejection: String? = null
        for ((version, rel) in eligible) {
            val expectedName = UpdateSourceUrlBuilder.expectedApkAssetName(version, buildVariant)
            val apkMatches = rel.assets.filter { it.name == expectedName }
            if (apkMatches.isEmpty()) {
                lastRejection = "版本 ${version.normalizedTag} 缺少预期的安装包 $expectedName"
                continue
            }
            if (apkMatches.size > 1) {
                lastRejection = "版本 ${version.normalizedTag} 存在多个同名安装包，拒绝模糊选择"
                continue
            }
            val apk = apkMatches.single()
            if (apk.sizeBytes <= 0L) {
                lastRejection = "版本 ${version.normalizedTag} 安装包大小无效"
                continue
            }
            if (!UpdateSourceUrlBuilder.isTrustedOfficialAssetUrl(apk.downloadUrl, allowedAssetHosts)) {
                lastRejection = "版本 ${version.normalizedTag} 安装包下载地址不受信任：${apk.downloadUrl}"
                continue
            }

            val digestHex = ChecksumsParser.parseAssetDigestSha256(apk.digest)
            val sumsAsset = rel.assets.firstOrNull { it.name == "SHA256SUMS.txt" }
            val sumsMap = checksumsByReleaseId[rel.id]?.let(ChecksumsParser::parseSha256Sums).orEmpty()
            val sumsHex = sumsMap[expectedName]

            if (digestHex == null && sumsHex == null) {
                lastRejection = "版本 ${version.normalizedTag} 缺少有效的 SHA-256 校验值"
                continue
            }
            if (digestHex != null && sumsHex != null && digestHex != sumsHex) {
                return CandidateResolutionResult.Rejected(
                    "版本 ${version.normalizedTag} 校验和相互冲突（GitHub Digest 与 SHA256SUMS.txt 不一致），已中止安装",
                )
            }
            val authoritativeSha = digestHex ?: sumsHex!!
            return CandidateResolutionResult.Selected(
                UpdateCandidate(
                    repository = repository,
                    version = version,
                    releaseId = rel.id,
                    assetId = apk.id,
                    assetName = apk.name,
                    expectedSizeBytes = apk.sizeBytes,
                    expectedSha256 = authoritativeSha,
                    assetDigestSha256 = digestHex,
                    officialApkUrl = apk.downloadUrl,
                    officialChecksumUrl = sumsAsset?.downloadUrl,
                    htmlUrl = rel.htmlUrl,
                    cleanReleaseNotesMarkdown = ReleaseNotesSanitizer.sanitize(rel.body),
                    rawReleaseNotes = rel.body,
                    provenance = provenance,
                    fetchedAtMs = fetchedAtMs,
                    publishedAtIso = rel.publishedAtIso,
                ),
            )
        }

        return lastRejection?.let(CandidateResolutionResult::Rejected)
            ?: CandidateResolutionResult.NoEligibleStableRelease
    }
}
