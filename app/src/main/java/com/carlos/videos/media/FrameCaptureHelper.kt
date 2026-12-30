package com.carlos.videos.media

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.provider.MediaStore
import android.util.Log
import android.view.PixelCopy
import android.widget.VideoView
import java.util.concurrent.ExecutorService

object FrameCaptureHelper {
    private const val TAG = "FrameCaptureHelper"

    fun interface Callback {
        fun onComplete(success: Boolean)
    }

    @JvmStatic
    fun captureAndSave(
        context: Context,
        videoUri: Uri,
        positionMs: Long,
        videoView: VideoView?,
        executor: ExecutorService,
        mainHandler: Handler,
        callback: Callback
    ) {
        val appContext = context.applicationContext
        executor.execute {
            val frame = extractFrameWithRetriever(appContext, videoUri, positionMs)
            if (frame != null) {
                val saved = saveBitmapToGallery(appContext.contentResolver, frame)
                frame.recycle()
                mainHandler.post { callback.onComplete(saved) }
                return@execute
            }
            mainHandler.post {
                tryPixelCopyFallback(appContext, videoView, executor, mainHandler, callback)
            }
        }
    }

    private fun extractFrameWithRetriever(context: Context, videoUri: Uri, positionMs: Long): Bitmap? {
        val timeUs = positionMs.coerceAtLeast(0L) * 1000L
        return try {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, videoUri)
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Retriever frame capture failed", e)
            null
        }
    }

    private fun tryPixelCopyFallback(
        appContext: Context,
        videoView: VideoView?,
        executor: ExecutorService,
        mainHandler: Handler,
        callback: Callback
    ) {
        if (videoView == null || videoView.width <= 0 || videoView.height <= 0 || !videoView.holder.surface.isValid) {
            callback.onComplete(false)
            return
        }
        val bitmap = Bitmap.createBitmap(videoView.width, videoView.height, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(videoView, bitmap, { copyResult ->
                if (copyResult != PixelCopy.SUCCESS) {
                    bitmap.recycle()
                    callback.onComplete(false)
                    return@request
                }
                executor.execute {
                    val saved = saveBitmapToGallery(appContext.contentResolver, bitmap)
                    bitmap.recycle()
                    mainHandler.post { callback.onComplete(saved) }
                }
            }, mainHandler)
        } catch (_: IllegalArgumentException) {
            bitmap.recycle()
            callback.onComplete(false)
        }
    }

    private fun saveBitmapToGallery(resolver: ContentResolver, bitmap: Bitmap): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Videos_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Videos")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            val compressed = resolver.openOutputStream(imageUri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            } ?: false
            if (!compressed) {
                resolver.delete(imageUri, null, null)
                false
            } else {
                resolver.update(imageUri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to save captured frame", e)
            resolver.delete(imageUri, null, null)
            false
        }
    }
}
