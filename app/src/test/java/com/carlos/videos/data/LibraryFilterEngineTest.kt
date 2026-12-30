package com.carlos.videos.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryFilterEngineTest {
    private class FakeMeta : LibraryFilterEngine.MetadataProvider {
        val keys = mutableMapOf<VideoItem, String>()
        val hidden = mutableSetOf<VideoItem>()
        val favorites = mutableSetOf<VideoItem>()
        val lastPlayed = mutableMapOf<VideoItem, Long>()
        val positions = mutableMapOf<VideoItem, Long>()

        override fun keyOf(item: VideoItem): String = keys[item] ?: ""
        override fun isHidden(item: VideoItem): Boolean = hidden.contains(item)
        override fun isFavorite(item: VideoItem): Boolean = favorites.contains(item)
        override fun getLastPlayed(item: VideoItem): Long = lastPlayed[item] ?: 0L
        override fun getPlaybackPosition(item: VideoItem): Long = positions[item] ?: 0L
        override fun getEffectiveDuration(item: VideoItem): Long = item.durationMs
    }

    @Test
    fun filterAndSortCoversAllModesAndPrivacyIsolation() {
        val mb = 1024L * 1024L
        val a = VideoItem(null, "Alpha.mp4", 60_000L, 120L * mb, 10L, "Camera", 1920, 1080, "video/mp4", "DCIM/")
        val b = VideoItem(null, "Bravo.mkv", 30_000L, 20L * mb, 20L, "Movies", 1280, 720, "video/x-matroska", "Movies/")
        val secret = VideoItem(null, "Secret.mp4", 90_000L, 200L * mb, 30L, "Vault", 1920, 1080, "video/mp4", "DCIM/")

        val meta = FakeMeta().apply {
            keys[a] = "k1"; keys[b] = "k2"; keys[secret] = "k3"
            hidden.add(secret)
            favorites.add(b)
            lastPlayed[a] = 100L; lastPlayed[b] = 500L
            positions[secret] = 15_000L
        }
        val all = listOf(a, b, secret)

        assertEquals(listOf(a, b), LibraryFilterEngine.filterAndSort(all, LibraryFilterEngine.FilterState(LibraryFilterEngine.FILTER_ALL, "", "", null, null, LibraryPreferences.SORT_NAME, true), meta))
        assertEquals(listOf(b), LibraryFilterEngine.filterAndSort(all, LibraryFilterEngine.FilterState(LibraryFilterEngine.FILTER_ALL, "", "mkv", null, null, LibraryPreferences.SORT_NAME, true), meta))
        assertEquals(listOf(b, a), LibraryFilterEngine.filterAndSort(all, LibraryFilterEngine.FilterState(LibraryFilterEngine.FILTER_PLAYLISTS, "", "", listOf("k2", "k3", "k1"), null, LibraryPreferences.SORT_NAME, true), meta))
        assertEquals(listOf(b, a), LibraryFilterEngine.filterAndSort(all, LibraryFilterEngine.FilterState(LibraryFilterEngine.FILTER_RECENT, "", "", null, null, LibraryPreferences.SORT_NAME, true), meta))
        assertEquals(listOf(secret), LibraryFilterEngine.filterAndSort(all, LibraryFilterEngine.FilterState(LibraryFilterEngine.FILTER_HIDDEN, "", "", null, null, LibraryPreferences.SORT_NAME, true), meta))
        assertEquals(listOf(a), LibraryFilterEngine.filterAndSort(all, LibraryFilterEngine.FilterState(LibraryFilterEngine.FILTER_LARGE, "", "", null, null, LibraryPreferences.SORT_SIZE, false), meta))
    }
}
