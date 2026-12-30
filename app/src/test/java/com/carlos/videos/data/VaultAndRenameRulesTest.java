package com.carlos.videos.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

public class VaultAndRenameRulesTest {
    @Test
    public void hashesPrivatePinsDeterministically() {
        String hashA1 = LibraryPreferences.hashPin("1234");
        String hashA2 = LibraryPreferences.hashPin("1234");
        String hashB = LibraryPreferences.hashPin("4321");

        assertEquals(64, hashA1.length());
        assertEquals(hashA1, hashA2);
        assertNotEquals(hashA1, hashB);
        assertEquals("", LibraryPreferences.hashPin(""));
        assertEquals("", LibraryPreferences.hashPin(null));
    }

    @Test
    public void buildsSanitizedRenamedFilenamesPreservingExtension() {
        assertEquals("Vacaciones.mp4",
                LibraryPreferences.buildRenamedFilename("VID_001.mp4", "Vacaciones"));
        assertEquals("Vacaciones.MP4",
                LibraryPreferences.buildRenamedFilename("VID_001.mp4", "Vacaciones.MP4"));
        assertEquals("a_b_c.mkv",
                LibraryPreferences.buildRenamedFilename("movie.mkv", "a/b\\c"));
        assertEquals("",
                LibraryPreferences.buildRenamedFilename("movie.mkv", "   "));
        assertEquals("",
                LibraryPreferences.buildRenamedFilename("movie.mkv", null));
        assertEquals("nuevo_nombre",
                LibraryPreferences.buildRenamedFilename("clip_sin_ext", "nuevo_nombre"));
    }
}
