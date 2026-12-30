package com.carlos.videos.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.appcompat.app.AppCompatDelegate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class LibraryPreferences {
    public static final int SORT_NAME = 1;
    public static final int SORT_NEWEST = 2;
    public static final int SORT_DURATION = 3;
    public static final int SORT_SIZE = 4;

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    private static final String PREFERENCES_NAME = "video_library";
    private static final String KEY_FAVORITES = "favorites";
    private static final String KEY_GRID_MODE = "grid_mode";
    private static final String KEY_SORT_MODE = "sort_mode";
    private static final String KEY_SORT_ASCENDING = "sort_ascending";
    private static final String KEY_SELECTED_FOLDER = "selected_folder";
    private static final String KEY_PERMISSION_REQUESTED = "permission_requested";
    private static final String KEY_PLAYLISTS_RAW = "custom_playlists_raw";
    private static final String KEY_EQ_ENABLED = "eq_enabled";
    private static final String KEY_EQ_PRESET = "eq_preset";
    private static final String KEY_EQ_BAND_PREFIX = "eq_band_";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_SEEK_STEP_SECONDS = "seek_step_seconds";
    private static final String KEY_SWAP_BRIGHTNESS_VOLUME = "swap_brightness_volume";
    private static final String KEY_HIDDEN_URIS = "hidden_uris";
    private static final String KEY_HIDDEN_FOLDERS = "hidden_folders";
    private static final String KEY_PRIVATE_PIN_HASH = "private_pin_hash";
    private static final String KEY_PRIVATE_PIN_SALT = "private_pin_salt";
    private static final String KEY_AUTO_PIP = "auto_pip_enabled";
    private static final String KEY_VOLUME_BOOST = "volume_boost_percent";
    private static final String KEY_RECENT_STREAMS_RAW = "recent_streams_raw";

    private static final String PREFIX_POSITION = "position:";
    private static final String PREFIX_DURATION = "duration:";
    private static final String PREFIX_LAST_PLAYED = "last_played:";
    private static final String PREFIX_BOOKMARKS = "bookmarks:";

    private static final long MIN_SAVE_POSITION_MS = 3_000L;
    private static final long END_MARGIN_MS = 5_000L;
    private static final double END_PROGRESS_THRESHOLD = 0.95;

    private final SharedPreferences preferences;

    public LibraryPreferences(Context context) {
        this.preferences = context.getApplicationContext()
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }

    public Set<String> getFavorites() {
        return new HashSet<>(preferences.getStringSet(KEY_FAVORITES, Collections.emptySet()));
    }

    public void saveFavorites(Set<String> favorites) {
        preferences.edit().putStringSet(KEY_FAVORITES, new HashSet<>(favorites)).apply();
    }

    public boolean isGridMode() {
        return preferences.getBoolean(KEY_GRID_MODE, true);
    }

    public void setGridMode(boolean gridMode) {
        preferences.edit().putBoolean(KEY_GRID_MODE, gridMode).apply();
    }

    public int getSortMode() {
        int mode = preferences.getInt(KEY_SORT_MODE, SORT_NAME);
        if (mode < SORT_NAME || mode > SORT_SIZE) {
            return SORT_NAME;
        }
        return mode;
    }

    public void setSortMode(int sortMode) {
        preferences.edit().putInt(KEY_SORT_MODE, sortMode).apply();
    }

    public boolean isSortAscending() {
        return preferences.getBoolean(KEY_SORT_ASCENDING, true);
    }

    public void setSortAscending(boolean ascending) {
        preferences.edit().putBoolean(KEY_SORT_ASCENDING, ascending).apply();
    }

    public String getSelectedFolder() {
        return preferences.getString(KEY_SELECTED_FOLDER, "");
    }

    public void setSelectedFolder(String folder) {
        preferences.edit().putString(KEY_SELECTED_FOLDER, folder == null ? "" : folder).apply();
    }

    public boolean wasPermissionRequested() {
        return preferences.getBoolean(KEY_PERMISSION_REQUESTED, false);
    }

    public void markPermissionRequested() {
        preferences.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply();
    }

    public String getPlaylistsRaw() {
        return preferences.getString(KEY_PLAYLISTS_RAW, "");
    }

    public void savePlaylistsRaw(String raw) {
        preferences.edit().putString(KEY_PLAYLISTS_RAW, raw == null ? "" : raw).apply();
    }

    public boolean isEqualizerEnabled() {
        return preferences.getBoolean(KEY_EQ_ENABLED, false);
    }

    public void setEqualizerEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_EQ_ENABLED, enabled).apply();
    }

    public int getEqualizerPreset() {
        return preferences.getInt(KEY_EQ_PRESET, 0);
    }

    public void setEqualizerPreset(int preset) {
        preferences.edit().putInt(KEY_EQ_PRESET, preset).apply();
    }

    public float[] getEqualizerBands() {
        float[] bands = new float[5];
        for (int i = 0; i < bands.length; i++) {
            bands[i] = preferences.getFloat(KEY_EQ_BAND_PREFIX + i, 0f);
        }
        return bands;
    }

    public void setEqualizerBands(float[] bands) {
        if (bands == null) {
            return;
        }
        SharedPreferences.Editor editor = preferences.edit();
        int count = Math.min(5, bands.length);
        for (int i = 0; i < count; i++) {
            editor.putFloat(KEY_EQ_BAND_PREFIX + i, bands[i]);
        }
        editor.apply();
    }

    public int getThemeMode() {
        int mode = preferences.getInt(KEY_THEME_MODE, THEME_DARK);
        if (mode < THEME_SYSTEM || mode > THEME_DARK) {
            return THEME_DARK;
        }
        return mode;
    }

    public void setThemeMode(int mode) {
        preferences.edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    public static void applyThemeMode(int mode) {
        switch (mode) {
            case THEME_LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case THEME_DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            case THEME_SYSTEM:
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    public int getSeekStepSeconds() {
        int step = preferences.getInt(KEY_SEEK_STEP_SECONDS, 10);
        return (step == 5 || step == 10 || step == 15 || step == 30) ? step : 10;
    }

    public void setSeekStepSeconds(int seconds) {
        preferences.edit().putInt(KEY_SEEK_STEP_SECONDS, seconds).apply();
    }

    public boolean isSwapBrightnessVolume() {
        return preferences.getBoolean(KEY_SWAP_BRIGHTNESS_VOLUME, false);
    }

    public void setSwapBrightnessVolume(boolean swap) {
        preferences.edit().putBoolean(KEY_SWAP_BRIGHTNESS_VOLUME, swap).apply();
    }

    public boolean isAutoPipEnabled() {
        return preferences.getBoolean(KEY_AUTO_PIP, false);
    }

    public void setAutoPipEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_AUTO_PIP, enabled).apply();
    }

    public int getVolumeBoostPercent() {
        int value = preferences.getInt(KEY_VOLUME_BOOST, 100);
        return Math.max(100, Math.min(200, value));
    }

    public void setVolumeBoostPercent(int percent) {
        int clamped = Math.max(100, Math.min(200, percent));
        preferences.edit().putInt(KEY_VOLUME_BOOST, clamped).apply();
    }

    public String getRecentStreamsRaw() {
        return preferences.getString(KEY_RECENT_STREAMS_RAW, "");
    }

    public void saveRecentStreamsRaw(String raw) {
        preferences.edit().putString(KEY_RECENT_STREAMS_RAW, raw == null ? "" : raw).apply();
    }

    public String getBookmarksRaw(String uriKey) {
        if (uriKey == null || uriKey.isEmpty()) {
            return "";
        }
        return preferences.getString(PREFIX_BOOKMARKS + uriKey, "");
    }

    public void saveBookmarksRaw(String uriKey, String raw) {
        if (uriKey == null || uriKey.isEmpty()) {
            return;
        }
        String key = PREFIX_BOOKMARKS + uriKey;
        if (raw == null || raw.isEmpty()) {
            preferences.edit().remove(key).apply();
        } else {
            preferences.edit().putString(key, raw).apply();
        }
    }

    public Map<String, String> getAllBookmarksRawMap() {
        Map<String, String> result = new java.util.LinkedHashMap<>();
        Map<String, ?> all = preferences.getAll();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String key = entry.getKey();
            if (key.startsWith(PREFIX_BOOKMARKS) && entry.getValue() instanceof String) {
                String raw = (String) entry.getValue();
                if (!raw.isEmpty()) {
                    result.put(key.substring(PREFIX_BOOKMARKS.length()), raw);
                }
            }
        }
        return result;
    }

    public void replaceAllBookmarksRawMap(Map<String, String> bookmarksByUri) {
        SharedPreferences.Editor editor = preferences.edit();
        for (String key : preferences.getAll().keySet()) {
            if (key.startsWith(PREFIX_BOOKMARKS)) {
                editor.remove(key);
            }
        }
        if (bookmarksByUri != null) {
            for (Map.Entry<String, String> entry : bookmarksByUri.entrySet()) {
                String uriKey = entry.getKey();
                String raw = entry.getValue();
                if (uriKey != null && !uriKey.isEmpty() && raw != null && !raw.isEmpty()) {
                    editor.putString(PREFIX_BOOKMARKS + uriKey, raw);
                }
            }
        }
        editor.apply();
    }

    public Set<String> getHiddenUris() {
        return new HashSet<>(preferences.getStringSet(KEY_HIDDEN_URIS, Collections.emptySet()));
    }

    public void saveHiddenUris(Set<String> hidden) {
        preferences.edit().putStringSet(KEY_HIDDEN_URIS, new HashSet<>(hidden)).apply();
    }

    public void hideUri(String uriKey) {
        if (uriKey == null || uriKey.isEmpty()) {
            return;
        }
        Set<String> hidden = getHiddenUris();
        if (hidden.add(uriKey)) {
            saveHiddenUris(hidden);
        }
    }

    public void unhideUri(String uriKey) {
        if (uriKey == null) {
            return;
        }
        Set<String> hidden = getHiddenUris();
        if (hidden.remove(uriKey)) {
            saveHiddenUris(hidden);
        }
    }

    public Set<String> getHiddenFolders() {
        return new HashSet<>(preferences.getStringSet(KEY_HIDDEN_FOLDERS, Collections.emptySet()));
    }

    public void saveHiddenFolders(Set<String> folders) {
        preferences.edit().putStringSet(KEY_HIDDEN_FOLDERS, new HashSet<>(folders)).apply();
    }

    public void hideFolder(String folderName) {
        if (folderName == null || folderName.isEmpty()) {
            return;
        }
        Set<String> folders = getHiddenFolders();
        if (folders.add(folderName)) {
            saveHiddenFolders(folders);
        }
    }

    public void unhideFolder(String folderName) {
        if (folderName == null) {
            return;
        }
        Set<String> folders = getHiddenFolders();
        if (folders.remove(folderName)) {
            saveHiddenFolders(folders);
        }
    }

    public boolean hasPrivatePin() {
        return !preferences.getString(KEY_PRIVATE_PIN_HASH, "").isEmpty();
    }

    public void setPrivatePin(String pin) {
        String salt = generatePinSalt();
        preferences.edit()
                .putString(KEY_PRIVATE_PIN_SALT, salt)
                .putString(KEY_PRIVATE_PIN_HASH, hashPinWithSalt(pin, salt))
                .apply();
    }

    public boolean verifyPrivatePin(String pin) {
        String stored = preferences.getString(KEY_PRIVATE_PIN_HASH, "");
        if (stored.isEmpty()) {
            return false;
        }
        String salt = preferences.getString(KEY_PRIVATE_PIN_SALT, "");
        if (!salt.isEmpty()) {
            return stored.equals(hashPinWithSalt(pin, salt));
        }
        return stored.equals(hashPin(pin));
    }

    public void clearPrivatePin() {
        preferences.edit()
                .remove(KEY_PRIVATE_PIN_HASH)
                .remove(KEY_PRIVATE_PIN_SALT)
                .apply();
    }

    public void recordLastPlayed(Uri uri, long timestampMs) {
        if (uri == null || timestampMs <= 0L) {
            return;
        }
        preferences.edit().putLong(PREFIX_LAST_PLAYED + uri, timestampMs).apply();
    }

    public long getLastPlayed(Uri uri) {
        if (uri == null) {
            return 0L;
        }
        return Math.max(0L, preferences.getLong(PREFIX_LAST_PLAYED + uri, 0L));
    }

    public long getPlaybackPosition(Uri uri) {
        if (uri == null) {
            return 0L;
        }
        return Math.max(0L, preferences.getLong(PREFIX_POSITION + uri, 0L));
    }

    public void savePlaybackPosition(Uri uri, long positionMs, long durationMs) {
        if (uri == null) {
            return;
        }
        String key = PREFIX_POSITION + uri;
        if (shouldSavePlaybackPosition(positionMs, durationMs)) {
            preferences.edit().putLong(key, positionMs).apply();
        } else {
            preferences.edit().remove(key).apply();
        }
    }

    public void clearPlaybackPosition(Uri uri) {
        if (uri == null) {
            return;
        }
        preferences.edit().remove(PREFIX_POSITION + uri).apply();
    }

    public long getLearnedDuration(String uriKey) {
        if (uriKey == null) {
            return 0L;
        }
        return Math.max(0L, preferences.getLong(PREFIX_DURATION + uriKey, 0L));
    }

    public void saveLearnedDuration(String uriKey, long durationMs) {
        if (uriKey == null || durationMs <= 0L) {
            return;
        }
        preferences.edit().putLong(PREFIX_DURATION + uriKey, durationMs).apply();
    }

    public void pruneDeletedUris(Set<String> existingUriKeys) {
        if (existingUriKeys == null) {
            return;
        }
        SharedPreferences.Editor editor = preferences.edit();
        boolean changed = false;

        Set<String> favorites = getFavorites();
        if (favorites.retainAll(existingUriKeys)) {
            editor.putStringSet(KEY_FAVORITES, favorites);
            changed = true;
        }

        Set<String> hidden = getHiddenUris();
        if (hidden.retainAll(existingUriKeys)) {
            editor.putStringSet(KEY_HIDDEN_URIS, hidden);
            changed = true;
        }

        Map<String, ?> allEntries = preferences.getAll();
        for (String key : allEntries.keySet()) {
            String uriKey = null;
            if (key.startsWith(PREFIX_POSITION)) {
                uriKey = key.substring(PREFIX_POSITION.length());
            } else if (key.startsWith(PREFIX_DURATION)) {
                uriKey = key.substring(PREFIX_DURATION.length());
            } else if (key.startsWith(PREFIX_LAST_PLAYED)) {
                uriKey = key.substring(PREFIX_LAST_PLAYED.length());
            } else if (key.startsWith(PREFIX_BOOKMARKS)) {
                uriKey = key.substring(PREFIX_BOOKMARKS.length());
            }
            if (uriKey != null && !isNetworkUriKey(uriKey) && !existingUriKeys.contains(uriKey)) {
                editor.remove(key);
                changed = true;
            }
        }
        if (changed) {
            editor.apply();
        }
    }

    private static boolean isNetworkUriKey(String uriKey) {
        String lower = uriKey.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://")
                || lower.startsWith("https://")
                || lower.startsWith("rtsp://")
                || lower.startsWith("mms://");
    }

    public static boolean shouldSavePlaybackPosition(long positionMs, long durationMs) {
        if (positionMs < MIN_SAVE_POSITION_MS) {
            return false;
        }
        if (durationMs > 0L) {
            long endThresholdByMargin = Math.max(0L, durationMs - END_MARGIN_MS);
            long endThresholdByRatio = (long) (durationMs * END_PROGRESS_THRESHOLD);
            if (positionMs >= endThresholdByMargin || positionMs >= endThresholdByRatio) {
                return false;
            }
        }
        return true;
    }

    public static String hashPin(String pin) {
        return hashPinWithSalt(pin, "videos_pin");
    }

    private static String hashPinWithSalt(String pin, String salt) {
        if (pin == null || pin.isEmpty()) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((salt + ":" + pin).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                String part = Integer.toHexString(0xff & b);
                if (part.length() == 1) {
                    hex.append('0');
                }
                hex.append(part);
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }

    private static String generatePinSalt() {
        byte[] saltBytes = new byte[16];
        new SecureRandom().nextBytes(saltBytes);
        StringBuilder hex = new StringBuilder(saltBytes.length * 2);
        for (byte b : saltBytes) {
            String part = Integer.toHexString(0xff & b);
            if (part.length() == 1) {
                hex.append('0');
            }
            hex.append(part);
        }
        return hex.toString();
    }

    public static String buildRenamedFilename(String originalTitle, String newBaseName) {
        if (newBaseName == null) {
            return "";
        }
        String sanitized = newBaseName.replace('/', '_').replace('\\', '_').trim();
        if (sanitized.isEmpty()) {
            return "";
        }
        String ext = "";
        if (originalTitle != null) {
            int dot = originalTitle.lastIndexOf('.');
            if (dot > 0 && dot < originalTitle.length() - 1) {
                ext = originalTitle.substring(dot);
            }
        }
        if (!ext.isEmpty() && !sanitized.toLowerCase(Locale.ROOT).endsWith(ext.toLowerCase(Locale.ROOT))) {
            return sanitized + ext;
        }
        return sanitized;
    }
}
