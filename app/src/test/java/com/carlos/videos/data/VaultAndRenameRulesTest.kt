package com.carlos.videos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class VaultAndRenameRulesTest {
    @Test
    fun hashesPrivatePinsDeterministically() {
        val hashA1 = LibraryPreferences.hashPin("1234")
        val hashA2 = LibraryPreferences.hashPin("1234")
        val hashB = LibraryPreferences.hashPin("4321")

        assertEquals(64, hashA1.length)
        assertEquals(hashA1, hashA2)
        assertNotEquals(hashA1, hashB)
        assertEquals("", LibraryPreferences.hashPin(""))
        assertEquals("", LibraryPreferences.hashPin(null))
    }

    @Test
    fun buildsSanitizedRenamedFilenamesPreservingExtension() {
        assertEquals("Vacaciones.mp4", LibraryPreferences.buildRenamedFilename("VID_001.mp4", "Vacaciones"))
        assertEquals("Vacaciones.MP4", LibraryPreferences.buildRenamedFilename("VID_001.mp4", "Vacaciones.MP4"))
        assertEquals("a_b_c.mkv", LibraryPreferences.buildRenamedFilename("movie.mkv", "a/b\\c"))
        assertEquals("", LibraryPreferences.buildRenamedFilename("movie.mkv", "   "))
        assertEquals("", LibraryPreferences.buildRenamedFilename("movie.mkv", null))
        assertEquals("nuevo_nombre", LibraryPreferences.buildRenamedFilename("clip_sin_ext", "nuevo_nombre"))
    }
}
