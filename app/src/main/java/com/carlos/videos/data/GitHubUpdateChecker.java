package com.carlos.videos.data;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Checks GitHub Releases API for newer APK versions.
 * Uses pure-Java parsing so version comparison and JSON extraction are directly unit-testable.
 */
public final class GitHubUpdateChecker {
    // Configure your GitHub repository owner and name here:
    public static final String REPO_OWNER = "cgutierrez98";
    public static final String REPO_NAME = "Videos";

    private static final String API_URL_TEMPLATE =
            "https://api.github.com/repos/%s/%s/releases/latest";
    private static final int CONNECT_TIMEOUT_MS = 8_000;
    private static final int READ_TIMEOUT_MS = 8_000;
    private static final int MAX_RESPONSE_BYTES = 512 * 1024;

    public static final class ReleaseInfo {
        public final String tagName;
        public final String releaseNotes;
        public final String htmlUrl;
        public final String apkDownloadUrl;

        public ReleaseInfo(String tagName, String releaseNotes, String htmlUrl, String apkDownloadUrl) {
            this.tagName = tagName == null ? "" : tagName.trim();
            this.releaseNotes = releaseNotes == null ? "" : releaseNotes.trim();
            this.htmlUrl = htmlUrl == null ? "" : htmlUrl.trim();
            this.apkDownloadUrl = apkDownloadUrl == null ? "" : apkDownloadUrl.trim();
        }

        public String getBestDownloadUrl() {
            return !apkDownloadUrl.isEmpty() ? apkDownloadUrl : htmlUrl;
        }
    }

    public static final class CheckResult {
        public final boolean success;
        public final boolean notConfigured;
        public final boolean updateAvailable;
        public final ReleaseInfo releaseInfo;
        public final String errorMessage;

        private CheckResult(
                boolean success,
                boolean notConfigured,
                boolean updateAvailable,
                ReleaseInfo releaseInfo,
                String errorMessage) {
            this.success = success;
            this.notConfigured = notConfigured;
            this.updateAvailable = updateAvailable;
            this.releaseInfo = releaseInfo;
            this.errorMessage = errorMessage == null ? "" : errorMessage;
        }

        public static CheckResult notConfigured() {
            return new CheckResult(false, true, false, null, "Repository not configured");
        }

        public static CheckResult upToDate(ReleaseInfo info) {
            return new CheckResult(true, false, false, info, "");
        }

        public static CheckResult updateAvailable(ReleaseInfo info) {
            return new CheckResult(true, false, true, info, "");
        }

        public static CheckResult failure(String error) {
            return new CheckResult(false, false, false, null, error);
        }
    }

    private GitHubUpdateChecker() {
    }

    public static boolean isConfigured(String owner, String repo) {
        return owner != null
                && repo != null
                && !owner.trim().isEmpty()
                && !repo.trim().isEmpty();
    }

    public static CheckResult checkLatestRelease(String currentVersionName) {
        return checkLatestRelease(REPO_OWNER, REPO_NAME, currentVersionName);
    }

    public static CheckResult checkLatestRelease(
            String owner,
            String repo,
            String currentVersionName) {
        if (!isConfigured(owner, repo)) {
            return CheckResult.notConfigured();
        }
        String endpoint = String.format(Locale.ROOT, API_URL_TEMPLATE, owner.trim(), repo.trim());
        HttpURLConnection connection = null;
        try {
            URL url = new URL(endpoint);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "Videos-Android-App");

            int code = connection.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return CheckResult.failure("HTTP 404");
            }
            if (code < 200 || code >= 300) {
                return CheckResult.failure("HTTP " + code);
            }

            String json = readStream(connection.getInputStream());
            ReleaseInfo info = parseReleaseJson(json);
            if (info == null || info.tagName.isEmpty()) {
                return CheckResult.failure("Invalid release payload");
            }
            boolean newer = compareVersions(currentVersionName, info.tagName) < 0;
            return newer ? CheckResult.updateAvailable(info) : CheckResult.upToDate(info);
        } catch (IOException | RuntimeException exception) {
            return CheckResult.failure(exception.getMessage());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * Parses a GitHub Releases API JSON response into ReleaseInfo.
     */
    public static ReleaseInfo parseReleaseJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        Object parsed = JsonBackupCodec.parseGenericJson(json);
        if (!(parsed instanceof Map)) {
            return null;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> root = (Map<String, Object>) parsed;
        String tagName = stringValue(root.get("tag_name"));
        String body = stringValue(root.get("body"));
        String htmlUrl = stringValue(root.get("html_url"));

        String apkUrl = "";
        Object assetsObj = root.get("assets");
        if (assetsObj instanceof List) {
            for (Object assetItem : (List<?>) assetsObj) {
                if (!(assetItem instanceof Map)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> asset = (Map<String, Object>) assetItem;
                String name = stringValue(asset.get("name")).toLowerCase(Locale.ROOT);
                String downloadUrl = stringValue(asset.get("browser_download_url"));
                if (name.endsWith(".apk") && !downloadUrl.isEmpty()) {
                    apkUrl = downloadUrl;
                    break;
                }
            }
        }
        return new ReleaseInfo(tagName, body, htmlUrl, apkUrl);
    }

    /**
     * Compares two semantic-ish version strings (e.g. "1.0" vs "v1.2.0").
     * Returns negative if current < latest, 0 if equal, positive if current > latest.
     */
    public static int compareVersions(String currentVersion, String latestVersion) {
        int[] currentParts = parseNumericParts(currentVersion);
        int[] latestParts = parseNumericParts(latestVersion);
        int maxLen = Math.max(currentParts.length, latestParts.length);
        for (int i = 0; i < maxLen; i++) {
            int c = i < currentParts.length ? currentParts[i] : 0;
            int l = i < latestParts.length ? latestParts[i] : 0;
            if (c != l) {
                return Integer.compare(c, l);
            }
        }
        return 0;
    }

    private static int[] parseNumericParts(String version) {
        if (version == null || version.trim().isEmpty()) {
            return new int[]{0};
        }
        String clean = version.trim();
        if (clean.startsWith("v") || clean.startsWith("V")) {
            clean = clean.substring(1);
        }
        int dash = clean.indexOf('-');
        if (dash >= 0) {
            clean = clean.substring(0, dash);
        }
        String[] tokens = clean.split("\\.");
        int[] parts = new int[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            String digits = tokens[i].replaceAll("[^0-9]", "");
            if (digits.isEmpty()) {
                parts[i] = 0;
            } else {
                try {
                    parts[i] = Integer.parseInt(digits);
                } catch (NumberFormatException ignored) {
                    parts[i] = 0;
                }
            }
        }
        return parts;
    }

    private static String stringValue(Object value) {
        return value instanceof String ? (String) value : "";
    }

    private static String readStream(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        try (InputStream input = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1 && out.size() < MAX_RESPONSE_BYTES) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
