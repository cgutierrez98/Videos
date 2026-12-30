package com.carlos.videos.ui

import com.carlos.videos.ui.library.LibraryEmptyReason
import com.carlos.videos.ui.library.LibraryUiState
import com.carlos.videos.ui.library.SettingsSheetState
import com.carlos.videos.ui.player.PlayerSheet
import com.carlos.videos.ui.player.PlayerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiStateRulesTest {
    @Test
    fun playerUiStateDefaultsAreSafe() {
        val state = PlayerUiState()
        assertEquals(PlayerSheet.NONE, state.activeSheet)
        assertEquals("", state.engineLabel)
        assertEquals(-1L, state.abStartMs)
        assertEquals(-1L, state.abEndMs)
        assertTrue(state.bookmarkPositionsMs.isEmpty())
        assertEquals(5, state.eqBands.size)
        assertEquals(100, state.volumeBoostPercent)
        assertFalse(state.inPipMode)
    }

    @Test
    fun libraryAndSettingsStateCopyCleanly() {
        val initial = LibraryUiState()
        assertEquals(LibraryEmptyReason.LOADING, initial.emptyReason)
        assertFalse(initial.settingsSheet.visible)

        val opened = initial.copy(
            emptyReason = LibraryEmptyReason.NONE,
            settingsSheet = SettingsSheetState(
                visible = true,
                themeMode = 2,
                seekStepSeconds = 15,
                swapGestures = true,
                autoPip = true,
                hasPrivatePin = true,
                versionName = "2.2.0"
            )
        )
        assertEquals(LibraryEmptyReason.NONE, opened.emptyReason)
        assertTrue(opened.settingsSheet.visible)
        assertEquals(15, opened.settingsSheet.seekStepSeconds)
        assertEquals("2.2.0", opened.settingsSheet.versionName)
    }
}
