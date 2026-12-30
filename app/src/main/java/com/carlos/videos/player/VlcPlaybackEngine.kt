package com.carlos.videos.player

import android.content.ContentResolver
import android.net.Uri
import android.os.Handler
import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.View
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.RendererItem
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.IOException

class VlcPlaybackEngine(
    private val contentResolver: ContentResolver,
    private val vlcLayout: VLCVideoLayout,
    private val mainHandler: Handler,
    private val libVlcProvider: LibVlcProvider,
    private val equalizerController: AudioEqualizerController,
    private val volumeBoostController: VolumeBoostController,
    private val listener: PlaybackEngine.Listener
) : PlaybackEngine {

    fun interface LibVlcProvider {
        fun getOrCreate(): LibVLC?
    }

    private var _vlcPlayer: MediaPlayer? = null
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var currentUri: Uri? = null
    private var networkStream = false
    override var isPrepared = false
        private set
    private var ended = false
    private var ducked = false
    private var videoTrackEnabled = true
    private var pendingSeekPosition = -1L
    private var lastKnownPositionMs = 0L
    override var durationMs = 0L
        private set
    private var currentSpeed = 1.0f
    private var currentScaleMode = PlaybackEngine.SCALE_FIT
    private var activeRenderer: RendererItem? = null

    fun setActiveRenderer(renderer: RendererItem?) {
        activeRenderer = renderer
        _vlcPlayer?.takeIf { !it.isReleased }?.setRenderer(renderer)
    }

    override val isVlc: Boolean = true
    override val isPlaying: Boolean
        get() = _vlcPlayer?.let { !it.isReleased && it.isPlaying } == true

    override fun hasEnded(): Boolean = ended

    override val currentPositionMs: Long
        get() {
            val time = _vlcPlayer?.takeIf { !it.isReleased }?.time ?: -1L
            if (time >= 0L) lastKnownPositionMs = time
            return lastKnownPositionMs
        }

    override val videoWidth: Int = 0
    override val videoHeight: Int = 0

    override fun load(uri: Uri?, startPositionMs: Long, isNetworkStream: Boolean): Boolean {
        release()
        uri ?: return false
        return try {
            val vlc = libVlcProvider.getOrCreate() ?: return false
            if (!isNetworkStream) {
                fileDescriptor = contentResolver.openFileDescriptor(uri, "r") ?: return false
            }
            currentUri = uri
            networkStream = isNetworkStream
            lastKnownPositionMs = startPositionMs.coerceAtLeast(0L)
            pendingSeekPosition = lastKnownPositionMs
            durationMs = 0L
            ended = false
            isPrepared = true

            vlcLayout.scaleX = 1.0f
            vlcLayout.scaleY = 1.0f
            vlcLayout.translationX = 0f
            vlcLayout.translationY = 0f
            vlcLayout.visibility = View.VISIBLE

            _vlcPlayer = MediaPlayer(vlc).apply {
                attachViews(vlcLayout, null, false, false)
                activeRenderer?.let { setRenderer(it) }
                applyScaleMode()
                rate = currentSpeed
                equalizerController.applyToVlcPlayer(this)
                volumeBoostController.applyToVlcPlayer(this, ducked)
            }
            attachMedia(vlc)
            true
        } catch (e: Throwable) {
            Log.w(TAG, "Unable to start LibVLC engine", e)
            release()
            false
        }
    }

    private fun attachMedia(vlc: LibVLC) {
        val player = _vlcPlayer ?: return
        val uri = currentUri ?: return
        if (!networkStream && fileDescriptor == null) return
        val media = if (networkStream) Media(vlc, uri) else Media(vlc, fileDescriptor!!.fileDescriptor)
        player.media = media
        media.release()
        player.setEventListener { event -> handleVlcEvent(event) }
    }

    private fun handleVlcEvent(event: MediaPlayer.Event) {
        val type = event.type
        val length = if (type == MediaPlayer.Event.LengthChanged) event.lengthChanged else 0L
        val time = if (type == MediaPlayer.Event.TimeChanged) event.timeChanged else 0L

        mainHandler.post {
            val player = _vlcPlayer ?: return@post
            if (player.isReleased) return@post
            when (type) {
                MediaPlayer.Event.EncounteredError -> listener.onError()
                MediaPlayer.Event.LengthChanged -> {
                    durationMs = length.coerceAtLeast(0L)
                    if (durationMs > 0L) listener.onDurationChanged(durationMs)
                }
                MediaPlayer.Event.TimeChanged -> {
                    lastKnownPositionMs = time.coerceAtLeast(0L)
                    listener.onProgress(lastKnownPositionMs, durationMs)
                }
                MediaPlayer.Event.Playing -> {
                    ended = false
                    if (pendingSeekPosition > 0L) {
                        player.time = pendingSeekPosition
                        pendingSeekPosition = -1L
                    }
                    if (!videoTrackEnabled) player.setVideoTrackEnabled(false)
                    equalizerController.applyToVlcPlayer(player)
                    volumeBoostController.applyToVlcPlayer(player, ducked)
                    listener.onPlaying()
                }
                MediaPlayer.Event.Paused, MediaPlayer.Event.Stopped -> listener.onPaused()
                MediaPlayer.Event.EndReached -> {
                    ended = true
                    lastKnownPositionMs = 0L
                    listener.onCompleted()
                }
            }
        }
    }

    override fun play() {
        _vlcPlayer?.takeIf { !it.isReleased }?.let {
            ended = false
            it.play()
        }
    }

    override fun pause() {
        _vlcPlayer?.takeIf { !it.isReleased && it.isPlaying }?.pause()
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        lastKnownPositionMs = clamped
        val player = _vlcPlayer?.takeIf { !it.isReleased } ?: return
        if (ended) {
            pendingSeekPosition = clamped
            restartFromBeginning()
            return
        }
        player.time = clamped
    }

    override fun restartFromBeginning() {
        val player = _vlcPlayer?.takeIf { !it.isReleased } ?: return
        val uri = currentUri ?: return
        val vlc = libVlcProvider.getOrCreate() ?: run { listener.onError(); return }
        ended = false
        lastKnownPositionMs = 0L
        if (pendingSeekPosition < 0L) pendingSeekPosition = 0L
        releaseFd()
        try {
            if (!networkStream) {
                fileDescriptor = contentResolver.openFileDescriptor(uri, "r") ?: run {
                    listener.onError(); return
                }
            }
            activeRenderer?.let { player.setRenderer(it) }
            attachMedia(vlc)
            player.rate = currentSpeed
            applyScaleMode()
            equalizerController.applyToVlcPlayer(player)
            volumeBoostController.applyToVlcPlayer(player, ducked)
            player.play()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to restart VLC media", e)
            listener.onError()
        }
    }

    override fun setSpeed(speed: Float) {
        currentSpeed = speed
        _vlcPlayer?.takeIf { !it.isReleased }?.rate = speed
    }

    override fun setScaleMode(scaleMode: Int, containerWidth: Int, containerHeight: Int) {
        currentScaleMode = scaleMode
        applyScaleMode()
    }

    private fun applyScaleMode() {
        val player = _vlcPlayer?.takeIf { !it.isReleased } ?: return
        player.videoScale = when (currentScaleMode) {
            PlaybackEngine.SCALE_FILL -> MediaPlayer.ScaleType.SURFACE_FILL
            PlaybackEngine.SCALE_STRETCH -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            else -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
        }
    }

    override fun setVideoTrackEnabled(enabled: Boolean) {
        videoTrackEnabled = enabled
        _vlcPlayer?.takeIf { !it.isReleased }?.setVideoTrackEnabled(enabled)
    }

    override fun updateVideoSurfaces() {
        _vlcPlayer?.takeIf { !it.isReleased }?.updateVideoSurfaces()
    }

    override fun setDucked(ducked: Boolean) {
        this.ducked = ducked
        volumeBoostController.applyToVlcPlayer(_vlcPlayer, ducked)
    }

    override fun reapplyAudioEffects() {
        equalizerController.applyToVlcPlayer(_vlcPlayer)
        volumeBoostController.applyToVlcPlayer(_vlcPlayer, ducked)
    }

    private fun releaseFd() {
        fileDescriptor?.let { try { it.close() } catch (_: IOException) { } }
        fileDescriptor = null
    }

    override fun release() {
        _vlcPlayer?.let {
            it.stop()
            it.detachViews()
            it.release()
        }
        _vlcPlayer = null
        releaseFd()
        isPrepared = false
        ended = false
        vlcLayout.visibility = View.GONE
    }

    override val vlcPlayer: MediaPlayer?
        get() = _vlcPlayer

    override val nativePlayer: android.media.MediaPlayer? = null

    companion object {
        private const val TAG = "VlcPlaybackEngine"
    }
}
