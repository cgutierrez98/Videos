package com.carlos.videos.data;

import com.carlos.videos.ui.library.MainActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java Strategy + State engine for library filtering, search, and sorting.
 * Decouples business rules from MainActivity so they are directly unit-testable on JVM.
 */
public final class LibraryFilterEngine {
    public static final int FILTER_ALL = 0;
    public static final int FILTER_RECENT = 1;
    public static final int FILTER_FAVORITES = 2;
    public static final int FILTER_PLAYLISTS = 3;
    public static final int FILTER_HIDDEN = 4;
    public static final int FILTER_LARGE = 5;
    public static final int FILTER_DUPLICATES = 6;

    public interface MetadataProvider {
        public String keyOf(VideoItem item);

        public boolean isHidden(VideoItem item);

        public boolean isFavorite(VideoItem item);

        public long getLastPlayed(VideoItem item);

        public long getPlaybackPosition(VideoItem item);

        public long getEffectiveDuration(VideoItem item);
    }

    public static final class FilterState {
        public final int filterMode;
        public final String selectedFolder;
        public final String query;
        public final List<String> playlistOrderUris;
        public final Set<String> duplicateCandidateUris;
        public final int sortMode;
        public final boolean sortAscending;

        public FilterState(
                int filterMode,
                String selectedFolder,
                String query,
                List<String> playlistOrderUris,
                Set<String> duplicateCandidateUris,
                int sortMode,
                boolean sortAscending) {
            this.filterMode = filterMode;
            this.selectedFolder = selectedFolder == null ? "" : selectedFolder;
            this.query = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
            this.playlistOrderUris = playlistOrderUris == null
                    ? Collections.emptyList()
                    : playlistOrderUris;
            this.duplicateCandidateUris = duplicateCandidateUris == null
                    ? Collections.emptySet()
                    : duplicateCandidateUris;
            this.sortMode = sortMode;
            this.sortAscending = sortAscending;
        }
    }

    private LibraryFilterEngine() {
    }

    public static List<VideoItem> filterAndSort(
            List<VideoItem> source,
            FilterState state,
            MetadataProvider metadata) {
        if (source == null || source.isEmpty() || state == null || metadata == null) {
            return new ArrayList<>();
        }

        List<VideoItem> result = new ArrayList<>();
        switch (state.filterMode) {
            case FILTER_PLAYLISTS:
                if (!state.playlistOrderUris.isEmpty()) {
                    Map<String, VideoItem> byKey = new HashMap<>(source.size());
                    for (VideoItem item : source) {
                        if (!metadata.isHidden(item)) {
                            byKey.put(metadata.keyOf(item), item);
                        }
                    }
                    for (String uriKey : state.playlistOrderUris) {
                        VideoItem item = byKey.get(uriKey);
                        if (item != null && matchesQuery(item, state.query)) {
                            result.add(item);
                        }
                    }
                }
                break;

            case FILTER_RECENT:
                for (VideoItem item : source) {
                    if (metadata.isHidden(item)) {
                        continue;
                    }
                    boolean hasRecent = metadata.getPlaybackPosition(item) > 0L
                            || metadata.getLastPlayed(item) > 0L;
                    if (hasRecent && matchesQuery(item, state.query)) {
                        result.add(item);
                    }
                }
                result.sort((first, second) -> {
                    int byTime = Long.compare(
                            metadata.getLastPlayed(second),
                            metadata.getLastPlayed(first));
                    if (byTime != 0) {
                        return byTime;
                    }
                    return Long.compare(
                            metadata.getPlaybackPosition(second),
                            metadata.getPlaybackPosition(first));
                });
                break;

            case FILTER_HIDDEN:
                for (VideoItem item : source) {
                    if (metadata.isHidden(item) && matchesQuery(item, state.query)) {
                        result.add(item);
                    }
                }
                result.sort(buildComparator(state.sortMode, state.sortAscending, metadata));
                break;

            case FILTER_LARGE:
                for (VideoItem item : source) {
                    if (!metadata.isHidden(item)
                            && item.sizeBytes >= StorageTelemetryAnalyzer.LARGE_VIDEO_THRESHOLD_BYTES
                            && matchesQuery(item, state.query)) {
                        result.add(item);
                    }
                }
                result.sort((a, b) -> Long.compare(b.sizeBytes, a.sizeBytes));
                break;

            case FILTER_DUPLICATES:
                for (VideoItem item : source) {
                    if (!metadata.isHidden(item)
                            && state.duplicateCandidateUris.contains(metadata.keyOf(item))
                            && matchesQuery(item, state.query)) {
                        result.add(item);
                    }
                }
                result.sort((a, b) -> {
                    int bySize = Long.compare(b.sizeBytes, a.sizeBytes);
                    return bySize != 0 ? bySize : a.title.compareToIgnoreCase(b.title);
                });
                break;

            case FILTER_FAVORITES:
            case FILTER_ALL:
            default:
                for (VideoItem item : source) {
                    if (metadata.isHidden(item)) {
                        continue;
                    }
                    boolean matchesFavorite = state.filterMode != FILTER_FAVORITES
                            || metadata.isFavorite(item);
                    boolean matchesFolder = state.selectedFolder.isEmpty()
                            || state.selectedFolder.equals(item.bucketName);
                    if (matchesFavorite && matchesFolder && matchesQuery(item, state.query)) {
                        result.add(item);
                    }
                }
                result.sort(buildComparator(state.sortMode, state.sortAscending, metadata));
                break;
        }
        return result;
    }

    public static boolean matchesQuery(VideoItem item, String normalizedQuery) {
        if (normalizedQuery == null || normalizedQuery.isEmpty()) {
            return true;
        }
        Locale locale = Locale.getDefault();
        String title = item.title == null ? "" : item.title.toLowerCase(locale);
        String folder = item.bucketName == null ? "" : item.bucketName.toLowerCase(locale);
        String ext = item.getExtensionLabel().toLowerCase(locale);
        return title.contains(normalizedQuery)
                || folder.contains(normalizedQuery)
                || ext.contains(normalizedQuery);
    }

    public static Comparator<VideoItem> buildComparator(
            int sortMode,
            boolean sortAscending,
            MetadataProvider metadata) {
        Comparator<VideoItem> base;
        switch (sortMode) {
            case LibraryPreferences.SORT_NEWEST:
                base = (first, second) -> Long.compare(first.dateAddedSeconds, second.dateAddedSeconds);
                break;
            case LibraryPreferences.SORT_DURATION:
                base = (first, second) -> Long.compare(
                        metadata.getEffectiveDuration(first),
                        metadata.getEffectiveDuration(second));
                break;
            case LibraryPreferences.SORT_SIZE:
                base = (first, second) -> Long.compare(first.sizeBytes, second.sizeBytes);
                break;
            case LibraryPreferences.SORT_NAME:
            default:
                base = (first, second) -> first.title.compareToIgnoreCase(second.title);
                break;
        }
        return sortAscending ? base : Collections.reverseOrder(base);
    }
}
