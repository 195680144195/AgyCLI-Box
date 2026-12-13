package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.AppSettings
import com.msls1441.agyclibox.model.UpdateChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `SemVer compares stable, beta, numeric suffixes and rc correctly`() {
        val v1014 = SemVer.parse("v1.0.14")!!
        val v110b1 = SemVer.parse("v1.1.0-beta.1")!!
        val v110b2 = SemVer.parse("1.1.0-beta.2")!!
        val v110b10 = SemVer.parse("v1.1.0-beta.10")!!
        val v110rc1 = SemVer.parse("v1.1.0-rc.1")!!
        val v110 = SemVer.parse("v1.1.0")!!

        assertTrue(v110b1 > v1014)
        assertTrue(v110b2 > v110b1)
        assertTrue(v110b10 > v110b2)
        assertTrue(v110rc1 > v110b10)
        assertTrue(v110 > v110rc1)
        assertFalse(v110.isPrerelease)
        assertTrue(v110b2.isPrerelease)
    }

    @Test
    fun `parseReleasesJson skips drafts and extracts APK download asset`() {
        val sampleJson = """
            [
              {
                "tag_name": "v1.1.0-beta.4",
                "name": "AgyCLI Box v1.1.0-beta.4 (Beta)",
                "draft": true,
                "prerelease": true,
                "html_url": "https://github.com/195680144195/AgyCLI-Box/releases/tag/v1.1.0-beta.4",
                "body": "draft",
                "assets": []
              },
              {
                "tag_name": "v1.1.0-beta.3",
                "name": "AgyCLI Box v1.1.0-beta.3 (Beta)",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/195680144195/AgyCLI-Box/releases/tag/v1.1.0-beta.3",
                "published_at": "2026-12-13T20:00:00Z",
                "body": "新增更新检测与 MT 风格编辑器",
                "assets": [
                  {
                    "name": "AgyCLI-Box-v1.1.0-beta.3-release.apk",
                    "size": 15500000,
                    "browser_download_url": "https://example.com/beta3.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.0.14",
                "name": "AgyCLI Box v1.0.14",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/195680144195/AgyCLI-Box/releases/tag/v1.0.14",
                "published_at": "2026-12-10T10:00:00Z",
                "body": "初始稳定版",
                "assets": []
              }
            ]
        """.trimIndent()

        val releases = AppUpdateChecker.parseReleasesJson(sampleJson)
        assertEquals(2, releases.size)
        val beta = releases[0]
        assertEquals("v1.1.0-beta.3", beta.tagName)
        assertTrue(beta.isPrerelease)
        assertEquals("https://example.com/beta3.apk", beta.apkDownloadUrl)
        assertEquals(15500000L, beta.apkSizeBytes)

        // STABLE channel on v1.0.14 ignores v1.1.0-beta.3
        val stableResult = AppUpdateChecker.selectBestUpdate(releases, "1.0.14", UpdateChannel.STABLE)
        assertTrue(stableResult is UpdateCheckOutcome.UpToDate)

        // BETA channel on v1.1.0-beta.2 detects v1.1.0-beta.3
        val betaResult = AppUpdateChecker.selectBestUpdate(releases, "1.1.0-beta.2", UpdateChannel.BETA)
        assertTrue(betaResult is UpdateCheckOutcome.UpdateAvailable)
        assertEquals("v1.1.0-beta.3", (betaResult as UpdateCheckOutcome.UpdateAvailable).release.tagName)

        // BETA channel on v1.1.0-beta.3 is up-to-date
        val betaUpToDate = AppUpdateChecker.selectBestUpdate(releases, "1.1.0-beta.3", UpdateChannel.BETA)
        assertTrue(betaUpToDate is UpdateCheckOutcome.UpToDate)
    }

    @Test
    fun `effectiveUpdateChannel defaults to BETA for prerelease builds and respects explicit choice`() {
        val defaultSettings = AppSettings()
        assertEquals(UpdateChannel.BETA, defaultSettings.effectiveUpdateChannel("1.1.0-beta.3"))
        assertEquals(UpdateChannel.STABLE, defaultSettings.effectiveUpdateChannel("1.1.0"))

        val forcedStable = defaultSettings.copy(updateChannel = UpdateChannel.STABLE)
        assertEquals(UpdateChannel.STABLE, forcedStable.effectiveUpdateChannel("1.1.0-beta.3"))
        assertNotNull(SemVer.parse("1.1.0-beta.3"))
    }
}
