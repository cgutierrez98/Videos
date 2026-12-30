package com.carlos.videos.data;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TelemetryAndBackupTest {

    @Test
    public void storageTelemetry_detectsLargeVideosFolderStatsAndDuplicates() {
        long mb = 1024L * 1024L;
        VideoItem raceA = new VideoItem(
                null, "Silverstone_Onboard.mp4", 120_000L, 150L * mb, 100L,
                "Camera", 1920, 1080, "video/mp4", "DCIM/Camera/");
        VideoItem raceACopy = new VideoItem(
                null, "Silverstone_Onboard (1).mp4", 120_400L, 148L * mb, 110L,
                "Downloads", 1920, 1080, "video/mp4", "Download/");
        VideoItem exactSize1 = new VideoItem(
                null, "Clip_A.mkv", 45_000L, 20L * mb, 120L,
                "Movies", 1280, 720, "video/x-matroska", "Movies/");
        VideoItem exactSize2 = new VideoItem(
                null, "Renamed_Clip.mkv", 90_000L, 20L * mb, 130L,
                "Movies", 1280, 720, "video/x-matroska", "Movies/");
        VideoItem uniqueSmall = new VideoItem(
                null, "Intro.mp4", 8_000L, 5L * mb, 140L,
                "Camera", 1280, 720, "video/mp4", "DCIM/Camera/");

        StorageTelemetryAnalyzer.TelemetryReport report = StorageTelemetryAnalyzer.analyze(
                Arrays.asList(raceA, raceACopy, exactSize1, exactSize2, uniqueSmall),
                "Desconocido",
                item -> item.durationMs);

        assertEquals(5, report.totalCount);
        assertEquals(343L * mb, report.totalBytes);
        assertEquals(2, report.largeVideos.size());
        assertEquals("Silverstone_Onboard.mp4", report.largeVideos.get(0).title);
        assertEquals(4, report.duplicateCandidates.size());
        assertFalse(report.duplicateCandidates.contains(uniqueSmall));
        assertEquals("Camera", report.folderStats.get(0).folderName);
        assertEquals(2, report.folderStats.get(0).videoCount);
    }

    @Test
    public void bookmarksAndStreams_roundTripAndValidation() {
        assertTrue(BookmarkAndStreamStore.isValidStreamUrl("https://cdn.example.com/live/master.m3u8"));
        assertTrue(BookmarkAndStreamStore.isValidStreamUrl("rtsp://192.168.1.50:554/stream1"));
        assertFalse(BookmarkAndStreamStore.isValidStreamUrl("file:///sdcard/video.mp4"));
        assertFalse(BookmarkAndStreamStore.isValidStreamUrl("not a url"));
        assertEquals("master.m3u8",
                BookmarkAndStreamStore.deriveStreamTitle("https://cdn.example.com/live/master.m3u8?token=abc"));

        List<BookmarkAndStreamStore.Bookmark> bookmarks = Arrays.asList(
                new BookmarkAndStreamStore.Bookmark(65_000L, "Adelantamiento\tT1"),
                new BookmarkAndStreamStore.Bookmark(12_000L, "Salida"));
        String raw = BookmarkAndStreamStore.serializeBookmarks(bookmarks);
        List<BookmarkAndStreamStore.Bookmark> parsed = BookmarkAndStreamStore.deserializeBookmarks(raw);

        assertEquals(2, parsed.size());
        assertEquals(12_000L, parsed.get(0).positionMs);
        assertEquals("Salida", parsed.get(0).label);
        assertEquals(65_000L, parsed.get(1).positionMs);
        assertEquals("Adelantamiento\tT1", parsed.get(1).label);
    }

    @Test
    public void backupJson_roundTripsAllFieldsWithEscapes() {
        BookmarkAndStreamStore.BackupData original = new BookmarkAndStreamStore.BackupData();
        original.themeMode = LibraryPreferences.THEME_LIGHT;
        original.seekStepSeconds = 15;
        original.swapGestures = true;
        original.autoPip = true;
        original.volumeBoostPercent = 165;
        original.eqEnabled = true;
        original.eqPreset = 2;
        original.eqBands = new float[]{-3f, 1.5f, 6f, 4.5f, 1f};
        original.favorites = new HashSet<>(Arrays.asList(
                "content://media/external/video/media/10",
                "content://media/external/video/media/22"));
        original.playlistsRaw = "id-1\tMis \"Favoritos\"\tcontent://media/external/video/media/10";
        original.recentStreamsRaw = "https://example.com/live.m3u8\tLive\t1700000000";
        original.bookmarksRawByUri = new LinkedHashMap<>();
        original.bookmarksRawByUri.put("content://media/external/video/media/10", "15000\tIntro\n90000\tFinal");

        String json = BookmarkAndStreamStore.serializeBackupJson(original);
        BookmarkAndStreamStore.BackupData restored = BookmarkAndStreamStore.deserializeBackupJson(json);

        assertEquals(LibraryPreferences.THEME_LIGHT, restored.themeMode);
        assertEquals(15, restored.seekStepSeconds);
        assertTrue(restored.swapGestures);
        assertTrue(restored.autoPip);
        assertEquals(165, restored.volumeBoostPercent);
        assertTrue(restored.eqEnabled);
        assertEquals(2, restored.eqPreset);
        assertArrayEquals(original.eqBands, restored.eqBands, 0.02f);
        assertEquals(original.favorites, restored.favorites);
        assertEquals(original.playlistsRaw, restored.playlistsRaw);
        assertEquals(original.recentStreamsRaw, restored.recentStreamsRaw);
        assertEquals(original.bookmarksRawByUri, restored.bookmarksRawByUri);
    }
}
