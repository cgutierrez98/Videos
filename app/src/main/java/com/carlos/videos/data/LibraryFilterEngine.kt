package com.carlos.videos.data

import java.util.Locale

object LibraryFilterEngine {
    const val FILTER_ALL = 0
    const val FILTER_RECENT = 1
    const val FILTER_FAVORITES = 2
    const val FILTER_PLAYLISTS = 3
    const val FILTER_HIDDEN = 4
    const val FILTER_LARGE = 5
    const val FILTER_DUPLICATES = 6

    interface MetadataProvider {
        fun keyOf(item: VideoItem): String
        fun isHidden(item: VideoItem): Boolean
        fun isFavorite(item: VideoItem): Boolean
        fun getLastPlayed(item: VideoItem): Long
        fun getPlaybackPosition(item: VideoItem): Long
        fun getEffectiveDuration(item: VideoItem): Long
    }

    class FilterState(
        @JvmField val filterMode: Int,
        selectedFolder: String?,
        query: String?,
        playlistOrderUris: List<String>?,
        duplicateCandidateUris: Set<String>?,
        @JvmField val sortMode: Int,
        @JvmField val sortAscending: Boolean
    ) {
        @JvmField val selectedFolder: String = selectedFolder ?: ""
        @JvmField val query: String = query?.trim()?.lowercase(Locale.getDefault()) ?: ""
        @JvmField val playlistOrderUris: List<String> = playlistOrderUris ?: emptyList()
        @JvmField val duplicateCandidateUris: Set<String> = duplicateCandidateUris ?: emptySet()
    }

    @JvmStatic
    fun filterAndSort(
        source: List<VideoItem>?,
        state: FilterState?,
        metadata: MetadataProvider?
    ): List<VideoItem> {
        if (source.isNullOrEmpty() || state == null || metadata == null) {
            return mutableListOf()
        }

        val result = mutableListOf<VideoItem>()
        when (state.filterMode) {
            FILTER_PLAYLISTS -> {
                if (state.playlistOrderUris.isNotEmpty()) {
                    val byKey = HashMap<String, VideoItem>(source.size)
                    for (item in source) {
                        if (!metadata.isHidden(item)) byKey[metadata.keyOf(item)] = item
                    }
                    for (uriKey in state.playlistOrderUris) {
                        val item = byKey[uriKey]
                        if (item != null && matchesQuery(item, state.query)) result.add(item)
                    }
                }
            }

            FILTER_RECENT -> {
                for (item in source) {
                    if (metadata.isHidden(item)) continue
                    val hasRecent = metadata.getPlaybackPosition(item) > 0L || metadata.getLastPlayed(item) > 0L
                    if (hasRecent && matchesQuery(item, state.query)) result.add(item)
                }
                result.sortWith { first, second ->
                    val byTime = metadata.getLastPlayed(second).compareTo(metadata.getLastPlayed(first))
                    if (byTime != 0) byTime
                    else metadata.getPlaybackPosition(second).compareTo(metadata.getPlaybackPosition(first))
                }
            }

            FILTER_HIDDEN -> {
                for (item in source) {
                    if (metadata.isHidden(item) && matchesQuery(item, state.query)) result.add(item)
                }
                result.sortWith(buildComparator(state.sortMode, state.sortAscending, metadata))
            }

            FILTER_LARGE -> {
                for (item in source) {
                    if (!metadata.isHidden(item)
                        && item.sizeBytes >= StorageTelemetryAnalyzer.LARGE_VIDEO_THRESHOLD_BYTES
                        && matchesQuery(item, state.query)
                    ) result.add(item)
                }
                result.sortByDescending { it.sizeBytes }
            }

            FILTER_DUPLICATES -> {
                for (item in source) {
                    if (!metadata.isHidden(item)
                        && state.duplicateCandidateUris.contains(metadata.keyOf(item))
                        && matchesQuery(item, state.query)
                    ) result.add(item)
                }
                result.sortWith(
                    compareByDescending<VideoItem> { it.sizeBytes }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title ?: "" }
                )
            }

            FILTER_FAVORITES, FILTER_ALL -> {
                for (item in source) {
                    if (metadata.isHidden(item)) continue
                    val matchesFav = state.filterMode != FILTER_FAVORITES || metadata.isFavorite(item)
                    val matchesFolder = state.selectedFolder.isEmpty() || state.selectedFolder == item.bucketName
                    if (matchesFav && matchesFolder && matchesQuery(item, state.query)) result.add(item)
                }
                result.sortWith(buildComparator(state.sortMode, state.sortAscending, metadata))
            }

            else -> {
                for (item in source) {
                    if (metadata.isHidden(item)) continue
                    val matchesFolder = state.selectedFolder.isEmpty() || state.selectedFolder == item.bucketName
                    if (matchesFolder && matchesQuery(item, state.query)) result.add(item)
                }
                result.sortWith(buildComparator(state.sortMode, state.sortAscending, metadata))
            }
        }
        return result
    }

    @JvmStatic
    fun matchesQuery(item: VideoItem, normalizedQuery: String?): Boolean {
        if (normalizedQuery.isNullOrEmpty()) return true
        val locale = Locale.getDefault()
        val title = (item.title ?: "").lowercase(locale)
        val folder = item.bucketName.lowercase(locale)
        val ext = item.extensionLabel.lowercase(locale)
        return title.contains(normalizedQuery) || folder.contains(normalizedQuery) || ext.contains(normalizedQuery)
    }

    @JvmStatic
    fun buildComparator(
        sortMode: Int,
        sortAscending: Boolean,
        metadata: MetadataProvider
    ): Comparator<VideoItem> {
        val base = when (sortMode) {
            LibraryPreferences.SORT_NEWEST -> Comparator<VideoItem> { a, b -> a.dateAddedSeconds.compareTo(b.dateAddedSeconds) }
            LibraryPreferences.SORT_DURATION -> Comparator { a, b -> metadata.getEffectiveDuration(a).compareTo(metadata.getEffectiveDuration(b)) }
            LibraryPreferences.SORT_SIZE -> Comparator { a, b -> a.sizeBytes.compareTo(b.sizeBytes) }
            else -> Comparator { a, b -> (a.title ?: "").compareTo(b.title ?: "", ignoreCase = true) }
        }
        return if (sortAscending) base else base.reversed()
    }
}
