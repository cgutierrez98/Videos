package com.carlos.videos.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryAndBackupTest {
    @Test
    fun storageTelemetryDetectsLargeVideosFolderStatsAndDuplicates() {
        val mb = 1024L * 1024L
        val raceA = VideoItem(null, "Silverstone_Onboard.mp4", 120_000L, 150L * mb, 100L, "Camera", 1920, 1080, "video/mp4", "DCIM/Camera/")
        val raceACopy = VideoItem(null, "Silverstone_Onboard (1).mp4", 120_400L, 148L * mb, 110L, "Downloads", 1920, 1080, "video/mp4", "Download/")
        val exact1 = VideoItem(null, "Clip_A.mkv", 45_000L, 20L * mb, 120L, "Movies", 1280, 720, "video/x-matroska", "Movies/")
        val exact2 = VideoItem(null, "Renamed_Clip.mkv", 90_000L, 20L * mb, 130L, "Movies", 1280, 720, "video/x-matroska", "Movies/")
        val unique = VideoItem(null, "Intro.mp4", 8_000L, 5L * mb, 140L, "Camera", 1280, 720, "video/mp4", "DCIM/Camera/")

        val report = StorageTelemetryAnalyzer.analyze(
            listOf(raceA, raceACopy, exact1, exact2, unique), "Desconocido"
        ) { it.durationMs }

        assertEquals(5, report.totalCount)
        assertEquals(343L * mb, report.totalBytes)
        assertEquals(2, report.largeVideos.size)
        assertEquals("Silverstone_Onboard.mp4", report.largeVideos[0].title)
        assertEquals(4, report.duplicateCandidates.size)
        assertFalse(report.duplicateCandidates.contains(unique))
        assertEquals("Camera", report.folderStats[0].folderName)
        assertEquals(2, report.folderStats[0].videoCount)
    }

    @Test
    fun bookmarksAndStreamsRoundTripAndValidation() {
        assertTrue(BookmarkAndStreamStore.isValidStreamUrl("https://cdn.example.com/live/master.m3u8"))
        assertTrue(BookmarkAndStreamStore.isValidStreamUrl("rtsp://192.168.1.50:554/stream1"))
        assertFalse(BookmarkAndStreamStore.isValidStreamUrl("file:///sdcard/video.mp4"))
        assertFalse(BookmarkAndStreamStore.isValidStreamUrl("not a url"))
        assertEquals("master.m3u8", BookmarkAndStreamStore.deriveStreamTitle("https://cdn.example.com/live/master.m3u8?token=abc"))

        val parsed = BookmarkAndStreamStore.deserializeBookmarks(
            BookmarkAndStreamStore.serializeBookmarks(
                listOf(
                    BookmarkAndStreamStore.Bookmark(65_000L, "Adelantamiento\tT1"),
                    BookmarkAndStreamStore.Bookmark(12_000L, "Salida")
                )
            )
        )
        assertEquals(2, parsed.size)
        assertEquals(12_000L, parsed[0].positionMs)
        assertEquals("Salida", parsed[0].label)
        assertEquals(65_000L, parsed[1].positionMs)
        assertEquals("Adelantamiento\tT1", parsed[1].label)
    }

    @Test
    fun backupJsonRoundTripsAllFieldsWithEscapes() {
        val original = BookmarkAndStreamStore.BackupData().apply {
            themeMode = LibraryPreferences.THEME_LIGHT
            seekStepSeconds = 15
            swapGestures = true
            autoPip = true
            volumeBoostPercent = 165
            eqEnabled = true
            eqPreset = 2
            eqBands = floatArrayOf(-3f, 1.5f, 6f, 4.5f, 1f)
            favorites = mutableSetOf("content://media/external/video/media/10", "content://media/external/video/media/22")
            playlistsRaw = "id-1\tMis \"Favoritos\"\tcontent://media/external/video/media/10"
            recentStreamsRaw = "https://example.com/live.m3u8\tLive\t1700000000"
            bookmarksRawByUri = linkedMapOf("content://media/external/video/media/10" to "15000\tIntro\n90000\tFinal")
        }
        val restored = BookmarkAndStreamStore.deserializeBackupJson(BookmarkAndStreamStore.serializeBackupJson(original))
        assertEquals(LibraryPreferences.THEME_LIGHT, restored.themeMode)
        assertEquals(15, restored.seekStepSeconds)
        assertTrue(restored.swapGestures)
        assertTrue(restored.autoPip)
        assertEquals(165, restored.volumeBoostPercent)
        assertTrue(restored.eqEnabled)
        assertEquals(2, restored.eqPreset)
        assertArrayEquals(original.eqBands, restored.eqBands, 0.02f)
        assertEquals(original.favorites, restored.favorites)
        assertEquals(original.playlistsRaw, restored.playlistsRaw)
        assertEquals(original.recentStreamsRaw, restored.recentStreamsRaw)
        assertEquals(original.bookmarksRawByUri, restored.bookmarksRawByUri)
    }
}
