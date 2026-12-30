package com.carlos.videos.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object StorageTelemetryAnalyzer {
    const val LARGE_VIDEO_THRESHOLD_BYTES: Long = 100L * 1024L * 1024L
    private const val MIN_DUPLICATE_SIZE_BYTES: Long = 64L * 1024L

    fun interface DurationResolver {
        fun resolveDurationMs(item: VideoItem): Long
    }

    data class FolderStat(
        @JvmField val folderName: String,
        @JvmField val videoCount: Int,
        @JvmField val totalBytes: Long,
        @JvmField val sharePercent: Int
    )

    data class TelemetryReport(
        @JvmField val totalCount: Int,
        @JvmField val totalBytes: Long,
        @JvmField val totalDurationMs: Long,
        @JvmField val folderStats: List<FolderStat>,
        @JvmField val largeVideos: List<VideoItem>,
        @JvmField val duplicateCandidates: List<VideoItem>
    )

    @JvmStatic
    fun analyze(
        items: List<VideoItem>?,
        unknownFolderLabel: String,
        durationResolver: DurationResolver?
    ): TelemetryReport {
        if (items.isNullOrEmpty()) {
            return TelemetryReport(0, 0L, 0L, emptyList(), emptyList(), emptyList())
        }

        var totalBytes = 0L
        var totalDurationMs = 0L
        val folderTotals = mutableMapOf<String, LongArray>()
        val largeVideos = mutableListOf<VideoItem>()
        val byExactSize = mutableMapOf<Long, MutableList<VideoItem>>()
        val byNormalizedTitle = mutableMapOf<String, MutableList<VideoItem>>()

        for (item in items) {
            val size = item.sizeBytes.coerceAtLeast(0L)
            val dur = (durationResolver?.resolveDurationMs(item) ?: item.durationMs).coerceAtLeast(0L)
            totalBytes += size
            totalDurationMs += dur

            if (size >= LARGE_VIDEO_THRESHOLD_BYTES) largeVideos.add(item)

            val folder = item.bucketName.ifEmpty { unknownFolderLabel }
            val acc = folderTotals.getOrPut(folder) { LongArray(2) }
            acc[0] += 1L
            acc[1] += size

            if (size >= MIN_DUPLICATE_SIZE_BYTES) {
                byExactSize.getOrPut(size) { mutableListOf() }.add(item)
            }
            val normTitle = normalizeBaseTitle(item.title)
            if (normTitle.isNotEmpty()) {
                byNormalizedTitle.getOrPut(normTitle) { mutableListOf() }.add(item)
            }
        }

        largeVideos.sortByDescending { it.sizeBytes }

        val folderStats = folderTotals.entries.map { (name, acc) ->
            val pct = if (totalBytes > 0L) (acc[1] * 100f / totalBytes).roundToInt() else 0
            FolderStat(name, acc[0].toInt(), acc[1], pct)
        }.sortedByDescending { it.totalBytes }

        val duplicates = linkedSetOf<VideoItem>()
        for (group in byExactSize.values) {
            if (group.size > 1) duplicates.addAll(group)
        }
        for (group in byNormalizedTitle.values) {
            if (group.size > 1) {
                for (i in group.indices) {
                    val first = group[i]
                    val d1 = durationResolver?.resolveDurationMs(first) ?: first.durationMs
                    for (j in i + 1 until group.size) {
                        val second = group[j]
                        val d2 = durationResolver?.resolveDurationMs(second) ?: second.durationMs
                        if (d1 > 0L && d2 > 0L && abs(d1 - d2) <= 1000L) {
                            duplicates.add(first)
                            duplicates.add(second)
                        }
                    }
                }
            }
        }
        val sortedDuplicates = duplicates.sortedWith(
            compareByDescending<VideoItem> { it.sizeBytes }.thenBy { it.title ?: "" }
        )

        return TelemetryReport(
            items.size,
            totalBytes,
            totalDurationMs,
            folderStats,
            largeVideos,
            sortedDuplicates
        )
    }

    @JvmStatic
    fun normalizeBaseTitle(title: String?): String {
        if (title.isNullOrEmpty()) return ""
        val dot = title.lastIndexOf('.')
        var base = if (dot > 0) title.substring(0, dot) else title
        base = base.trim().lowercase(Locale.ROOT)
        base = base.replace(Regex("\\s*\\(\\d+\\)$"), "")
        base = base.replace(Regex("\\s*-\\s*copia$"), "")
        base = base.replace(Regex("\\s*-\\s*copy$"), "")
        return base.trim()
    }
}
