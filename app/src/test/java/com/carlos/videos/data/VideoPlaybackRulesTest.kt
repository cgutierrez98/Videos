package com.carlos.videos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlaybackRulesTest {
    @Test
    fun discardsPositionNearStart() {
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(0L, 60_000L))
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(2_999L, 60_000L))
    }

    @Test
    fun savesPositionInMiddle() {
        assertTrue(LibraryPreferences.shouldSavePlaybackPosition(3_000L, 60_000L))
        assertTrue(LibraryPreferences.shouldSavePlaybackPosition(30_000L, 60_000L))
    }

    @Test
    fun discardsPositionNearEndByMarginOrPercentage() {
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(55_000L, 60_000L))
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(950_000L, 1_000_000L))
        assertTrue(LibraryPreferences.shouldSavePlaybackPosition(900_000L, 1_000_000L))
    }

    @Test
    fun savesPositionWhenDurationUnknownAndPastStartThreshold() {
        assertFalse(LibraryPreferences.shouldSavePlaybackPosition(1_500L, 0L))
        assertTrue(LibraryPreferences.shouldSavePlaybackPosition(10_000L, 0L))
    }

    @Test
    fun formatsVideoResolutionAndExtensionLabels() {
        val mkvItem = VideoItem(null, "movie.sample.mkv", 120_000L, 2048L, 1000L, "Movies", 1920, 1080, "video/x-matroska", "Movies/")
        assertEquals("1920 × 1080", mkvItem.resolutionLabel)
        assertEquals("MKV", mkvItem.extensionLabel)

        val fallbackItem = VideoItem(null, "clip_without_extension", 10_000L, 512L, 1000L, "", 0, 0, "video/mp4", "")
        assertEquals("", fallbackItem.resolutionLabel)
        assertEquals("MP4", fallbackItem.extensionLabel)
    }
}
