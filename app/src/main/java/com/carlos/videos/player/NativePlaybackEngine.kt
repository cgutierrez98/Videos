package com.carlos.videos.player

import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.view.View
import android.widget.VideoView

class NativePlaybackEngine(
    private val videoView: VideoView,
    private val mainHandler: Handler,
    private val equalizerController: AudioEqualizerController,
    private val volumeBoostController: VolumeBoostController,
    private val listener: PlaybackEngine.Listener,
    private val onTimeoutFallback: Runnable
) : PlaybackEngine {

    private var nativeMediaPlayer: MediaPlayer? = null
    override var isPrepared = false
        private set
    private var ended = false
    private var ducked = false
    private var _durationMs = 0L
    private var lastKnownPositionMs = 0L
    override var videoWidth = 0
        private set
    override var videoHeight = 0
        private set
    private var currentSpeed = 1.0f
    private var currentScaleMode = PlaybackEngine.SCALE_FIT
    private var containerWidth = 0
    private var containerHeight = 0
    private var progressLoopActive = false
    private var progressIntervalMs = 500L

    private val fallbackRunnable = Runnable {
        if (!isPrepared) onTimeoutFallback.run()
    }

    private val progressRunnable = object : Runnable {
        override fun run() {
            if (!progressLoopActive || !isPrepared || !videoView.isPlaying) return
            val pos = videoView.currentPosition
            val dur = videoView.duration
            if (pos > 0) lastKnownPositionMs = pos.toLong()
            if (dur > 0) _durationMs = dur.toLong()
            listener.onProgress(lastKnownPositionMs, _durationMs)
            mainHandler.postDelayed(this, progressIntervalMs)
        }
    }

    init {
        videoView.setOnPreparedListener { mp ->
            mainHandler.removeCallbacks(fallbackRunnable)
            isPrepared = true
            ended = false
            nativeMediaPlayer = mp
            videoWidth = mp.videoWidth
            videoHeight = mp.videoHeight
            _durationMs = videoView.duration.toLong().coerceAtLeast(0L)
            if (lastKnownPositionMs > 0L) videoView.seekTo(lastKnownPositionMs.toInt())
            applyScaleTransform()
            applySpeed()
            equalizerController.attachToNativePlayer(mp)
            volumeBoostController.attachToNativePlayer(mp)
            volumeBoostController.reapply(mp, null, ducked)
            listener.onPrepared(_durationMs, videoWidth, videoHeight)
        }
        videoView.setOnCompletionListener {
            stopProgressLoop()
            ended = true
            lastKnownPositionMs = 0L
            listener.onCompleted()
        }
        videoView.setOnErrorListener { _, _, _ ->
            mainHandler.removeCallbacks(fallbackRunnable)
            stopProgressLoop()
            listener.onError()
            true
        }
    }

    fun setProgressIntervalMs(intervalMs: Long) {
        progressIntervalMs = intervalMs.coerceAtLeast(150L)
    }

    fun cancelFallbackTimeout() {
        mainHandler.removeCallbacks(fallbackRunnable)
    }

    override val isVlc: Boolean = false
    override val isPlaying: Boolean
        get() = isPrepared && videoView.isPlaying

    override fun hasEnded(): Boolean = ended

    override val currentPositionMs: Long
        get() {
            if (isPrepared) {
                val pos = videoView.currentPosition
                if (pos >= 0) lastKnownPositionMs = pos.toLong()
            }
            return lastKnownPositionMs
        }

    override val durationMs: Long
        get() {
            if (isPrepared) {
                val dur = videoView.duration
                if (dur > 0) _durationMs = dur.toLong()
            }
            return _durationMs
        }

    override fun load(uri: Uri?, startPositionMs: Long, isNetworkStream: Boolean): Boolean {
        if (uri == null || isNetworkStream) return false
        stopProgressLoop()
        mainHandler.removeCallbacks(fallbackRunnable)
        isPrepared = false
        ended = false
        nativeMediaPlayer = null
        _durationMs = 0L
        videoWidth = 0
        videoHeight = 0
        lastKnownPositionMs = startPositionMs.coerceAtLeast(0L)
        videoView.scaleX = 1.0f
        videoView.scaleY = 1.0f
        videoView.translationX = 0f
        videoView.translationY = 0f
        videoView.visibility = View.VISIBLE
        videoView.setVideoURI(uri)
        mainHandler.postDelayed(fallbackRunnable, FALLBACK_TIMEOUT_MS)
        return true
    }

    override fun play() {
        if (!isPrepared) return
        ended = false
        videoView.start()
        applySpeed()
        startProgressLoop()
        listener.onPlaying()
    }

    override fun pause() {
        stopProgressLoop()
        if (isPrepared && videoView.isPlaying) videoView.pause()
        listener.onPaused()
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        lastKnownPositionMs = clamped
        ended = false
        if (isPrepared) videoView.seekTo(clamped.toInt())
    }

    override fun restartFromBeginning() {
        seekTo(0L)
        play()
    }

    override fun setSpeed(speed: Float) {
        currentSpeed = speed
        applySpeed()
    }

    private fun applySpeed() {
        val mp = nativeMediaPlayer ?: return
        if (!isPrepared) return
        try {
            val wasPlaying = mp.isPlaying
            val params = mp.playbackParams
            params.speed = currentSpeed
            mp.playbackParams = params
            if (!wasPlaying && mp.isPlaying) mp.pause()
        } catch (_: Exception) {
        }
    }

    override fun setScaleMode(scaleMode: Int, containerWidth: Int, containerHeight: Int) {
        currentScaleMode = scaleMode
        this.containerWidth = containerWidth
        this.containerHeight = containerHeight
        applyScaleTransform()
    }

    private fun applyScaleTransform() {
        if (containerWidth <= 0 || containerHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) {
            videoView.scaleX = 1.0f
            videoView.scaleY = 1.0f
            return
        }
        val viewRatio = containerWidth.toFloat() / containerHeight
        val videoRatio = videoWidth.toFloat() / videoHeight
        when (currentScaleMode) {
            PlaybackEngine.SCALE_FILL -> {
                val fill = if (videoRatio > viewRatio) videoRatio / viewRatio else viewRatio / videoRatio
                videoView.scaleX = fill
                videoView.scaleY = fill
            }
            PlaybackEngine.SCALE_STRETCH -> {
                if (videoRatio > viewRatio) {
                    videoView.scaleX = 1.0f
                    videoView.scaleY = videoRatio / viewRatio
                } else {
                    videoView.scaleX = viewRatio / videoRatio
                    videoView.scaleY = 1.0f
                }
            }
            else -> {
                videoView.scaleX = 1.0f
                videoView.scaleY = 1.0f
            }
        }
    }

    override fun setVideoTrackEnabled(enabled: Boolean) {}
    override fun updateVideoSurfaces() = applyScaleTransform()

    override fun setDucked(ducked: Boolean) {
        this.ducked = ducked
        volumeBoostController.reapply(nativeMediaPlayer, null, ducked)
    }

    override fun reapplyAudioEffects() {
        equalizerController.reapply(nativeMediaPlayer, null)
        volumeBoostController.reapply(nativeMediaPlayer, null, ducked)
    }

    private fun startProgressLoop() {
        progressLoopActive = true
        mainHandler.removeCallbacks(progressRunnable)
        mainHandler.post(progressRunnable)
    }

    private fun stopProgressLoop() {
        progressLoopActive = false
        mainHandler.removeCallbacks(progressRunnable)
    }

    override fun release() {
        stopProgressLoop()
        mainHandler.removeCallbacks(fallbackRunnable)
        equalizerController.releaseNativeEqualizer()
        volumeBoostController.releaseNativeEnhancer()
        nativeMediaPlayer = null
        isPrepared = false
        ended = false
        videoView.stopPlayback()
        videoView.visibility = View.GONE
    }

    override val vlcPlayer: org.videolan.libvlc.MediaPlayer? = null
    override val nativePlayer: MediaPlayer?
        get() = nativeMediaPlayer

    companion object {
        private const val FALLBACK_TIMEOUT_MS = 4000L
    }
}
