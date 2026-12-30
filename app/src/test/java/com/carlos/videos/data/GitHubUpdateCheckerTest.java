package com.carlos.videos.data;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class GitHubUpdateCheckerTest {

    @Test
    public void comparesSemanticVersionsCorrectly() {
        assertTrue(GitHubUpdateChecker.compareVersions("1.0", "v1.0.1") < 0);
        assertTrue(GitHubUpdateChecker.compareVersions("1.0.0", "v1.2.0") < 0);
        assertTrue(GitHubUpdateChecker.compareVersions("1.9", "1.10") < 0);
        assertEquals(0, GitHubUpdateChecker.compareVersions("1.0", "v1.0.0"));
        assertTrue(GitHubUpdateChecker.compareVersions("2.0.0", "v1.9.9") > 0);
        assertEquals(0, GitHubUpdateChecker.compareVersions("1.2.0", "v1.2.0-beta1"));
    }

    @Test
    public void parsesGitHubReleaseJsonAndSelectsApkAsset() {
        String sampleJson = "{\n"
                + "  \"tag_name\": \"v1.3.0\",\n"
                + "  \"html_url\": \"https://github.com/acme/Videos/releases/tag/v1.3.0\",\n"
                + "  \"body\": \"Mejoras de rendimiento y PiP\",\n"
                + "  \"assets\": [\n"
                + "    {\n"
                + "      \"name\": \"checksums.txt\",\n"
                + "      \"browser_download_url\": \"https://github.com/acme/Videos/releases/download/v1.3.0/checksums.txt\"\n"
                + "    },\n"
                + "    {\n"
                + "      \"name\": \"app-release.apk\",\n"
                + "      \"browser_download_url\": \"https://github.com/acme/Videos/releases/download/v1.3.0/app-release.apk\"\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        GitHubUpdateChecker.ReleaseInfo info = GitHubUpdateChecker.parseReleaseJson(sampleJson);
        assertNotNull(info);
        assertEquals("v1.3.0", info.tagName);
        assertEquals("Mejoras de rendimiento y PiP", info.releaseNotes);
        assertEquals("https://github.com/acme/Videos/releases/download/v1.3.0/app-release.apk",
                info.apkDownloadUrl);
        assertEquals(info.apkDownloadUrl, info.getBestDownloadUrl());
    }

    @Test
    public void detectsUnconfiguredPlaceholderRepo() {
        assertFalse(GitHubUpdateChecker.isConfigured("", "Videos"));
        assertFalse(GitHubUpdateChecker.isConfigured("cgutierrez98", ""));
        assertTrue(GitHubUpdateChecker.isConfigured("cgutierrez98", "Videos"));
    }
}
