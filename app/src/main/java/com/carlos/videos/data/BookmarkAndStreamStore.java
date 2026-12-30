package com.carlos.videos.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class BookmarkAndStreamStore {
    private static final int MAX_RECENT_STREAMS = 20;

    public static final class Bookmark {
        public final long positionMs;
        public final String label;

        public Bookmark(long positionMs, String label) {
            this.positionMs = Math.max(0L, positionMs);
            this.label = label == null ? "" : label.trim();
        }
    }

    public static final class StreamEntry {
        public final String url;
        public final String title;
        public final long timestampMs;

        public StreamEntry(String url, String title, long timestampMs) {
            this.url = url == null ? "" : url.trim();
            this.title = (title == null || title.trim().isEmpty())
                    ? deriveStreamTitle(this.url)
                    : title.trim();
            this.timestampMs = Math.max(0L, timestampMs);
        }
    }

    public static final class BackupData {
        public int themeMode = LibraryPreferences.THEME_DARK;
        public int seekStepSeconds = 10;
        public boolean swapGestures = false;
        public boolean autoPip = false;
        public int volumeBoostPercent = 100;
        public boolean eqEnabled = false;
        public int eqPreset = 0;
        public float[] eqBands = new float[5];
        public Set<String> favorites = new HashSet<>();
        public String playlistsRaw = "";
        public String recentStreamsRaw = "";
        public Map<String, String> bookmarksRawByUri = new LinkedHashMap<>();
    }

    private final LibraryPreferences preferences;

    public BookmarkAndStreamStore(LibraryPreferences preferences) {
        this.preferences = preferences;
    }

    public List<Bookmark> getBookmarks(String uriKey) {
        return deserializeBookmarks(preferences.getBookmarksRaw(uriKey));
    }

    public List<Bookmark> addBookmark(String uriKey, long positionMs, String label) {
        List<Bookmark> current = new ArrayList<>(getBookmarks(uriKey));
        current.add(new Bookmark(positionMs, label));
        current.sort(Comparator.comparingLong(b -> b.positionMs));
        preferences.saveBookmarksRaw(uriKey, serializeBookmarks(current));
        return Collections.unmodifiableList(current);
    }

    public List<Bookmark> removeBookmark(String uriKey, int index) {
        List<Bookmark> current = new ArrayList<>(getBookmarks(uriKey));
        if (index >= 0 && index < current.size()) {
            current.remove(index);
            preferences.saveBookmarksRaw(uriKey, serializeBookmarks(current));
        }
        return Collections.unmodifiableList(current);
    }

    public void clearBookmarks(String uriKey) {
        preferences.saveBookmarksRaw(uriKey, "");
    }

    public List<StreamEntry> getRecentStreams() {
        return deserializeStreams(preferences.getRecentStreamsRaw());
    }

    public void recordStream(String url, String title, long timestampMs) {
        if (!isValidStreamUrl(url)) {
            return;
        }
        String cleanUrl = url.trim();
        List<StreamEntry> current = new ArrayList<>(getRecentStreams());
        current.removeIf(entry -> entry.url.equalsIgnoreCase(cleanUrl));
        current.add(0, new StreamEntry(cleanUrl, title, timestampMs));
        if (current.size() > MAX_RECENT_STREAMS) {
            current = new ArrayList<>(current.subList(0, MAX_RECENT_STREAMS));
        }
        preferences.saveRecentStreamsRaw(serializeStreams(current));
    }

    public void clearRecentStreams() {
        preferences.saveRecentStreamsRaw("");
    }

    public BackupData captureBackup() {
        BackupData data = new BackupData();
        data.themeMode = preferences.getThemeMode();
        data.seekStepSeconds = preferences.getSeekStepSeconds();
        data.swapGestures = preferences.isSwapBrightnessVolume();
        data.autoPip = preferences.isAutoPipEnabled();
        data.volumeBoostPercent = preferences.getVolumeBoostPercent();
        data.eqEnabled = preferences.isEqualizerEnabled();
        data.eqPreset = preferences.getEqualizerPreset();
        data.eqBands = preferences.getEqualizerBands();
        data.favorites = preferences.getFavorites();
        data.playlistsRaw = preferences.getPlaylistsRaw();
        data.recentStreamsRaw = preferences.getRecentStreamsRaw();
        data.bookmarksRawByUri = preferences.getAllBookmarksRawMap();
        return data;
    }

    public void applyBackup(BackupData data) {
        if (data == null) {
            return;
        }
        preferences.setThemeMode(data.themeMode);
        preferences.setSeekStepSeconds(data.seekStepSeconds);
        preferences.setSwapBrightnessVolume(data.swapGestures);
        preferences.setAutoPipEnabled(data.autoPip);
        preferences.setVolumeBoostPercent(data.volumeBoostPercent);
        preferences.setEqualizerEnabled(data.eqEnabled);
        preferences.setEqualizerPreset(data.eqPreset);
        if (data.eqBands != null && data.eqBands.length == 5) {
            preferences.setEqualizerBands(data.eqBands);
        }
        if (data.favorites != null) {
            preferences.saveFavorites(data.favorites);
        }
        preferences.savePlaylistsRaw(data.playlistsRaw);
        preferences.saveRecentStreamsRaw(data.recentStreamsRaw);
        preferences.replaceAllBookmarksRawMap(data.bookmarksRawByUri);
    }

    public static boolean isValidStreamUrl(String url) {
        if (url == null) {
            return false;
        }
        String trimmed = url.trim();
        if (trimmed.length() < 10 || trimmed.contains(" ")) {
            return false;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        int schemeEnd;
        if (lower.startsWith("http://")) {
            schemeEnd = 7;
        } else if (lower.startsWith("https://")) {
            schemeEnd = 8;
        } else if (lower.startsWith("rtsp://")) {
            schemeEnd = 7;
        } else if (lower.startsWith("mms://")) {
            schemeEnd = 6;
        } else {
            return false;
        }
        String rest = trimmed.substring(schemeEnd);
        return !rest.isEmpty() && !rest.startsWith("/");
    }

    public static String deriveStreamTitle(String url) {
        if (url == null || url.trim().isEmpty()) {
            return "Stream";
        }
        String clean = url.trim();
        int queryIdx = clean.indexOf('?');
        if (queryIdx > 0) {
            clean = clean.substring(0, queryIdx);
        }
        int fragmentIdx = clean.indexOf('#');
        if (fragmentIdx > 0) {
            clean = clean.substring(0, fragmentIdx);
        }
        while (clean.endsWith("/") && clean.length() > 1) {
            clean = clean.substring(0, clean.length() - 1);
        }
        int schemeIdx = clean.indexOf("://");
        String afterScheme = schemeIdx >= 0 ? clean.substring(schemeIdx + 3) : clean;
        int lastSlash = afterScheme.lastIndexOf('/');
        if (lastSlash >= 0 && lastSlash < afterScheme.length() - 1) {
            String segment = afterScheme.substring(lastSlash + 1);
            if (!segment.isEmpty()) {
                return segment;
            }
        }
        return afterScheme.isEmpty() ? "Stream" : afterScheme;
    }

    static String serializeBookmarks(List<Bookmark> list) {
        if (list == null || list.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            Bookmark b = list.get(i);
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(b.positionMs).append('\t').append(escapeField(b.label));
        }
        return sb.toString();
    }

    static List<Bookmark> deserializeBookmarks(String raw) {
        List<Bookmark> result = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        String[] lines = raw.split("\n", -1);
        for (String line : lines) {
            if (line.isEmpty()) {
                continue;
            }
            int tab = line.indexOf('\t');
            if (tab <= 0) {
                continue;
            }
            try {
                long pos = Long.parseLong(line.substring(0, tab));
                String label = unescapeField(line.substring(tab + 1));
                result.add(new Bookmark(pos, label));
            } catch (NumberFormatException ignored) {
            }
        }
        result.sort(Comparator.comparingLong(b -> b.positionMs));
        return result;
    }

    static String serializeStreams(List<StreamEntry> list) {
        if (list == null || list.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            StreamEntry entry = list.get(i);
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(escapeField(entry.url))
                    .append('\t')
                    .append(escapeField(entry.title))
                    .append('\t')
                    .append(entry.timestampMs);
        }
        return sb.toString();
    }

    static List<StreamEntry> deserializeStreams(String raw) {
        List<StreamEntry> result = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        String[] lines = raw.split("\n", -1);
        for (String line : lines) {
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            if (parts.length < 2) {
                continue;
            }
            String url = unescapeField(parts[0]);
            if (!isValidStreamUrl(url)) {
                continue;
            }
            String title = unescapeField(parts[1]);
            long ts = 0L;
            if (parts.length >= 3) {
                try {
                    ts = Long.parseLong(parts[2]);
                } catch (NumberFormatException ignored) {
                }
            }
            result.add(new StreamEntry(url, title, ts));
        }
        return result;
    }

    private static String escapeField(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\') {
                out.append("\\\\");
            } else if (c == '\n') {
                out.append("\\n");
            } else if (c == '\t') {
                out.append("\\t");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String unescapeField(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                if (next == 'n') {
                    out.append('\n');
                } else if (next == 't') {
                    out.append('\t');
                } else {
                    out.append(next);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    // Delegated to JsonBackupCodec (pure-Java RFC 8259 JSON serializer & parser)
    public static String serializeBackupJson(BackupData data) {
        return JsonBackupCodec.serialize(data);
    }

    public static BackupData deserializeBackupJson(String json) {
        return JsonBackupCodec.deserialize(json);
    }
}
