package com.carlos.videos.util;

import java.util.Locale;

public final class VideoDurationFormatter {
    private VideoDurationFormatter() {
    }

    public static String format(long durationMs) {
        long totalSeconds = Math.max(0, durationMs) / 1000;
        long seconds = totalSeconds % 60;
        long minutes = (totalSeconds / 60) % 60;
        long hours = totalSeconds / 3600;

        if (hours > 0) {
            return String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.getDefault(), "%d:%02d", totalSeconds / 60, seconds);
    }
}
