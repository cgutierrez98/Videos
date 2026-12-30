package com.carlos.videos.ui.library

import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.carlos.videos.R
import com.carlos.videos.data.LibraryFilterEngine
import com.carlos.videos.data.VideoItem
import com.carlos.videos.media.ThumbnailLoader
import com.carlos.videos.ui.theme.VideosThemeDefaults

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    thumbnailLoader: ThumbnailLoader,
    callbacks: LibraryCallbacks
) {
    val colors = VideosThemeDefaults.colors
    val configuration = LocalConfiguration.current
    val spanCount = remember(state.gridMode, configuration.screenWidthDp) {
        if (!state.gridMode) 1 else maxOf(2, configuration.screenWidthDp / 180)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Header / Contextual Selection Bar
            AnimatedContent(
                targetState = state.selectionMode,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                label = "header_selection"
            ) { selecting ->
                if (selecting) {
                    SelectionActionBar(
                        selectedCount = state.selectedCount,
                        inHiddenZone = state.filterMode == LibraryFilterEngine.FILTER_HIDDEN,
                        callbacks = callbacks
                    )
                } else {
                    EditorialHeader(
                        countLabel = state.libraryCountLabel,
                        state = state,
                        callbacks = callbacks
                    )
                }
            }

            // Hero Continue Watching Card
            AnimatedVisibility(
                visible = state.heroVideo != null && !state.selectionMode,
                enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
            ) {
                state.heroVideo?.let { hero ->
                    HeroContinueCard(
                        hero = hero,
                        thumbnailLoader = thumbnailLoader,
                        onResume = { callbacks.onResumeHero(hero.item) },
                        onDismiss = callbacks::onDismissHero
                    )
                }
            }

            // Search Bar
            EditorialSearchBar(
                query = state.searchQuery,
                onQueryChange = callbacks::onSearchQueryChanged
            )

            // Primary Filter & Control Chips
            PrimaryControlsRow(state = state, callbacks = callbacks)

            // Folder Chips
            AnimatedVisibility(
                visible = state.filterMode != LibraryFilterEngine.FILTER_PLAYLISTS
                        && state.filterMode != LibraryFilterEngine.FILTER_HIDDEN
                        && state.filterMode != LibraryFilterEngine.FILTER_RECENT
                        && state.filterMode != LibraryFilterEngine.FILTER_LARGE
                        && state.filterMode != LibraryFilterEngine.FILTER_DUPLICATES
                        && state.folders.size > 1,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                FolderChipsRow(
                    folders = state.folders,
                    selectedFolder = state.selectedFolder,
                    onFolderSelected = callbacks::onFolderSelected
                )
            }

            // Playlists Bar
            AnimatedVisibility(
                visible = state.filterMode == LibraryFilterEngine.FILTER_PLAYLISTS,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                PlaylistsSection(state = state, callbacks = callbacks)
            }

            // Private Zone Banner
            AnimatedVisibility(visible = state.filterMode == LibraryFilterEngine.FILTER_HIDDEN) {
                BannerRow(
                    text = state.privateBannerText,
                    actionLabel = stringResource(R.string.lock_private_zone).uppercase(),
                    onAction = callbacks::onLockPrivateZone
                )
            }

            // Telemetry Filter Banner
            AnimatedVisibility(
                visible = state.filterMode == LibraryFilterEngine.FILTER_LARGE
                        || state.filterMode == LibraryFilterEngine.FILTER_DUPLICATES
            ) {
                BannerRow(
                    text = state.telemetryBannerText,
                    actionLabel = stringResource(R.string.show_all_videos).uppercase(),
                    onAction = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_ALL) }
                )
            }

            // Limited Media Access Banner
            AnimatedVisibility(visible = state.showLimitedAccessBanner) {
                BannerRow(
                    text = stringResource(R.string.limited_access_message),
                    actionLabel = stringResource(R.string.manage_access).uppercase(),
                    onAction = callbacks::onRequestPermissions
                )
            }

            // Body: Grid/List or Empty/Loading State
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (state.emptyReason != LibraryEmptyReason.NONE) {
                    EmptyOrStatusState(
                        reason = state.emptyReason,
                        onAction = { callbacks.onEmptyActionClick(state.emptyReason) }
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(spanCount),
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 28.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = state.videos,
                            key = { it.item.uri.toString() }
                        ) { row ->
                            if (state.gridMode) {
                                VideoGridCard(
                                    row = row,
                                    inHiddenZone = state.filterMode == LibraryFilterEngine.FILTER_HIDDEN,
                                    inPlaylist = state.filterMode == LibraryFilterEngine.FILTER_PLAYLISTS,
                                    selectionMode = state.selectionMode,
                                    thumbnailLoader = thumbnailLoader,
                                    callbacks = callbacks
                                )
                            } else {
                                VideoListCard(
                                    row = row,
                                    inHiddenZone = state.filterMode == LibraryFilterEngine.FILTER_HIDDEN,
                                    inPlaylist = state.filterMode == LibraryFilterEngine.FILTER_PLAYLISTS,
                                    selectionMode = state.selectionMode,
                                    thumbnailLoader = thumbnailLoader,
                                    callbacks = callbacks
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialHeader(
    countLabel: String,
    state: LibraryUiState,
    callbacks: LibraryCallbacks
) {
    val colors = VideosThemeDefaults.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.editorial_kicker).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.accentText
            )
            Text(
                text = stringResource(R.string.video_library_title).uppercase(),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = countLabel.uppercase(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.library_options),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.open_network_stream)) },
                    onClick = { menuExpanded = false; callbacks.onOptionsAction(8) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_title)) },
                    onClick = { menuExpanded = false; callbacks.onOptionsAction(1) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.new_playlist)) },
                    onClick = { menuExpanded = false; callbacks.onOptionsAction(2) }
                )
                if (state.filterMode != LibraryFilterEngine.FILTER_HIDDEN) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.storage_telemetry_menu)) },
                        onClick = { menuExpanded = false; callbacks.onOptionsAction(9) }
                    )
                }
                if (state.filterMode != LibraryFilterEngine.FILTER_HIDDEN
                    && state.filterMode != LibraryFilterEngine.FILTER_PLAYLISTS
                    && state.selectedFolder.isNotEmpty()
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.hide_folder)) },
                        onClick = { menuExpanded = false; callbacks.onOptionsAction(6) }
                    )
                }
                if (state.filterMode == LibraryFilterEngine.FILTER_HIDDEN && state.hasHiddenFolders) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.unhide_folder)) },
                        onClick = { menuExpanded = false; callbacks.onOptionsAction(7) }
                    )
                }
                if (state.filterMode != LibraryFilterEngine.FILTER_HIDDEN) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.hidden_videos_menu)) },
                        onClick = { menuExpanded = false; callbacks.onOptionsAction(4) }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings_title)) },
                    onClick = { menuExpanded = false; callbacks.onOptionsAction(5) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.refresh_library)) },
                    onClick = { menuExpanded = false; callbacks.onOptionsAction(3) }
                )
            }
        }
    }
}

@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    inHiddenZone: Boolean,
    callbacks: LibraryCallbacks
) {
    val colors = VideosThemeDefaults.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(colors.accentSoft)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = callbacks::onExitSelection) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.exit_selection))
        }
        Text(
            text = stringResource(R.string.selection_count, selectedCount),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        IconButton(onClick = callbacks::onSelectAll) {
            Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.select_all))
        }
        IconButton(onClick = callbacks::onBatchPlaylist) {
            Icon(Icons.Default.PlaylistAdd, contentDescription = stringResource(R.string.add_to_playlist))
        }
        IconButton(onClick = callbacks::onBatchFavorite) {
            Icon(Icons.Default.FavoriteBorder, contentDescription = stringResource(R.string.add_to_favorites))
        }
        IconButton(onClick = callbacks::onBatchShare) {
            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.share_video))
        }
        IconButton(onClick = callbacks::onBatchToggleHidden) {
            Icon(
                imageVector = if (inHiddenZone) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                contentDescription = stringResource(
                    if (inHiddenZone) R.string.batch_unhide else R.string.batch_hide
                )
            )
        }
        IconButton(onClick = callbacks::onBatchDelete) {
            Icon(
                Icons.Default.Delete,
                contentDescription = stringResource(R.string.delete_video),
                tint = colors.danger
            )
        }
    }
}

@Composable
private fun HeroContinueCard(
    hero: HeroContinueUi,
    thumbnailLoader: ThumbnailLoader,
    onResume: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VideosThemeDefaults.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .clickable(onClick = onResume),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.accentText.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.placeholder)
            ) {
                VideoThumbnail(
                    item = hero.item,
                    thumbnailLoader = thumbnailLoader,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.hero_continue_kicker),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentText,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.hero_dismiss_desc),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                            .padding(3.dp)
                    )
                }
                Text(
                    text = hero.item.title ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { hero.progressFraction.coerceIn(0.02f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = colors.accent,
                    trackColor = colors.outline
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = hero.progressLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.hero_resume_action),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentText
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorialSearchBar(
    query: String,
    onQueryChange: (String) -> Unit
) {
    val colors = VideosThemeDefaults.colors
    val focusManager = LocalFocusManager.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .height(46.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_videos),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(colors.accentText),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange(""); focusManager.clearFocus() }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PrimaryControlsRow(state: LibraryUiState, callbacks: LibraryCallbacks) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            TacticalChip(
                label = stringResource(R.string.filter_all).uppercase(),
                selected = state.filterMode == LibraryFilterEngine.FILTER_ALL,
                onClick = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_ALL) }
            )
        }
        item {
            TacticalChip(
                label = stringResource(R.string.filter_recent).uppercase(),
                selected = state.filterMode == LibraryFilterEngine.FILTER_RECENT,
                onClick = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_RECENT) }
            )
        }
        item {
            TacticalChip(
                label = stringResource(R.string.filter_favorites).uppercase(),
                selected = state.filterMode == LibraryFilterEngine.FILTER_FAVORITES,
                onClick = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_FAVORITES) }
            )
        }
        item {
            TacticalChip(
                label = stringResource(R.string.filter_playlists).uppercase(),
                selected = state.filterMode == LibraryFilterEngine.FILTER_PLAYLISTS,
                onClick = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_PLAYLISTS) }
            )
        }
        if (state.filterMode != LibraryFilterEngine.FILTER_PLAYLISTS
            && state.filterMode != LibraryFilterEngine.FILTER_RECENT
        ) {
            item {
                TacticalActionChip(
                    label = state.sortLabel.uppercase(),
                    icon = { Icon(Icons.AutoMirrored.Filled.Sort, null, Modifier.size(16.dp)) },
                    onClick = callbacks::onOpenSort
                )
            }
        }
        item {
            TacticalActionChip(
                label = stringResource(
                    if (state.gridMode) R.string.list_view else R.string.grid_view
                ).uppercase(),
                icon = {
                    Icon(
                        imageVector = if (state.gridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = callbacks::onToggleLayout
            )
        }
    }
}

@Composable
private fun FolderChipsRow(
    folders: List<String>,
    selectedFolder: String,
    onFolderSelected: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            TacticalChip(
                label = stringResource(R.string.all_folders),
                selected = selectedFolder.isEmpty(),
                onClick = { onFolderSelected("") }
            )
        }
        items(folders) { folder ->
            TacticalChip(
                label = folder,
                selected = folder == selectedFolder,
                onClick = { onFolderSelected(folder) }
            )
        }
    }
}

@Composable
private fun PlaylistsSection(state: LibraryUiState, callbacks: LibraryCallbacks) {
    val colors = VideosThemeDefaults.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Column {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.playlists, key = { it.id }) { pl ->
                TacticalChip(
                    label = stringResource(R.string.playlist_item_count, pl.name, pl.videoUris.size),
                    selected = pl.id == state.selectedPlaylistId,
                    onClick = { callbacks.onPlaylistSelected(pl.id) }
                )
            }
            item {
                TacticalActionChip(
                    label = stringResource(R.string.new_playlist).uppercase(),
                    accent = true,
                    icon = {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    onClick = callbacks::onCreatePlaylist
                )
            }
        }
        if (state.selectedPlaylistSummary.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                color = colors.bannerBackground,
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.selectedPlaylistSummary,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(
                        onClick = callbacks::onPlayPlaylist,
                        enabled = state.selectedPlaylistHasItems
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = if (state.selectedPlaylistHasItems) colors.accentText else colors.outline,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.play_playlist).uppercase(),
                            color = if (state.selectedPlaylistHasItems) colors.accentText else colors.outline,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.playlist_options))
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.rename_playlist)) },
                                onClick = { menuExpanded = false; callbacks.onPlaylistMenuAction(1) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.delete_playlist)) },
                                onClick = { menuExpanded = false; callbacks.onPlaylistMenuAction(2) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.new_playlist)) },
                                onClick = { menuExpanded = false; callbacks.onPlaylistMenuAction(3) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerRow(text: String, actionLabel: String, onAction: () -> Unit) {
    val colors = VideosThemeDefaults.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(8.dp),
        color = colors.bannerBackground,
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    color = colors.accentText,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun TacticalChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = VideosThemeDefaults.colors
    Surface(
        modifier = Modifier
            .height(38.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) colors.accent else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.outline)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = 0.6.sp,
                color = if (selected) colors.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TacticalActionChip(
    label: String,
    accent: Boolean = false,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val colors = VideosThemeDefaults.colors
    Surface(
        modifier = Modifier
            .height(38.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (accent) colors.accentText else colors.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            icon()
            Text(
                text = label,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = if (accent) colors.accentText else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoGridCard(
    row: VideoRowUi,
    inHiddenZone: Boolean,
    inPlaylist: Boolean,
    selectionMode: Boolean,
    thumbnailLoader: ThumbnailLoader,
    callbacks: LibraryCallbacks
) {
    val colors = VideosThemeDefaults.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { callbacks.onVideoClick(row.item) },
                onLongClick = { callbacks.onVideoLongClick(row.item) }
            ),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (row.isSelected) 2.dp else 1.dp,
            color = if (row.isSelected) colors.accent else colors.outline
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(colors.placeholder)
            ) {
                VideoThumbnail(
                    item = row.item,
                    thumbnailLoader = thumbnailLoader,
                    modifier = Modifier.fillMaxSize()
                )
                if (selectionMode && row.isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(24.dp)
                    )
                }
                DurationBadge(
                    text = row.formattedDuration,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                )
                if (row.effectiveDurationMs > 0L && row.savedPositionMs > 0L) {
                    val progress = (row.savedPositionMs.toFloat() / row.effectiveDurationMs).coerceIn(0.02f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter),
                        color = colors.accent,
                        trackColor = Color(0x4DFFFFFF)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 0.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.item.title ?: "",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = row.metadataLine.uppercase(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!selectionMode) {
                    IconButton(
                        onClick = { callbacks.onFavoriteClick(row.item) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (row.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = stringResource(
                                if (row.isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites
                            ),
                            tint = if (row.isFavorite) colors.accentText else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.video_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        VideoContextDropdown(
                            expanded = menuExpanded,
                            row = row,
                            inHiddenZone = inHiddenZone,
                            inPlaylist = inPlaylist,
                            callbacks = callbacks,
                            onDismiss = { menuExpanded = false }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoListCard(
    row: VideoRowUi,
    inHiddenZone: Boolean,
    inPlaylist: Boolean,
    selectionMode: Boolean,
    thumbnailLoader: ThumbnailLoader,
    callbacks: LibraryCallbacks
) {
    val colors = VideosThemeDefaults.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { callbacks.onVideoClick(row.item) },
                onLongClick = { callbacks.onVideoLongClick(row.item) }
            ),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (row.isSelected) 2.dp else 1.dp,
            color = if (row.isSelected) colors.accent else colors.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .height(78.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.placeholder)
            ) {
                VideoThumbnail(
                    item = row.item,
                    thumbnailLoader = thumbnailLoader,
                    modifier = Modifier.fillMaxSize()
                )
                if (selectionMode && row.isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(22.dp)
                    )
                }
                DurationBadge(
                    text = row.formattedDuration,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                )
                if (row.effectiveDurationMs > 0L && row.savedPositionMs > 0L) {
                    val progress = (row.savedPositionMs.toFloat() / row.effectiveDurationMs).coerceIn(0.02f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter),
                        color = colors.accent,
                        trackColor = Color(0x4DFFFFFF)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.item.title ?: "",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = row.metadataLine.uppercase(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!selectionMode) {
                IconButton(onClick = { callbacks.onFavoriteClick(row.item) }) {
                    Icon(
                        imageVector = if (row.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (row.isFavorite) colors.accentText else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.video_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    VideoContextDropdown(
                        expanded = menuExpanded,
                        row = row,
                        inHiddenZone = inHiddenZone,
                        inPlaylist = inPlaylist,
                        callbacks = callbacks,
                        onDismiss = { menuExpanded = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoContextDropdown(
    expanded: Boolean,
    row: VideoRowUi,
    inHiddenZone: Boolean,
    inPlaylist: Boolean,
    callbacks: LibraryCallbacks,
    onDismiss: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.play_video)) },
            onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 1) }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.share_video)) },
            onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 2) }
        )
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(
                        if (row.isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites
                    )
                )
            },
            onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 3) }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.add_to_playlist)) },
            onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 4) }
        )
        if (inPlaylist) {
            val (canMoveUp, canMoveDown) = callbacks.isPlaylistVideoMovable(row.item)
            if (canMoveUp) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.move_up_in_playlist)) },
                    onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 7) }
                )
            }
            if (canMoveDown) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.move_down_in_playlist)) },
                    onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 8) }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.remove_from_playlist)) },
                onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 9) }
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.rename_video)) },
            onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 10) }
        )
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(
                        if (inHiddenZone) R.string.unhide_video else R.string.hide_video
                    )
                )
            },
            onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 11) }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.video_details_title)) },
            onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 5) }
        )
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(R.string.delete_video),
                    color = VideosThemeDefaults.colors.danger
                )
            },
            onClick = { onDismiss(); callbacks.onVideoMenuAction(row.item, 6) }
        )
    }
}

@Composable
private fun DurationBadge(text: String, modifier: Modifier = Modifier) {
    val colors = VideosThemeDefaults.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xDD111112))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = colors.accent
        )
    }
}

@Composable
private fun VideoThumbnail(
    item: VideoItem,
    thumbnailLoader: ThumbnailLoader,
    modifier: Modifier = Modifier
) {
    val placeholderColor = VideosThemeDefaults.colors.placeholder
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Default.VideoLibrary,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.size(28.dp)
        )
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    val img = ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }
                    val ph = ImageView(ctx).apply {
                        visibility = android.view.View.GONE
                    }
                    addView(ph)
                    addView(
                        img,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                    tag = img to ph
                }
            },
            update = { container ->
                @Suppress("UNCHECKED_CAST")
                val (img, ph) = container.tag as Pair<ImageView, ImageView>
                thumbnailLoader.load(item.uri, img, ph)
            }
        )
    }
}

@Composable
private fun EmptyOrStatusState(reason: LibraryEmptyReason, onAction: () -> Unit) {
    val colors = VideosThemeDefaults.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (reason == LibraryEmptyReason.LOADING) {
            CircularProgressIndicator(color = colors.accentText, modifier = Modifier.size(40.dp))
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.loading_videos),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            return
        }

        val icon = if (reason == LibraryEmptyReason.EMPTY_HIDDEN) Icons.Default.Lock else Icons.Default.VideoLibrary
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accentText,
            modifier = Modifier.size(52.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        val (msgRes, btnRes) = when (reason) {
            LibraryEmptyReason.PERMISSION_REQUIRED -> R.string.permission_required to R.string.grant_video_access
            LibraryEmptyReason.PERMISSION_DENIED -> R.string.permission_permanently_denied to R.string.open_settings
            LibraryEmptyReason.LOAD_ERROR -> R.string.video_library_error to R.string.retry
            LibraryEmptyReason.EMPTY_LIBRARY -> R.string.empty_video_library to 0
            LibraryEmptyReason.EMPTY_SEARCH -> R.string.no_matching_videos to R.string.clear_search_action
            LibraryEmptyReason.EMPTY_HIDDEN -> R.string.empty_hidden to R.string.show_all_videos
            LibraryEmptyReason.EMPTY_TELEMETRY -> R.string.empty_telemetry_filter to R.string.show_all_videos
            LibraryEmptyReason.EMPTY_RECENT -> R.string.empty_recent to R.string.show_all_videos
            LibraryEmptyReason.EMPTY_PLAYLISTS -> R.string.empty_playlists to R.string.create_playlist
            LibraryEmptyReason.EMPTY_PLAYLIST_ITEMS -> R.string.empty_playlist_items to R.string.show_all_videos
            LibraryEmptyReason.EMPTY_FAVORITES -> R.string.empty_favorites to R.string.show_all_videos
            LibraryEmptyReason.EMPTY_FOLDER -> R.string.empty_folder_videos to R.string.show_all_videos
            else -> R.string.empty_video_library to 0
        }
        Text(
            text = stringResource(msgRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (btnRes != 0) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text(
                    text = stringResource(btnRes).uppercase(),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
