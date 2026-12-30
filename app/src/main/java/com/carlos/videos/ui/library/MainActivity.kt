package com.carlos.videos.ui.library

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateUtils
import android.text.format.Formatter
import android.util.Log
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.carlos.videos.R
import com.carlos.videos.data.BookmarkAndStreamStore
import com.carlos.videos.data.GitHubUpdateChecker
import com.carlos.videos.data.LibraryFilterEngine
import com.carlos.videos.data.LibraryPreferences
import com.carlos.videos.data.PlaylistStore
import com.carlos.videos.data.StorageTelemetryAnalyzer
import com.carlos.videos.data.VideoItem
import com.carlos.videos.data.VideoRepository
import com.carlos.videos.media.ThumbnailLoader
import com.carlos.videos.security.PrivateVaultAuth
import com.carlos.videos.ui.player.VideoActivity
import com.carlos.videos.ui.theme.VideosTheme
import com.carlos.videos.util.VideoDurationFormatter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val queryExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val searchRunnable = Runnable { rebuildUiState() }
    private val mediaChangeRefreshRunnable = Runnable { loadVideos(false) }
    private val debouncedDurationUiRunnable = Runnable { rebuildUiState() }

    private val videos = mutableListOf<VideoItem>()
    private val visibleVideos = mutableListOf<VideoItem>()
    private val favorites = mutableSetOf<String>()
    private val hiddenUris = mutableSetOf<String>()
    private val hiddenFolders = mutableSetOf<String>()
    private val selectedUris = linkedSetOf<String>()
    private val pendingDeleteUris = mutableListOf<Uri>()

    private lateinit var preferences: LibraryPreferences
    private lateinit var playlistStore: PlaylistStore
    private lateinit var bookmarkAndStreamStore: BookmarkAndStreamStore
    private lateinit var repository: VideoRepository
    private lateinit var thumbnailLoader: ThumbnailLoader

    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var deleteLauncher: ActivityResultLauncher<IntentSenderRequest>
    private lateinit var renameLauncher: ActivityResultLauncher<IntentSenderRequest>
    private lateinit var exportBackupLauncher: ActivityResultLauncher<String>
    private lateinit var importBackupLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var backPressedCallback: OnBackPressedCallback
    private var mediaObserver: ContentObserver? = null
    private var observerRegistered = false

    private var pendingRenameUri: Uri? = null
    private var pendingRenameFilename: String? = null
    private var filterMode = LibraryFilterEngine.FILTER_ALL
    private var selectedPlaylistId = ""
    private var searchQuery = ""
    private var privateUnlocked = false
    private var launchingInternalFlow = false
    private var selectionMode = false
    private var gridMode = true
    private var sortMode = LibraryPreferences.SORT_NAME
    private var sortAscending = true
    private var selectedFolder = ""
    private var cachedDuplicateUris: Set<String> = emptySet()
    private var isLoading = false
    private var hasLoadError = false

    private var uiState by mutableStateOf(LibraryUiState())
    private var themeModeState by mutableStateOf(LibraryPreferences.THEME_DARK)

    private val callbacks = object : LibraryCallbacks {
        override fun onVideoClick(item: VideoItem) {
            if (selectionMode) toggleItemSelection(item)
            else openVideo(item, filterMode == LibraryFilterEngine.FILTER_PLAYLISTS)
        }

        override fun onVideoLongClick(item: VideoItem) {
            if (!selectionMode) enterSelectionMode(item) else toggleItemSelection(item)
        }

        override fun onFavoriteClick(item: VideoItem) = toggleFavorite(item)
        override fun onVideoMenuAction(item: VideoItem, actionId: Int) = handleVideoMenuAction(item, actionId)
        override fun onFilterSelected(mode: Int) = setFilterMode(mode)
        override fun onSearchQueryChanged(query: String) {
            searchQuery = query
            uiState = uiState.copy(searchQuery = query)
            mainHandler.removeCallbacks(searchRunnable)
            mainHandler.postDelayed(searchRunnable, 120L)
        }

        override fun onToggleLayout() {
            gridMode = !gridMode
            preferences.setGridMode(gridMode)
            rebuildUiState()
        }

        override fun onOpenSort() = showSortDialog()
        override fun onFolderSelected(folder: String) {
            selectedFolder = folder
            preferences.setSelectedFolder(folder)
            rebuildUiState()
        }

        override fun onPlaylistSelected(playlistId: String) {
            selectedPlaylistId = playlistId
            rebuildUiState()
        }

        override fun onCreatePlaylist() = showCreatePlaylistDialog(null)
        override fun onPlayPlaylist() {
            visibleVideos.firstOrNull()?.let { openVideo(it, true) }
        }

        override fun onPlaylistMenuAction(actionId: Int) = handlePlaylistMenuAction(actionId)
        override fun onOptionsAction(actionId: Int) { handleOptionsItem(actionId) }
        override fun onDismissHero() {
            uiState.heroVideo?.item?.uri?.let { preferences.clearPlaybackPosition(it) }
            rebuildUiState()
        }

        override fun onResumeHero(item: VideoItem) = openVideo(item, false)
        override fun onExitSelection() = exitSelectionMode()
        override fun onSelectAll() = selectAllVisible()
        override fun onBatchPlaylist() = batchAddToPlaylist()
        override fun onBatchFavorite() = batchToggleFavorites()
        override fun onBatchShare() = batchShare()
        override fun onBatchToggleHidden() = batchToggleHidden()
        override fun onBatchDelete() = batchDelete()
        override fun onLockPrivateZone() = lockPrivateZone()
        override fun onRequestPermissions() = requestVideoPermissions()
        override fun onEmptyActionClick(reason: LibraryEmptyReason) = handleEmptyAction(reason)

        override fun isPlaylistVideoMovable(item: VideoItem): Pair<Boolean, Boolean> {
            val playlist = playlistStore.getPlaylist(selectedPlaylistId) ?: return false to false
            val idx = playlist.videoUris.indexOf(item.uri.toString())
            if (idx < 0) return false to false
            return (idx > 0) to (idx < playlist.videoUris.size - 1)
        }
        override fun onDismissSettings() {
            uiState = uiState.copy(settingsSheet = uiState.settingsSheet.copy(visible = false))
        }
        override fun onSelectThemeMode(mode: Int) {
            preferences.setThemeMode(mode)
            themeModeState = mode
            LibraryPreferences.applyThemeMode(mode)
            syncSettingsSheetState(visible = true)
        }
        override fun onSelectSeekStep(seconds: Int) {
            preferences.setSeekStepSeconds(seconds)
            syncSettingsSheetState(visible = true)
        }
        override fun onToggleSwapGestures(enabled: Boolean) {
            preferences.setSwapBrightnessVolume(enabled)
            syncSettingsSheetState(visible = true)
        }
        override fun onToggleAutoPip(enabled: Boolean) {
            preferences.setAutoPipEnabled(enabled)
            syncSettingsSheetState(visible = true)
        }
        override fun onManagePin() {
            PrivateVaultAuth.showManagePinDialog(this@MainActivity, preferences) {
                syncSettingsSheetState(visible = uiState.settingsSheet.visible)
            }
        }
        override fun onExportBackup() {
            exportBackupLauncher.launch("videos_backup.json")
        }
        override fun onImportBackup() {
            importBackupLauncher.launch(arrayOf("application/json", "*/*"))
        }
        override fun onCheckUpdates() {
            checkForGitHubUpdates()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        preferences = LibraryPreferences(this)
        themeModeState = preferences.themeMode
        LibraryPreferences.applyThemeMode(themeModeState)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        playlistStore = PlaylistStore(preferences)
        bookmarkAndStreamStore = BookmarkAndStreamStore(preferences)
        repository = VideoRepository(this, preferences)
        thumbnailLoader = ThumbnailLoader(this)

        favorites.addAll(preferences.favorites)
        hiddenUris.addAll(preferences.hiddenUris)
        hiddenFolders.addAll(preferences.hiddenFolders)
        gridMode = preferences.isGridMode
        sortMode = preferences.sortMode
        sortAscending = preferences.isSortAscending
        selectedFolder = preferences.selectedFolder

        if (savedInstanceState != null) {
            val savedMode = savedInstanceState.getInt(STATE_FILTER_MODE, LibraryFilterEngine.FILTER_ALL)
            filterMode = if (savedMode == LibraryFilterEngine.FILTER_HIDDEN
                || savedMode == LibraryFilterEngine.FILTER_LARGE
                || savedMode == LibraryFilterEngine.FILTER_DUPLICATES
            ) LibraryFilterEngine.FILTER_ALL else savedMode
            selectedPlaylistId = savedInstanceState.getString(STATE_PLAYLIST_ID, "")
            searchQuery = savedInstanceState.getString(STATE_SEARCH_QUERY, "")
            savedInstanceState.getStringArrayList(STATE_PENDING_DELETE_URIS)?.forEach {
                pendingDeleteUris.add(Uri.parse(it))
            }
            savedInstanceState.getString(STATE_PENDING_RENAME_URI)?.takeIf { it.isNotEmpty() }?.let {
                pendingRenameUri = Uri.parse(it)
            }
            pendingRenameFilename = savedInstanceState.getString(STATE_PENDING_RENAME_NAME)
        }

        setupLaunchers()
        setupBackHandling()

        setContent {
            val darkTheme = when (themeModeState) {
                LibraryPreferences.THEME_LIGHT -> false
                LibraryPreferences.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }
            VideosTheme(darkTheme = darkTheme) {
                LibraryScreen(
                    state = uiState,
                    thumbnailLoader = thumbnailLoader,
                    callbacks = callbacks
                )
            }
        }

        refreshPermissionUiAndLoad()
    }

    private fun setupLaunchers() {
        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            preferences.markPermissionRequested()
            refreshPermissionUiAndLoad()
        }

        deleteLauncher = registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            launchingInternalFlow = false
            if (result.resultCode == RESULT_OK) {
                pendingDeleteUris.forEach { uri ->
                    thumbnailLoader.remove(uri)
                    preferences.clearPlaybackPosition(uri)
                    val key = uri.toString()
                    favorites.remove(key)
                    hiddenUris.remove(key)
                }
                preferences.saveFavorites(favorites)
                preferences.saveHiddenUris(hiddenUris)
                exitSelectionMode()
                showToast(getString(R.string.video_deleted))
                loadVideos(false)
            }
            pendingDeleteUris.clear()
        }

        renameLauncher = registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            launchingInternalFlow = false
            val targetUri = pendingRenameUri
            val targetName = pendingRenameFilename
            pendingRenameUri = null
            pendingRenameFilename = null
            if (result.resultCode == RESULT_OK && targetUri != null && targetName != null) {
                queryExecutor.execute {
                    val success = try {
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, targetName)
                        }
                        contentResolver.update(targetUri, values, null, null) > 0
                    } catch (e: RuntimeException) {
                        Log.w(TAG, "Unable to rename video $targetUri", e)
                        false
                    }
                    mainHandler.post {
                        if (isFinishing || isDestroyed) return@post
                        showToast(getString(if (success) R.string.video_renamed else R.string.video_rename_failed))
                        if (success) loadVideos(false)
                    }
                }
            }
        }

        exportBackupLauncher = registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
            this::exportBackupToUri
        )

        importBackupLauncher = registerForActivityResult(
            ActivityResultContracts.OpenDocument(),
            this::importBackupFromUri
        )

        mediaObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                if (hasVideoAccess()) {
                    mainHandler.removeCallbacks(mediaChangeRefreshRunnable)
                    mainHandler.postDelayed(mediaChangeRefreshRunnable, 400L)
                }
            }
        }
    }

    private fun setupBackHandling() {
        backPressedCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                when {
                    selectionMode -> exitSelectionMode()
                    filterMode == LibraryFilterEngine.FILTER_HIDDEN -> lockPrivateZone()
                    filterMode == LibraryFilterEngine.FILTER_LARGE
                            || filterMode == LibraryFilterEngine.FILTER_DUPLICATES ->
                        setFilterMode(LibraryFilterEngine.FILTER_ALL)
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, backPressedCallback)
    }

    private fun updateBackCallbackEnabled() {
        backPressedCallback.isEnabled = selectionMode
                || filterMode == LibraryFilterEngine.FILTER_HIDDEN
                || filterMode == LibraryFilterEngine.FILTER_LARGE
                || filterMode == LibraryFilterEngine.FILTER_DUPLICATES
    }

    private fun refreshPermissionUiAndLoad() {
        if (hasVideoAccess()) {
            registerMediaObserverIfNeeded()
            loadVideos(videos.isEmpty())
        } else {
            unregisterMediaObserver()
            videos.clear()
            visibleVideos.clear()
            isLoading = false
            rebuildUiState()
        }
    }

    private fun hasVideoAccess(): Boolean =
        hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
                || hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun isPermissionPermanentlyDenied(): Boolean =
        preferences.wasPermissionRequested()
                && !hasVideoAccess()
                && !shouldShowRequestPermissionRationale(Manifest.permission.READ_MEDIA_VIDEO)

    private fun requestVideoPermissions() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
        )
    }

    private fun loadVideos(showFullScreenSpinner: Boolean) {
        if (showFullScreenSpinner) {
            isLoading = true
            hasLoadError = false
            rebuildUiState()
        }
        queryExecutor.execute {
            try {
                val result = repository.queryAllVideos()
                if (hasPermission(Manifest.permission.READ_MEDIA_VIDEO)) {
                    val validKeys = result.map { it.uri.toString() }.toSet()
                    preferences.pruneDeletedUris(validKeys)
                    playlistStore.pruneDeletedUris(validKeys)
                    favorites.retainAll(validKeys)
                    hiddenUris.retainAll(validKeys)
                }
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    isLoading = false
                    hasLoadError = false
                    videos.clear()
                    videos.addAll(result)
                    if (filterMode == LibraryFilterEngine.FILTER_DUPLICATES) {
                        cachedDuplicateUris = extractUriSet(buildPublicTelemetryReport().duplicateCandidates)
                    }
                    rebuildUiState()
                    for (item in videos) {
                        if (repository.getEffectiveDuration(item) <= 0L) {
                            repository.resolveDurationIfNeeded(item) { _, _ ->
                                if (!isFinishing && !isDestroyed) {
                                    mainHandler.removeCallbacks(debouncedDurationUiRunnable)
                                    mainHandler.postDelayed(debouncedDurationUiRunnable, 250L)
                                }
                            }
                        }
                    }
                }
            } catch (e: RuntimeException) {
                Log.e(TAG, "Unable to query the device video library", e)
                mainHandler.post {
                    if (!isFinishing && !isDestroyed) {
                        isLoading = false
                        if (videos.isEmpty()) hasLoadError = true
                        rebuildUiState()
                    }
                }
            }
        }
    }

    private fun isVideoHidden(item: VideoItem): Boolean =
        hiddenUris.contains(item.uri.toString())
                || (item.bucketName.isNotEmpty() && hiddenFolders.contains(item.bucketName))

    private fun setFilterMode(mode: Int) {
        if (selectionMode) exitSelectionMode()
        if (mode != LibraryFilterEngine.FILTER_HIDDEN) privateUnlocked = false
        if (mode == LibraryFilterEngine.FILTER_DUPLICATES) {
            cachedDuplicateUris = extractUriSet(buildPublicTelemetryReport().duplicateCandidates)
        }
        filterMode = mode
        updateBackCallbackEnabled()
        rebuildUiState()
    }

    private fun lockPrivateZone() {
        privateUnlocked = false
        setFilterMode(LibraryFilterEngine.FILTER_ALL)
    }

    private fun rebuildUiState() {
        val isPartialAccess = !hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
                && hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

        if (!hasVideoAccess()) {
            val reason = if (isPermissionPermanentlyDenied()) {
                LibraryEmptyReason.PERMISSION_DENIED
            } else {
                LibraryEmptyReason.PERMISSION_REQUIRED
            }
            uiState = LibraryUiState(
                filterMode = filterMode,
                gridMode = gridMode,
                sortLabel = buildSortLabel(),
                showLimitedAccessBanner = isPartialAccess,
                emptyReason = reason
            )
            return
        }

        if (isLoading && videos.isEmpty()) {
            uiState = LibraryUiState(
                filterMode = filterMode,
                gridMode = gridMode,
                sortLabel = buildSortLabel(),
                emptyReason = LibraryEmptyReason.LOADING
            )
            return
        }

        if (hasLoadError && videos.isEmpty()) {
            uiState = LibraryUiState(
                filterMode = filterMode,
                gridMode = gridMode,
                sortLabel = buildSortLabel(),
                emptyReason = LibraryEmptyReason.LOAD_ERROR
            )
            return
        }

        if (filterMode == LibraryFilterEngine.FILTER_HIDDEN && !privateUnlocked) {
            filterMode = LibraryFilterEngine.FILTER_ALL
            updateBackCallbackEnabled()
        }

        val playlists = playlistStore.playlists
        var activePlaylist = playlistStore.getPlaylist(selectedPlaylistId)
        if (activePlaylist == null && playlists.isNotEmpty()) {
            activePlaylist = playlists.first()
            selectedPlaylistId = activePlaylist.id
        } else if (activePlaylist == null) {
            selectedPlaylistId = ""
        }

        val folders = videos
            .filter { !isVideoHidden(it) && it.bucketName.isNotEmpty() }
            .map { it.bucketName }
            .distinct()
        if (selectedFolder.isNotEmpty() && selectedFolder !in folders) {
            selectedFolder = ""
            preferences.setSelectedFolder("")
        }

        val normalizedQuery = searchQuery.trim().lowercase()
        val filterState = LibraryFilterEngine.FilterState(
            filterMode,
            selectedFolder,
            normalizedQuery,
            if (filterMode == LibraryFilterEngine.FILTER_PLAYLISTS) activePlaylist?.videoUris else emptyList(),
            cachedDuplicateUris,
            sortMode,
            sortAscending
        )

        visibleVideos.clear()
        visibleVideos.addAll(
            LibraryFilterEngine.filterAndSort(
                videos,
                filterState,
                object : LibraryFilterEngine.MetadataProvider {
                    override fun keyOf(item: VideoItem) = item.uri.toString()
                    override fun isHidden(item: VideoItem) = isVideoHidden(item)
                    override fun isFavorite(item: VideoItem) = favorites.contains(item.uri.toString())
                    override fun getLastPlayed(item: VideoItem) = preferences.getLastPlayed(item.uri)
                    override fun getPlaybackPosition(item: VideoItem) = preferences.getPlaybackPosition(item.uri)
                    override fun getEffectiveDuration(item: VideoItem) = repository.getEffectiveDuration(item)
                }
            )
        )

        val rows = visibleVideos.map { item ->
            val key = item.uri.toString()
            val effDur = repository.getEffectiveDuration(item)
            val savedPos = preferences.getPlaybackPosition(item.uri)
            val dateText = if (item.dateAddedSeconds > 0L) {
                DateUtils.formatDateTime(
                    this,
                    item.dateAddedSeconds * 1000L,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
                )
            } else getString(R.string.unknown_value)
            val sizeText = Formatter.formatFileSize(this, item.sizeBytes)
            val res = item.resolutionLabel
            val meta = if (!gridMode && res.isNotEmpty()) {
                getString(R.string.video_metadata_with_resolution, dateText, sizeText, res)
            } else {
                getString(R.string.video_metadata, dateText, sizeText)
            }
            VideoRowUi(
                item = item,
                effectiveDurationMs = effDur,
                savedPositionMs = savedPos,
                isFavorite = favorites.contains(key),
                isSelected = selectionMode && selectedUris.contains(key),
                formattedDuration = if (effDur > 0L) VideoDurationFormatter.format(effDur) else "--:--",
                metadataLine = meta
            )
        }

        val heroUi = buildHeroContinueUi(normalizedQuery)
        val publicCount = videos.count { !isVideoHidden(it) }
        val isFiltered = filterMode != LibraryFilterEngine.FILTER_ALL
                || selectedFolder.isNotEmpty()
                || normalizedQuery.isNotEmpty()
        val countLabel = when {
            filterMode == LibraryFilterEngine.FILTER_HIDDEN ->
                resources.getQuantityString(R.plurals.video_count, visibleVideos.size, visibleVideos.size)
            isFiltered && publicCount > 0 ->
                getString(R.string.video_count_filtered, visibleVideos.size, publicCount)
            else ->
                resources.getQuantityString(R.plurals.video_count, publicCount, publicCount)
        }

        val emptyReason = when {
            filterMode == LibraryFilterEngine.FILTER_PLAYLISTS && playlists.isEmpty() ->
                LibraryEmptyReason.EMPTY_PLAYLISTS
            videos.isEmpty() -> LibraryEmptyReason.EMPTY_LIBRARY
            visibleVideos.isEmpty() && normalizedQuery.isNotEmpty() -> LibraryEmptyReason.EMPTY_SEARCH
            visibleVideos.isEmpty() && filterMode == LibraryFilterEngine.FILTER_HIDDEN -> LibraryEmptyReason.EMPTY_HIDDEN
            visibleVideos.isEmpty() && (filterMode == LibraryFilterEngine.FILTER_LARGE
                    || filterMode == LibraryFilterEngine.FILTER_DUPLICATES) -> LibraryEmptyReason.EMPTY_TELEMETRY
            visibleVideos.isEmpty() && filterMode == LibraryFilterEngine.FILTER_RECENT -> LibraryEmptyReason.EMPTY_RECENT
            visibleVideos.isEmpty() && filterMode == LibraryFilterEngine.FILTER_PLAYLISTS -> LibraryEmptyReason.EMPTY_PLAYLIST_ITEMS
            visibleVideos.isEmpty() && filterMode == LibraryFilterEngine.FILTER_FAVORITES -> LibraryEmptyReason.EMPTY_FAVORITES
            visibleVideos.isEmpty() -> LibraryEmptyReason.EMPTY_FOLDER
            else -> LibraryEmptyReason.NONE
        }

        uiState = LibraryUiState(
            filterMode = filterMode,
            gridMode = gridMode,
            sortLabel = buildSortLabel(),
            selectionMode = selectionMode,
            selectedCount = selectedUris.size,
            searchQuery = searchQuery,
            libraryCountLabel = countLabel,
            heroVideo = heroUi,
            videos = rows,
            folders = folders,
            selectedFolder = selectedFolder,
            playlists = playlists,
            selectedPlaylistId = selectedPlaylistId,
            selectedPlaylistSummary = activePlaylist?.let {
                getString(R.string.playlist_item_count, it.name, it.videoUris.size)
            } ?: "",
            selectedPlaylistHasItems = activePlaylist?.videoUris?.isNotEmpty() == true,
            showLimitedAccessBanner = isPartialAccess,
            privateBannerText = if (filterMode == LibraryFilterEngine.FILTER_HIDDEN) {
                getString(R.string.private_zone_banner, visibleVideos.size)
            } else "",
            telemetryBannerText = when (filterMode) {
                LibraryFilterEngine.FILTER_LARGE -> getString(R.string.telemetry_banner_large, visibleVideos.size)
                LibraryFilterEngine.FILTER_DUPLICATES -> getString(R.string.telemetry_banner_duplicates, visibleVideos.size)
                else -> ""
            },
            hasHiddenFolders = hiddenFolders.isNotEmpty(),
            emptyReason = emptyReason
        )
    }

    private fun buildHeroContinueUi(normalizedQuery: String): HeroContinueUi? {
        if (selectionMode
            || filterMode != LibraryFilterEngine.FILTER_ALL
            || selectedFolder.isNotEmpty()
            || normalizedQuery.isNotEmpty()
        ) return null

        var best: VideoItem? = null
        var bestLast = -1L
        var bestPos = 0L
        for (item in videos) {
            if (isVideoHidden(item)) continue
            val saved = preferences.getPlaybackPosition(item.uri)
            if (saved <= 0L) continue
            val last = preferences.getLastPlayed(item.uri)
            if (best == null || last > bestLast || (last == bestLast && saved > bestPos)) {
                best = item
                bestLast = last
                bestPos = saved
            }
        }
        val video = best ?: return null
        val duration = repository.getEffectiveDuration(video)
        val frac = if (duration > 0L) (bestPos.toFloat() / duration).coerceIn(0.02f, 1f) else 0f
        val posLabel = VideoDurationFormatter.format(bestPos)
        val durLabel = if (duration > 0L) VideoDurationFormatter.format(duration) else getString(R.string.unknown_value)
        return HeroContinueUi(
            item = video,
            progressFraction = frac,
            progressLabel = getString(R.string.hero_progress_format, posLabel, durLabel)
        )
    }

    private fun buildSortLabel(): String {
        val nameRes = when (sortMode) {
            LibraryPreferences.SORT_NEWEST -> R.string.sort_newest
            LibraryPreferences.SORT_DURATION -> R.string.sort_duration
            LibraryPreferences.SORT_SIZE -> R.string.sort_size
            else -> R.string.sort_name
        }
        return getString(R.string.sort_label_format, getString(nameRes), if (sortAscending) "↑" else "↓")
    }

    private fun handleEmptyAction(reason: LibraryEmptyReason) {
        when (reason) {
            LibraryEmptyReason.PERMISSION_REQUIRED -> requestVideoPermissions()
            LibraryEmptyReason.PERMISSION_DENIED -> {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                    }
                )
            }
            LibraryEmptyReason.LOAD_ERROR -> loadVideos(true)
            LibraryEmptyReason.EMPTY_SEARCH -> {
                searchQuery = ""
                rebuildUiState()
            }
            LibraryEmptyReason.EMPTY_PLAYLISTS -> showCreatePlaylistDialog(null)
            else -> {
                selectedFolder = ""
                preferences.setSelectedFolder("")
                setFilterMode(LibraryFilterEngine.FILTER_ALL)
            }
        }
    }

    private fun handleOptionsItem(id: Int) {
        when (id) {
            1 -> showSortDialog()
            2 -> showCreatePlaylistDialog(null)
            3 -> loadVideos(videos.isEmpty())
            4 -> PrivateVaultAuth.authenticate(this, preferences) {
                privateUnlocked = true
                setFilterMode(LibraryFilterEngine.FILTER_HIDDEN)
            }
            5 -> syncSettingsSheetState(visible = true)
            6 -> if (selectedFolder.isNotEmpty()) {
                hiddenFolders.add(selectedFolder)
                preferences.hideFolder(selectedFolder)
                selectedFolder = ""
                preferences.setSelectedFolder("")
                rebuildUiState()
                showToast(getString(R.string.batch_hidden_done))
            }
            7 -> showUnhideFolderDialog()
            8 -> LibraryDialogs.showNetworkStreamDialog(this, bookmarkAndStreamStore) { url, title ->
                openNetworkStream(url, title)
            }
            9 -> showStorageTelemetry()
        }
    }

    private fun syncSettingsSheetState(visible: Boolean) {
        uiState = uiState.copy(
            settingsSheet = SettingsSheetState(
                visible = visible,
                themeMode = preferences.themeMode,
                seekStepSeconds = preferences.seekStepSeconds,
                swapGestures = preferences.isSwapBrightnessVolume,
                autoPip = preferences.isAutoPipEnabled,
                hasPrivatePin = preferences.hasPrivatePin(),
                versionName = getCurrentVersionName()
            )
        )
    }

    private fun handleVideoMenuAction(item: VideoItem, id: Int) {
        val activePlaylist = if (filterMode == LibraryFilterEngine.FILTER_PLAYLISTS) {
            playlistStore.getPlaylist(selectedPlaylistId)
        } else null
        val playlistIdx = activePlaylist?.videoUris?.indexOf(item.uri.toString()) ?: -1
        when (id) {
            1 -> openVideo(item, filterMode == LibraryFilterEngine.FILTER_PLAYLISTS)
            2 -> shareVideo(item)
            3 -> toggleFavorite(item)
            4 -> showAddToPlaylistDialog(item)
            5 -> LibraryDialogs.showVideoDetailsDialog(this, item, repository.getEffectiveDuration(item))
            6 -> item.uri?.let { requestDeleteVideos(listOf(it)) }
            7 -> if (activePlaylist != null && playlistIdx > 0 && playlistStore.moveVideo(activePlaylist.id, playlistIdx, playlistIdx - 1)) rebuildUiState()
            8 -> if (activePlaylist != null && playlistIdx >= 0 && playlistStore.moveVideo(activePlaylist.id, playlistIdx, playlistIdx + 1)) rebuildUiState()
            9 -> if (activePlaylist != null && playlistStore.removeVideo(activePlaylist.id, item.uri.toString())) {
                showToast(getString(R.string.removed_from_playlist, activePlaylist.name))
                rebuildUiState()
            }
            10 -> showRenameVideoDialog(item)
            11 -> toggleHiddenForSingleVideo(item)
        }
    }

    private fun handlePlaylistMenuAction(id: Int) {
        val playlist = playlistStore.getPlaylist(selectedPlaylistId) ?: return
        when (id) {
            1 -> LibraryDialogs.showSingleInputDialog(
                this, R.string.rename_playlist, R.string.playlist_name_hint, playlist.name
            ) { newName ->
                if (playlistStore.renamePlaylist(playlist.id, newName)) {
                    showToast(getString(R.string.playlist_renamed))
                    rebuildUiState()
                }
            }
            2 -> MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_playlist)
                .setMessage(getString(R.string.delete_playlist_confirm, playlist.name))
                .setPositiveButton(R.string.delete) { _, _ ->
                    if (playlistStore.deletePlaylist(playlist.id)) {
                        selectedPlaylistId = ""
                        showToast(getString(R.string.playlist_deleted))
                        rebuildUiState()
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            3 -> showCreatePlaylistDialog(null)
        }
    }

    private fun showCreatePlaylistDialog(urisToAdd: Collection<String>?) {
        LibraryDialogs.showSingleInputDialog(
            this, R.string.create_playlist, R.string.playlist_name_hint, ""
        ) { name ->
            val created = playlistStore.createPlaylist(name) ?: return@showSingleInputDialog
            selectedPlaylistId = created.id
            if (!urisToAdd.isNullOrEmpty()) {
                var added = 0
                urisToAdd.forEach { if (playlistStore.addVideo(created.id, it)) added++ }
                showToast(
                    if (added <= 1) getString(R.string.added_to_playlist, created.name)
                    else getString(R.string.batch_added_to_playlist, added, created.name)
                )
            } else {
                showToast(getString(R.string.playlist_created))
            }
            rebuildUiState()
        }
    }

    private fun showAddToPlaylistDialog(item: VideoItem) {
        val playlists = playlistStore.playlists
        val uriKey = item.uri.toString()
        if (playlists.isEmpty()) {
            showCreatePlaylistDialog(listOf(uriKey))
            return
        }
        val containing = playlistStore.getPlaylistIdsContaining(uriKey)
        val labels = playlists.map { getString(R.string.playlist_item_count, it.name, it.videoUris.size) }.toTypedArray()
        val checked = playlists.map { containing.contains(it.id) }.toBooleanArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.add_to_playlist)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val target = playlists[which]
                if (isChecked) playlistStore.addVideo(target.id, uriKey)
                else playlistStore.removeVideo(target.id, uriKey)
                if (filterMode == LibraryFilterEngine.FILTER_PLAYLISTS) rebuildUiState()
            }
            .setNeutralButton(R.string.new_playlist) { _, _ -> showCreatePlaylistDialog(listOf(uriKey)) }
            .setPositiveButton(R.string.close, null)
            .show()
    }

    private fun showRenameVideoDialog(item: VideoItem) {
        val uri = item.uri ?: return
        val currentTitle = item.title.orEmpty()
        val base = currentTitle.substringBeforeLast('.', currentTitle)
        LibraryDialogs.showSingleInputDialog(this, R.string.rename_video, R.string.rename_video_hint, base) { newBase ->
            val finalName = LibraryPreferences.buildRenamedFilename(currentTitle, newBase)
            if (finalName.isEmpty() || finalName == currentTitle) return@showSingleInputDialog
            try {
                pendingRenameUri = uri
                pendingRenameFilename = finalName
                val intent = MediaStore.createWriteRequest(contentResolver, listOf(uri))
                launchingInternalFlow = true
                renameLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
            } catch (e: RuntimeException) {
                launchingInternalFlow = false
                pendingRenameUri = null
                pendingRenameFilename = null
                Log.w(TAG, "Unable to request rename for $uri", e)
                showToast(getString(R.string.video_rename_failed))
            }
        }
    }

    private fun showSortDialog() {
        val labels = arrayOf(
            getString(R.string.sort_name),
            getString(R.string.sort_newest),
            getString(R.string.sort_duration),
            getString(R.string.sort_size)
        )
        val checked = (sortMode - 1).coerceIn(0, 3)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sort_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                val chosen = which + 1
                if (sortMode == chosen) sortAscending = !sortAscending
                else {
                    sortMode = chosen
                    sortAscending = chosen == LibraryPreferences.SORT_NAME
                }
                preferences.setSortMode(sortMode)
                preferences.setSortAscending(sortAscending)
                rebuildUiState()
                dialog.dismiss()
            }
            .setNeutralButton(if (sortAscending) R.string.sort_order_desc else R.string.sort_order_asc) { _, _ ->
                sortAscending = !sortAscending
                preferences.setSortAscending(sortAscending)
                rebuildUiState()
            }
            .show()
    }

    private fun showUnhideFolderDialog() {
        if (hiddenFolders.isEmpty()) return
        val arr = hiddenFolders.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.unhide_folder)
            .setItems(arr) { _, which ->
                val folder = arr[which]
                hiddenFolders.remove(folder)
                preferences.unhideFolder(folder)
                rebuildUiState()
                showToast(getString(R.string.batch_unhidden_done))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun toggleFavorite(item: VideoItem) {
        val key = item.uri.toString()
        if (!favorites.add(key)) favorites.remove(key)
        preferences.saveFavorites(favorites)
        rebuildUiState()
    }

    private fun toggleHiddenForSingleVideo(item: VideoItem) {
        val key = item.uri.toString()
        if (filterMode == LibraryFilterEngine.FILTER_HIDDEN) {
            hiddenUris.remove(key)
            preferences.unhideUri(key)
            if (item.bucketName.isNotEmpty() && hiddenFolders.remove(item.bucketName)) {
                preferences.unhideFolder(item.bucketName)
            }
            showToast(getString(R.string.batch_unhidden_done))
        } else {
            hiddenUris.add(key)
            preferences.hideUri(key)
            showToast(getString(R.string.batch_hidden_done))
        }
        rebuildUiState()
    }

    private fun enterSelectionMode(initial: VideoItem) {
        selectionMode = true
        selectedUris.clear()
        selectedUris.add(initial.uri.toString())
        updateBackCallbackEnabled()
        rebuildUiState()
    }

    private fun toggleItemSelection(item: VideoItem) {
        val key = item.uri.toString()
        if (!selectedUris.remove(key)) selectedUris.add(key)
        if (selectedUris.isEmpty()) exitSelectionMode() else rebuildUiState()
    }

    private fun exitSelectionMode() {
        if (!selectionMode) return
        selectionMode = false
        selectedUris.clear()
        updateBackCallbackEnabled()
        rebuildUiState()
    }

    private fun selectAllVisible() {
        selectionMode = true
        if (selectedUris.size == visibleVideos.size) {
            exitSelectionMode()
            return
        }
        selectedUris.clear()
        visibleVideos.forEach { selectedUris.add(it.uri.toString()) }
        rebuildUiState()
    }

    private fun batchAddToPlaylist() {
        if (selectedUris.isEmpty()) return
        val snapshot = selectedUris.toList()
        val playlists = playlistStore.playlists
        if (playlists.isEmpty()) {
            showCreatePlaylistDialog(snapshot)
            exitSelectionMode()
            return
        }
        val labels = playlists.map { getString(R.string.playlist_item_count, it.name, it.videoUris.size) }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.add_to_playlist)
            .setItems(labels) { _, which ->
                val target = playlists[which]
                var added = 0
                snapshot.forEach { if (playlistStore.addVideo(target.id, it)) added++ }
                showToast(getString(R.string.batch_added_to_playlist, added, target.name))
                exitSelectionMode()
            }
            .setNeutralButton(R.string.new_playlist) { _, _ ->
                showCreatePlaylistDialog(snapshot)
                exitSelectionMode()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun batchToggleFavorites() {
        if (selectedUris.isEmpty()) return
        val allFav = selectedUris.all { favorites.contains(it) }
        if (allFav) favorites.removeAll(selectedUris) else favorites.addAll(selectedUris)
        preferences.saveFavorites(favorites)
        showToast(getString(R.string.batch_favorite_done))
        exitSelectionMode()
    }

    private fun batchShare() {
        if (selectedUris.isEmpty()) return
        val uris = ArrayList(selectedUris.map { Uri.parse(it) })
        var clip: ClipData? = null
        uris.forEach { u ->
            if (clip == null) clip = ClipData.newUri(contentResolver, getString(R.string.video), u)
            else clip?.addItem(ClipData.Item(u))
        }
        val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = "video/*"
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0])
            else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchingInternalFlow = true
        startActivity(Intent.createChooser(intent, getString(R.string.share_video)))
    }

    private fun batchToggleHidden() {
        if (selectedUris.isEmpty()) return
        if (filterMode == LibraryFilterEngine.FILTER_HIDDEN) {
            selectedUris.forEach { hiddenUris.remove(it); preferences.unhideUri(it) }
            visibleVideos.forEach {
                if (selectedUris.contains(it.uri.toString()) && hiddenFolders.remove(it.bucketName)) {
                    preferences.unhideFolder(it.bucketName)
                }
            }
            showToast(getString(R.string.batch_unhidden_done))
        } else {
            selectedUris.forEach { hiddenUris.add(it); preferences.hideUri(it) }
            showToast(getString(R.string.batch_hidden_done))
        }
        exitSelectionMode()
    }

    private fun batchDelete() {
        if (selectedUris.isNotEmpty()) requestDeleteVideos(selectedUris.map { Uri.parse(it) })
    }

    private fun shareVideo(item: VideoItem) {
        val uri = item.uri ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(contentResolver, getString(R.string.video), uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchingInternalFlow = true
        startActivity(Intent.createChooser(intent, getString(R.string.share_video)))
    }

    private fun requestDeleteVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        try {
            pendingDeleteUris.clear()
            pendingDeleteUris.addAll(uris)
            val pi = MediaStore.createDeleteRequest(contentResolver, uris)
            launchingInternalFlow = true
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } catch (e: RuntimeException) {
            launchingInternalFlow = false
            pendingDeleteUris.clear()
            Log.w(TAG, "Unable to delete videos", e)
            showToast(getString(R.string.video_delete_failed))
        }
    }

    private fun buildPublicTelemetryReport(): StorageTelemetryAnalyzer.TelemetryReport {
        val publicVideos = videos.filter { !isVideoHidden(it) }
        return StorageTelemetryAnalyzer.analyze(
            publicVideos,
            getString(R.string.unknown_value),
            repository::getEffectiveDuration
        )
    }

    private fun extractUriSet(items: List<VideoItem>): Set<String> =
        items.mapNotNull { it.uri?.toString() }.toSet()

    private fun showStorageTelemetry() {
        val report = buildPublicTelemetryReport()
        LibraryDialogs.showStorageTelemetryDialog(
            this,
            report,
            {
                selectedFolder = ""
                preferences.setSelectedFolder("")
                setFilterMode(LibraryFilterEngine.FILTER_LARGE)
            },
            {
                selectedFolder = ""
                preferences.setSelectedFolder("")
                cachedDuplicateUris = extractUriSet(report.duplicateCandidates)
                setFilterMode(LibraryFilterEngine.FILTER_DUPLICATES)
            }
        )
    }

    private fun exportBackupToUri(targetUri: Uri?) {
        targetUri ?: return
        val snapshot = bookmarkAndStreamStore.captureBackup()
        queryExecutor.execute {
            val ok = try {
                val json = BookmarkAndStreamStore.serializeBackupJson(snapshot)
                contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                    out.write(json.toByteArray(StandardCharsets.UTF_8))
                    out.flush()
                    true
                } ?: false
            } catch (e: IOException) {
                Log.w(TAG, "Unable to export backup JSON", e)
                false
            } catch (e: RuntimeException) {
                Log.w(TAG, "Unable to export backup JSON", e)
                false
            }
            mainHandler.post {
                if (!isFinishing && !isDestroyed) {
                    showToast(getString(if (ok) R.string.backup_exported else R.string.backup_error))
                }
            }
        }
    }

    private fun importBackupFromUri(sourceUri: Uri?) {
        sourceUri ?: return
        queryExecutor.execute {
            val parsed = try {
                contentResolver.openInputStream(sourceUri)?.use { input ->
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(4096)
                    var read: Int
                    while (input.read(chunk).also { read = it } != -1 && buffer.size() < 4 * 1024 * 1024) {
                        buffer.write(chunk, 0, read)
                    }
                    BookmarkAndStreamStore.deserializeBackupJson(String(buffer.toByteArray(), StandardCharsets.UTF_8))
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to import backup JSON", e)
                null
            }
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                if (parsed == null) {
                    showToast(getString(R.string.backup_error))
                    return@post
                }
                bookmarkAndStreamStore.applyBackup(parsed)
                playlistStore.reload()
                favorites.clear()
                favorites.addAll(preferences.favorites)
                themeModeState = preferences.themeMode
                LibraryPreferences.applyThemeMode(themeModeState)
                rebuildUiState()
                showToast(getString(R.string.backup_imported))
            }
        }
    }

    private fun getCurrentVersionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
    } catch (_: PackageManager.NameNotFoundException) {
        "1.0"
    }

    private fun checkForGitHubUpdates() {
        val currentVersion = getCurrentVersionName()
        showToast(getString(R.string.checking_updates))
        queryExecutor.execute {
            val result = GitHubUpdateChecker.checkLatestRelease(currentVersion)
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                when {
                    result.notConfigured -> MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.updates_section_title)
                        .setMessage(R.string.update_repo_not_configured)
                        .setPositiveButton(R.string.close, null)
                        .show()
                    !result.success -> showToast(getString(R.string.update_check_failed))
                    !result.updateAvailable -> showToast(getString(R.string.up_to_date_message, currentVersion))
                    else -> {
                        val info = result.releaseInfo ?: run {
                            showToast(getString(R.string.update_check_failed))
                            return@post
                        }
                        val notes = info.releaseNotes.ifEmpty { getString(R.string.update_no_notes) }
                        val downloadUrl = info.bestDownloadUrl
                        val builder = MaterialAlertDialogBuilder(this)
                            .setTitle(getString(R.string.update_available_title, info.tagName))
                            .setMessage(notes)
                            .setNegativeButton(R.string.close, null)
                        if (downloadUrl.isNotEmpty()) {
                            builder.setPositiveButton(R.string.download_update_apk) { _, _ -> openExternalUrl(downloadUrl) }
                        }
                        if (info.htmlUrl.isNotEmpty() && info.htmlUrl != downloadUrl) {
                            builder.setNeutralButton(R.string.view_release_github) { _, _ -> openExternalUrl(info.htmlUrl) }
                        }
                        builder.show()
                    }
                }
            }
        }
    }

    private fun openExternalUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to open URL: $url", e)
            showToast(getString(R.string.update_check_failed))
        }
    }

    private fun openNetworkStream(url: String, title: String) {
        val intent = Intent(this, VideoActivity::class.java).apply {
            putExtra(VideoActivity.EXTRA_VIDEO_URI, url)
            putExtra(VideoActivity.EXTRA_VIDEO_TITLE, title)
            putExtra(VideoActivity.EXTRA_PRIVATE_MODE, false)
        }
        launchingInternalFlow = true
        startActivity(intent)
    }

    private fun openVideo(item: VideoItem, autoAdvance: Boolean) {
        val intent = Intent(this, VideoActivity::class.java).apply {
            putExtra(VideoActivity.EXTRA_VIDEO_URI, item.uri.toString())
            putExtra(VideoActivity.EXTRA_VIDEO_TITLE, item.title)
            putExtra(VideoActivity.EXTRA_VIDEO_SIZE, item.sizeBytes)
            putExtra(VideoActivity.EXTRA_AUTO_ADVANCE, autoAdvance)
            putExtra(VideoActivity.EXTRA_PRIVATE_MODE, filterMode == LibraryFilterEngine.FILTER_HIDDEN)
        }
        val tappedIndex = visibleVideos.indexOf(item)
        if (tappedIndex >= 0 && visibleVideos.isNotEmpty()) {
            val half = MAX_PLAYLIST_SLICE / 2
            var start = (tappedIndex - half).coerceAtLeast(0)
            val end = (start + MAX_PLAYLIST_SLICE).coerceAtMost(visibleVideos.size)
            start = (end - MAX_PLAYLIST_SLICE).coerceAtLeast(0)

            val slice = visibleVideos.subList(start, end)
            intent.putStringArrayListExtra(VideoActivity.EXTRA_PLAYLIST_URIS, ArrayList(slice.map { it.uri.toString() }))
            intent.putStringArrayListExtra(VideoActivity.EXTRA_PLAYLIST_TITLES, ArrayList(slice.map { it.title.orEmpty() }))
            intent.putExtra(VideoActivity.EXTRA_PLAYLIST_SIZES, slice.map { it.sizeBytes }.toLongArray())
            intent.putExtra(VideoActivity.EXTRA_PLAYLIST_INDEX, tappedIndex - start)
        }
        launchingInternalFlow = true
        startActivity(intent)
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun registerMediaObserverIfNeeded() {
        val observer = mediaObserver ?: return
        if (!observerRegistered) {
            contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
            observerRegistered = true
        }
    }

    private fun unregisterMediaObserver() {
        val observer = mediaObserver ?: return
        if (observerRegistered) {
            contentResolver.unregisterContentObserver(observer)
            observerRegistered = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val persistedMode = if (filterMode == LibraryFilterEngine.FILTER_HIDDEN
            || filterMode == LibraryFilterEngine.FILTER_LARGE
            || filterMode == LibraryFilterEngine.FILTER_DUPLICATES
        ) LibraryFilterEngine.FILTER_ALL else filterMode
        outState.putInt(STATE_FILTER_MODE, persistedMode)
        outState.putString(STATE_PLAYLIST_ID, selectedPlaylistId)
        outState.putString(STATE_SEARCH_QUERY, searchQuery)
        if (pendingDeleteUris.isNotEmpty()) {
            outState.putStringArrayList(STATE_PENDING_DELETE_URIS, ArrayList(pendingDeleteUris.map { it.toString() }))
        }
        pendingRenameUri?.let { outState.putString(STATE_PENDING_RENAME_URI, it.toString()) }
        pendingRenameFilename?.let { outState.putString(STATE_PENDING_RENAME_NAME, it) }
    }

    override fun onStart() {
        super.onStart()
        launchingInternalFlow = false
        themeModeState = preferences.themeMode
        if (hasVideoAccess()) {
            registerMediaObserverIfNeeded()
            if (videos.isEmpty()) loadVideos(true) else rebuildUiState()
        } else {
            rebuildUiState()
        }
    }

    override fun onStop() {
        unregisterMediaObserver()
        mainHandler.removeCallbacks(mediaChangeRefreshRunnable)
        mainHandler.removeCallbacks(debouncedDurationUiRunnable)
        if (filterMode == LibraryFilterEngine.FILTER_HIDDEN && !isChangingConfigurations && !launchingInternalFlow) {
            lockPrivateZone()
        }
        super.onStop()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(searchRunnable)
        mainHandler.removeCallbacks(mediaChangeRefreshRunnable)
        mainHandler.removeCallbacks(debouncedDurationUiRunnable)
        queryExecutor.shutdownNow()
        thumbnailLoader.shutdown()
        repository.release()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val STATE_FILTER_MODE = "filter_mode"
        private const val STATE_PLAYLIST_ID = "selected_playlist_id"
        private const val STATE_SEARCH_QUERY = "search_query"
        private const val STATE_PENDING_DELETE_URIS = "pending_delete_uris"
        private const val STATE_PENDING_RENAME_URI = "pending_rename_uri"
        private const val STATE_PENDING_RENAME_NAME = "pending_rename_name"
        private const val MAX_PLAYLIST_SLICE = 100
    }
}
