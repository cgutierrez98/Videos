package com.carlos.videos.player

import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import com.carlos.videos.data.LibraryPreferences
import org.videolan.libvlc.MediaPlayer
import kotlin.math.roundToInt

class VolumeBoostController(private val preferences: LibraryPreferences) {
    var boostPercent: Int = preferences.volumeBoostPercent
        set(value) {
            val clamped = value.coerceIn(MIN_PERCENT, MAX_PERCENT)
            field = clamped
            preferences.setVolumeBoostPercent(clamped)
        }

    private var loudnessEnhancer: LoudnessEnhancer? = null

    fun isBoostActive(): Boolean = boostPercent > MIN_PERCENT

    fun attachToNativePlayer(mediaPlayer: android.media.MediaPlayer?) {
        releaseNativeEnhancer()
        mediaPlayer ?: return
        try {
            val sessionId = mediaPlayer.audioSessionId
            if (sessionId == 0) return
            loudnessEnhancer = LoudnessEnhancer(sessionId)
            applyNativeGain()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to attach LoudnessEnhancer", e)
            releaseNativeEnhancer()
        }
    }

    fun applyToVlcPlayer(vlcPlayer: MediaPlayer?, ducked: Boolean) {
        if (vlcPlayer == null || vlcPlayer.isReleased) return
        try {
            vlcPlayer.volume = if (ducked) 30 else boostPercent
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to set VLC volume", e)
        }
    }

    fun reapply(
        nativePlayer: android.media.MediaPlayer?,
        vlcPlayer: MediaPlayer?,
        ducked: Boolean
    ) {
        if (vlcPlayer != null) {
            applyToVlcPlayer(vlcPlayer, ducked)
        } else if (nativePlayer != null) {
            try {
                val vol = if (ducked) 0.25f else 1.0f
                nativePlayer.setVolume(vol, vol)
            } catch (_: IllegalStateException) {
            }
            if (loudnessEnhancer == null && boostPercent > MIN_PERCENT) {
                attachToNativePlayer(nativePlayer)
            } else {
                applyNativeGain()
            }
        }
    }

    private fun applyNativeGain() {
        val enhancer = loudnessEnhancer ?: return
        try {
            val gainMb = ((boostPercent - MIN_PERCENT) * 12f).roundToInt()
            if (gainMb <= 0) {
                enhancer.setTargetGain(0)
                enhancer.enabled = false
            } else {
                enhancer.setTargetGain(gainMb)
                enhancer.enabled = true
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to update LoudnessEnhancer gain", e)
        }
    }

    fun releaseNativeEnhancer() {
        loudnessEnhancer?.let {
            try { it.release() } catch (_: RuntimeException) { }
        }
        loudnessEnhancer = null
    }

    companion object {
        private const val TAG = "VolumeBoost"
        const val MIN_PERCENT = 100
        const val MAX_PERCENT = 200
    }
}
