package com.carlos.videos.data

import android.net.Uri
import java.util.Locale

data class VideoItem(
    @JvmField val uri: Uri?,
    @JvmField val title: String?,
    @JvmField val durationMs: Long,
    @JvmField val sizeBytes: Long,
    @JvmField val dateAddedSeconds: Long,
    @JvmField val bucketName: String,
    @JvmField val width: Int,
    @JvmField val height: Int,
    @JvmField val mimeType: String,
    @JvmField val relativePath: String
) {
    constructor(
        uri: Uri?,
        title: String?,
        durationMs: Long,
        sizeBytes: Long,
        dateAddedSeconds: Long,
        bucketName: String?,
        width: Int,
        height: Int,
        mimeType: String?,
        relativePath: String?,
        @Suppress("UNUSED_PARAMETER") unused: Unit = Unit
    ) : this(
        uri, title, durationMs, sizeBytes, dateAddedSeconds,
        bucketName ?: "", width, height, mimeType ?: "", relativePath ?: ""
    )

    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "$width × $height" else ""

    val extensionLabel: String
        get() {
            if (title != null) {
                val dot = title.lastIndexOf('.')
                if (dot > 0 && dot < title.length - 1) {
                    return title.substring(dot + 1).uppercase(Locale.ROOT)
                }
            }
            if (mimeType.isNotEmpty()) {
                val slash = mimeType.indexOf('/')
                if (slash >= 0 && slash < mimeType.length - 1) {
                    return mimeType.substring(slash + 1).uppercase(Locale.ROOT)
                }
            }
            return ""
        }
}
