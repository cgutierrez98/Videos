package com.carlos.videos.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Locale;

public class VideoDurationFormatterTest {
    @Test
    public void formatsMinutesAndSeconds() {
        Locale previousLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            assertEquals("2:05", VideoDurationFormatter.format(125_000));
        } finally {
            Locale.setDefault(previousLocale);
        }
    }

    @Test
    public void formatsHoursMinutesAndSeconds() {
        Locale previousLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            assertEquals("1:01:01", VideoDurationFormatter.format(3_661_000));
        } finally {
            Locale.setDefault(previousLocale);
        }
    }

    @Test
    public void clampsNegativeDurationToZero() {
        assertEquals("0:00", VideoDurationFormatter.format(-1));
    }
}
