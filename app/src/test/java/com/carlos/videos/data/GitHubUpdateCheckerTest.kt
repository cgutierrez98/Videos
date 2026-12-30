package com.carlos.videos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {
    @Test
    fun comparesSemanticVersionsCorrectly() {
        assertTrue(GitHubUpdateChecker.compareVersions("1.0", "v1.0.1") < 0)
        assertTrue(GitHubUpdateChecker.compareVersions("1.0.0", "v1.2.0") < 0)
        assertTrue(GitHubUpdateChecker.compareVersions("1.9", "1.10") < 0)
        assertEquals(0, GitHubUpdateChecker.compareVersions("1.0", "v1.0.0"))
        assertTrue(GitHubUpdateChecker.compareVersions("2.0.0", "v1.9.9") > 0)
        assertEquals(0, GitHubUpdateChecker.compareVersions("1.2.0", "v1.2.0-beta1"))
    }

    @Test
    fun parsesGitHubReleaseJsonAndSelectsApkAsset() {
        val sampleJson = """
            {
              "tag_name": "v1.3.0",
              "html_url": "https://github.com/acme/Videos/releases/tag/v1.3.0",
              "body": "Mejoras de rendimiento y PiP",
              "assets": [
                { "name": "checksums.txt", "browser_download_url": "https://github.com/acme/Videos/releases/download/v1.3.0/checksums.txt" },
                { "name": "app-release.apk", "browser_download_url": "https://github.com/acme/Videos/releases/download/v1.3.0/app-release.apk" }
              ]
            }
        """.trimIndent()
        val info = GitHubUpdateChecker.parseReleaseJson(sampleJson)
        assertNotNull(info)
        assertEquals("v1.3.0", info!!.tagName)
        assertEquals("Mejoras de rendimiento y PiP", info.releaseNotes)
        assertEquals("https://github.com/acme/Videos/releases/download/v1.3.0/app-release.apk", info.apkDownloadUrl)
        assertEquals(info.apkDownloadUrl, info.bestDownloadUrl)
    }

    @Test
    fun detectsUnconfiguredPlaceholderRepo() {
        assertFalse(GitHubUpdateChecker.isConfigured("", "Videos"))
        assertFalse(GitHubUpdateChecker.isConfigured("cgutierrez98", ""))
        assertTrue(GitHubUpdateChecker.isConfigured("cgutierrez98", "Videos"))
    }
}
