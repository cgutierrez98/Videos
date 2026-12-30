package com.carlos.videos.ui.library

import android.net.Uri
import android.view.View
import androidx.compose.runtime.Immutable
import com.carlos.videos.data.PlaylistStore
import com.carlos.videos.data.VideoItem

@Immutable
data class VideoRowUi(
    val item: VideoItem,
    val effectiveDurationMs: Long,
    val savedPositionMs: Long,
    val isFavorite: Boolean,
    val isSelected: Boolean,
    val formattedDuration: String,
    val metadataLine: String
)

@Immutable
data class HeroContinueUi(
    val item: VideoItem,
    val progressFraction: Float,
    val progressLabel: String
)

enum class LibraryEmptyReason {
    NONE,
    LOADING,
    PERMISSION_REQUIRED,
    PERMISSION_DENIED,
    LOAD_ERROR,
    EMPTY_LIBRARY,
    EMPTY_SEARCH,
    EMPTY_HIDDEN,
    EMPTY_TELEMETRY,
    EMPTY_RECENT,
    EMPTY_PLAYLISTS,
    EMPTY_PLAYLIST_ITEMS,
    EMPTY_FAVORITES,
    EMPTY_FOLDER
}

@Immutable
data class SettingsSheetState(
    val visible: Boolean = false,
    val themeMode: Int = 0,
    val seekStepSeconds: Int = 10,
    val swapGestures: Boolean = false,
    val autoPip: Boolean = false,
    val hasPrivatePin: Boolean = false,
    val versionName: String = ""
)

@Immutable
data class LibraryUiState(
    val filterMode: Int = 0,
    val gridMode: Boolean = true,
    val sortLabel: String = "",
    val selectionMode: Boolean = false,
    val selectedCount: Int = 0,
    val searchQuery: String = "",
    val libraryCountLabel: String = "",
    val heroVideo: HeroContinueUi? = null,
    val videos: List<VideoRowUi> = emptyList(),
    val folders: List<String> = emptyList(),
    val selectedFolder: String = "",
    val playlists: List<PlaylistStore.VideoPlaylist> = emptyList(),
    val selectedPlaylistId: String = "",
    val selectedPlaylistSummary: String = "",
    val selectedPlaylistHasItems: Boolean = false,
    val showLimitedAccessBanner: Boolean = false,
    val privateBannerText: String = "",
    val telemetryBannerText: String = "",
    val hasHiddenFolders: Boolean = false,
    val emptyReason: LibraryEmptyReason = LibraryEmptyReason.LOADING,
    val darkTheme: Boolean = true,
    val settingsSheet: SettingsSheetState = SettingsSheetState()
)

interface LibraryCallbacks {
    fun onVideoClick(item: VideoItem)
    fun onVideoLongClick(item: VideoItem)
    fun onFavoriteClick(item: VideoItem)
    fun onVideoMenuAction(item: VideoItem, actionId: Int)
    fun onFilterSelected(mode: Int)
    fun onSearchQueryChanged(query: String)
    fun onToggleLayout()
    fun onOpenSort()
    fun onFolderSelected(folder: String)
    fun onPlaylistSelected(playlistId: String)
    fun onCreatePlaylist()
    fun onPlayPlaylist()
    fun onPlaylistMenuAction(actionId: Int)
    fun onOptionsAction(actionId: Int)
    fun onDismissHero()
    fun onResumeHero(item: VideoItem)
    fun onExitSelection()
    fun onSelectAll()
    fun onBatchPlaylist()
    fun onBatchFavorite()
    fun onBatchShare()
    fun onBatchToggleHidden()
    fun onBatchDelete()
    fun onLockPrivateZone()
    fun onRequestPermissions()
    fun onEmptyActionClick(reason: LibraryEmptyReason)
    fun onOpenContextMenuAnchor(item: VideoItem, anchor: View) {}
    fun isPlaylistVideoMovable(item: VideoItem): Pair<Boolean, Boolean> = false to false
    fun getUriString(uri: Uri): String = uri.toString()
    fun onDismissSettings() {}
    fun onSelectThemeMode(mode: Int) {}
    fun onSelectSeekStep(seconds: Int) {}
    fun onToggleSwapGestures(enabled: Boolean) {}
    fun onToggleAutoPip(enabled: Boolean) {}
    fun onManagePin() {}
    fun onExportBackup() {}
    fun onImportBackup() {}
    fun onCheckUpdates() {}
}
