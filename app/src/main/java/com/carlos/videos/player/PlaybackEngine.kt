package com.carlos.videos.player

import android.net.Uri

interface PlaybackEngine {
    interface Listener {
        fun onPrepared(durationMs: Long, videoWidth: Int, videoHeight: Int)
        fun onPlaying()
        fun onPaused()
        fun onDurationChanged(durationMs: Long)
        fun onProgress(positionMs: Long, durationMs: Long)
        fun onCompleted()
        fun onError()
    }

    val isVlc: Boolean
    val isPrepared: Boolean
    val isPlaying: Boolean
    fun hasEnded(): Boolean
    val currentPositionMs: Long
    val durationMs: Long
    val videoWidth: Int
    val videoHeight: Int

    fun load(uri: Uri?, startPositionMs: Long, isNetworkStream: Boolean): Boolean
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun restartFromBeginning()
    fun setSpeed(speed: Float)
    fun setScaleMode(scaleMode: Int, containerWidth: Int, containerHeight: Int)
    fun setVideoTrackEnabled(enabled: Boolean)
    fun updateVideoSurfaces()
    fun setDucked(ducked: Boolean)
    fun reapplyAudioEffects()
    fun release()

    val vlcPlayer: org.videolan.libvlc.MediaPlayer?
    val nativePlayer: android.media.MediaPlayer?

    companion object {
        const val SCALE_FIT = 0
        const val SCALE_FILL = 1
        const val SCALE_STRETCH = 2
    }
}
