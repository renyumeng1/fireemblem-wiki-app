package com.fireemblem.companion.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterDomainTest {
    @Test
    fun semverParsingComparesNumericallyAndRejectsMutableAliases() {
        val v39 = ReleaseVersion.parse("v0.3.9")
        val v310 = ReleaseVersion.parse("v0.3.10")
        assertNotNull(v39)
        assertNotNull(v310)
        assertTrue(v310!! > v39!!)
        assertEquals("0.3.10", v310.versionName)
        assertEquals("v0.3.10", v310.normalizedTag)

        val v350 = ReleaseVersion.parse("v0.3.5")!!
        val v351 = ReleaseVersion.parse("v0.3.5.1")!!
        val v3510 = ReleaseVersion.parse("v0.3.5.10")!!
        val v360 = ReleaseVersion.parse("v0.3.6")!!
        assertEquals("0.3.5.1", v351.versionName)
        assertEquals("v0.3.5.1", v351.normalizedTag)
        assertTrue(v351 > v350)
        assertTrue(v3510 > v351)
        assertTrue(v360 > v3510)

        assertNull(ReleaseVersion.parse("latest"))
        assertNull(ReleaseVersion.parse("v0.3.5-rc1"))
        assertNull(ReleaseVersion.parse("v0.3.5.1.2"))
        assertNull(ReleaseVersion.parse("assets-v1"))
        assertNull(ReleaseVersion.parse(""))
    }

    @Test
    fun proxyValidationNormalizesTrailingSlashesBuildsDualPreviewAndRejectsUnsafeInputs() {
        assertEquals(ProxyPrefixValidation.Empty, UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix("  "))
        assertTrue(UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix("http://mirror.test") is ProxyPrefixValidation.Invalid)
        assertTrue(UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix("https://user:pass@mirror.test/") is ProxyPrefixValidation.Invalid)
        assertTrue(UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix("https://mirror.test/#frag") is ProxyPrefixValidation.Invalid)
        assertTrue(UpdateSourceUrlBuilder.validateAndNormalizeProxyPrefix("https://mirror.test/?foo=1") is ProxyPrefixValidation.Invalid)

        val preview = UpdateSourceUrlBuilder.buildPreview("https://gh-proxy.example.com///", ReleaseVersion(0, 3, 5))
        assertTrue(preview.isValid)
        assertEquals("https://gh-proxy.example.com/", preview.normalizedPrefix)
        assertEquals(
            "https://gh-proxy.example.com/https://api.github.com/repos/renyumeng1/fireemblem-wiki-app/releases/latest",
            preview.metadataUrlPreview,
        )
        assertEquals(
            "https://gh-proxy.example.com/https://github.com/renyumeng1/fireemblem-wiki-app/releases/download/v0.3.5/fireemblem-companion-0.3.5-release.apk",
            preview.apkUrlPreview,
        )
    }

    @Test
    fun releaseNotesSanitizerStripsMachineCommentsHtmlPreviewGalleryAndRawShaBlock() {
        val raw = """
            <!-- build-inputs: commit:abc1234 assets:deadbeef -->
            ## Fire Emblem Companion v0.3.5 (`versionCode 120`)
            
            ### 新增特性
            - 全角色高清头像统一
            
            ### 实机界面预览
            <table>
              <tr>
                <td align="center" width="50%">
                  <img src="https://raw.githubusercontent.com/renyumeng1/fireemblem-wiki-app/v0.3.5/docs/screenshots/51_v035_home_updater_banner_badge_tablet.png" width="360" /><br />
                  <b>首页更新横幅</b>
                </td>
              </tr>
            </table>
            
            <!-- series-changelog:start -->
            ### 本系列累计功能更新
            - v0.3.4 三作角色并排对比
            <!-- series-changelog:end -->
            
            ### 安装包 SHA-256 校验
            ```text
            aaaa  fireemblem-companion-0.3.5-release.apk
            ```
        """.trimIndent()
        val clean = ReleaseNotesSanitizer.sanitize(raw)
        assertFalse(clean.contains("build-inputs"))
        assertFalse(clean.contains("series-changelog"))
        assertFalse(clean.contains("<table"))
        assertFalse(clean.contains("<img"))
        assertFalse(clean.contains("实机界面预览"))
        assertFalse(clean.contains("aaaa  fireemblem"))
        assertTrue(clean.contains("全角色高清头像统一"))
        assertTrue(clean.contains("本系列累计功能更新"))
    }

    @Test
    fun releaseSelectorRejectsDraftLatestConflictsAndSelectsExactAsset() {
        val sha = "a".repeat(64)
        val wrongSha = "b".repeat(64)
        val releases = listOf(
            RemoteReleaseRecord(
                id = 1L,
                tagName = "latest",
                name = "Rolling",
                htmlUrl = "https://github.com/renyumeng1/fireemblem-wiki-app/releases/tag/latest",
                body = "",
                isDraft = false,
                isPrerelease = false,
                assets = listOf(
                    RemoteReleaseAsset(10L, "other.apk", "https://github.com/renyumeng1/fireemblem-wiki-app/releases/download/latest/other.apk", 5000L),
                ),
            ),
            RemoteReleaseRecord(
                id = 2L,
                tagName = "v0.3.6",
                name = "Beta",
                htmlUrl = "https://github.com/renyumeng1/fireemblem-wiki-app/releases/tag/v0.3.6",
                body = "",
                isDraft = false,
                isPrerelease = true,
                assets = listOf(
                    RemoteReleaseAsset(11L, "fireemblem-companion-0.3.6-release.apk", "https://github.com/renyumeng1/fireemblem-wiki-app/releases/download/v0.3.6/fireemblem-companion-0.3.6-release.apk", 5000L, "sha256:$sha"),
                ),
            ),
            RemoteReleaseRecord(
                id = 3L,
                tagName = "v0.3.5",
                name = "v0.3.5",
                htmlUrl = "https://github.com/renyumeng1/fireemblem-wiki-app/releases/tag/v0.3.5",
                body = "<!-- build-inputs: x -->\n## 修复与升级",
                isDraft = false,
                isPrerelease = false,
                assets = listOf(
                    RemoteReleaseAsset(12L, "wrong-first.apk", "https://github.com/renyumeng1/fireemblem-wiki-app/releases/download/v0.3.5/wrong-first.apk", 100L),
                    RemoteReleaseAsset(13L, "fireemblem-companion-0.3.5-release.apk", "https://github.com/renyumeng1/fireemblem-wiki-app/releases/download/v0.3.5/fireemblem-companion-0.3.5-release.apk", 9_000_000L, "sha256:$sha"),
                ),
            ),
        )
        val ok = GitHubReleaseSelector.selectBestCandidate(
            releases = releases,
            checksumsByReleaseId = mapOf(3L to "$sha  fireemblem-companion-0.3.5-release.apk"),
            repository = UpdateSourceUrlBuilder.DEFAULT_REPOSITORY,
            provenance = MetadataProvenance.OFFICIAL_DIRECT,
            fetchedAtMs = 1000L,
        )
        assertTrue(ok is CandidateResolutionResult.Selected)
        val selected = (ok as CandidateResolutionResult.Selected).candidate
        assertEquals("0.3.5", selected.version.versionName)
        assertEquals(13L, selected.assetId)
        assertEquals(sha, selected.expectedSha256)

        val conflict = GitHubReleaseSelector.selectBestCandidate(
            releases = releases,
            checksumsByReleaseId = mapOf(3L to "$wrongSha  fireemblem-companion-0.3.5-release.apk"),
            repository = UpdateSourceUrlBuilder.DEFAULT_REPOSITORY,
            provenance = MetadataProvenance.OFFICIAL_DIRECT,
            fetchedAtMs = 1000L,
        )
        assertTrue(conflict is CandidateResolutionResult.Rejected)
    }

    @Test
    fun checkPolicySkipsOfflineWithoutConsumingSlotHandlesRollbackIgnoreAndApkValidation() {
        val now = 10_000_000_000L
        assertEquals(
            AutomaticCheckDecision.SkipOffline,
            UpdateCheckPolicy.evaluateAutomaticCheck(
                autoCheckEnabled = true,
                isNetworkOnline = false,
                nowMs = now,
                lastAttemptAtMs = 0L,
                retryAfterUntilMs = 0L,
            ),
        )
        assertEquals(
            AutomaticCheckDecision.NormalizeClockRollback(now),
            UpdateCheckPolicy.evaluateAutomaticCheck(
                autoCheckEnabled = true,
                isNetworkOnline = true,
                nowMs = now,
                lastAttemptAtMs = now + 50_000L,
                retryAfterUntilMs = 0L,
            ),
        )
        assertTrue(
            UpdateCheckPolicy.evaluateAutomaticCheck(
                autoCheckEnabled = true,
                isNetworkOnline = true,
                nowMs = now,
                lastAttemptAtMs = now - 1000L,
                retryAfterUntilMs = 0L,
            ) is AutomaticCheckDecision.SkipWithinInterval,
        )
        assertEquals(
            AutomaticCheckDecision.Run,
            UpdateCheckPolicy.evaluateAutomaticCheck(
                autoCheckEnabled = true,
                isNetworkOnline = true,
                nowMs = now,
                lastAttemptAtMs = now - UpdateCheckPolicy.DEFAULT_INTERVAL_MS - 1L,
                retryAfterUntilMs = 0L,
            ),
        )

        val candidate = UpdateCandidate(
            repository = UpdateSourceUrlBuilder.DEFAULT_REPOSITORY,
            version = ReleaseVersion(0, 3, 6),
            releaseId = 1L,
            assetId = 2L,
            assetName = "fireemblem-companion-0.3.6-release.apk",
            expectedSizeBytes = 100_000_000L,
            expectedSha256 = "f".repeat(64),
            assetDigestSha256 = "f".repeat(64),
            officialApkUrl = "https://github.com/renyumeng1/fireemblem-wiki-app/releases/download/v0.3.6/fireemblem-companion-0.3.6-release.apk",
            officialChecksumUrl = null,
            htmlUrl = "https://github.com/renyumeng1/fireemblem-wiki-app/releases/tag/v0.3.6",
            cleanReleaseNotesMarkdown = "Notes",
            rawReleaseNotes = "Notes",
            provenance = MetadataProvenance.OFFICIAL_DIRECT,
            fetchedAtMs = now,
        )
        val badgeVisible = UpdateCheckPolicy.evaluateBadgeAndBanner(ReleaseVersion(0, 3, 5), candidate, ignoredVersionName = null)
        assertTrue(badgeVisible.showNavigationBadge)
        assertTrue(badgeVisible.showHomeAndPersonalBanner)

        val badgeIgnored = UpdateCheckPolicy.evaluateBadgeAndBanner(ReleaseVersion(0, 3, 5), candidate, ignoredVersionName = "0.3.6")
        assertTrue(badgeIgnored.hasNewerRelease)
        assertFalse(badgeIgnored.showNavigationBadge)
        assertFalse(badgeIgnored.showHomeAndPersonalBanner)

        val storageLow = UpdateCheckPolicy.evaluateStoragePreflight(100_000_000L, 150_000_000L)
        assertFalse(storageLow.sufficient)
        assertNotNull(storageLow.message)

        val installed = InstalledPackageIdentity("com.fireemblem.companion", "0.3.5", 100L, setOf("cert1"))
        val downgrade = UpdateCheckPolicy.validateApkIdentity(
            candidate,
            installed,
            ApkValidationInput("com.fireemblem.companion", "0.3.5", 100L, "f".repeat(64), 100_000_000L, setOf("cert1")),
        )
        assertTrue(downgrade is ApkPreflightResult.Rejected)

        val wrongSigner = UpdateCheckPolicy.validateApkIdentity(
            candidate,
            installed,
            ApkValidationInput("com.fireemblem.companion", "0.3.6", 105L, "f".repeat(64), 100_000_000L, setOf("evil")),
        )
        assertTrue(wrongSigner is ApkPreflightResult.Rejected)

        val okApk = UpdateCheckPolicy.validateApkIdentity(
            candidate,
            installed,
            ApkValidationInput("com.fireemblem.companion", "0.3.6", 105L, "f".repeat(64), 100_000_000L, setOf("cert1")),
        )
        assertTrue(okApk is ApkPreflightResult.Verified)
    }
}
