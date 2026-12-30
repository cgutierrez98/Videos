package com.carlos.videos.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

class LibraryPreferences(context: Context) {
    private val preferences: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    val favorites: Set<String>
        get() = HashSet(preferences.getStringSet(KEY_FAVORITES, emptySet()) ?: emptySet())

    fun saveFavorites(favorites: Set<String>) {
        preferences.edit().putStringSet(KEY_FAVORITES, HashSet(favorites)).apply()
    }

    val isGridMode: Boolean
        get() = preferences.getBoolean(KEY_GRID_MODE, true)

    fun setGridMode(gridMode: Boolean) {
        preferences.edit().putBoolean(KEY_GRID_MODE, gridMode).apply()
    }

    val sortMode: Int
        get() {
            val mode = preferences.getInt(KEY_SORT_MODE, SORT_NAME)
            return if (mode in SORT_NAME..SORT_SIZE) mode else SORT_NAME
        }

    fun setSortMode(sortMode: Int) {
        preferences.edit().putInt(KEY_SORT_MODE, sortMode).apply()
    }

    val isSortAscending: Boolean
        get() = preferences.getBoolean(KEY_SORT_ASCENDING, true)

    fun setSortAscending(ascending: Boolean) {
        preferences.edit().putBoolean(KEY_SORT_ASCENDING, ascending).apply()
    }

    val selectedFolder: String
        get() = preferences.getString(KEY_SELECTED_FOLDER, "") ?: ""

    fun setSelectedFolder(folder: String?) {
        preferences.edit().putString(KEY_SELECTED_FOLDER, folder ?: "").apply()
    }

    fun wasPermissionRequested(): Boolean = preferences.getBoolean(KEY_PERMISSION_REQUESTED, false)

    fun markPermissionRequested() {
        preferences.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply()
    }

    val playlistsRaw: String
        get() = preferences.getString(KEY_PLAYLISTS_RAW, "") ?: ""

    fun savePlaylistsRaw(raw: String?) {
        preferences.edit().putString(KEY_PLAYLISTS_RAW, raw ?: "").apply()
    }

    val isEqualizerEnabled: Boolean
        get() = preferences.getBoolean(KEY_EQ_ENABLED, false)

    fun setEqualizerEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
    }

    val equalizerPreset: Int
        get() = preferences.getInt(KEY_EQ_PRESET, 0)

    fun setEqualizerPreset(preset: Int) {
        preferences.edit().putInt(KEY_EQ_PRESET, preset).apply()
    }

    val equalizerBands: FloatArray
        get() = FloatArray(5) { i -> preferences.getFloat(KEY_EQ_BAND_PREFIX + i, 0f) }

    fun setEqualizerBands(bands: FloatArray?) {
        bands ?: return
        val editor = preferences.edit()
        for (i in 0 until minOf(5, bands.size)) {
            editor.putFloat(KEY_EQ_BAND_PREFIX + i, bands[i])
        }
        editor.apply()
    }

    val themeMode: Int
        get() {
            val mode = preferences.getInt(KEY_THEME_MODE, THEME_DARK)
            return if (mode in THEME_SYSTEM..THEME_DARK) mode else THEME_DARK
        }

    fun setThemeMode(mode: Int) {
        preferences.edit().putInt(KEY_THEME_MODE, mode).apply()
    }

    val seekStepSeconds: Int
        get() {
            val step = preferences.getInt(KEY_SEEK_STEP_SECONDS, 10)
            return if (step == 5 || step == 10 || step == 15 || step == 30) step else 10
        }

    fun setSeekStepSeconds(seconds: Int) {
        preferences.edit().putInt(KEY_SEEK_STEP_SECONDS, seconds).apply()
    }

    val isSwapBrightnessVolume: Boolean
        get() = preferences.getBoolean(KEY_SWAP_BRIGHTNESS_VOLUME, false)

    fun setSwapBrightnessVolume(swap: Boolean) {
        preferences.edit().putBoolean(KEY_SWAP_BRIGHTNESS_VOLUME, swap).apply()
    }

    val isAutoPipEnabled: Boolean
        get() = preferences.getBoolean(KEY_AUTO_PIP, false)

    fun setAutoPipEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_AUTO_PIP, enabled).apply()
    }

    val volumeBoostPercent: Int
        get() = preferences.getInt(KEY_VOLUME_BOOST, 100).coerceIn(100, 200)

    fun setVolumeBoostPercent(percent: Int) {
        preferences.edit().putInt(KEY_VOLUME_BOOST, percent.coerceIn(100, 200)).apply()
    }

    val recentStreamsRaw: String
        get() = preferences.getString(KEY_RECENT_STREAMS_RAW, "") ?: ""

    fun saveRecentStreamsRaw(raw: String?) {
        preferences.edit().putString(KEY_RECENT_STREAMS_RAW, raw ?: "").apply()
    }

    fun getBookmarksRaw(uriKey: String?): String =
        if (uriKey.isNullOrEmpty()) "" else preferences.getString(PREFIX_BOOKMARKS + uriKey, "") ?: ""

    fun saveBookmarksRaw(uriKey: String?, raw: String?) {
        if (uriKey.isNullOrEmpty()) return
        val key = PREFIX_BOOKMARKS + uriKey
        if (raw.isNullOrEmpty()) preferences.edit().remove(key).apply()
        else preferences.edit().putString(key, raw).apply()
    }

    val allBookmarksRawMap: Map<String, String>
        get() {
            val result = linkedMapOf<String, String>()
            for ((key, value) in preferences.all) {
                if (key.startsWith(PREFIX_BOOKMARKS) && value is String && value.isNotEmpty()) {
                    result[key.removePrefix(PREFIX_BOOKMARKS)] = value
                }
            }
            return result
        }

    fun replaceAllBookmarksRawMap(bookmarksByUri: Map<String, String>?) {
        val editor = preferences.edit()
        preferences.all.keys.filter { it.startsWith(PREFIX_BOOKMARKS) }.forEach { editor.remove(it) }
        bookmarksByUri?.forEach { (uriKey, raw) ->
            if (uriKey.isNotEmpty() && raw.isNotEmpty()) {
                editor.putString(PREFIX_BOOKMARKS + uriKey, raw)
            }
        }
        editor.apply()
    }

    val hiddenUris: Set<String>
        get() = HashSet(preferences.getStringSet(KEY_HIDDEN_URIS, emptySet()) ?: emptySet())

    fun saveHiddenUris(hidden: Set<String>) {
        preferences.edit().putStringSet(KEY_HIDDEN_URIS, HashSet(hidden)).apply()
    }

    fun hideUri(uriKey: String?) {
        if (uriKey.isNullOrEmpty()) return
        val hidden = hiddenUris.toMutableSet()
        if (hidden.add(uriKey)) saveHiddenUris(hidden)
    }

    fun unhideUri(uriKey: String?) {
        uriKey ?: return
        val hidden = hiddenUris.toMutableSet()
        if (hidden.remove(uriKey)) saveHiddenUris(hidden)
    }

    val hiddenFolders: Set<String>
        get() = HashSet(preferences.getStringSet(KEY_HIDDEN_FOLDERS, emptySet()) ?: emptySet())

    fun saveHiddenFolders(folders: Set<String>) {
        preferences.edit().putStringSet(KEY_HIDDEN_FOLDERS, HashSet(folders)).apply()
    }

    fun hideFolder(folderName: String?) {
        if (folderName.isNullOrEmpty()) return
        val folders = hiddenFolders.toMutableSet()
        if (folders.add(folderName)) saveHiddenFolders(folders)
    }

    fun unhideFolder(folderName: String?) {
        folderName ?: return
        val folders = hiddenFolders.toMutableSet()
        if (folders.remove(folderName)) saveHiddenFolders(folders)
    }

    fun hasPrivatePin(): Boolean = !(preferences.getString(KEY_PRIVATE_PIN_HASH, "") ?: "").isEmpty()

    fun setPrivatePin(pin: String?) {
        val salt = generatePinSalt()
        preferences.edit()
            .putString(KEY_PRIVATE_PIN_SALT, salt)
            .putString(KEY_PRIVATE_PIN_HASH, hashPinWithSalt(pin, salt))
            .apply()
    }

    fun verifyPrivatePin(pin: String?): Boolean {
        val stored = preferences.getString(KEY_PRIVATE_PIN_HASH, "") ?: ""
        if (stored.isEmpty()) return false
        val salt = preferences.getString(KEY_PRIVATE_PIN_SALT, "") ?: ""
        return if (salt.isNotEmpty()) stored == hashPinWithSalt(pin, salt) else stored == hashPin(pin)
    }

    fun clearPrivatePin() {
        preferences.edit().remove(KEY_PRIVATE_PIN_HASH).remove(KEY_PRIVATE_PIN_SALT).apply()
    }

    fun recordLastPlayed(uri: Uri?, timestampMs: Long) {
        if (uri == null || timestampMs <= 0L) return
        preferences.edit().putLong(PREFIX_LAST_PLAYED + uri, timestampMs).apply()
    }

    fun getLastPlayed(uri: Uri?): Long =
        if (uri == null) 0L else preferences.getLong(PREFIX_LAST_PLAYED + uri, 0L).coerceAtLeast(0L)

    fun getPlaybackPosition(uri: Uri?): Long =
        if (uri == null) 0L else preferences.getLong(PREFIX_POSITION + uri, 0L).coerceAtLeast(0L)

    fun savePlaybackPosition(uri: Uri?, positionMs: Long, durationMs: Long) {
        uri ?: return
        val key = PREFIX_POSITION + uri
        if (shouldSavePlaybackPosition(positionMs, durationMs)) {
            preferences.edit().putLong(key, positionMs).apply()
        } else {
            preferences.edit().remove(key).apply()
        }
    }

    fun clearPlaybackPosition(uri: Uri?) {
        uri ?: return
        preferences.edit().remove(PREFIX_POSITION + uri).apply()
    }

    fun getLearnedDuration(uriKey: String?): Long =
        if (uriKey == null) 0L else preferences.getLong(PREFIX_DURATION + uriKey, 0L).coerceAtLeast(0L)

    fun saveLearnedDuration(uriKey: String?, durationMs: Long) {
        if (uriKey == null || durationMs <= 0L) return
        preferences.edit().putLong(PREFIX_DURATION + uriKey, durationMs).apply()
    }

    fun pruneDeletedUris(existingUriKeys: Set<String>?) {
        existingUriKeys ?: return
        val editor = preferences.edit()
        var changed = false

        val favs = favorites.toMutableSet()
        if (favs.retainAll(existingUriKeys)) {
            editor.putStringSet(KEY_FAVORITES, favs)
            changed = true
        }
        val hidden = hiddenUris.toMutableSet()
        if (hidden.retainAll(existingUriKeys)) {
            editor.putStringSet(KEY_HIDDEN_URIS, hidden)
            changed = true
        }
        for (key in preferences.all.keys) {
            val uriKey = when {
                key.startsWith(PREFIX_POSITION) -> key.removePrefix(PREFIX_POSITION)
                key.startsWith(PREFIX_DURATION) -> key.removePrefix(PREFIX_DURATION)
                key.startsWith(PREFIX_LAST_PLAYED) -> key.removePrefix(PREFIX_LAST_PLAYED)
                key.startsWith(PREFIX_BOOKMARKS) -> key.removePrefix(PREFIX_BOOKMARKS)
                else -> null
            }
            if (uriKey != null && !isNetworkUriKey(uriKey) && uriKey !in existingUriKeys) {
                editor.remove(key)
                changed = true
            }
        }
        if (changed) editor.apply()
    }

    companion object {
        const val SORT_NAME = 1
        const val SORT_NEWEST = 2
        const val SORT_DURATION = 3
        const val SORT_SIZE = 4

        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        private const val PREFERENCES_NAME = "video_library"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_GRID_MODE = "grid_mode"
        private const val KEY_SORT_MODE = "sort_mode"
        private const val KEY_SORT_ASCENDING = "sort_ascending"
        private const val KEY_SELECTED_FOLDER = "selected_folder"
        private const val KEY_PERMISSION_REQUESTED = "permission_requested"
        private const val KEY_PLAYLISTS_RAW = "custom_playlists_raw"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_BAND_PREFIX = "eq_band_"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_SEEK_STEP_SECONDS = "seek_step_seconds"
        private const val KEY_SWAP_BRIGHTNESS_VOLUME = "swap_brightness_volume"
        private const val KEY_HIDDEN_URIS = "hidden_uris"
        private const val KEY_HIDDEN_FOLDERS = "hidden_folders"
        private const val KEY_PRIVATE_PIN_HASH = "private_pin_hash"
        private const val KEY_PRIVATE_PIN_SALT = "private_pin_salt"
        private const val KEY_AUTO_PIP = "auto_pip_enabled"
        private const val KEY_VOLUME_BOOST = "volume_boost_percent"
        private const val KEY_RECENT_STREAMS_RAW = "recent_streams_raw"

        private const val PREFIX_POSITION = "position:"
        private const val PREFIX_DURATION = "duration:"
        private const val PREFIX_LAST_PLAYED = "last_played:"
        private const val PREFIX_BOOKMARKS = "bookmarks:"

        private const val MIN_SAVE_POSITION_MS = 3_000L
        private const val END_MARGIN_MS = 5_000L
        private const val END_PROGRESS_THRESHOLD = 0.95

        @JvmStatic
        fun applyThemeMode(mode: Int) {
            when (mode) {
                THEME_LIGHT -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                THEME_DARK -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            }
        }

        private fun isNetworkUriKey(uriKey: String): Boolean {
            val lower = uriKey.lowercase(Locale.ROOT)
            return lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("rtsp://") || lower.startsWith("mms://")
        }

        @JvmStatic
        fun shouldSavePlaybackPosition(positionMs: Long, durationMs: Long): Boolean {
            if (positionMs < MIN_SAVE_POSITION_MS) return false
            if (durationMs > 0L) {
                val endByMargin = (durationMs - END_MARGIN_MS).coerceAtLeast(0L)
                val endByRatio = (durationMs * END_PROGRESS_THRESHOLD).toLong()
                if (positionMs >= endByMargin || positionMs >= endByRatio) return false
            }
            return true
        }

        @JvmStatic
        fun hashPin(pin: String?): String = hashPinWithSalt(pin, "videos_pin")

        private fun hashPinWithSalt(pin: String?, salt: String): String {
            if (pin.isNullOrEmpty()) return ""
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest("$salt:$pin".toByteArray(StandardCharsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        private fun generatePinSalt(): String {
            val saltBytes = ByteArray(16)
            SecureRandom().nextBytes(saltBytes)
            return saltBytes.joinToString("") { "%02x".format(it) }
        }

        @JvmStatic
        fun buildRenamedFilename(originalTitle: String?, newBaseName: String?): String {
            val sanitized = newBaseName?.replace('/', '_')?.replace('\\', '_')?.trim().orEmpty()
            if (sanitized.isEmpty()) return ""
            var ext = ""
            if (originalTitle != null) {
                val dot = originalTitle.lastIndexOf('.')
                if (dot > 0 && dot < originalTitle.length - 1) ext = originalTitle.substring(dot)
            }
            return if (ext.isNotEmpty() && !sanitized.lowercase(Locale.ROOT).endsWith(ext.lowercase(Locale.ROOT))) {
                sanitized + ext
            } else sanitized
        }
    }
}
