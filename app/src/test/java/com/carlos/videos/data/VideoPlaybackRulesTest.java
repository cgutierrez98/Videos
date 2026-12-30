package com.carlos.videos.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VideoPlaybackRulesTest {
    @Test
    public void discardsPositionNearStart() {
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(0L, 60_000L));
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(2_999L, 60_000L));
    }

    @Test
    public void savesPositionInMiddle() {
        assertTrue(LibraryPreferences.shouldSavePlaybackPosition(3_000L, 60_000L));
        assertTrue(LibraryPreferences.shouldSavePlaybackPosition(30_000L, 60_000L));
    }

    @Test
    public void discardsPositionNearEndByMarginOrPercentage() {
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(55_000L, 60_000L));
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(950_000L, 1_000_000L));
        assertTrue(LibraryPreferences.shouldSavePlaybackPosition(900_000L, 1_000_000L));
    }

    @Test
    public void savesPositionWhenDurationUnknownAndPastStartThreshold() {
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(1_500L, 0L));
        assertTrue(LibraryPreferences.shouldSavePlaybackPosition(10_000L, 0L));
    }

    @Test
    public void formatsVideoResolutionAndExtensionLabels() {
        VideoItem mkvItem = new VideoItem(
                null,
                "movie.sample.mkv",
                120_000L,
                2048L,
                1000L,
                "Movies",
                1920,
                1080,
                "video/x-matroska",
                "Movies/");
        assertEquals("1920 × 1080", mkvItem.getResolutionLabel());
        assertEquals("MKV", mkvItem.getExtensionLabel());

        VideoItem fallbackMimeItem = new VideoItem(
                null,
                "clip_without_extension",
                10_000L,
                512L,
                1000L,
                "",
                0,
                0,
                "video/mp4",
                "");
        assertEquals("", fallbackMimeItem.getResolutionLabel());
        assertEquals("MP4", fallbackMimeItem.getExtensionLabel());
    }
}
