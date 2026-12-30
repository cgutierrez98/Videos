package com.carlos.videos.data

import java.util.Locale

class BookmarkAndStreamStore(private val preferences: LibraryPreferences) {
    data class Bookmark(
        @JvmField val positionMs: Long,
        @JvmField val label: String
    )

    class StreamEntry(
        url: String?,
        title: String?,
        timestampMs: Long
    ) {
        @JvmField val url: String = url?.trim().orEmpty()
        @JvmField val title: String = if (title.isNullOrBlank()) deriveStreamTitle(this.url) else title.trim()
        @JvmField val timestampMs: Long = timestampMs.coerceAtLeast(0L)
    }

    class BackupData {
        @JvmField var themeMode: Int = LibraryPreferences.THEME_DARK
        @JvmField var seekStepSeconds: Int = 10
        @JvmField var swapGestures: Boolean = false
        @JvmField var autoPip: Boolean = false
        @JvmField var volumeBoostPercent: Int = 100
        @JvmField var eqEnabled: Boolean = false
        @JvmField var eqPreset: Int = 0
        @JvmField var eqBands: FloatArray = FloatArray(5)
        @JvmField var favorites: MutableSet<String> = mutableSetOf()
        @JvmField var playlistsRaw: String = ""
        @JvmField var recentStreamsRaw: String = ""
        @JvmField var bookmarksRawByUri: MutableMap<String, String> = linkedMapOf()
    }

    fun getBookmarks(uriKey: String?): List<Bookmark> =
        deserializeBookmarks(preferences.getBookmarksRaw(uriKey))

    fun addBookmark(uriKey: String?, positionMs: Long, label: String?): List<Bookmark> {
        val current = getBookmarks(uriKey).toMutableList()
        current.add(Bookmark(positionMs.coerceAtLeast(0L), label?.trim().orEmpty()))
        current.sortBy { it.positionMs }
        preferences.saveBookmarksRaw(uriKey, serializeBookmarks(current))
        return current.toList()
    }

    fun removeBookmark(uriKey: String?, index: Int): List<Bookmark> {
        val current = getBookmarks(uriKey).toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            preferences.saveBookmarksRaw(uriKey, serializeBookmarks(current))
        }
        return current.toList()
    }

    fun clearBookmarks(uriKey: String?) {
        preferences.saveBookmarksRaw(uriKey, "")
    }

    val recentStreams: List<StreamEntry>
        get() = deserializeStreams(preferences.recentStreamsRaw)

    fun recordStream(url: String?, title: String?, timestampMs: Long) {
        if (!isValidStreamUrl(url)) return
        val cleanUrl = url!!.trim()
        val current = recentStreams.toMutableList()
        current.removeAll { it.url.equals(cleanUrl, ignoreCase = true) }
        current.add(0, StreamEntry(cleanUrl, title, timestampMs))
        val trimmed = if (current.size > MAX_RECENT_STREAMS) current.subList(0, MAX_RECENT_STREAMS) else current
        preferences.saveRecentStreamsRaw(serializeStreams(trimmed))
    }

    fun clearRecentStreams() {
        preferences.saveRecentStreamsRaw("")
    }

    fun captureBackup(): BackupData = BackupData().apply {
        themeMode = preferences.themeMode
        seekStepSeconds = preferences.seekStepSeconds
        swapGestures = preferences.isSwapBrightnessVolume
        autoPip = preferences.isAutoPipEnabled
        volumeBoostPercent = preferences.volumeBoostPercent
        eqEnabled = preferences.isEqualizerEnabled
        eqPreset = preferences.equalizerPreset
        eqBands = preferences.equalizerBands
        favorites = preferences.favorites.toMutableSet()
        playlistsRaw = preferences.playlistsRaw
        recentStreamsRaw = preferences.recentStreamsRaw
        bookmarksRawByUri = preferences.allBookmarksRawMap.toMutableMap()
    }

    fun applyBackup(data: BackupData?) {
        data ?: return
        preferences.setThemeMode(data.themeMode)
        preferences.setSeekStepSeconds(data.seekStepSeconds)
        preferences.setSwapBrightnessVolume(data.swapGestures)
        preferences.setAutoPipEnabled(data.autoPip)
        preferences.setVolumeBoostPercent(data.volumeBoostPercent)
        preferences.setEqualizerEnabled(data.eqEnabled)
        preferences.setEqualizerPreset(data.eqPreset)
        if (data.eqBands.size == 5) preferences.setEqualizerBands(data.eqBands)
        preferences.saveFavorites(data.favorites)
        preferences.savePlaylistsRaw(data.playlistsRaw)
        preferences.saveRecentStreamsRaw(data.recentStreamsRaw)
        preferences.replaceAllBookmarksRawMap(data.bookmarksRawByUri)
    }

    companion object {
        private const val MAX_RECENT_STREAMS = 20

        @JvmStatic
        fun isValidStreamUrl(url: String?): Boolean {
            if (url == null) return false
            val trimmed = url.trim()
            if (trimmed.length < 10 || trimmed.contains(" ")) return false
            val lower = trimmed.lowercase(Locale.ROOT)
            val schemeEnd = when {
                lower.startsWith("http://") -> 7
                lower.startsWith("https://") -> 8
                lower.startsWith("rtsp://") -> 7
                lower.startsWith("mms://") -> 6
                else -> return false
            }
            val rest = trimmed.substring(schemeEnd)
            return rest.isNotEmpty() && !rest.startsWith("/")
        }

        @JvmStatic
        fun deriveStreamTitle(url: String?): String {
            if (url.isNullOrBlank()) return "Stream"
            var clean = url.trim()
            clean.indexOf('?').takeIf { it > 0 }?.let { clean = clean.substring(0, it) }
            clean.indexOf('#').takeIf { it > 0 }?.let { clean = clean.substring(0, it) }
            while (clean.endsWith("/") && clean.length > 1) clean = clean.dropLast(1)
            val schemeIdx = clean.indexOf("://")
            val afterScheme = if (schemeIdx >= 0) clean.substring(schemeIdx + 3) else clean
            val lastSlash = afterScheme.lastIndexOf('/')
            if (lastSlash >= 0 && lastSlash < afterScheme.length - 1) {
                val seg = afterScheme.substring(lastSlash + 1)
                if (seg.isNotEmpty()) return seg
            }
            return afterScheme.ifEmpty { "Stream" }
        }

        @JvmStatic
        fun serializeBookmarks(list: List<Bookmark>?): String {
            if (list.isNullOrEmpty()) return ""
            return list.joinToString("\n") { "${it.positionMs}\t${escapeField(it.label)}" }
        }

        @JvmStatic
        fun deserializeBookmarks(raw: String?): List<Bookmark> {
            if (raw.isNullOrEmpty()) return emptyList()
            val result = mutableListOf<Bookmark>()
            for (line in raw.split("\n")) {
                if (line.isEmpty()) continue
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                try {
                    result.add(Bookmark(line.substring(0, tab).toLong().coerceAtLeast(0L), unescapeField(line.substring(tab + 1))))
                } catch (_: NumberFormatException) {
                }
            }
            return result.sortedBy { it.positionMs }
        }

        @JvmStatic
        fun serializeStreams(list: List<StreamEntry>?): String {
            if (list.isNullOrEmpty()) return ""
            return list.joinToString("\n") { "${escapeField(it.url)}\t${escapeField(it.title)}\t${it.timestampMs}" }
        }

        @JvmStatic
        fun deserializeStreams(raw: String?): List<StreamEntry> {
            if (raw.isNullOrEmpty()) return emptyList()
            val result = mutableListOf<StreamEntry>()
            for (line in raw.split("\n")) {
                if (line.isEmpty()) continue
                val parts = line.split("\t")
                if (parts.size < 2) continue
                val url = unescapeField(parts[0])
                if (!isValidStreamUrl(url)) continue
                val title = unescapeField(parts[1])
                val ts = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                result.add(StreamEntry(url, title, ts))
            }
            return result
        }

        @JvmStatic
        fun serializeBackupJson(data: BackupData): String = JsonBackupCodec.serialize(data)

        @JvmStatic
        fun deserializeBackupJson(json: String?): BackupData = JsonBackupCodec.deserialize(json)

        private fun escapeField(value: String?): String {
            if (value.isNullOrEmpty()) return ""
            return buildString(value.length) {
                for (c in value) {
                    when (c) {
                        '\\' -> append("\\\\")
                        '\n' -> append("\\n")
                        '\t' -> append("\\t")
                        else -> append(c)
                    }
                }
            }
        }

        private fun unescapeField(value: String?): String {
            if (value.isNullOrEmpty()) return ""
            return buildString(value.length) {
                var i = 0
                while (i < value.length) {
                    val c = value[i]
                    if (c == '\\' && i + 1 < value.length) {
                        when (val next = value[++i]) {
                            'n' -> append('\n')
                            't' -> append('\t')
                            else -> append(next)
                        }
                    } else append(c)
                    i++
                }
            }
        }
    }
}
