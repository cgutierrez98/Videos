package com.carlos.videos.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale

object GitHubUpdateChecker {
    const val REPO_OWNER = "cgutierrez98"
    const val REPO_NAME = "Videos"

    private const val API_URL_TEMPLATE = "https://api.github.com/repos/%s/%s/releases/latest"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_RESPONSE_BYTES = 512 * 1024

    class ReleaseInfo(
        tagName: String?,
        releaseNotes: String?,
        htmlUrl: String?,
        apkDownloadUrl: String?
    ) {
        @JvmField val tagName: String = tagName?.trim().orEmpty()
        @JvmField val releaseNotes: String = releaseNotes?.trim().orEmpty()
        @JvmField val htmlUrl: String = htmlUrl?.trim().orEmpty()
        @JvmField val apkDownloadUrl: String = apkDownloadUrl?.trim().orEmpty()

        val bestDownloadUrl: String
            get() = apkDownloadUrl.ifEmpty { htmlUrl }
    }

    class CheckResult private constructor(
        @JvmField val success: Boolean,
        @JvmField val notConfigured: Boolean,
        @JvmField val updateAvailable: Boolean,
        @JvmField val releaseInfo: ReleaseInfo?,
        @JvmField val errorMessage: String
    ) {
        companion object {
            fun notConfigured() = CheckResult(false, true, false, null, "Repository not configured")
            fun upToDate(info: ReleaseInfo) = CheckResult(true, false, false, info, "")
            fun updateAvailable(info: ReleaseInfo) = CheckResult(true, false, true, info, "")
            fun failure(error: String?) = CheckResult(false, false, false, null, error.orEmpty())
        }
    }

    @JvmStatic
    fun isConfigured(owner: String?, repo: String?): Boolean =
        !owner.isNullOrBlank() && !repo.isNullOrBlank()

    @JvmStatic
    fun checkLatestRelease(currentVersionName: String?): CheckResult =
        checkLatestRelease(REPO_OWNER, REPO_NAME, currentVersionName)

    @JvmStatic
    fun checkLatestRelease(owner: String?, repo: String?, currentVersionName: String?): CheckResult {
        if (!isConfigured(owner, repo)) return CheckResult.notConfigured()
        val endpoint = String.format(Locale.ROOT, API_URL_TEMPLATE, owner!!.trim(), repo!!.trim())
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Videos-Android-App")
            }
            val code = connection.responseCode
            if (code !in 200..299) return CheckResult.failure("HTTP $code")
            val json = readStream(connection.inputStream)
            val info = parseReleaseJson(json)
            if (info == null || info.tagName.isEmpty()) return CheckResult.failure("Invalid release payload")
            if (compareVersions(currentVersionName, info.tagName) < 0) CheckResult.updateAvailable(info)
            else CheckResult.upToDate(info)
        } catch (e: IOException) {
            CheckResult.failure(e.message)
        } catch (e: RuntimeException) {
            CheckResult.failure(e.message)
        } finally {
            connection?.disconnect()
        }
    }

    @JvmStatic
    fun parseReleaseJson(json: String?): ReleaseInfo? {
        if (json.isNullOrBlank()) return null
        val root = JsonBackupCodec.parseGenericJson(json) as? Map<*, *> ?: return null
        val tagName = root["tag_name"] as? String ?: ""
        val body = root["body"] as? String ?: ""
        val htmlUrl = root["html_url"] as? String ?: ""
        var apkUrl = ""
        (root["assets"] as? List<*>)?.forEach { item ->
            val asset = item as? Map<*, *> ?: return@forEach
            val name = (asset["name"] as? String ?: "").lowercase(Locale.ROOT)
            val url = asset["browser_download_url"] as? String ?: ""
            if (apkUrl.isEmpty() && name.endsWith(".apk") && url.isNotEmpty()) apkUrl = url
        }
        return ReleaseInfo(tagName, body, htmlUrl, apkUrl)
    }

    @JvmStatic
    fun compareVersions(currentVersion: String?, latestVersion: String?): Int {
        val currentParts = parseNumericParts(currentVersion)
        val latestParts = parseNumericParts(latestVersion)
        val maxLen = maxOf(currentParts.size, latestParts.size)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val l = latestParts.getOrElse(i) { 0 }
            if (c != l) return c.compareTo(l)
        }
        return 0
    }

    private fun parseNumericParts(version: String?): IntArray {
        if (version.isNullOrBlank()) return intArrayOf(0)
        var clean = version.trim()
        if (clean.startsWith("v", ignoreCase = true)) clean = clean.substring(1)
        clean.indexOf('-').takeIf { it >= 0 }?.let { clean = clean.substring(0, it) }
        return clean.split(".").map { token ->
            token.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 0
        }.toIntArray()
    }

    private fun readStream(input: InputStream?): String {
        input ?: return ""
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            var read: Int
            while (stream.read(buffer).also { read = it } != -1 && out.size() < MAX_RESPONSE_BYTES) {
                out.write(buffer, 0, read)
            }
            String(out.toByteArray(), StandardCharsets.UTF_8)
        }
    }
}
