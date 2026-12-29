package com.example

import com.example.data.AppUpdateClient
import com.example.model.AppUpdateParser
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YunaAppUpdateTest {

    @Test
    fun normalizeRepoSlug_acceptsSlugAndGitHubUrl_rejectsInvalid() {
        assertEquals("tonny/yuna", AppUpdateParser.normalizeRepoSlug("tonny/yuna"))
        assertEquals("tonny/yuna", AppUpdateParser.normalizeRepoSlug("https://github.com/tonny/yuna"))
        assertEquals("tonny/yuna", AppUpdateParser.normalizeRepoSlug("https://github.com/tonny/yuna.git/"))
        assertNull(AppUpdateParser.normalizeRepoSlug("not-a-repo"))
        assertNull(AppUpdateParser.normalizeRepoSlug("owner/"))
        assertNull(AppUpdateParser.normalizeRepoSlug("owner/bad repo"))
    }

    @Test
    fun urlAllowlist_allowsOnlyGitHubHttpsHosts() {
        assertTrue(AppUpdateParser.isAllowedGitHubHttpsUrl("https://api.github.com/repos/a/b/releases/latest"))
        assertTrue(AppUpdateParser.isAllowedGitHubHttpsUrl("https://github.com/a/b/releases/download/v1.1.0/yuna.apk"))
        assertTrue(AppUpdateParser.isAllowedGitHubHttpsUrl("https://objects.githubusercontent.com/some/path"))
        assertTrue(AppUpdateParser.isAllowedGitHubHttpsUrl("https://release-assets.githubusercontent.com/file"))

        assertFalse(AppUpdateParser.isAllowedGitHubHttpsUrl("http://github.com/a/b/releases/download/v1.1.0/yuna.apk"))
        assertFalse(AppUpdateParser.isAllowedGitHubHttpsUrl("https://evil.example.com/yuna.apk"))
        assertFalse(AppUpdateParser.isAllowedGitHubHttpsUrl("file:///sdcard/yuna.apk"))
        assertFalse(AppUpdateParser.isAllowedGitHubHttpsUrl("javascript:alert(1)"))
    }

    @Test
    fun versionComparison_handlesSemverAndVersionCode() {
        assertTrue(AppUpdateParser.isRemoteNewer("1.0", 1, "v1.1.0", 10100))
        assertTrue(AppUpdateParser.isRemoteNewer("1.2.0", 10200, "v1.10.0", 11000))
        assertTrue(AppUpdateParser.isRemoteNewer("1.1.0", 10100, "v1.1.0", 10101))
        assertFalse(AppUpdateParser.isRemoteNewer("1.1.0", 10100, "v1.1.0", 10100))
        assertFalse(AppUpdateParser.isRemoteNewer("2.0.0", 20000, "v1.9.9", 10909))
    }

    @Test
    fun dailyCheck_enforces24HourInterval() {
        val now = 1_750_000_000_000L
        assertTrue(AppUpdateParser.shouldRunDailyCheck(0L, now))
        assertFalse(AppUpdateParser.shouldRunDailyCheck(now - 23L * 3600L * 1000L, now))
        assertTrue(AppUpdateParser.shouldRunDailyCheck(now - 24L * 3600L * 1000L, now))
    }

    @Test
    fun parseReleaseJson_extractsApkSha256VersionCodeAndNotes() {
        val sampleHash = "a".repeat(64)
        val json = """
            {
              "tag_name": "v1.2.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/tonny/yuna/releases/tag/v1.2.0",
              "body": "Bug fixes and faster chat.\n- Version code: `10200`\n- SHA-256: `$sampleHash`",
              "assets": [
                {
                  "name": "yuna-v1.2.0.apk",
                  "size": 42000000,
                  "browser_download_url": "https://github.com/tonny/yuna/releases/download/v1.2.0/yuna-v1.2.0.apk",
                  "digest": "sha256:$sampleHash"
                },
                {
                  "name": "yuna-v1.2.0.apk.sha256",
                  "size": 84,
                  "browser_download_url": "https://github.com/tonny/yuna/releases/download/v1.2.0/yuna-v1.2.0.apk.sha256"
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateParser.parseReleaseJson(json).getOrThrow()
        assertNotNull(release)
        assertEquals("v1.2.0", release!!.tagName)
        assertEquals("1.2.0", release.versionName)
        assertEquals(10200, release.remoteVersionCode)
        assertEquals(42_000_000L, release.apkSizeBytes)
        assertEquals(sampleHash, release.expectedSha256)
        assertNotNull(release.sha256AssetUrl)
    }

    @Test
    fun parseReleaseJson_ignoresDraftAndUntrustedUrls() {
        val draftJson = """
            {
              "tag_name": "v2.0.0",
              "draft": true,
              "prerelease": false,
              "assets": [
                {
                  "name": "yuna.apk",
                  "browser_download_url": "https://github.com/tonny/yuna/releases/download/v2.0.0/yuna.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateParser.parseReleaseJson(draftJson).getOrThrow())

        val badHostJson = """
            {
              "tag_name": "v2.0.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "yuna.apk",
                  "browser_download_url": "https://attacker.example/yuna.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateParser.parseReleaseJson(badHostJson).getOrThrow())
    }

    @Test
    fun computeFileSha256_matchesKnownDigest() {
        val temp = File.createTempFile("yuna_sha_test", ".bin")
        try {
            temp.writeText("hello")
            assertEquals(
                "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
                AppUpdateClient.computeFileSha256(temp)
            )
        } finally {
            temp.delete()
        }
    }
}
