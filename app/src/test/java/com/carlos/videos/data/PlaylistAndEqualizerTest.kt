package com.carlos.videos.data

import com.carlos.videos.player.AudioEqualizerController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class PlaylistAndEqualizerTest {
    @Test
    fun roundTripsSerializedPlaylistsWithSpecialCharacters() {
        val original = listOf(
            PlaylistStore.VideoPlaylist("id-1", "Viaje\t2026\\Verano\nTop", listOf("content://media/1", "content://media/2")),
            PlaylistStore.VideoPlaylist("id-2", "🎬 Favoritos \"HD\"", emptyList())
        )
        val decoded = PlaylistStore.deserialize(PlaylistStore.serialize(original))
        assertEquals(2, decoded.size)
        assertEquals("id-1", decoded[0].id)
        assertEquals("Viaje\t2026\\Verano\nTop", decoded[0].name)
        assertEquals(listOf("content://media/1", "content://media/2"), decoded[0].videoUris)
        assertEquals("id-2", decoded[1].id)
        assertEquals("🎬 Favoritos \"HD\"", decoded[1].name)
        assertTrue(decoded[1].videoUris.isEmpty())
    }

    @Test
    fun handlesEmptyAndNullSerializedPlaylists() {
        assertTrue(PlaylistStore.deserialize(null).isEmpty())
        assertTrue(PlaylistStore.deserialize("").isEmpty())
        assertEquals("", PlaylistStore.serialize(emptyList()))
    }

    @Test
    fun interpolatesAndClampsEqualizerFrequencies() {
        val curve = floatArrayOf(6f, 0f, -6f, 3f, 12f)
        assertEquals(6f, AudioEqualizerController.interpolateGainDb(60f, curve), 0.01f)
        assertEquals(0f, AudioEqualizerController.interpolateGainDb(230f, curve), 0.01f)
        assertEquals(-6f, AudioEqualizerController.interpolateGainDb(910f, curve), 0.01f)
        assertEquals(12f, AudioEqualizerController.interpolateGainDb(14000f, curve), 0.01f)
        assertEquals(6f, AudioEqualizerController.interpolateGainDb(20f, curve), 0.01f)
        assertEquals(12f, AudioEqualizerController.interpolateGainDb(20000f, curve), 0.01f)
        assertEquals(3f, AudioEqualizerController.interpolateGainDb(sqrt(60.0 * 230.0).toFloat(), curve), 0.05f)
        val extreme = floatArrayOf(-25f, 0f, 0f, 0f, 30f)
        assertEquals(-12f, AudioEqualizerController.interpolateGainDb(60f, extreme), 0.01f)
        assertEquals(12f, AudioEqualizerController.interpolateGainDb(14000f, extreme), 0.01f)
    }
}
