package com.fireemblem.companion.update

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.testing.WorkManagerTestInitHelper
import com.fireemblem.companion.ui.AppUpdateSettingsCardContent
import com.fireemblem.companion.ui.UpdateAvailableBanner
import com.fireemblem.companion.ui.AppAppearanceMode
import com.fireemblem.companion.ui.theme.FireEmblemTheme
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdaterIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private var activeServer: MockWebServer? = null

    @After
    fun tearDown() {
        runCatching { activeServer?.shutdown() }
        activeServer = null
        UpdateJobStore(context).clear()
        UpdateStorageHelper.clearUpdateCache(context)
    }

    private fun startTlsMockServer(dispatcher: Dispatcher): Pair<MockWebServer, OkHttpClient> {
        val localhostCert = HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
        val serverCerts = HandshakeCertificates.Builder()
            .heldCertificate(localhostCert)
            .build()
        val clientCerts = HandshakeCertificates.Builder()
            .addTrustedCertificate(localhostCert.certificate)
            .build()
        val server = MockWebServer().apply {
            useHttps(serverCerts.sslSocketFactory(), false)
            this.dispatcher = dispatcher
            start()
        }
        activeServer = server
        val client = OkHttpClient.Builder()
            .sslSocketFactory(clientCerts.sslSocketFactory(), clientCerts.trustManager)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        return server to client
    }

    @Test
    fun tlsClientRejectsMutableLatestAliasPicksStableReleaseVerifiesChecksumsAndProbesSeparately() {
        val expectedSha = "c".repeat(64)
        val serverAndClient = startTlsMockServer(
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    val base = activeServer!!.url("/").toString().trimEnd('/')
                    return when {
                        path.endsWith("/releases/latest") -> MockResponse()
                            .setResponseCode(200)
                            .setBody(
                                """
                                {
                                  "id": 100,
                                  "tag_name": "latest",
                                  "name": "Rolling",
                                  "html_url": "$base/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/tag/latest",
                                  "body": "rolling",
                                  "draft": false,
                                  "prerelease": false,
                                  "assets": []
                                }
                                """.trimIndent(),
                            )
                        path.contains("/releases?per_page=") -> MockResponse()
                            .setResponseCode(200)
                            .setHeader("ETag", "\"etag-36\"")
                            .setBody(
                                """
                                [
                                  {
                                    "id": 101,
                                    "tag_name": "v0.3.7-rc1",
                                    "name": "v0.3.7-rc1",
                                    "html_url": "$base/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/tag/v0.3.7-rc1",
                                    "body": "beta",
                                    "draft": false,
                                    "prerelease": true,
                                    "assets": []
                                  },
                                  {
                                    "id": 102,
                                    "tag_name": "v0.3.6",
                                    "name": "v0.3.6",
                                    "html_url": "$base/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/tag/v0.3.6",
                                    "body": "<!-- build-inputs: commit:deadbeef -->\n### 本次更新\n- 全角色高清头像\n\n### 安装包 SHA-256 校验\n```text\n$expectedSha  fireemblem-companion-0.3.6-release.apk\n```",
                                    "draft": false,
                                    "prerelease": false,
                                    "published_at": "2026-12-01T10:00:00Z",
                                    "assets": [
                                      {
                                        "id": 201,
                                        "name": "wrong.apk",
                                        "browser_download_url": "$base/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/download/v0.3.6/wrong.apk",
                                        "size": 100
                                      },
                                      {
                                        "id": 202,
                                        "name": "fireemblem-companion-0.3.6-release.apk",
                                        "browser_download_url": "$base/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/download/v0.3.6/fireemblem-companion-0.3.6-release.apk",
                                        "size": 12345678,
                                        "digest": "sha256:$expectedSha"
                                      },
                                      {
                                        "id": 203,
                                        "name": "SHA256SUMS.txt",
                                        "browser_download_url": "$base/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/download/v0.3.6/SHA256SUMS.txt",
                                        "size": 128
                                      }
                                    ]
                                  }
                                ]
                                """.trimIndent(),
                            )
                        path.endsWith("/SHA256SUMS.txt") -> MockResponse()
                            .setResponseCode(200)
                            .setBody("$expectedSha  fireemblem-companion-0.3.6-release.apk\n")
                        path.endsWith(".apk") -> MockResponse().setResponseCode(502)
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            },
        )
        val server = serverAndClient.first
        val client = serverAndClient.second
        val baseUrl = server.url("/").toString().trimEnd('/')
        val host = server.hostName

        val releaseClient = OkHttpReleaseClient(
            client = client,
            apiOrigin = baseUrl,
            webOrigin = baseUrl,
            allowedAssetHosts = setOf(host),
            buildVariant = "release",
        )
        val outcome = releaseClient.checkForUpdate(
            settings = AppUpdateSettings(transportMode = UpdateTransportMode.DIRECT_ONLY),
            installedVersion = ReleaseVersion(0, 3, 5),
            nowMs = 1_000_000L,
        )
        assertTrue(outcome is ReleaseCheckOutcome.Available)
        val cand = (outcome as ReleaseCheckOutcome.Available).candidate
        assertEquals("0.3.6", cand.version.versionName)
        assertEquals(202L, cand.assetId)
        assertEquals(expectedSha, cand.expectedSha256)
        assertEquals(MetadataProvenance.OFFICIAL_DIRECT, cand.provenance)
        assertFalse(cand.cleanReleaseNotesMarkdown.contains("build-inputs"))
        assertTrue(cand.cleanReleaseNotesMarkdown.contains("全角色高清头像"))

        val probe = releaseClient.probeConnectivity(
            settings = AppUpdateSettings(transportMode = UpdateTransportMode.DIRECT_ONLY),
            knownCandidate = cand,
        )
        assertTrue(probe.apiReachable)
        assertFalse(probe.apkReachable)
    }

    @Test
    fun tlsClientFailsOverInAutoAndSupportsDirectApiProxyApkAndRejectsChecksumConflict() {
        val digestSha = "d".repeat(64)
        val mismatchSumsSha = "e".repeat(64)
        var serveConflictSums = false
        val serverAndClient = startTlsMockServer(
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    val base = activeServer!!.url("/").toString().trimEnd('/')
                    if (path.startsWith("/proxy/")) {
                        val proxiedTarget = path.removePrefix("/proxy/")
                        if (proxiedTarget.contains("/releases/latest")) {
                            return MockResponse().setResponseCode(200).setBody(
                                """
                                {
                                  "id": 300,
                                  "tag_name": "v0.3.6",
                                  "name": "v0.3.6",
                                  "html_url": "$base/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/tag/v0.3.6",
                                  "body": "Proxy failover OK",
                                  "draft": false,
                                  "prerelease": false,
                                  "assets": [
                                    {
                                      "id": 301,
                                      "name": "fireemblem-companion-0.3.6-release.apk",
                                      "browser_download_url": "$base/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/download/v0.3.6/fireemblem-companion-0.3.6-release.apk",
                                      "size": 8888888,
                                      "digest": "sha256:$digestSha"
                                    },
                                    {
                                      "id": 302,
                                      "name": "SHA256SUMS.txt",
                                      "browser_download_url": "$base/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/download/v0.3.6/SHA256SUMS.txt",
                                      "size": 120
                                    }
                                  ]
                                }
                                """.trimIndent(),
                            )
                        }
                        if (proxiedTarget.contains("SHA256SUMS.txt")) {
                            val sum = if (serveConflictSums) mismatchSumsSha else digestSha
                            return MockResponse().setResponseCode(200)
                                .setBody("$sum  fireemblem-companion-0.3.6-release.apk\n")
                        }
                    }
                    // Direct API returns 503 unless direct-conflict mode tests it
                    return MockResponse().setResponseCode(503)
                }
            },
        )
        val server = serverAndClient.first
        val client = serverAndClient.second
        val baseUrl = server.url("/").toString().trimEnd('/')
        val proxyPrefix = "$baseUrl/proxy/"

        val releaseClient = OkHttpReleaseClient(
            client = client,
            apiOrigin = baseUrl,
            webOrigin = baseUrl,
            allowedAssetHosts = setOf(server.hostName),
            buildVariant = "release",
        )

        // Direct API fails, DIRECT_API_PROXY_APK must NOT use proxy for metadata
        val directApiOnly = releaseClient.checkForUpdate(
            settings = AppUpdateSettings(
                transportMode = UpdateTransportMode.DIRECT_API_PROXY_APK,
                customProxyPrefix = proxyPrefix,
            ),
            installedVersion = ReleaseVersion(0, 3, 5),
        )
        assertTrue(directApiOnly is ReleaseCheckOutcome.Failed)

        // AUTO fails direct API then succeeds via proxy and tags PROXIED_UNTRUSTED
        val autoOutcome = releaseClient.checkForUpdate(
            settings = AppUpdateSettings(
                transportMode = UpdateTransportMode.AUTO,
                customProxyPrefix = proxyPrefix,
            ),
            installedVersion = ReleaseVersion(0, 3, 5),
        )
        assertTrue(autoOutcome is ReleaseCheckOutcome.Available)
        assertEquals(MetadataProvenance.PROXIED_UNTRUSTED, (autoOutcome as ReleaseCheckOutcome.Available).candidate.provenance)

        // Conflicting SHA256SUMS.txt vs asset.digest is strictly rejected
        serveConflictSums = true
        val conflictOutcome = releaseClient.checkForUpdate(
            settings = AppUpdateSettings(
                transportMode = UpdateTransportMode.PROXY_FIRST,
                customProxyPrefix = proxyPrefix,
            ),
            installedVersion = ReleaseVersion(0, 3, 5),
        )
        assertTrue(conflictOutcome is ReleaseCheckOutcome.Failed)
    }

    @Test
    fun workManagerAndStorageCleanupReconcileStagedJobsAndValidateApkIdentity() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        val stagedDir = UpdateStorageHelper.stagedDir(context)
        val extDir = UpdateStorageHelper.externalDownloadDir(context)
        val stagedFile = File(stagedDir, "update-0.3.6.apk").apply { writeText("fake-apk") }
        val extFile = extDir?.let { File(it, "part.apk").apply { writeText("part") } }
        assertTrue(UpdateStorageHelper.calculateCacheBytes(context) > 0L)

        // Persist job pointing to deleted file -> reconcile marks VERIFICATION_FAILED
        val missingFile = File(stagedDir, "missing.apk")
        UpdateJobStore(context).write(
            PersistedUpdateJob(
                jobId = "job-1",
                releaseId = 1L,
                assetId = 2L,
                versionName = "0.3.6",
                assetName = "fireemblem-companion-0.3.6-release.apk",
                expectedSizeBytes = 100L,
                expectedSha256 = "a".repeat(64),
                provenanceName = MetadataProvenance.OFFICIAL_DIRECT.name,
                officialApkUrl = "https://github.com/renyumeng1/fireemblem-wiki-app/releases/download/v0.3.6/fireemblem-companion-0.3.6-release.apk",
                stagedApkPath = missingFile.absolutePath,
                stagedVersionCode = 120L,
                stageName = AppUpdateStage.READY_TO_INSTALL.name,
            ),
        )
        val reconciled = UpdateReconcileWorker.reconcileActiveJob(context)
        assertNotNull(reconciled)
        assertEquals(AppUpdateStage.VERIFICATION_FAILED, reconciled!!.stage)
        assertNull(reconciled.stagedApkPath)

        UpdateStorageHelper.clearUpdateCache(context)
        assertFalse(stagedFile.exists())
        if (extFile != null) assertFalse(extFile.exists())
        assertEquals(0L, UpdateStorageHelper.calculateCacheBytes(context))

        // Signer & downgrade validation in UpdateCheckPolicy
        val cand = UpdateCandidate(
            repository = UpdateSourceUrlBuilder.DEFAULT_REPOSITORY,
            version = ReleaseVersion(0, 3, 6),
            releaseId = 1L,
            assetId = 2L,
            assetName = "fireemblem-companion-0.3.6-release.apk",
            expectedSizeBytes = 5000L,
            expectedSha256 = "a".repeat(64),
            assetDigestSha256 = "a".repeat(64),
            officialApkUrl = "https://github.com/renyumeng1/fireemblem-wiki-app/releases/download/v0.3.6/fireemblem-companion-0.3.6-release.apk",
            officialChecksumUrl = null,
            htmlUrl = "https://github.com/renyumeng1/fireemblem-wiki-app/releases/tag/v0.3.6",
            cleanReleaseNotesMarkdown = "notes",
            rawReleaseNotes = "notes",
            provenance = MetadataProvenance.OFFICIAL_DIRECT,
            fetchedAtMs = 1000L,
        )
        val installed = InstalledPackageIdentity(
            packageName = "com.fireemblem.companion",
            versionName = "0.3.5",
            versionCode = 110L,
            signerSha256Digests = setOf("s1".padEnd(64, '0')),
        )
        val wrongSigner = ApkValidationInput(
            packageName = "com.fireemblem.companion",
            versionName = "0.3.6",
            versionCode = 120L,
            sha256Hex = "a".repeat(64),
            fileSizeBytes = 5000L,
            signerSha256Digests = setOf("s2".padEnd(64, '9')),
        )
        assertTrue(UpdateCheckPolicy.validateApkIdentity(cand, installed, wrongSigner) is ApkPreflightResult.Rejected)

        val downgrade = wrongSigner.copy(
            versionCode = 100L,
            signerSha256Digests = installed.signerSha256Digests,
        )
        assertTrue(UpdateCheckPolicy.validateApkIdentity(cand, installed, downgrade) is ApkPreflightResult.Rejected)
    }

    @Test
    fun updaterUiRendersDarkCompactBannerNotesIntegrityToggleDualProxyAndMeteredDialog() {
        val sha = "9".repeat(64)
        val candidate = UpdateCandidate(
            repository = UpdateSourceUrlBuilder.DEFAULT_REPOSITORY,
            version = ReleaseVersion(0, 3, 6),
            releaseId = 42L,
            assetId = 43L,
            assetName = "fireemblem-companion-0.3.6-release.apk",
            expectedSizeBytes = 44L * 1024L * 1024L,
            expectedSha256 = sha,
            assetDigestSha256 = sha,
            officialApkUrl = "https://github.com/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/download/v0.3.6/fireemblem-companion-0.3.6-release.apk",
            officialChecksumUrl = null,
            htmlUrl = "https://github.com/${UpdateSourceUrlBuilder.DEFAULT_REPOSITORY}/releases/tag/v0.3.6",
            cleanReleaseNotesMarkdown = "### 主要更新\n- 支持应用内安全更新与校验",
            rawReleaseNotes = "raw",
            provenance = MetadataProvenance.OFFICIAL_DIRECT,
            fetchedAtMs = 1_700_000_000_000L,
        )
        var ignoredCaptured: String? = null
        var meteredConfirmed = false

        composeRule.setContent {
            var uiState by remember {
                mutableStateOf(
                    AppUpdaterUiState(
                        installedVersionName = "0.3.5",
                        installedVersionCode = 115L,
                        settings = AppUpdateSettings(
                            autoCheckEnabled = true,
                            transportMode = UpdateTransportMode.AUTO,
                            lastSuccessfulCheckAtMs = 1_700_000_000_000L,
                        ),
                        candidate = candidate,
                        stage = AppUpdateStage.AVAILABLE,
                        connectivityReport = ConnectivityProbeReport(
                            apiReachable = true,
                            apiMessage = "版本接口连通正常（HTTP 200）",
                            apkReachable = false,
                            apkMessage = "下载 APK 失败（下载节点超时）",
                        ),
                        cacheBytes = 12 * 1024L * 1024L,
                        pendingMeteredPrompt = MeteredDownloadPrompt(candidate, candidate.expectedSizeBytes),
                        showNavBadge = true,
                        showBanner = true,
                    ),
                )
            }
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.3f),
            ) {
                FireEmblemTheme(appearanceOverride = AppAppearanceMode.DARK) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(
                            Modifier
                                .width(360.dp)
                                .safeDrawingPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            UpdateAvailableBanner(
                                state = uiState,
                                onViewUpdate = {},
                                onIgnoreVersion = { ver ->
                                    ignoredCaptured = ver
                                    uiState = uiState.copy(showBanner = false, showNavBadge = false)
                                },
                            )
                            AppUpdateSettingsCardContent(
                                state = uiState,
                                externalOpenSignal = 1,
                                onCheckNow = {},
                                onProbeConnectivity = {},
                                onDownload = { _, bypass ->
                                    if (bypass) {
                                        meteredConfirmed = true
                                        uiState = uiState.copy(pendingMeteredPrompt = null)
                                    }
                                },
                                onDismissMeteredPrompt = {
                                    uiState = uiState.copy(pendingMeteredPrompt = null)
                                },
                                onCancelDownload = {},
                                onInstall = {},
                                onIgnoreVersion = { ignoredCaptured = it },
                                onClearCache = {},
                                onUpdateSettings = { _, _, _ -> },
                            )
                        }
                    }
                }
            }
        }

        // Metered dialog shows exact MB and triggers confirmation bypass
        composeRule.onNodeWithTag("updater-metered-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("updater-metered-confirm").performClick()
        assertTrue(meteredConfirmed)
        composeRule.waitForIdle()

        // Banner ignore action fires and dismisses banner
        composeRule.onNodeWithTag("updater-banner-ignore").performScrollTo().performClick()
        assertEquals("0.3.6", ignoredCaptured)
        composeRule.onNodeWithTag("updater-banner").assertDoesNotExist()

        // Sanitized notes & collapsible checksum block
        composeRule.onNodeWithTag("updater-release-notes").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("updater-integrity-toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("updater-integrity-details").performScrollTo().assertIsDisplayed()

        // Connectivity diagnostics distinguishes API vs APK
        composeRule.onNodeWithTag("updater-connectivity-report").performScrollTo().assertIsDisplayed()

        // Proxy input validates & previews normalized dual URLs
        composeRule.onNodeWithTag("updater-proxy-input")
            .performScrollTo()
            .performTextReplacement("https://mirror.example.com///")
        composeRule.onNodeWithText("API: https://mirror.example.com/https://api.github.com/repos/renyumeng1/fireemblem-wiki-app/releases/latest", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("APK: https://mirror.example.com/https://github.com/renyumeng1/fireemblem-wiki-app/releases/download/v0.3.6/fireemblem-companion-0.3.6-release.apk", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
