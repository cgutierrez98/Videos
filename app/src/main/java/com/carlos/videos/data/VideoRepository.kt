package com.carlos.videos.data

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import com.carlos.videos.R
import com.carlos.videos.ui.player.VideoActivity
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.interfaces.IMedia
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class VideoRepository(context: Context, private val preferences: LibraryPreferences) {
    fun interface DurationResolvedListener {
        fun onDurationResolved(uri: Uri?, durationMs: Long)
    }

    data class SingleVideoMetadata(
        @JvmField val title: String?,
        @JvmField val sizeBytes: Long
    )

    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver
    private val mainHandler = Handler(Looper.getMainLooper())
    private val durationExecutor = Executors.newSingleThreadExecutor()
    private val resolvedDurations = ConcurrentHashMap<String, Long>()
    private val loadingDurations = Collections.synchronizedSet(mutableSetOf<String>())
    private var sharedLibVlc: LibVLC? = null

    fun queryAllVideos(): List<VideoItem> {
        val result = mutableListOf<VideoItem>()
        val cursor = contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            VIDEO_COLUMNS,
            null,
            null,
            null
        ) ?: throw IllegalStateException("MediaStore returned no cursor")

        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val durationCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
            val dateCol = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val bucketCol = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val widthCol = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val mimeCol = c.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            val pathCol = c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            val fallbackName = appContext.getString(R.string.app_name)

            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                result.add(
                    VideoItem(
                        uri = uri,
                        title = getStringOrDefault(c, nameCol, fallbackName),
                        durationMs = getLongOrZero(c, durationCol),
                        sizeBytes = getLongOrZero(c, sizeCol),
                        dateAddedSeconds = getLongOrZero(c, dateCol),
                        bucketName = getStringOrDefault(c, bucketCol, ""),
                        width = getIntOrZero(c, widthCol),
                        height = getIntOrZero(c, heightCol),
                        mimeType = getStringOrDefault(c, mimeCol, ""),
                        relativePath = getStringOrDefault(c, pathCol, "")
                    )
                )
            }
        }
        return result
    }

    fun querySingleMetadata(uri: Uri): SingleVideoMetadata {
        var title = uri.lastPathSegment
        var sizeBytes = 0L
        try {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val titleIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (titleIdx >= 0 && !c.isNull(titleIdx)) title = c.getString(titleIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                }
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to read metadata for video: $uri", e)
        }
        return SingleVideoMetadata(title, sizeBytes)
    }

    fun getEffectiveDuration(item: VideoItem): Long {
        if (item.durationMs > 0L) return item.durationMs
        val key = item.uri?.toString() ?: return 0L
        resolvedDurations[key]?.let { return it }
        val learned = preferences.getLearnedDuration(key)
        if (learned > 0L) {
            resolvedDurations[key] = learned
            return learned
        }
        return 0L
    }

    fun resolveDurationIfNeeded(item: VideoItem, listener: DurationResolvedListener) {
        val uri = item.uri ?: return
        if (getEffectiveDuration(item) > 0L) return
        val key = uri.toString()
        if (resolvedDurations.containsKey(key) || !loadingDurations.add(key)) return

        durationExecutor.execute {
            try {
                var length = extractWithRetriever(uri)
                if (length <= 0L && VideoActivity.isVlcFormat(item.title)) {
                    length = extractWithVlc(uri)
                }
                if (length > 0L) {
                    resolvedDurations[key] = length
                    preferences.saveLearnedDuration(key, length)
                    mainHandler.post { listener.onDurationResolved(uri, length) }
                } else {
                    resolvedDurations[key] = 0L
                }
            } finally {
                loadingDurations.remove(key)
            }
        }
    }

    private fun extractWithRetriever(uri: Uri): Long = try {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(appContext, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }
    } catch (_: Exception) {
        0L
    }

    private fun extractWithVlc(uri: Uri): Long {
        var media: Media? = null
        return try {
            contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                val vlc = getOrCreateLibVlc() ?: return 0L
                media = Media(vlc, fd.fileDescriptor).also { m ->
                    m.parseAsync(IMedia.Parse.ParseLocal, 2000)
                    var i = 0
                    while (i < 20 && !m.isParsed) {
                        if (Thread.currentThread().isInterrupted) return 0L
                        Thread.sleep(100)
                        i++
                    }
                }
                (media?.duration ?: 0L).coerceAtLeast(0L)
            } ?: 0L
        } catch (e: Throwable) {
            Log.d(TAG, "Unable to read duration via VLC for $uri", e)
            0L
        } finally {
            media?.release()
        }
    }

    @Synchronized
    private fun getOrCreateLibVlc(): LibVLC? {
        if (sharedLibVlc == null) {
            sharedLibVlc = try {
                LibVLC(appContext, ArrayList())
            } catch (e: Throwable) {
                Log.w(TAG, "Unable to initialize LibVLC for metadata", e)
                null
            }
        }
        return sharedLibVlc
    }

    fun release() {
        durationExecutor.shutdownNow()
        synchronized(this) {
            sharedLibVlc?.release()
            sharedLibVlc = null
        }
    }

    companion object {
        private const val TAG = "VideoRepository"
        private val VIDEO_COLUMNS = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.RELATIVE_PATH
        )

        private fun getStringOrDefault(c: Cursor, col: Int, fallback: String): String =
            if (col < 0 || c.isNull(col)) fallback else c.getString(col) ?: fallback

        private fun getLongOrZero(c: Cursor, col: Int): Long =
            if (col < 0 || c.isNull(col)) 0L else c.getLong(col).coerceAtLeast(0L)

        private fun getIntOrZero(c: Cursor, col: Int): Int =
            if (col < 0 || c.isNull(col)) 0 else c.getInt(col).coerceAtLeast(0)
    }
}
