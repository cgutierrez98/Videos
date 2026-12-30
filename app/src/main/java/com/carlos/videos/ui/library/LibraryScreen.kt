package com.carlos.videos.ui.library

import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.material.icons.filled.MoreHoriz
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.carlos.videos.ui.theme.CinemaBlack
import com.carlos.videos.ui.theme.StudioOffWhite
import com.carlos.videos.ui.theme.VideosThemeDefaults

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    thumbnailLoader: ThumbnailLoader,
    callbacks: LibraryCallbacks
) {
    val configuration = LocalConfiguration.current
    val spanCount = remember(state.gridMode, configuration.screenWidthDp) {
        if (!state.gridMode) 1 else maxOf(2, configuration.screenWidthDp / 180)
    }
    val gridState = rememberLazyGridState()
    val isScrolled by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 12
        }
    }
    val colors = VideosThemeDefaults.colors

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
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "header_selection"
            ) { selecting ->
                if (selecting) {
                    SelectionActionBar(
                        selectedCount = state.selectedCount,
                        inHiddenZone = state.filterMode == LibraryFilterEngine.FILTER_HIDDEN,
                        callbacks = callbacks
                    )
                } else {
                    CinemaHeader(
                        countLabel = state.libraryCountLabel,
                        state = state,
                        callbacks = callbacks
                    )
                }
            }

            // Cinematic Hero Continue Watching Card
            AnimatedVisibility(
                visible = state.heroVideo != null && !state.selectionMode,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(240)),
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

            // Capsule Search Bar
            CinemaSearchBar(
                query = state.searchQuery,
                onQueryChange = callbacks::onSearchQueryChanged
            )

            // Primary Filter & Control Pills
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
                    actionLabel = stringResource(R.string.lock_private_zone),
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
                    actionLabel = stringResource(R.string.show_all_videos),
                    onAction = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_ALL) }
                )
            }

            // Limited Media Access Banner
            AnimatedVisibility(visible = state.showLimitedAccessBanner) {
                BannerRow(
                    text = stringResource(R.string.limited_access_message),
                    actionLabel = stringResource(R.string.manage_access),
                    onAction = callbacks::onRequestPermissions
                )
            }

            // Subtle hairline divider appears when scrolled
            AnimatedVisibility(visible = isScrolled && state.emptyReason == LibraryEmptyReason.NONE) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = colors.outline
                )
            }

            // Body: Grid/List or Skeleton/Empty State
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (state.emptyReason) {
                    LibraryEmptyReason.LOADING -> LoadingSkeletonGrid(
                        gridMode = state.gridMode,
                        spanCount = spanCount
                    )
                    LibraryEmptyReason.NONE -> LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(spanCount),
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = 10.dp,
                            bottom = 32.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(if (state.gridMode) 20.dp else 10.dp)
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
                                    callbacks = callbacks,
                                    modifier = Modifier.animateItem()
                                )
                            } else {
                                VideoListCard(
                                    row = row,
                                    inHiddenZone = state.filterMode == LibraryFilterEngine.FILTER_HIDDEN,
                                    inPlaylist = state.filterMode == LibraryFilterEngine.FILTER_PLAYLISTS,
                                    selectionMode = state.selectionMode,
                                    thumbnailLoader = thumbnailLoader,
                                    callbacks = callbacks,
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                    else -> EmptyOrStatusState(
                        reason = state.emptyReason,
                        onAction = { callbacks.onEmptyActionClick(state.emptyReason) }
                    )
                }
            }
        }
    }

    if (state.settingsSheet.visible) {
        SettingsBottomSheet(
            settings = state.settingsSheet,
            onSelectTheme = callbacks::onSelectThemeMode,
            onSelectSeekStep = callbacks::onSelectSeekStep,
            onToggleSwapGestures = callbacks::onToggleSwapGestures,
            onToggleAutoPip = callbacks::onToggleAutoPip,
            onManagePin = callbacks::onManagePin,
            onExportBackup = callbacks::onExportBackup,
            onImportBackup = callbacks::onImportBackup,
            onCheckUpdates = callbacks::onCheckUpdates,
            onDismiss = callbacks::onDismissSettings
        )
    }
}

@Composable
private fun CinemaHeader(
    countLabel: String,
    state: LibraryUiState,
    callbacks: LibraryCallbacks
) {
    val colors = VideosThemeDefaults.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.video_library_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = countLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            Surface(
                shape = CircleShape,
                color = colors.bannerBackground,
                border = BorderStroke(0.5.dp, colors.outline)
            ) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = stringResource(R.string.library_options),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp)
                    )
                }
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
    Surface(
        color = colors.bannerBackground,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 6.dp),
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
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onResume),
        shape = RoundedCornerShape(18.dp),
        color = colors.placeholder,
        border = BorderStroke(0.5.dp, colors.outline)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2.05f)
        ) {
            VideoThumbnail(
                item = hero.item,
                thumbnailLoader = thumbnailLoader,
                modifier = Modifier.fillMaxSize()
            )
            // Cinematic bottom gradient scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0x260A0A0C),
                            0.42f to Color(0x400A0A0C),
                            1.0f to Color(0xE80A0A0C)
                        )
                    )
            )
            // Dismiss button
            Surface(
                shape = CircleShape,
                color = Color(0x660A0A0C),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.hero_dismiss_desc),
                        tint = StudioOffWhite,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            // Kicker badge top-left
            Surface(
                shape = CircleShape,
                color = Color(0x660A0A0C),
                border = BorderStroke(0.5.dp, Color(0x33FFFFFF)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.hero_continue_kicker),
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioOffWhite,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            // Bottom title, progress & play button
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = hero.item.title ?: "",
                        style = MaterialTheme.typography.titleLarge,
                        color = StudioOffWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color(0x4DFFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(hero.progressFraction.coerceIn(0.03f, 1f))
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(StudioOffWhite)
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = hero.progressLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xCCF5F5F7),
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    shape = CircleShape,
                    color = StudioOffWhite,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.hero_resume_action),
                            tint = CinemaBlack,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaSearchBar(
    query: String,
    onQueryChange: (String) -> Unit
) {
    val colors = VideosThemeDefaults.colors
    val focusManager = LocalFocusManager.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .height(44.dp),
        shape = RoundedCornerShape(14.dp),
        color = colors.bannerBackground,
        border = BorderStroke(0.5.dp, colors.outline)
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
                modifier = Modifier.size(18.dp)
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
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PrimaryControlsRow(state: LibraryUiState, callbacks: LibraryCallbacks) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            PillChip(
                label = stringResource(R.string.filter_all),
                selected = state.filterMode == LibraryFilterEngine.FILTER_ALL,
                onClick = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_ALL) }
            )
        }
        item {
            PillChip(
                label = stringResource(R.string.filter_recent),
                selected = state.filterMode == LibraryFilterEngine.FILTER_RECENT,
                onClick = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_RECENT) }
            )
        }
        item {
            PillChip(
                label = stringResource(R.string.filter_favorites),
                selected = state.filterMode == LibraryFilterEngine.FILTER_FAVORITES,
                onClick = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_FAVORITES) }
            )
        }
        item {
            PillChip(
                label = stringResource(R.string.filter_playlists),
                selected = state.filterMode == LibraryFilterEngine.FILTER_PLAYLISTS,
                onClick = { callbacks.onFilterSelected(LibraryFilterEngine.FILTER_PLAYLISTS) }
            )
        }
        if (state.filterMode != LibraryFilterEngine.FILTER_PLAYLISTS
            && state.filterMode != LibraryFilterEngine.FILTER_RECENT
        ) {
            item {
                PillActionChip(
                    label = state.sortLabel,
                    icon = {
                        Icon(
                            Icons.AutoMirrored.Filled.Sort,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    onClick = callbacks::onOpenSort
                )
            }
        }
        item {
            PillActionChip(
                label = stringResource(
                    if (state.gridMode) R.string.list_view else R.string.grid_view
                ),
                icon = {
                    Icon(
                        imageVector = if (state.gridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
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
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            PillChip(
                label = stringResource(R.string.all_folders),
                selected = selectedFolder.isEmpty(),
                onClick = { onFolderSelected("") }
            )
        }
        items(folders) { folder ->
            PillChip(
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
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.playlists, key = { it.id }) { pl ->
                PillChip(
                    label = stringResource(R.string.playlist_item_count, pl.name, pl.videoUris.size),
                    selected = pl.id == state.selectedPlaylistId,
                    onClick = { callbacks.onPlaylistSelected(pl.id) }
                )
            }
            item {
                PillActionChip(
                    label = stringResource(R.string.new_playlist),
                    accent = true,
                    icon = {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(15.dp)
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
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = colors.bannerBackground,
                border = BorderStroke(0.5.dp, colors.outline)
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
                            text = stringResource(R.string.play_playlist),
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
            .padding(horizontal = 18.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = colors.bannerBackground,
        border = BorderStroke(0.5.dp, colors.outline)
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
private fun PillChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = VideosThemeDefaults.colors
    Surface(
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) colors.accent else colors.bannerBackground,
        border = if (selected) null else BorderStroke(0.5.dp, colors.outline)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 15.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PillActionChip(
    label: String,
    accent: Boolean = false,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val colors = VideosThemeDefaults.colors
    Surface(
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = colors.bannerBackground,
        border = BorderStroke(0.5.dp, if (accent) colors.accentText.copy(alpha = 0.5f) else colors.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            icon()
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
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
    callbacks: LibraryCallbacks,
    modifier: Modifier = Modifier
) {
    val colors = VideosThemeDefaults.colors
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { callbacks.onVideoClick(row.item) },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    callbacks.onVideoLongClick(row.item)
                }
            )
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.placeholder,
            border = BorderStroke(
                width = if (row.isSelected) 2.dp else 0.5.dp,
                color = if (row.isSelected) colors.accent else colors.outline
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                VideoThumbnail(
                    item = row.item,
                    thumbnailLoader = thumbnailLoader,
                    modifier = Modifier.fillMaxSize()
                )
                if (selectionMode && row.isSelected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x44000000))
                    )
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = StudioOffWhite,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(22.dp)
                    )
                }
                if (row.isFavorite && !selectionMode) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0x990A0A0C),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
                            .size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = null,
                                tint = StudioOffWhite,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                DurationBadge(
                    text = row.formattedDuration,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(7.dp)
                )
                if (row.effectiveDurationMs > 0L && row.savedPositionMs > 0L) {
                    val progress = (row.savedPositionMs.toFloat() / row.effectiveDurationMs).coerceIn(0.03f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .align(Alignment.BottomCenter)
                            .background(Color(0x4DFFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(2.5.dp)
                                .background(StudioOffWhite)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.item.title ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = row.metadataLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!selectionMode) {
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.video_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoListCard(
    row: VideoRowUi,
    inHiddenZone: Boolean,
    inPlaylist: Boolean,
    selectionMode: Boolean,
    thumbnailLoader: ThumbnailLoader,
    callbacks: LibraryCallbacks,
    modifier: Modifier = Modifier
) {
    val colors = VideosThemeDefaults.colors
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = { callbacks.onVideoClick(row.item) },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    callbacks.onVideoLongClick(row.item)
                }
            ),
        shape = RoundedCornerShape(14.dp),
        color = if (row.isSelected) colors.accentSoft else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (row.isSelected) 1.5.dp else 0.5.dp,
            color = if (row.isSelected) colors.accent else colors.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(132.dp)
                    .height(74.dp)
                    .clip(RoundedCornerShape(10.dp))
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
                        tint = StudioOffWhite,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(20.dp)
                    )
                }
                DurationBadge(
                    text = row.formattedDuration,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                )
                if (row.effectiveDurationMs > 0L && row.savedPositionMs > 0L) {
                    val progress = (row.savedPositionMs.toFloat() / row.effectiveDurationMs).coerceIn(0.03f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .align(Alignment.BottomCenter)
                            .background(Color(0x4DFFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(2.5.dp)
                                .background(StudioOffWhite)
                        )
                    }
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
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = row.metadataLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!selectionMode) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        callbacks.onFavoriteClick(row.item)
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (row.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (row.isFavorite) colors.accentText else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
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
                            modifier = Modifier.size(18.dp)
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
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xB80A0A0C))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = 10.5.sp,
            color = StudioOffWhite
        )
    }
}

@Composable
private fun VideoThumbnail(
    item: VideoItem,
    thumbnailLoader: ThumbnailLoader,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Default.VideoLibrary,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
            modifier = Modifier.size(26.dp)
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
                val uri = item.uri
                if (uri != null) {
                    thumbnailLoader.load(uri, img, ph)
                }
            }
        )
    }
}

@Composable
private fun LoadingSkeletonGrid(gridMode: Boolean, spanCount: Int) {
    val colors = VideosThemeDefaults.colors
    val transition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val shimmerX by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            colors.bannerBackground,
            colors.outline.copy(alpha = 0.55f),
            colors.bannerBackground
        ),
        start = Offset(shimmerX - 240f, 0f),
        end = Offset(shimmerX + 240f, 240f)
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(spanCount),
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(if (gridMode) 20.dp else 10.dp),
        userScrollEnabled = false
    ) {
        items(if (gridMode) 6 else 5) {
            if (gridMode) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(shimmerBrush)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.bannerBackground.copy(alpha = 0.5f))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(132.dp)
                            .height(74.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(shimmerBrush)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(13.dp)
                                .clip(CircleShape)
                                .background(shimmerBrush)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(shimmerBrush)
                        )
                    }
                }
            }
        }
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
        val icon = if (reason == LibraryEmptyReason.EMPTY_HIDDEN) Icons.Default.Lock else Icons.Default.VideoLibrary
        Surface(
            shape = CircleShape,
            color = colors.bannerBackground,
            border = BorderStroke(0.5.dp, colors.outline),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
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
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onAction,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text(
                    text = stringResource(btnRes),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
