package com.carlos.videos.player

import android.media.audiofx.Equalizer
import android.util.Log
import com.carlos.videos.data.LibraryPreferences
import org.videolan.libvlc.MediaPlayer
import kotlin.math.ln
import kotlin.math.roundToInt

class AudioEqualizerController(private val preferences: LibraryPreferences) {
    var isEnabled: Boolean = preferences.isEqualizerEnabled
        private set

    var preset: Int = preferences.equalizerPreset
        private set

    private val gains: FloatArray = preferences.equalizerBands
    private var nativeEqualizer: Equalizer? = null

    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        preferences.setEqualizerEnabled(enabled)
    }

    val bandGains: FloatArray
        get() = gains.clone()

    fun applyPreset(presetIndex: Int) {
        if (presetIndex !in PRESET_GAINS.indices) return
        preset = presetIndex
        System.arraycopy(PRESET_GAINS[presetIndex], 0, gains, 0, BAND_COUNT)
        preferences.setEqualizerPreset(presetIndex)
        preferences.setEqualizerBands(gains)
    }

    fun setBandGain(bandIndex: Int, db: Float) {
        if (bandIndex !in 0 until BAND_COUNT) return
        gains[bandIndex] = clampDb(db)
        preset = PRESET_CUSTOM
        preferences.setEqualizerPreset(PRESET_CUSTOM)
        preferences.setEqualizerBands(gains)
    }

    fun resetToFlat() = applyPreset(PRESET_FLAT)

    fun attachToNativePlayer(mediaPlayer: android.media.MediaPlayer?) {
        releaseNativeEqualizer()
        mediaPlayer ?: return
        try {
            val sessionId = mediaPlayer.audioSessionId
            if (sessionId == 0) return
            nativeEqualizer = Equalizer(0, sessionId)
            applyToNativeEqualizer()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to attach native audio equalizer", e)
            releaseNativeEqualizer()
        }
    }

    fun applyToVlcPlayer(vlcPlayer: MediaPlayer?) {
        if (vlcPlayer == null || vlcPlayer.isReleased) return
        try {
            if (!isEnabled) {
                vlcPlayer.setEqualizer(null)
                return
            }
            val vlcEq = MediaPlayer.Equalizer.create()
            vlcEq.preAmp = 0f
            val count = MediaPlayer.Equalizer.getBandCount()
            for (i in 0 until count) {
                val freqHz = MediaPlayer.Equalizer.getBandFrequency(i)
                vlcEq.setAmp(i, interpolateGainDb(freqHz, gains))
            }
            vlcPlayer.setEqualizer(vlcEq)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to apply VLC equalizer", e)
        }
    }

    fun reapply(nativePlayer: android.media.MediaPlayer?, vlcPlayer: MediaPlayer?) {
        if (vlcPlayer != null) {
            applyToVlcPlayer(vlcPlayer)
        } else if (nativeEqualizer == null && nativePlayer != null) {
            attachToNativePlayer(nativePlayer)
        } else {
            applyToNativeEqualizer()
        }
    }

    private fun applyToNativeEqualizer() {
        val eq = nativeEqualizer ?: return
        try {
            eq.enabled = isEnabled
            if (!isEnabled) return
            val numBands = eq.numberOfBands
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            for (i in 0 until numBands) {
                val band = i.toShort()
                val freqHz = eq.getCenterFreq(band) / 1000f
                val levelMb = (interpolateGainDb(freqHz, gains) * 100f).roundToInt()
                eq.setBandLevel(band, levelMb.coerceIn(minMb, maxMb).toShort())
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to update native equalizer bands", e)
        }
    }

    fun releaseNativeEqualizer() {
        nativeEqualizer?.let {
            try { it.release() } catch (_: RuntimeException) { }
        }
        nativeEqualizer = null
    }

    companion object {
        private const val TAG = "AudioEqualizer"
        const val BAND_COUNT = 5
        val BAND_FREQUENCIES_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
        const val MIN_DB = -12f
        const val MAX_DB = 12f

        const val PRESET_FLAT = 0
        const val PRESET_CINEMA = 1
        const val PRESET_VOICE = 2
        const val PRESET_BASS = 3
        const val PRESET_MUSIC = 4
        const val PRESET_NIGHT = 5
        const val PRESET_CUSTOM = 6

        val PRESET_GAINS = arrayOf(
            floatArrayOf(0f, 0f, 0f, 0f, 0f),
            floatArrayOf(4f, 1f, -1f, 3f, 4f),
            floatArrayOf(-3f, 1f, 6f, 5f, 1f),
            floatArrayOf(7f, 4f, 0f, 1f, 2f),
            floatArrayOf(4f, 2f, -1f, 3f, 5f),
            floatArrayOf(-5f, -2f, 4f, 3f, -4f)
        )

        @JvmStatic
        fun interpolateGainDb(targetFreqHz: Float, fiveBandGainsDb: FloatArray?): Float {
            if (fiveBandGainsDb == null || fiveBandGainsDb.size < BAND_COUNT) return 0f
            if (targetFreqHz <= BAND_FREQUENCIES_HZ[0]) return clampDb(fiveBandGainsDb[0])
            val last = BAND_COUNT - 1
            if (targetFreqHz >= BAND_FREQUENCIES_HZ[last]) return clampDb(fiveBandGainsDb[last])
            for (i in 0 until last) {
                val f0 = BAND_FREQUENCIES_HZ[i]
                val f1 = BAND_FREQUENCIES_HZ[i + 1]
                if (targetFreqHz in f0..f1) {
                    val t = ((ln(targetFreqHz.toDouble()) - ln(f0.toDouble())) /
                        (ln(f1.toDouble()) - ln(f0.toDouble()))).toFloat()
                    return clampDb(fiveBandGainsDb[i] + t * (fiveBandGainsDb[i + 1] - fiveBandGainsDb[i]))
                }
            }
            return 0f
        }

        private fun clampDb(db: Float): Float = db.coerceIn(MIN_DB, MAX_DB)
    }
}
