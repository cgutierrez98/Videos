package com.carlos.videos.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class StorageTelemetryAnalyzer {
    public static final long LARGE_VIDEO_THRESHOLD_BYTES = 100L * 1024L * 1024L;
    private static final long MIN_DUPLICATE_SIZE_BYTES = 64L * 1024L;

    public interface DurationResolver {
        public long resolveDurationMs(VideoItem item);
    }

    public static final class FolderStat {
        public final String folderName;
        public final int videoCount;
        public final long totalBytes;
        public final int sharePercent;

        public FolderStat(String folderName, int videoCount, long totalBytes, int sharePercent) {
            this.folderName = folderName;
            this.videoCount = videoCount;
            this.totalBytes = totalBytes;
            this.sharePercent = sharePercent;
        }
    }

    public static final class TelemetryReport {
        public final int totalCount;
        public final long totalBytes;
        public final long totalDurationMs;
        public final List<FolderStat> folderStats;
        public final List<VideoItem> largeVideos;
        public final List<VideoItem> duplicateCandidates;

        public TelemetryReport(
                int totalCount,
                long totalBytes,
                long totalDurationMs,
                List<FolderStat> folderStats,
                List<VideoItem> largeVideos,
                List<VideoItem> duplicateCandidates) {
            this.totalCount = totalCount;
            this.totalBytes = totalBytes;
            this.totalDurationMs = totalDurationMs;
            this.folderStats = Collections.unmodifiableList(folderStats);
            this.largeVideos = Collections.unmodifiableList(largeVideos);
            this.duplicateCandidates = Collections.unmodifiableList(duplicateCandidates);
        }
    }

    private StorageTelemetryAnalyzer() {
    }

    public static TelemetryReport analyze(
            List<VideoItem> items,
            String unknownFolderLabel,
            DurationResolver durationResolver) {
        if (items == null || items.isEmpty()) {
            return new TelemetryReport(
                    0, 0L, 0L,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyList());
        }

        long totalBytes = 0L;
        long totalDurationMs = 0L;
        Map<String, long[]> folderTotals = new HashMap<>();
        List<VideoItem> largeVideos = new ArrayList<>();
        Map<Long, List<VideoItem>> byExactSize = new HashMap<>();
        Map<String, List<VideoItem>> byNormalizedTitle = new HashMap<>();

        for (VideoItem item : items) {
            long size = Math.max(0L, item.sizeBytes);
            long dur = durationResolver != null
                    ? Math.max(0L, durationResolver.resolveDurationMs(item))
                    : Math.max(0L, item.durationMs);
            totalBytes += size;
            totalDurationMs += dur;

            if (size >= LARGE_VIDEO_THRESHOLD_BYTES) {
                largeVideos.add(item);
            }

            String folder = item.bucketName.isEmpty() ? unknownFolderLabel : item.bucketName;
            long[] acc = folderTotals.get(folder);
            if (acc == null) {
                acc = new long[2];
                folderTotals.put(folder, acc);
            }
            acc[0] += 1L;
            acc[1] += size;

            if (size >= MIN_DUPLICATE_SIZE_BYTES) {
                byExactSize.computeIfAbsent(size, k -> new ArrayList<>()).add(item);
            }
            String normTitle = normalizeBaseTitle(item.title);
            if (!normTitle.isEmpty()) {
                byNormalizedTitle.computeIfAbsent(normTitle, k -> new ArrayList<>()).add(item);
            }
        }

        largeVideos.sort((a, b) -> Long.compare(b.sizeBytes, a.sizeBytes));

        List<FolderStat> folderStats = new ArrayList<>(folderTotals.size());
        for (Map.Entry<String, long[]> entry : folderTotals.entrySet()) {
            long count = entry.getValue()[0];
            long bytes = entry.getValue()[1];
            int pct = totalBytes > 0L ? Math.round(bytes * 100f / totalBytes) : 0;
            folderStats.add(new FolderStat(entry.getKey(), (int) count, bytes, pct));
        }
        folderStats.sort((a, b) -> Long.compare(b.totalBytes, a.totalBytes));

        List<VideoItem> duplicateSet = new ArrayList<>();
        for (List<VideoItem> sameSizeGroup : byExactSize.values()) {
            if (sameSizeGroup.size() > 1) {
                for (VideoItem candidate : sameSizeGroup) {
                    if (!duplicateSet.contains(candidate)) {
                        duplicateSet.add(candidate);
                    }
                }
            }
        }
        for (List<VideoItem> sameNameGroup : byNormalizedTitle.values()) {
            if (sameNameGroup.size() > 1) {
                for (int i = 0; i < sameNameGroup.size(); i++) {
                    VideoItem first = sameNameGroup.get(i);
                    long d1 = durationResolver != null
                            ? durationResolver.resolveDurationMs(first)
                            : first.durationMs;
                    for (int j = i + 1; j < sameNameGroup.size(); j++) {
                        VideoItem second = sameNameGroup.get(j);
                        long d2 = durationResolver != null
                                ? durationResolver.resolveDurationMs(second)
                                : second.durationMs;
                        if (d1 > 0L && d2 > 0L && Math.abs(d1 - d2) <= 1000L) {
                            if (!duplicateSet.contains(first)) {
                                duplicateSet.add(first);
                            }
                            if (!duplicateSet.contains(second)) {
                                duplicateSet.add(second);
                            }
                        }
                    }
                }
            }
        }
        duplicateSet.sort(Comparator.comparingLong((VideoItem v) -> -v.sizeBytes)
                .thenComparing(v -> v.title == null ? "" : v.title));

        return new TelemetryReport(
                items.size(),
                totalBytes,
                totalDurationMs,
                folderStats,
                largeVideos,
                duplicateSet);
    }

    public static String normalizeBaseTitle(String title) {
        if (title == null || title.isEmpty()) {
            return "";
        }
        String base = title;
        int dot = base.lastIndexOf('.');
        if (dot > 0) {
            base = base.substring(0, dot);
        }
        base = base.trim().toLowerCase(Locale.ROOT);
        base = base.replaceAll("\\s*\\(\\d+\\)$", "");
        base = base.replaceAll("\\s*-\\s*copia$", "");
        base = base.replaceAll("\\s*-\\s*copy$", "");
        return base.trim();
    }
}
