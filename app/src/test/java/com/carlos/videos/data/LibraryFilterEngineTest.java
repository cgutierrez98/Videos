package com.carlos.videos.data;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;

public class LibraryFilterEngineTest {

    private static final class FakeMeta implements LibraryFilterEngine.MetadataProvider {
        final Map<VideoItem, String> keys = new HashMap<>();
        final Set<VideoItem> hidden = new HashSet<>();
        final Set<VideoItem> favorites = new HashSet<>();
        final Map<VideoItem, Long> lastPlayed = new HashMap<>();
        final Map<VideoItem, Long> positions = new HashMap<>();

        @Override
        public String keyOf(VideoItem item) {
            return keys.get(item);
        }

        @Override
        public boolean isHidden(VideoItem item) {
            return hidden.contains(item);
        }

        @Override
        public boolean isFavorite(VideoItem item) {
            return favorites.contains(item);
        }

        @Override
        public long getLastPlayed(VideoItem item) {
            return lastPlayed.getOrDefault(item, 0L);
        }

        @Override
        public long getPlaybackPosition(VideoItem item) {
            return positions.getOrDefault(item, 0L);
        }

        @Override
        public long getEffectiveDuration(VideoItem item) {
            return item.durationMs;
        }
    }

    @Test
    public void filterAndSort_coversAllModesAndPrivacyIsolation() {
        long mb = 1024L * 1024L;
        VideoItem a = new VideoItem(null, "Alpha.mp4", 60_000L, 120L * mb, 10L, "Camera", 1920, 1080, "video/mp4", "DCIM/");
        VideoItem b = new VideoItem(null, "Bravo.mkv", 30_000L, 20L * mb, 20L, "Movies", 1280, 720, "video/x-matroska", "Movies/");
        VideoItem secret = new VideoItem(null, "Secret.mp4", 90_000L, 200L * mb, 30L, "Vault", 1920, 1080, "video/mp4", "DCIM/");

        FakeMeta meta = new FakeMeta();
        meta.keys.put(a, "k1");
        meta.keys.put(b, "k2");
        meta.keys.put(secret, "k3");
        meta.hidden.add(secret);
        meta.favorites.add(b);
        meta.lastPlayed.put(a, 100L);
        meta.lastPlayed.put(b, 500L);
        meta.positions.put(secret, 15_000L);

        List<VideoItem> all = Arrays.asList(a, b, secret);

        // ALL hides secret
        List<VideoItem> visibleAll = LibraryFilterEngine.filterAndSort(
                all,
                new LibraryFilterEngine.FilterState(
                        LibraryFilterEngine.FILTER_ALL, "", "", null, null,
                        LibraryPreferences.SORT_NAME, true),
                meta);
        assertEquals(Arrays.asList(a, b), visibleAll);

        // Search by format matches MKV
        List<VideoItem> mkvOnly = LibraryFilterEngine.filterAndSort(
                all,
                new LibraryFilterEngine.FilterState(
                        LibraryFilterEngine.FILTER_ALL, "", "mkv", null, null,
                        LibraryPreferences.SORT_NAME, true),
                meta);
        assertEquals(Collections.singletonList(b), mkvOnly);

        // PLAYLISTS respects explicit order and excludes hidden
        List<VideoItem> playlist = LibraryFilterEngine.filterAndSort(
                all,
                new LibraryFilterEngine.FilterState(
                        LibraryFilterEngine.FILTER_PLAYLISTS, "", "",
                        Arrays.asList("k2", "k3", "k1"), null,
                        LibraryPreferences.SORT_NAME, true),
                meta);
        assertEquals(Arrays.asList(b, a), playlist);

        // RECENT orders most recent first and excludes hidden
        List<VideoItem> recent = LibraryFilterEngine.filterAndSort(
                all,
                new LibraryFilterEngine.FilterState(
                        LibraryFilterEngine.FILTER_RECENT, "", "", null, null,
                        LibraryPreferences.SORT_NAME, true),
                meta);
        assertEquals(Arrays.asList(b, a), recent);

        // HIDDEN returns only hidden items
        List<VideoItem> hidden = LibraryFilterEngine.filterAndSort(
                all,
                new LibraryFilterEngine.FilterState(
                        LibraryFilterEngine.FILTER_HIDDEN, "", "", null, null,
                        LibraryPreferences.SORT_NAME, true),
                meta);
        assertEquals(Collections.singletonList(secret), hidden);

        // LARGE excludes hidden large items
        List<VideoItem> large = LibraryFilterEngine.filterAndSort(
                all,
                new LibraryFilterEngine.FilterState(
                        LibraryFilterEngine.FILTER_LARGE, "", "", null, null,
                        LibraryPreferences.SORT_SIZE, false),
                meta);
        assertEquals(Collections.singletonList(a), large);
    }
}
