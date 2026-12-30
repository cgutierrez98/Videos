package com.carlos.videos.data;

import com.carlos.videos.player.AudioEqualizerController;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class PlaylistAndEqualizerTest {
    @Test
    public void roundTripsSerializedPlaylistsWithSpecialCharacters() {
        List<PlaylistStore.VideoPlaylist> original = Arrays.asList(
                new PlaylistStore.VideoPlaylist(
                        "id-1",
                        "Viaje\t2026\\Verano\nTop",
                        Arrays.asList("content://media/1", "content://media/2")),
                new PlaylistStore.VideoPlaylist(
                        "id-2",
                        "🎬 Favoritos \"HD\"",
                        Collections.emptyList()));

        String encoded = PlaylistStore.serialize(original);
        List<PlaylistStore.VideoPlaylist> decoded = PlaylistStore.deserialize(encoded);

        assertEquals(2, decoded.size());
        assertEquals("id-1", decoded.get(0).id);
        assertEquals("Viaje\t2026\\Verano\nTop", decoded.get(0).name);
        assertEquals(Arrays.asList("content://media/1", "content://media/2"), decoded.get(0).videoUris);

        assertEquals("id-2", decoded.get(1).id);
        assertEquals("🎬 Favoritos \"HD\"", decoded.get(1).name);
        assertTrue(decoded.get(1).videoUris.isEmpty());
    }

    @Test
    public void handlesEmptyAndNullSerializedPlaylists() {
        assertTrue(PlaylistStore.deserialize(null).isEmpty());
        assertTrue(PlaylistStore.deserialize("").isEmpty());
        assertEquals("", PlaylistStore.serialize(Collections.emptyList()));
    }

    @Test
    public void interpolatesAndClampsEqualizerFrequencies() {
        float[] curve = {6f, 0f, -6f, 3f, 12f};

        // Exact anchor frequencies
        assertEquals(6f, AudioEqualizerController.interpolateGainDb(60f, curve), 0.01f);
        assertEquals(0f, AudioEqualizerController.interpolateGainDb(230f, curve), 0.01f);
        assertEquals(-6f, AudioEqualizerController.interpolateGainDb(910f, curve), 0.01f);
        assertEquals(12f, AudioEqualizerController.interpolateGainDb(14000f, curve), 0.01f);

        // Below lowest & above highest band clamp to endpoint
        assertEquals(6f, AudioEqualizerController.interpolateGainDb(20f, curve), 0.01f);
        assertEquals(12f, AudioEqualizerController.interpolateGainDb(20000f, curve), 0.01f);

        // Midpoint in log space between 60 Hz (+6) and 230 Hz (0) -> ~117.5 Hz gives ~+3 dB
        float geoMid = (float) Math.sqrt(60.0 * 230.0);
        assertEquals(3f, AudioEqualizerController.interpolateGainDb(geoMid, curve), 0.05f);

        // Clamping beyond [-12, 12]
        float[] extreme = {-25f, 0f, 0f, 0f, 30f};
        assertEquals(-12f, AudioEqualizerController.interpolateGainDb(60f, extreme), 0.01f);
        assertEquals(12f, AudioEqualizerController.interpolateGainDb(14000f, extreme), 0.01f);
    }
}
