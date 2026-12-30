package com.carlos.videos.player;

import com.carlos.videos.data.LibraryPreferences;

import android.media.audiofx.Equalizer;
import android.util.Log;

import org.videolan.libvlc.MediaPlayer;

public final class AudioEqualizerController {
    private static final String TAG = "AudioEqualizer";

    public static final int BAND_COUNT = 5;
    public static final float[] BAND_FREQUENCIES_HZ = {60f, 230f, 910f, 3600f, 14000f};
    public static final float MIN_DB = -12f;
    public static final float MAX_DB = 12f;

    public static final int PRESET_FLAT = 0;
    public static final int PRESET_CINEMA = 1;
    public static final int PRESET_VOICE = 2;
    public static final int PRESET_BASS = 3;
    public static final int PRESET_MUSIC = 4;
    public static final int PRESET_NIGHT = 5;
    public static final int PRESET_CUSTOM = 6;

    public static final float[][] PRESET_GAINS = {
            {0f, 0f, 0f, 0f, 0f},       // Plano
            {4f, 1f, -1f, 3f, 4f},      // Cine
            {-3f, 1f, 6f, 5f, 1f},      // Voces
            {7f, 4f, 0f, 1f, 2f},       // Graves
            {4f, 2f, -1f, 3f, 5f},      // Música
            {-5f, -2f, 4f, 3f, -4f}     // Noche
    };

    private final LibraryPreferences preferences;
    private boolean enabled;
    private int preset;
    private final float[] bandGains;
    private Equalizer nativeEqualizer;

    public AudioEqualizerController(LibraryPreferences preferences) {
        this.preferences = preferences;
        this.enabled = preferences.isEqualizerEnabled();
        this.preset = preferences.getEqualizerPreset();
        this.bandGains = preferences.getEqualizerBands();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        preferences.setEqualizerEnabled(enabled);
    }

    public int getPreset() {
        return preset;
    }

    public float[] getBandGains() {
        return bandGains.clone();
    }

    public void applyPreset(int presetIndex) {
        if (presetIndex < 0 || presetIndex >= PRESET_GAINS.length) {
            return;
        }
        this.preset = presetIndex;
        System.arraycopy(PRESET_GAINS[presetIndex], 0, bandGains, 0, BAND_COUNT);
        preferences.setEqualizerPreset(presetIndex);
        preferences.setEqualizerBands(bandGains);
    }

    public void setBandGain(int bandIndex, float db) {
        if (bandIndex < 0 || bandIndex >= BAND_COUNT) {
            return;
        }
        bandGains[bandIndex] = clampDb(db);
        preset = PRESET_CUSTOM;
        preferences.setEqualizerPreset(PRESET_CUSTOM);
        preferences.setEqualizerBands(bandGains);
    }

    public void resetToFlat() {
        applyPreset(PRESET_FLAT);
    }

    public void attachToNativePlayer(android.media.MediaPlayer mediaPlayer) {
        releaseNativeEqualizer();
        if (mediaPlayer == null) {
            return;
        }
        try {
            int sessionId = mediaPlayer.getAudioSessionId();
            if (sessionId == 0) {
                return;
            }
            nativeEqualizer = new Equalizer(0, sessionId);
            applyToNativeEqualizer();
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to attach native audio equalizer", exception);
            releaseNativeEqualizer();
        }
    }

    public void applyToVlcPlayer(MediaPlayer vlcPlayer) {
        if (vlcPlayer == null || vlcPlayer.isReleased()) {
            return;
        }
        try {
            if (!enabled) {
                vlcPlayer.setEqualizer(null);
                return;
            }
            MediaPlayer.Equalizer vlcEq = MediaPlayer.Equalizer.create();
            vlcEq.setPreAmp(0f);
            int count = MediaPlayer.Equalizer.getBandCount();
            for (int i = 0; i < count; i++) {
                float freqHz = MediaPlayer.Equalizer.getBandFrequency(i);
                float gain = interpolateGainDb(freqHz, bandGains);
                vlcEq.setAmp(i, gain);
            }
            vlcPlayer.setEqualizer(vlcEq);
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to apply VLC equalizer", exception);
        }
    }

    public void reapply(android.media.MediaPlayer nativePlayer, MediaPlayer vlcPlayer) {
        if (vlcPlayer != null) {
            applyToVlcPlayer(vlcPlayer);
        } else {
            if (nativeEqualizer == null && nativePlayer != null) {
                attachToNativePlayer(nativePlayer);
            } else {
                applyToNativeEqualizer();
            }
        }
    }

    private void applyToNativeEqualizer() {
        if (nativeEqualizer == null) {
            return;
        }
        try {
            nativeEqualizer.setEnabled(enabled);
            if (!enabled) {
                return;
            }
            short numBands = nativeEqualizer.getNumberOfBands();
            short[] range = nativeEqualizer.getBandLevelRange();
            short minMb = range[0];
            short maxMb = range[1];
            for (short i = 0; i < numBands; i++) {
                float freqHz = nativeEqualizer.getCenterFreq(i) / 1000f;
                float gainDb = interpolateGainDb(freqHz, bandGains);
                int levelMb = Math.round(gainDb * 100f);
                short clamped = (short) Math.max(minMb, Math.min(maxMb, levelMb));
                nativeEqualizer.setBandLevel(i, clamped);
            }
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to update native equalizer bands", exception);
        }
    }

    public void releaseNativeEqualizer() {
        if (nativeEqualizer != null) {
            try {
                nativeEqualizer.release();
            } catch (RuntimeException ignored) {
            }
            nativeEqualizer = null;
        }
    }

    public static float interpolateGainDb(float targetFreqHz, float[] fiveBandGainsDb) {
        if (fiveBandGainsDb == null || fiveBandGainsDb.length < BAND_COUNT) {
            return 0f;
        }
        if (targetFreqHz <= BAND_FREQUENCIES_HZ[0]) {
            return clampDb(fiveBandGainsDb[0]);
        }
        int last = BAND_COUNT - 1;
        if (targetFreqHz >= BAND_FREQUENCIES_HZ[last]) {
            return clampDb(fiveBandGainsDb[last]);
        }
        for (int i = 0; i < last; i++) {
            float f0 = BAND_FREQUENCIES_HZ[i];
            float f1 = BAND_FREQUENCIES_HZ[i + 1];
            if (targetFreqHz >= f0 && targetFreqHz <= f1) {
                double logTarget = Math.log(targetFreqHz);
                double log0 = Math.log(f0);
                double log1 = Math.log(f1);
                float t = (float) ((logTarget - log0) / (log1 - log0));
                float interpolated = fiveBandGainsDb[i] + t * (fiveBandGainsDb[i + 1] - fiveBandGainsDb[i]);
                return clampDb(interpolated);
            }
        }
        return 0f;
    }

    private static float clampDb(float db) {
        return Math.max(MIN_DB, Math.min(MAX_DB, db));
    }
}
