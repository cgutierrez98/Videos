package com.carlos.videos.ui.library;

import com.carlos.videos.R;
import com.carlos.videos.data.BookmarkAndStreamStore;
import com.carlos.videos.data.GitHubUpdateChecker;
import com.carlos.videos.data.LibraryFilterEngine;
import com.carlos.videos.data.LibraryPreferences;
import com.carlos.videos.data.PlaylistStore;
import com.carlos.videos.security.PrivateVaultAuth;
import com.carlos.videos.data.StorageTelemetryAnalyzer;
import com.carlos.videos.util.SystemBarInsets;
import com.carlos.videos.media.ThumbnailLoader;
import com.carlos.videos.ui.player.VideoActivity;
import com.carlos.videos.util.VideoDurationFormatter;
import com.carlos.videos.data.VideoItem;
import com.carlos.videos.data.VideoRepository;

import android.Manifest;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";
    private static final String STATE_FILTER_MODE = "filter_mode";
    private static final String STATE_PLAYLIST_ID = "selected_playlist_id";
    private static final String STATE_SEARCH_QUERY = "search_query";
    private static final String STATE_PENDING_DELETE_URIS = "pending_delete_uris";
    private static final String STATE_PENDING_RENAME_URI = "pending_rename_uri";
    private static final String STATE_PENDING_RENAME_NAME = "pending_rename_name";
    private static final int MAX_PLAYLIST_SLICE = 100;

    private static final int FILTER_ALL = 0;
    private static final int FILTER_RECENT = 1;
    private static final int FILTER_FAVORITES = 2;
    private static final int FILTER_PLAYLISTS = 3;
    private static final int FILTER_HIDDEN = 4;
    private static final int FILTER_LARGE = 5;
    private static final int FILTER_DUPLICATES = 6;

    private enum EmptyAction {
        NONE,
        REQUEST_PERMISSION,
        OPEN_SETTINGS,
        RETRY_LOAD,
        CLEAR_SEARCH,
        SHOW_ALL,
        CREATE_PLAYLIST
    }

    private final ExecutorService queryExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable searchRunnable = this::updateVisibleVideos;
    private final Runnable mediaChangeRefreshRunnable = () -> loadVideos(false);
    private final Runnable debouncedDurationUiRunnable = this::updateVisibleVideos;

    private final List<VideoItem> videos = new ArrayList<>();
    private final List<VideoItem> visibleVideos = new ArrayList<>();
    private final Set<String> favorites = new HashSet<>();
    private final Set<String> hiddenUris = new HashSet<>();
    private final Set<String> hiddenFolders = new HashSet<>();
    private final Set<String> selectedUris = new LinkedHashSet<>();

    private LibraryPreferences preferences;
    private PlaylistStore playlistStore;
    private BookmarkAndStreamStore bookmarkAndStreamStore;
    private VideoRepository repository;
    private ThumbnailLoader thumbnailLoader;
    private VideoAdapter adapter;
    private GridLayoutManager layoutManager;

    private RecyclerView videoRecycler;
    private View emptyStateContainer;
    private ImageView statusIcon;
    private TextView statusText;
    private TextView libraryCount;
    private ProgressBar progressBar;
    private Button actionButton;
    private View libraryHeader;
    private View selectionActionBar;
    private TextView selectionCountText;
    private ImageButton selectionHideButton;
    private View heroContinueCard;
    private ImageView heroThumbnail;
    private View heroPlaceholder;
    private TextView heroTitle;
    private ProgressBar heroProgressBar;
    private TextView heroProgressText;
    private ImageButton heroDismissButton;
    private View heroResumeButton;
    private VideoItem currentHeroVideo;

    private TextView allFilter;
    private TextView recentFilter;
    private TextView favoritesFilter;
    private TextView playlistsFilter;
    private TextView sortButton;
    private TextView layoutButton;
    private View searchContainer;
    private EditText searchInput;
    private ImageButton clearSearchButton;
    private HorizontalScrollView folderScroll;
    private LinearLayout folderContainer;
    private View playlistsSection;
    private LinearLayout playlistsChipsContainer;
    private View playlistActionsBar;
    private TextView selectedPlaylistSummary;
    private Button playPlaylistButton;
    private View privateZoneBanner;
    private TextView privateZoneText;
    private View telemetryFilterBanner;
    private TextView telemetryBannerText;
    private View limitedAccessBanner;

    private ActivityResultLauncher<String[]> permissionLauncher;
    private ActivityResultLauncher<IntentSenderRequest> deleteLauncher;
    private ActivityResultLauncher<IntentSenderRequest> renameLauncher;
    private ActivityResultLauncher<String> exportBackupLauncher;
    private ActivityResultLauncher<String[]> importBackupLauncher;

    private final List<Uri> pendingDeleteUris = new ArrayList<>();
    private Uri pendingRenameUri;
    private String pendingRenameFilename;
    private ContentObserver mediaObserver;
    private boolean observerRegistered;
    private OnBackPressedCallback backPressedCallback;

    private int filterMode = FILTER_ALL;
    private String selectedPlaylistId = "";
    private boolean privateUnlocked;
    private boolean launchingInternalFlow;
    private boolean selectionMode;
    private boolean gridMode = true;
    private int sortMode = LibraryPreferences.SORT_NAME;
    private boolean sortAscending = true;
    private String selectedFolder = "";
    private EmptyAction emptyAction = EmptyAction.NONE;
    private Set<String> cachedDuplicateUris = Collections.emptySet();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        preferences = new LibraryPreferences(this);
        LibraryPreferences.applyThemeMode(preferences.getThemeMode());
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        SystemBarInsets.applyEdges(findViewById(R.id.app_bar), true, true, true, false);
        SystemBarInsets.applyEdges(findViewById(R.id.video_recycler), true, false, true, true);
        SystemBarInsets.applyEdges(findViewById(R.id.empty_state_container), true, false, true, true);

        playlistStore = new PlaylistStore(preferences);
        bookmarkAndStreamStore = new BookmarkAndStreamStore(preferences);
        repository = new VideoRepository(this, preferences);
        thumbnailLoader = new ThumbnailLoader(this);
        favorites.addAll(preferences.getFavorites());
        hiddenUris.addAll(preferences.getHiddenUris());
        hiddenFolders.addAll(preferences.getHiddenFolders());
        gridMode = preferences.isGridMode();
        sortMode = preferences.getSortMode();
        sortAscending = preferences.isSortAscending();
        selectedFolder = preferences.getSelectedFolder();

        if (savedInstanceState != null) {
            int savedMode = savedInstanceState.getInt(STATE_FILTER_MODE, FILTER_ALL);
            filterMode = (savedMode == FILTER_HIDDEN
                    || savedMode == FILTER_LARGE
                    || savedMode == FILTER_DUPLICATES)
                    ? FILTER_ALL
                    : savedMode;
            selectedPlaylistId = savedInstanceState.getString(STATE_PLAYLIST_ID, "");
            ArrayList<String> savedDeletes = savedInstanceState.getStringArrayList(STATE_PENDING_DELETE_URIS);
            if (savedDeletes != null) {
                for (String uriStr : savedDeletes) {
                    pendingDeleteUris.add(Uri.parse(uriStr));
                }
            }
            String savedRenameUri = savedInstanceState.getString(STATE_PENDING_RENAME_URI);
            if (savedRenameUri != null && !savedRenameUri.isEmpty()) {
                pendingRenameUri = Uri.parse(savedRenameUri);
            }
            pendingRenameFilename = savedInstanceState.getString(STATE_PENDING_RENAME_NAME);
        }

        bindViews();
        setupRecyclerView();
        setupLaunchers();
        setupBackHandling();
        setupControls(savedInstanceState);
        refreshPermissionUiAndLoad();
    }

    private void bindViews() {
        videoRecycler = findViewById(R.id.video_recycler);
        emptyStateContainer = findViewById(R.id.empty_state_container);
        statusIcon = findViewById(R.id.status_icon);
        statusText = findViewById(R.id.status_text);
        libraryCount = findViewById(R.id.library_count);
        progressBar = findViewById(R.id.progress_bar);
        actionButton = findViewById(R.id.action_button);
        libraryHeader = findViewById(R.id.library_header);
        selectionActionBar = findViewById(R.id.selection_action_bar);
        selectionCountText = findViewById(R.id.selection_count_text);
        selectionHideButton = findViewById(R.id.selection_hide_button);

        heroContinueCard = findViewById(R.id.hero_continue_card);
        heroThumbnail = findViewById(R.id.hero_thumbnail);
        heroPlaceholder = findViewById(R.id.hero_placeholder);
        heroTitle = findViewById(R.id.hero_title);
        heroProgressBar = findViewById(R.id.hero_progress_bar);
        heroProgressText = findViewById(R.id.hero_progress_text);
        heroDismissButton = findViewById(R.id.hero_dismiss_button);
        heroResumeButton = findViewById(R.id.hero_resume_button);

        allFilter = findViewById(R.id.filter_all);
        recentFilter = findViewById(R.id.filter_recent);
        favoritesFilter = findViewById(R.id.filter_favorites);
        playlistsFilter = findViewById(R.id.filter_playlists);
        sortButton = findViewById(R.id.sort_button);
        layoutButton = findViewById(R.id.layout_button);
        searchContainer = findViewById(R.id.search_container);
        searchInput = findViewById(R.id.search_input);
        clearSearchButton = findViewById(R.id.clear_search_button);
        folderScroll = findViewById(R.id.folder_scroll);
        folderContainer = findViewById(R.id.folder_container);
        playlistsSection = findViewById(R.id.playlists_section);
        playlistsChipsContainer = findViewById(R.id.playlists_chips_container);
        playlistActionsBar = findViewById(R.id.playlist_actions_bar);
        selectedPlaylistSummary = findViewById(R.id.selected_playlist_summary);
        playPlaylistButton = findViewById(R.id.play_playlist_button);
        privateZoneBanner = findViewById(R.id.private_zone_banner);
        privateZoneText = findViewById(R.id.private_zone_text);
        telemetryFilterBanner = findViewById(R.id.telemetry_filter_banner);
        telemetryBannerText = findViewById(R.id.telemetry_banner_text);
        limitedAccessBanner = findViewById(R.id.limited_access_banner);
    }

    private void setupRecyclerView() {
        adapter = new VideoAdapter(thumbnailLoader, new VideoAdapter.OnVideoActionListener() {
            @Override
            public void onVideoClick(VideoItem item) {
                if (selectionMode) {
                    toggleItemSelection(item);
                } else {
                    openVideo(item, filterMode == FILTER_PLAYLISTS);
                }
            }

            @Override
            public void onFavoriteClick(VideoItem item) {
                toggleFavorite(item);
            }

            @Override
            public void onMoreClick(VideoItem item, View anchor) {
                showVideoContextMenu(item, anchor);
            }

            @Override
            public void onVideoLongClick(VideoItem item, View anchor) {
                if (!selectionMode) {
                    enterSelectionMode(item);
                } else {
                    toggleItemSelection(item);
                }
            }
        });

        layoutManager = new GridLayoutManager(this, computeSpanCount());
        videoRecycler.setLayoutManager(layoutManager);
        videoRecycler.setAdapter(adapter);
        videoRecycler.addItemDecoration(new GridSpacingDecoration(dpToPx(12)));
        videoRecycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    hideKeyboard();
                }
            }
        });
    }

    private void setupLaunchers() {
        permissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                grants -> {
                    preferences.markPermissionRequested();
                    refreshPermissionUiAndLoad();
                });

        deleteLauncher = registerForActivityResult(
                new ActivityResultContracts.StartIntentSenderForResult(),
                result -> {
                    launchingInternalFlow = false;
                    if (result.getResultCode() == RESULT_OK) {
                        for (Uri uri : pendingDeleteUris) {
                            thumbnailLoader.remove(uri);
                            preferences.clearPlaybackPosition(uri);
                            String key = uri.toString();
                            favorites.remove(key);
                            hiddenUris.remove(key);
                        }
                        preferences.saveFavorites(favorites);
                        preferences.saveHiddenUris(hiddenUris);
                        exitSelectionMode();
                        Snackbar.make(videoRecycler, R.string.video_deleted, Snackbar.LENGTH_SHORT).show();
                        loadVideos(false);
                    }
                    pendingDeleteUris.clear();
                });

        renameLauncher = registerForActivityResult(
                new ActivityResultContracts.StartIntentSenderForResult(),
                result -> {
                    launchingInternalFlow = false;
                    Uri targetUri = pendingRenameUri;
                    String targetName = pendingRenameFilename;
                    pendingRenameUri = null;
                    pendingRenameFilename = null;
                    if (result.getResultCode() == RESULT_OK && targetUri != null && targetName != null) {
                        queryExecutor.execute(() -> {
                            boolean updated = false;
                            try {
                                ContentValues values = new ContentValues();
                                values.put(MediaStore.MediaColumns.DISPLAY_NAME, targetName);
                                updated = getContentResolver().update(targetUri, values, null, null) > 0;
                            } catch (RuntimeException exception) {
                                Log.w(TAG, "Unable to rename video " + targetUri, exception);
                            }
                            boolean success = updated;
                            mainHandler.post(() -> {
                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }
                                Snackbar.make(
                                        videoRecycler,
                                        success ? R.string.video_renamed : R.string.video_rename_failed,
                                        Snackbar.LENGTH_SHORT).show();
                                if (success) {
                                    loadVideos(false);
                                }
                            });
                        });
                    }
                });

        exportBackupLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/json"),
                this::exportBackupToUri);

        importBackupLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                this::importBackupFromUri);

        mediaObserver = new ContentObserver(mainHandler) {
            @Override
            public void onChange(boolean selfChange) {
                if (hasVideoAccess()) {
                    mainHandler.removeCallbacks(mediaChangeRefreshRunnable);
                    mainHandler.postDelayed(mediaChangeRefreshRunnable, 400);
                }
            }
        };
    }

    private void setupBackHandling() {
        backPressedCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (selectionMode) {
                    exitSelectionMode();
                } else if (filterMode == FILTER_HIDDEN) {
                    lockPrivateZone();
                } else if (filterMode == FILTER_LARGE || filterMode == FILTER_DUPLICATES) {
                    setFilterMode(FILTER_ALL);
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backPressedCallback);
    }

    private void updateBackCallbackEnabled() {
        if (backPressedCallback != null) {
            backPressedCallback.setEnabled(selectionMode
                    || filterMode == FILTER_HIDDEN
                    || filterMode == FILTER_LARGE
                    || filterMode == FILTER_DUPLICATES);
        }
    }

    private void setupControls(Bundle savedInstanceState) {
        actionButton.setOnClickListener(view -> onActionButtonClicked());
        allFilter.setOnClickListener(view -> setFilterMode(FILTER_ALL));
        recentFilter.setOnClickListener(view -> setFilterMode(FILTER_RECENT));
        favoritesFilter.setOnClickListener(view -> setFilterMode(FILTER_FAVORITES));
        playlistsFilter.setOnClickListener(view -> setFilterMode(FILTER_PLAYLISTS));
        sortButton.setOnClickListener(view -> showSortDialog());
        layoutButton.setOnClickListener(view -> toggleLayout());
        findViewById(R.id.options_button).setOnClickListener(this::showOptionsMenu);
        findViewById(R.id.manage_access_button).setOnClickListener(view -> requestVideoPermissions());
        findViewById(R.id.lock_private_button).setOnClickListener(view -> lockPrivateZone());
        findViewById(R.id.telemetry_clear_button).setOnClickListener(view -> setFilterMode(FILTER_ALL));

        View.OnClickListener resumeHeroListener = view -> {
            if (currentHeroVideo != null) {
                openVideo(currentHeroVideo, false);
            }
        };
        heroContinueCard.setOnClickListener(resumeHeroListener);
        heroResumeButton.setOnClickListener(resumeHeroListener);
        heroDismissButton.setOnClickListener(view -> {
            if (currentHeroVideo != null) {
                preferences.clearPlaybackPosition(currentHeroVideo.uri);
                currentHeroVideo = null;
                updateVisibleVideos();
            }
        });

        findViewById(R.id.selection_close_button).setOnClickListener(view -> exitSelectionMode());
        findViewById(R.id.selection_all_button).setOnClickListener(view -> selectAllVisible());
        findViewById(R.id.selection_playlist_button).setOnClickListener(view -> batchAddToPlaylist());
        findViewById(R.id.selection_favorite_button).setOnClickListener(view -> batchToggleFavorites());
        findViewById(R.id.selection_share_button).setOnClickListener(view -> batchShare());
        selectionHideButton.setOnClickListener(view -> batchToggleHidden());
        findViewById(R.id.selection_delete_button).setOnClickListener(view -> batchDelete());

        playPlaylistButton.setOnClickListener(view -> {
            if (!visibleVideos.isEmpty()) {
                openVideo(visibleVideos.get(0), true);
            }
        });
        findViewById(R.id.playlist_more_button).setOnClickListener(this::showSelectedPlaylistMenu);

        clearSearchButton.setOnClickListener(view -> {
            searchInput.setText("");
            hideKeyboard();
        });

        searchInput.setOnFocusChangeListener((view, hasFocus) -> searchContainer.setActivated(hasFocus));
        searchInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                mainHandler.removeCallbacks(searchRunnable);
                updateVisibleVideos();
                hideKeyboard();
                return true;
            }
            return false;
        });

        if (savedInstanceState != null) {
            String restoredQuery = savedInstanceState.getString(STATE_SEARCH_QUERY, "");
            searchInput.setText(restoredQuery);
            clearSearchButton.setVisibility(restoredQuery.isEmpty() ? View.GONE : View.VISIBLE);
        }

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                clearSearchButton.setVisibility(
                        text != null && text.length() > 0 ? View.VISIBLE : View.GONE);
                mainHandler.removeCallbacks(searchRunnable);
                mainHandler.postDelayed(searchRunnable, 150);
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });

        updateFilterUi();
        updateLayoutToggleUi();
        updateSortButtonUi();
    }

    private void refreshPermissionUiAndLoad() {
        updateLimitedAccessBanner();
        if (hasVideoAccess()) {
            registerMediaObserverIfNeeded();
            loadVideos(videos.isEmpty());
        } else {
            unregisterMediaObserver();
            videos.clear();
            visibleVideos.clear();
            heroContinueCard.setVisibility(View.GONE);
            adapter.submitList(Collections.emptyList());
            if (isPermissionPermanentlyDenied()) {
                showActionState(
                        R.string.permission_permanently_denied,
                        R.string.open_settings,
                        EmptyAction.OPEN_SETTINGS);
            } else {
                showActionState(
                        R.string.permission_required,
                        R.string.grant_video_access,
                        EmptyAction.REQUEST_PERMISSION);
            }
        }
    }

    private void updateLimitedAccessBanner() {
        boolean isPartial = !hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
                && hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        limitedAccessBanner.setVisibility(isPartial ? View.VISIBLE : View.GONE);
    }

    private boolean hasVideoAccess() {
        return hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
                || hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
    }

    private boolean hasPermission(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isPermissionPermanentlyDenied() {
        return preferences.wasPermissionRequested()
                && !hasVideoAccess()
                && !shouldShowRequestPermissionRationale(Manifest.permission.READ_MEDIA_VIDEO);
    }

    private void requestVideoPermissions() {
        permissionLauncher.launch(new String[]{
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        });
    }

    private void onActionButtonClicked() {
        switch (emptyAction) {
            case REQUEST_PERMISSION:
                requestVideoPermissions();
                break;
            case OPEN_SETTINGS:
                Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                intent.setData(Uri.fromParts("package", getPackageName(), null));
                startActivity(intent);
                break;
            case RETRY_LOAD:
                loadVideos(true);
                break;
            case CLEAR_SEARCH:
                searchInput.setText("");
                hideKeyboard();
                break;
            case SHOW_ALL:
                selectedFolder = "";
                preferences.setSelectedFolder("");
                setFilterMode(FILTER_ALL);
                break;
            case CREATE_PLAYLIST:
                showCreatePlaylistDialog(null);
                break;
            case NONE:
            default:
                break;
        }
    }

    private void loadVideos(boolean showFullScreenSpinner) {
        if (showFullScreenSpinner) {
            showLoadingState();
        }
        queryExecutor.execute(() -> {
            try {
                List<VideoItem> result = repository.queryAllVideos();
                if (hasPermission(Manifest.permission.READ_MEDIA_VIDEO)) {
                    Set<String> validKeys = new HashSet<>(result.size());
                    for (VideoItem item : result) {
                        validKeys.add(item.uri.toString());
                    }
                    preferences.pruneDeletedUris(validKeys);
                    playlistStore.pruneDeletedUris(validKeys);
                    favorites.retainAll(validKeys);
                    hiddenUris.retainAll(validKeys);
                }
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    videos.clear();
                    videos.addAll(result);
                    if (filterMode == FILTER_DUPLICATES) {
                        cachedDuplicateUris = extractUriSet(buildPublicTelemetryReport().duplicateCandidates);
                    }
                    rebuildSecondaryBars();
                    updateVisibleVideos();
                    for (VideoItem item : videos) {
                        if (repository.getEffectiveDuration(item) <= 0L) {
                            repository.resolveDurationIfNeeded(item, (uri, durationMs) -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    scheduleDebouncedDurationUiRefresh();
                                }
                            });
                        }
                    }
                });
            } catch (RuntimeException exception) {
                Log.e(TAG, "Unable to query the device video library", exception);
                mainHandler.post(() -> {
                    if (!isFinishing() && !isDestroyed() && videos.isEmpty()) {
                        showActionState(
                                R.string.video_library_error,
                                R.string.retry,
                                EmptyAction.RETRY_LOAD);
                    }
                });
            }
        });
    }

    private void scheduleDebouncedDurationUiRefresh() {
        mainHandler.removeCallbacks(debouncedDurationUiRunnable);
        mainHandler.postDelayed(debouncedDurationUiRunnable, 250L);
    }

    private void setFilterMode(int mode) {
        if (selectionMode) {
            exitSelectionMode();
        }
        if (mode != FILTER_HIDDEN) {
            privateUnlocked = false;
        }
        if (mode == FILTER_DUPLICATES) {
            cachedDuplicateUris = extractUriSet(buildPublicTelemetryReport().duplicateCandidates);
        }
        filterMode = mode;
        updateFilterUi();
        updateBackCallbackEnabled();
        rebuildSecondaryBars();
        updateVisibleVideos();
    }

    private void lockPrivateZone() {
        privateUnlocked = false;
        setFilterMode(FILTER_ALL);
    }

    private void updateFilterUi() {
        allFilter.setSelected(filterMode == FILTER_ALL);
        recentFilter.setSelected(filterMode == FILTER_RECENT);
        favoritesFilter.setSelected(filterMode == FILTER_FAVORITES);
        playlistsFilter.setSelected(filterMode == FILTER_PLAYLISTS);

        allFilter.setTypeface(null, filterMode == FILTER_ALL ? Typeface.BOLD : Typeface.NORMAL);
        recentFilter.setTypeface(null, filterMode == FILTER_RECENT ? Typeface.BOLD : Typeface.NORMAL);
        favoritesFilter.setTypeface(null, filterMode == FILTER_FAVORITES ? Typeface.BOLD : Typeface.NORMAL);
        playlistsFilter.setTypeface(null, filterMode == FILTER_PLAYLISTS ? Typeface.BOLD : Typeface.NORMAL);

        boolean showSort = filterMode != FILTER_PLAYLISTS && filterMode != FILTER_RECENT;
        sortButton.setVisibility(showSort ? View.VISIBLE : View.GONE);
        privateZoneBanner.setVisibility(filterMode == FILTER_HIDDEN ? View.VISIBLE : View.GONE);
        boolean isTelemetryFilter = filterMode == FILTER_LARGE || filterMode == FILTER_DUPLICATES;
        telemetryFilterBanner.setVisibility(isTelemetryFilter ? View.VISIBLE : View.GONE);
    }

    private void rebuildSecondaryBars() {
        if (filterMode == FILTER_PLAYLISTS) {
            folderScroll.setVisibility(View.GONE);
            playlistsSection.setVisibility(View.VISIBLE);
            rebuildPlaylistUi();
        } else if (filterMode == FILTER_HIDDEN
                || filterMode == FILTER_RECENT
                || filterMode == FILTER_LARGE
                || filterMode == FILTER_DUPLICATES) {
            playlistsSection.setVisibility(View.GONE);
            folderScroll.setVisibility(View.GONE);
        } else {
            playlistsSection.setVisibility(View.GONE);
            rebuildFolderChips();
        }
    }

    private void rebuildFolderChips() {
        Set<String> folders = new LinkedHashSet<>();
        for (VideoItem item : videos) {
            if (!isVideoHidden(item) && !item.bucketName.isEmpty()) {
                folders.add(item.bucketName);
            }
        }
        if (!selectedFolder.isEmpty() && !folders.contains(selectedFolder)) {
            selectedFolder = "";
            preferences.setSelectedFolder("");
        }
        folderContainer.removeAllViews();
        if (folders.size() <= 1) {
            folderScroll.setVisibility(View.GONE);
            return;
        }
        folderScroll.setVisibility(View.VISIBLE);
        addFolderChip(getString(R.string.all_folders), "");
        for (String folder : folders) {
            addFolderChip(folder, folder);
        }
    }

    private void addFolderChip(String label, String folderKey) {
        TextView chip = new TextView(this);
        boolean selected = folderKey.equals(selectedFolder);
        chip.setBackgroundResource(R.drawable.bg_filter);
        chip.setText(label);
        chip.setTextSize(13f);
        chip.setTextColor(ContextCompat.getColorStateList(this, R.color.filter_text));
        chip.setSelected(selected);
        chip.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        chip.setGravity(Gravity.CENTER);
        int hPad = dpToPx(14);
        chip.setPadding(hPad, 0, hPad, 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dpToPx(38));
        if (folderContainer.getChildCount() > 0) {
            params.setMarginStart(dpToPx(8));
        }
        chip.setLayoutParams(params);
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setOnClickListener(view -> {
            selectedFolder = folderKey;
            preferences.setSelectedFolder(folderKey);
            rebuildFolderChips();
            updateVisibleVideos();
        });
        folderContainer.addView(chip);
    }

    private void rebuildPlaylistUi() {
        List<PlaylistStore.VideoPlaylist> playlists = playlistStore.getPlaylists();
        playlistsChipsContainer.removeAllViews();

        PlaylistStore.VideoPlaylist selectedPlaylist = playlistStore.getPlaylist(selectedPlaylistId);
        if (selectedPlaylist == null && !playlists.isEmpty()) {
            selectedPlaylist = playlists.get(0);
            selectedPlaylistId = selectedPlaylist.id;
        } else if (selectedPlaylist == null) {
            selectedPlaylistId = "";
        }

        for (PlaylistStore.VideoPlaylist playlist : playlists) {
            boolean selected = playlist.id.equals(selectedPlaylistId);
            TextView chip = new TextView(this);
            chip.setBackgroundResource(R.drawable.bg_filter);
            chip.setText(getString(R.string.playlist_item_count, playlist.name, playlist.videoUris.size()));
            chip.setTextSize(13f);
            chip.setTextColor(ContextCompat.getColorStateList(this, R.color.filter_text));
            chip.setSelected(selected);
            chip.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            chip.setGravity(Gravity.CENTER);
            int hPad = dpToPx(14);
            chip.setPadding(hPad, 0, hPad, 0);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dpToPx(38));
            if (playlistsChipsContainer.getChildCount() > 0) {
                params.setMarginStart(dpToPx(8));
            }
            chip.setLayoutParams(params);
            chip.setClickable(true);
            chip.setFocusable(true);
            chip.setOnClickListener(view -> {
                selectedPlaylistId = playlist.id;
                rebuildPlaylistUi();
                updateVisibleVideos();
            });
            playlistsChipsContainer.addView(chip);
        }

        TextView newChip = new TextView(this);
        newChip.setBackgroundResource(R.drawable.bg_filter);
        newChip.setText(R.string.new_playlist);
        newChip.setAllCaps(true);
        newChip.setLetterSpacing(0.05f);
        newChip.setTextSize(12f);
        newChip.setTextColor(ContextCompat.getColor(this, R.color.library_accent_text));
        newChip.setTypeface(null, Typeface.BOLD);
        newChip.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_add, 0, 0, 0);
        newChip.setCompoundDrawablePadding(dpToPx(4));
        newChip.setGravity(Gravity.CENTER);
        int hPad = dpToPx(12);
        newChip.setPadding(hPad, 0, hPad, 0);
        LinearLayout.LayoutParams newParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dpToPx(38));
        if (playlistsChipsContainer.getChildCount() > 0) {
            newParams.setMarginStart(dpToPx(8));
        }
        newChip.setLayoutParams(newParams);
        newChip.setClickable(true);
        newChip.setFocusable(true);
        newChip.setOnClickListener(view -> showCreatePlaylistDialog(null));
        playlistsChipsContainer.addView(newChip);

        if (selectedPlaylist != null) {
            playlistActionsBar.setVisibility(View.VISIBLE);
            selectedPlaylistSummary.setText(getString(
                    R.string.playlist_item_count,
                    selectedPlaylist.name,
                    selectedPlaylist.videoUris.size()));
            boolean hasItems = !selectedPlaylist.videoUris.isEmpty();
            playPlaylistButton.setEnabled(hasItems);
            playPlaylistButton.setAlpha(hasItems ? 1f : 0.4f);
        } else {
            playlistActionsBar.setVisibility(View.GONE);
        }
    }

    private void showSelectedPlaylistMenu(View anchor) {
        PlaylistStore.VideoPlaylist playlist = playlistStore.getPlaylist(selectedPlaylistId);
        if (playlist == null) {
            return;
        }
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, R.string.rename_playlist);
        menu.getMenu().add(0, 2, 1, R.string.delete_playlist);
        menu.getMenu().add(0, 3, 2, R.string.new_playlist);
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    showRenamePlaylistDialog(playlist);
                    return true;
                case 2:
                    showDeletePlaylistConfirmation(playlist);
                    return true;
                case 3:
                    showCreatePlaylistDialog(null);
                    return true;
                default:
                    return false;
            }
        });
        menu.show();
    }

    private void showCreatePlaylistDialog(Collection<String> urisToAdd) {
        LibraryDialogs.showSingleInputDialog(
                this,
                R.string.create_playlist,
                R.string.playlist_name_hint,
                "",
                name -> {
                    PlaylistStore.VideoPlaylist created = playlistStore.createPlaylist(name);
                    if (created == null) {
                        return;
                    }
                    selectedPlaylistId = created.id;
                    if (urisToAdd != null && !urisToAdd.isEmpty()) {
                        int addedCount = 0;
                        for (String uri : urisToAdd) {
                            if (playlistStore.addVideo(created.id, uri)) {
                                addedCount++;
                            }
                        }
                        Snackbar.make(
                                videoRecycler,
                                addedCount <= 1
                                        ? getString(R.string.added_to_playlist, created.name)
                                        : getString(R.string.batch_added_to_playlist, addedCount, created.name),
                                Snackbar.LENGTH_SHORT).show();
                    } else {
                        Snackbar.make(videoRecycler, R.string.playlist_created, Snackbar.LENGTH_SHORT).show();
                    }
                    if (filterMode == FILTER_PLAYLISTS) {
                        rebuildPlaylistUi();
                        updateVisibleVideos();
                    }
                });
    }

    private void showRenamePlaylistDialog(PlaylistStore.VideoPlaylist playlist) {
        LibraryDialogs.showSingleInputDialog(
                this,
                R.string.rename_playlist,
                R.string.playlist_name_hint,
                playlist.name,
                newName -> {
                    if (playlistStore.renamePlaylist(playlist.id, newName)) {
                        Snackbar.make(videoRecycler, R.string.playlist_renamed, Snackbar.LENGTH_SHORT).show();
                        rebuildPlaylistUi();
                    }
                });
    }

    private void showDeletePlaylistConfirmation(PlaylistStore.VideoPlaylist playlist) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_playlist)
                .setMessage(getString(R.string.delete_playlist_confirm, playlist.name))
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    if (playlistStore.deletePlaylist(playlist.id)) {
                        selectedPlaylistId = "";
                        Snackbar.make(videoRecycler, R.string.playlist_deleted, Snackbar.LENGTH_SHORT).show();
                        rebuildPlaylistUi();
                        updateVisibleVideos();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showAddToPlaylistDialog(VideoItem item) {
        List<PlaylistStore.VideoPlaylist> playlists = playlistStore.getPlaylists();
        String uriKey = item.uri.toString();
        if (playlists.isEmpty()) {
            showCreatePlaylistDialog(Collections.singletonList(uriKey));
            return;
        }
        Set<String> containing = playlistStore.getPlaylistIdsContaining(uriKey);
        String[] labels = new String[playlists.size()];
        boolean[] checked = new boolean[playlists.size()];
        for (int i = 0; i < playlists.size(); i++) {
            PlaylistStore.VideoPlaylist playlist = playlists.get(i);
            labels[i] = getString(R.string.playlist_item_count, playlist.name, playlist.videoUris.size());
            checked[i] = containing.contains(playlist.id);
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.add_to_playlist)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                    PlaylistStore.VideoPlaylist target = playlists.get(which);
                    if (isChecked) {
                        playlistStore.addVideo(target.id, uriKey);
                    } else {
                        playlistStore.removeVideo(target.id, uriKey);
                    }
                    if (filterMode == FILTER_PLAYLISTS) {
                        rebuildPlaylistUi();
                        updateVisibleVideos();
                    }
                })
                .setNeutralButton(R.string.new_playlist,
                        (dialog, which) -> showCreatePlaylistDialog(Collections.singletonList(uriKey)))
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private void enterSelectionMode(VideoItem initialItem) {
        selectionMode = true;
        selectedUris.clear();
        selectedUris.add(initialItem.uri.toString());
        updateBackCallbackEnabled();
        updateSelectionUi();
        updateVisibleVideos();
    }

    private void toggleItemSelection(VideoItem item) {
        String key = item.uri.toString();
        if (!selectedUris.remove(key)) {
            selectedUris.add(key);
        }
        if (selectedUris.isEmpty()) {
            exitSelectionMode();
        } else {
            updateSelectionUi();
            updateVisibleVideos();
        }
    }

    private void exitSelectionMode() {
        if (!selectionMode) {
            return;
        }
        selectionMode = false;
        selectedUris.clear();
        updateBackCallbackEnabled();
        updateSelectionUi();
        updateVisibleVideos();
    }

    private void selectAllVisible() {
        if (!selectionMode) {
            selectionMode = true;
        }
        if (selectedUris.size() == visibleVideos.size()) {
            selectedUris.clear();
            exitSelectionMode();
            return;
        }
        selectedUris.clear();
        for (VideoItem item : visibleVideos) {
            selectedUris.add(item.uri.toString());
        }
        updateSelectionUi();
        updateVisibleVideos();
    }

    private void updateSelectionUi() {
        if (selectionMode) {
            libraryHeader.setVisibility(View.GONE);
            heroContinueCard.setVisibility(View.GONE);
            selectionActionBar.setVisibility(View.VISIBLE);
            selectionCountText.setText(getString(R.string.selection_count, selectedUris.size()));
            boolean inHidden = filterMode == FILTER_HIDDEN;
            selectionHideButton.setImageResource(
                    inHidden ? R.drawable.ic_visibility : R.drawable.ic_visibility_off);
            selectionHideButton.setContentDescription(getString(
                    inHidden ? R.string.batch_unhide : R.string.batch_hide));
        } else {
            selectionActionBar.setVisibility(View.GONE);
            libraryHeader.setVisibility(View.VISIBLE);
        }
    }

    private void batchAddToPlaylist() {
        if (selectedUris.isEmpty()) {
            return;
        }
        List<String> snapshot = new ArrayList<>(selectedUris);
        List<PlaylistStore.VideoPlaylist> playlists = playlistStore.getPlaylists();
        if (playlists.isEmpty()) {
            showCreatePlaylistDialog(snapshot);
            exitSelectionMode();
            return;
        }
        String[] labels = new String[playlists.size()];
        for (int i = 0; i < playlists.size(); i++) {
            PlaylistStore.VideoPlaylist pl = playlists.get(i);
            labels[i] = getString(R.string.playlist_item_count, pl.name, pl.videoUris.size());
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.add_to_playlist)
                .setItems(labels, (dialog, which) -> {
                    PlaylistStore.VideoPlaylist target = playlists.get(which);
                    int added = 0;
                    for (String uri : snapshot) {
                        if (playlistStore.addVideo(target.id, uri)) {
                            added++;
                        }
                    }
                    Snackbar.make(videoRecycler,
                            getString(R.string.batch_added_to_playlist, added, target.name),
                            Snackbar.LENGTH_SHORT).show();
                    exitSelectionMode();
                })
                .setNeutralButton(R.string.new_playlist, (dialog, which) -> {
                    showCreatePlaylistDialog(snapshot);
                    exitSelectionMode();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void batchToggleFavorites() {
        if (selectedUris.isEmpty()) {
            return;
        }
        boolean allAlreadyFav = true;
        for (String uri : selectedUris) {
            if (!favorites.contains(uri)) {
                allAlreadyFav = false;
                break;
            }
        }
        if (allAlreadyFav) {
            favorites.removeAll(selectedUris);
        } else {
            favorites.addAll(selectedUris);
        }
        preferences.saveFavorites(favorites);
        Snackbar.make(videoRecycler, R.string.batch_favorite_done, Snackbar.LENGTH_SHORT).show();
        exitSelectionMode();
    }

    private void batchShare() {
        if (selectedUris.isEmpty()) {
            return;
        }
        ArrayList<Uri> uris = new ArrayList<>(selectedUris.size());
        ClipData clipData = null;
        for (String uriStr : selectedUris) {
            Uri uri = Uri.parse(uriStr);
            uris.add(uri);
            if (clipData == null) {
                clipData = ClipData.newUri(getContentResolver(), getString(R.string.video), uri);
            } else {
                clipData.addItem(new ClipData.Item(uri));
            }
        }
        Intent shareIntent = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        shareIntent.setType("video/*");
        if (uris.size() == 1) {
            shareIntent.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        } else {
            shareIntent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        if (clipData != null) {
            shareIntent.setClipData(clipData);
        }
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        launchingInternalFlow = true;
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_video)));
    }

    private void batchToggleHidden() {
        if (selectedUris.isEmpty()) {
            return;
        }
        if (filterMode == FILTER_HIDDEN) {
            for (String uri : selectedUris) {
                hiddenUris.remove(uri);
                preferences.unhideUri(uri);
            }
            for (VideoItem item : visibleVideos) {
                if (selectedUris.contains(item.uri.toString()) && hiddenFolders.remove(item.bucketName)) {
                    preferences.unhideFolder(item.bucketName);
                }
            }
            Snackbar.make(videoRecycler, R.string.batch_unhidden_done, Snackbar.LENGTH_SHORT).show();
        } else {
            for (String uri : selectedUris) {
                hiddenUris.add(uri);
                preferences.hideUri(uri);
            }
            Snackbar.make(videoRecycler, R.string.batch_hidden_done, Snackbar.LENGTH_SHORT).show();
        }
        exitSelectionMode();
        rebuildSecondaryBars();
    }

    private void batchDelete() {
        if (selectedUris.isEmpty()) {
            return;
        }
        List<Uri> targets = new ArrayList<>(selectedUris.size());
        for (String uri : selectedUris) {
            targets.add(Uri.parse(uri));
        }
        requestDeleteVideos(targets);
    }

    private void toggleLayout() {
        gridMode = !gridMode;
        preferences.setGridMode(gridMode);
        layoutManager.setSpanCount(computeSpanCount());
        updateLayoutToggleUi();
        updateVisibleVideos();
    }

    private void updateLayoutToggleUi() {
        layoutButton.setText(gridMode ? R.string.list_view : R.string.grid_view);
        layoutButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
                gridMode ? R.drawable.ic_view_toggle : R.drawable.ic_view_grid,
                0,
                0,
                0);
    }

    private int computeSpanCount() {
        if (!gridMode) {
            return 1;
        }
        int widthDp = getResources().getConfiguration().screenWidthDp;
        return Math.max(2, widthDp / 180);
    }

    private void showOptionsMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 8, 0, R.string.open_network_stream);
        menu.getMenu().add(0, 1, 1, R.string.sort_title);
        menu.getMenu().add(0, 2, 2, R.string.new_playlist);
        if (filterMode != FILTER_HIDDEN) {
            menu.getMenu().add(0, 9, 3, R.string.storage_telemetry_menu);
        }
        if (filterMode != FILTER_HIDDEN && filterMode != FILTER_PLAYLISTS && !selectedFolder.isEmpty()) {
            menu.getMenu().add(0, 6, 4, R.string.hide_folder);
        }
        if (filterMode == FILTER_HIDDEN && !hiddenFolders.isEmpty()) {
            menu.getMenu().add(0, 7, 4, R.string.unhide_folder);
        }
        if (filterMode != FILTER_HIDDEN) {
            menu.getMenu().add(0, 4, 5, R.string.hidden_videos_menu);
        }
        menu.getMenu().add(0, 5, 6, R.string.settings_title);
        menu.getMenu().add(0, 3, 7, R.string.refresh_library);
        menu.setOnMenuItemClickListener(this::handleOptionsItem);
        menu.show();
    }

    private boolean handleOptionsItem(MenuItem item) {
        switch (item.getItemId()) {
            case 1:
                showSortDialog();
                return true;
            case 2:
                showCreatePlaylistDialog(null);
                return true;
            case 3:
                loadVideos(videos.isEmpty());
                return true;
            case 4:
                PrivateVaultAuth.authenticate(this, preferences, () -> {
                    privateUnlocked = true;
                    setFilterMode(FILTER_HIDDEN);
                });
                return true;
            case 5:
                LibraryDialogs.showSettingsDialog(
                        this,
                        preferences,
                        getCurrentVersionName(),
                        () -> exportBackupLauncher.launch("videos_backup.json"),
                        () -> importBackupLauncher.launch(new String[]{"application/json", "*/*"}),
                        this::checkForGitHubUpdates);
                return true;
            case 6:
                if (!selectedFolder.isEmpty()) {
                    hiddenFolders.add(selectedFolder);
                    preferences.hideFolder(selectedFolder);
                    selectedFolder = "";
                    preferences.setSelectedFolder("");
                    rebuildSecondaryBars();
                    updateVisibleVideos();
                    Snackbar.make(videoRecycler, R.string.batch_hidden_done, Snackbar.LENGTH_SHORT).show();
                }
                return true;
            case 7:
                showUnhideFolderDialog();
                return true;
            case 8:
                LibraryDialogs.showNetworkStreamDialog(
                        this,
                        bookmarkAndStreamStore,
                        this::openNetworkStream);
                return true;
            case 9:
                showStorageTelemetry();
                return true;
            default:
                return false;
        }
    }

    private String getCurrentVersionName() {
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName != null ? info.versionName : "1.0";
        } catch (PackageManager.NameNotFoundException ignored) {
            return "1.0";
        }
    }

    private void checkForGitHubUpdates() {
        String currentVersion = getCurrentVersionName();
        Snackbar.make(videoRecycler, R.string.checking_updates, Snackbar.LENGTH_SHORT).show();
        queryExecutor.execute(() -> {
            GitHubUpdateChecker.CheckResult result = GitHubUpdateChecker.checkLatestRelease(currentVersion);
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (result.notConfigured) {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.updates_section_title)
                            .setMessage(R.string.update_repo_not_configured)
                            .setPositiveButton(R.string.close, null)
                            .show();
                    return;
                }
                if (!result.success) {
                    Snackbar.make(videoRecycler, R.string.update_check_failed, Snackbar.LENGTH_LONG).show();
                    return;
                }
                if (!result.updateAvailable) {
                    Snackbar.make(
                            videoRecycler,
                            getString(R.string.up_to_date_message, currentVersion),
                            Snackbar.LENGTH_LONG).show();
                    return;
                }
                GitHubUpdateChecker.ReleaseInfo info = result.releaseInfo;
                String notes = info.releaseNotes.isEmpty()
                        ? getString(R.string.update_no_notes)
                        : info.releaseNotes;
                MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                        .setTitle(getString(R.string.update_available_title, info.tagName))
                        .setMessage(notes)
                        .setNegativeButton(R.string.close, null);

                String downloadUrl = info.getBestDownloadUrl();
                if (!downloadUrl.isEmpty()) {
                    builder.setPositiveButton(R.string.download_update_apk, (d, w) -> openExternalUrl(downloadUrl));
                }
                if (!info.htmlUrl.isEmpty() && !info.htmlUrl.equals(downloadUrl)) {
                    builder.setNeutralButton(R.string.view_release_github, (d, w) -> openExternalUrl(info.htmlUrl));
                }
                builder.show();
            });
        });
    }

    private void openExternalUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to open URL: " + url, exception);
            Snackbar.make(videoRecycler, R.string.update_check_failed, Snackbar.LENGTH_SHORT).show();
        }
    }

    private StorageTelemetryAnalyzer.TelemetryReport buildPublicTelemetryReport() {
        List<VideoItem> publicVideos = new ArrayList<>(videos.size());
        for (VideoItem item : videos) {
            if (!isVideoHidden(item)) {
                publicVideos.add(item);
            }
        }
        return StorageTelemetryAnalyzer.analyze(
                publicVideos,
                getString(R.string.unknown_value),
                repository::getEffectiveDuration);
    }

    private static Set<String> extractUriSet(List<VideoItem> items) {
        Set<String> set = new HashSet<>(items.size());
        for (VideoItem item : items) {
            if (item.uri != null) {
                set.add(item.uri.toString());
            }
        }
        return set;
    }

    private void showStorageTelemetry() {
        StorageTelemetryAnalyzer.TelemetryReport report = buildPublicTelemetryReport();
        LibraryDialogs.showStorageTelemetryDialog(
                this,
                report,
                () -> {
                    selectedFolder = "";
                    preferences.setSelectedFolder("");
                    setFilterMode(FILTER_LARGE);
                },
                () -> {
                    selectedFolder = "";
                    preferences.setSelectedFolder("");
                    cachedDuplicateUris = extractUriSet(report.duplicateCandidates);
                    setFilterMode(FILTER_DUPLICATES);
                });
    }

    private void exportBackupToUri(Uri targetUri) {
        if (targetUri == null) {
            return;
        }
        BookmarkAndStreamStore.BackupData snapshot = bookmarkAndStreamStore.captureBackup();
        queryExecutor.execute(() -> {
            boolean ok = false;
            try {
                String json = BookmarkAndStreamStore.serializeBackupJson(snapshot);
                try (OutputStream out = getContentResolver().openOutputStream(targetUri, "wt")) {
                    if (out != null) {
                        out.write(json.getBytes(StandardCharsets.UTF_8));
                        out.flush();
                        ok = true;
                    }
                }
            } catch (IOException | RuntimeException exception) {
                Log.w(TAG, "Unable to export backup JSON", exception);
            }
            boolean success = ok;
            mainHandler.post(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Snackbar.make(
                            videoRecycler,
                            success ? R.string.backup_exported : R.string.backup_error,
                            Snackbar.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void importBackupFromUri(Uri sourceUri) {
        if (sourceUri == null) {
            return;
        }
        queryExecutor.execute(() -> {
            BookmarkAndStreamStore.BackupData parsed = null;
            try (InputStream in = getContentResolver().openInputStream(sourceUri)) {
                if (in != null) {
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    byte[] chunk = new byte[4096];
                    int read;
                    while ((read = in.read(chunk)) != -1 && buffer.size() < 4 * 1024 * 1024) {
                        buffer.write(chunk, 0, read);
                    }
                    String json = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
                    parsed = BookmarkAndStreamStore.deserializeBackupJson(json);
                }
            } catch (IOException | RuntimeException exception) {
                Log.w(TAG, "Unable to import backup JSON", exception);
            }
            BookmarkAndStreamStore.BackupData finalData = parsed;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (finalData == null) {
                    Snackbar.make(videoRecycler, R.string.backup_error, Snackbar.LENGTH_SHORT).show();
                    return;
                }
                bookmarkAndStreamStore.applyBackup(finalData);
                playlistStore.reload();
                favorites.clear();
                favorites.addAll(preferences.getFavorites());
                LibraryPreferences.applyThemeMode(preferences.getThemeMode());
                rebuildSecondaryBars();
                updateVisibleVideos();
                Snackbar.make(videoRecycler, R.string.backup_imported, Snackbar.LENGTH_SHORT).show();
            });
        });
    }

    private void showUnhideFolderDialog() {
        if (hiddenFolders.isEmpty()) {
            return;
        }
        String[] folders = hiddenFolders.toArray(new String[0]);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.unhide_folder)
                .setItems(folders, (dialog, which) -> {
                    String folder = folders[which];
                    hiddenFolders.remove(folder);
                    preferences.unhideFolder(folder);
                    updateVisibleVideos();
                    Snackbar.make(videoRecycler, R.string.batch_unhidden_done, Snackbar.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showSortDialog() {
        String[] labels = {
                getString(R.string.sort_name),
                getString(R.string.sort_newest),
                getString(R.string.sort_duration),
                getString(R.string.sort_size)
        };
        int checkedIndex = Math.max(0, Math.min(3, sortMode - 1));
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.sort_title)
                .setSingleChoiceItems(labels, checkedIndex, (dialog, which) -> {
                    int chosenMode = which + 1;
                    if (sortMode == chosenMode) {
                        sortAscending = !sortAscending;
                    } else {
                        sortMode = chosenMode;
                        sortAscending = chosenMode == LibraryPreferences.SORT_NAME;
                    }
                    preferences.setSortMode(sortMode);
                    preferences.setSortAscending(sortAscending);
                    updateSortButtonUi();
                    updateVisibleVideos();
                    dialog.dismiss();
                })
                .setNeutralButton(
                        sortAscending ? R.string.sort_order_desc : R.string.sort_order_asc,
                        (dialog, which) -> {
                            sortAscending = !sortAscending;
                            preferences.setSortAscending(sortAscending);
                            updateSortButtonUi();
                            updateVisibleVideos();
                        })
                .show();
    }

    private void updateSortButtonUi() {
        int nameRes;
        switch (sortMode) {
            case LibraryPreferences.SORT_NEWEST:
                nameRes = R.string.sort_newest;
                break;
            case LibraryPreferences.SORT_DURATION:
                nameRes = R.string.sort_duration;
                break;
            case LibraryPreferences.SORT_SIZE:
                nameRes = R.string.sort_size;
                break;
            case LibraryPreferences.SORT_NAME:
            default:
                nameRes = R.string.sort_name;
                break;
        }
        sortButton.setText(getString(
                R.string.sort_label_format,
                getString(nameRes),
                sortAscending ? "↑" : "↓"));
    }

    private boolean isVideoHidden(VideoItem item) {
        return hiddenUris.contains(item.uri.toString())
                || (!item.bucketName.isEmpty() && hiddenFolders.contains(item.bucketName));
    }

    private static boolean matchesSearchQuery(VideoItem item, String query) {
        if (query == null || query.isEmpty()) {
            return true;
        }
        Locale locale = Locale.getDefault();
        return item.title.toLowerCase(locale).contains(query)
                || (!item.bucketName.isEmpty() && item.bucketName.toLowerCase(locale).contains(query))
                || (!item.getExtensionLabel().isEmpty()
                && item.getExtensionLabel().toLowerCase(locale).contains(query));
    }

    private void updateHeroContinueCard(String query) {
        if (selectionMode
                || filterMode != FILTER_ALL
                || !selectedFolder.isEmpty()
                || !query.isEmpty()) {
            currentHeroVideo = null;
            heroContinueCard.setVisibility(View.GONE);
            return;
        }

        VideoItem best = null;
        long bestLastPlayed = -1L;
        long bestSavedPos = 0L;

        for (VideoItem item : videos) {
            if (isVideoHidden(item)) {
                continue;
            }
            long savedPos = preferences.getPlaybackPosition(item.uri);
            if (savedPos <= 0L) {
                continue;
            }
            long lastPlayed = preferences.getLastPlayed(item.uri);
            if (best == null
                    || lastPlayed > bestLastPlayed
                    || (lastPlayed == bestLastPlayed && savedPos > bestSavedPos)) {
                best = item;
                bestLastPlayed = lastPlayed;
                bestSavedPos = savedPos;
            }
        }

        if (best == null) {
            currentHeroVideo = null;
            heroContinueCard.setVisibility(View.GONE);
            return;
        }

        currentHeroVideo = best;
        long durationMs = repository.getEffectiveDuration(best);
        heroTitle.setText(best.title);
        String posLabel = VideoDurationFormatter.format(bestSavedPos);
        String durLabel = durationMs > 0L
                ? VideoDurationFormatter.format(durationMs)
                : getString(R.string.unknown_value);
        heroProgressText.setText(getString(R.string.hero_progress_format, posLabel, durLabel));
        int progress = durationMs > 0L
                ? (int) Math.min(1000L, Math.max(20L, bestSavedPos * 1000L / durationMs))
                : 0;
        heroProgressBar.setProgress(progress);
        thumbnailLoader.load(best.uri, heroThumbnail, heroPlaceholder);
        heroContinueCard.setVisibility(View.VISIBLE);
    }

    private void updateVisibleVideos() {
        if (!hasVideoAccess()) {
            return;
        }
        if (filterMode == FILTER_HIDDEN && !privateUnlocked) {
            filterMode = FILTER_ALL;
            updateFilterUi();
        }
        String query = searchInput == null
                ? ""
                : searchInput.getText().toString().trim().toLowerCase(Locale.getDefault());
        visibleVideos.clear();
        PlaylistStore.VideoPlaylist activePlaylist = filterMode == FILTER_PLAYLISTS
                ? playlistStore.getPlaylist(selectedPlaylistId)
                : null;
        LibraryFilterEngine.FilterState filterState = new LibraryFilterEngine.FilterState(
                filterMode,
                selectedFolder,
                query,
                activePlaylist != null ? activePlaylist.videoUris : Collections.emptyList(),
                cachedDuplicateUris,
                sortMode,
                sortAscending);
        visibleVideos.addAll(LibraryFilterEngine.filterAndSort(
                videos,
                filterState,
                new LibraryFilterEngine.MetadataProvider() {
                    @Override
                    public String keyOf(VideoItem item) {
                        return item.uri.toString();
                    }

                    @Override
                    public boolean isHidden(VideoItem item) {
                        return isVideoHidden(item);
                    }

                    @Override
                    public boolean isFavorite(VideoItem item) {
                        return favorites.contains(item.uri.toString());
                    }

                    @Override
                    public long getLastPlayed(VideoItem item) {
                        return preferences.getLastPlayed(item.uri);
                    }

                    @Override
                    public long getPlaybackPosition(VideoItem item) {
                        return preferences.getPlaybackPosition(item.uri);
                    }

                    @Override
                    public long getEffectiveDuration(VideoItem item) {
                        return repository.getEffectiveDuration(item);
                    }
                }));

        if (filterMode == FILTER_HIDDEN) {
            privateZoneText.setText(getString(R.string.private_zone_banner, visibleVideos.size()));
        } else if (filterMode == FILTER_LARGE) {
            telemetryBannerText.setText(
                    getString(R.string.telemetry_banner_large, visibleVideos.size()));
        } else if (filterMode == FILTER_DUPLICATES) {
            telemetryBannerText.setText(
                    getString(R.string.telemetry_banner_duplicates, visibleVideos.size()));
        }

        updateHeroContinueCard(query);

        List<VideoAdapter.RowItem> rows = new ArrayList<>(visibleVideos.size());
        for (VideoItem item : visibleVideos) {
            String key = item.uri.toString();
            rows.add(new VideoAdapter.RowItem(
                    item,
                    repository.getEffectiveDuration(item),
                    preferences.getPlaybackPosition(item.uri),
                    favorites.contains(key),
                    gridMode,
                    selectionMode,
                    selectionMode && selectedUris.contains(key)));
        }
        adapter.submitList(rows);
        updateLibraryCountLabel(query);

        progressBar.setVisibility(View.GONE);
        if (filterMode == FILTER_PLAYLISTS && playlistStore.getPlaylists().isEmpty()) {
            showEmptyState(
                    R.string.empty_playlists,
                    R.string.create_playlist,
                    EmptyAction.CREATE_PLAYLIST);
        } else if (videos.isEmpty()) {
            showEmptyState(R.string.empty_video_library, 0, EmptyAction.NONE);
        } else if (visibleVideos.isEmpty()) {
            if (!query.isEmpty()) {
                showEmptyState(
                        R.string.no_matching_videos,
                        R.string.clear_search_action,
                        EmptyAction.CLEAR_SEARCH);
            } else if (filterMode == FILTER_HIDDEN) {
                showEmptyState(
                        R.string.empty_hidden,
                        R.string.show_all_videos,
                        EmptyAction.SHOW_ALL);
            } else if (filterMode == FILTER_LARGE || filterMode == FILTER_DUPLICATES) {
                showEmptyState(
                        R.string.empty_telemetry_filter,
                        R.string.show_all_videos,
                        EmptyAction.SHOW_ALL);
            } else if (filterMode == FILTER_RECENT) {
                showEmptyState(
                        R.string.empty_recent,
                        R.string.show_all_videos,
                        EmptyAction.SHOW_ALL);
            } else if (filterMode == FILTER_PLAYLISTS) {
                showEmptyState(
                        R.string.empty_playlist_items,
                        R.string.show_all_videos,
                        EmptyAction.SHOW_ALL);
            } else if (filterMode == FILTER_FAVORITES) {
                showEmptyState(
                        R.string.empty_favorites,
                        R.string.show_all_videos,
                        EmptyAction.SHOW_ALL);
            } else {
                showEmptyState(
                        R.string.empty_folder_videos,
                        R.string.show_all_videos,
                        EmptyAction.SHOW_ALL);
            }
        } else {
            emptyStateContainer.setVisibility(View.GONE);
            videoRecycler.setVisibility(View.VISIBLE);
        }
    }

    private void updateLibraryCountLabel(String query) {
        int publicCount = 0;
        for (VideoItem item : videos) {
            if (!isVideoHidden(item)) {
                publicCount++;
            }
        }
        boolean isFiltered = filterMode != FILTER_ALL || !selectedFolder.isEmpty() || !query.isEmpty();
        if (filterMode == FILTER_HIDDEN) {
            libraryCount.setText(getResources().getQuantityString(
                    R.plurals.video_count, visibleVideos.size(), visibleVideos.size()));
        } else if (isFiltered && publicCount > 0) {
            libraryCount.setText(getString(
                    R.string.video_count_filtered, visibleVideos.size(), publicCount));
        } else {
            libraryCount.setText(getResources().getQuantityString(
                    R.plurals.video_count, publicCount, publicCount));
        }
    }

    private Comparator<VideoItem> comparatorForCurrentSort() {
        Comparator<VideoItem> base;
        switch (sortMode) {
            case LibraryPreferences.SORT_NEWEST:
                base = (first, second) -> Long.compare(first.dateAddedSeconds, second.dateAddedSeconds);
                break;
            case LibraryPreferences.SORT_DURATION:
                base = (first, second) -> Long.compare(
                        repository.getEffectiveDuration(first),
                        repository.getEffectiveDuration(second));
                break;
            case LibraryPreferences.SORT_SIZE:
                base = (first, second) -> Long.compare(first.sizeBytes, second.sizeBytes);
                break;
            case LibraryPreferences.SORT_NAME:
            default:
                base = (first, second) -> first.title.compareToIgnoreCase(second.title);
                break;
        }
        return sortAscending ? base : Collections.reverseOrder(base);
    }

    private void showLoadingState() {
        emptyAction = EmptyAction.NONE;
        emptyStateContainer.setVisibility(View.VISIBLE);
        statusIcon.setVisibility(View.GONE);
        progressBar.setVisibility(View.VISIBLE);
        statusText.setText(R.string.loading_videos);
        statusText.setVisibility(View.VISIBLE);
        actionButton.setVisibility(View.GONE);
        videoRecycler.setVisibility(View.GONE);
    }

    private void showActionState(int messageResource, int buttonResource, EmptyAction action) {
        emptyAction = action;
        emptyStateContainer.setVisibility(View.VISIBLE);
        statusIcon.setVisibility(View.VISIBLE);
        progressBar.setVisibility(View.GONE);
        statusText.setText(messageResource);
        statusText.setVisibility(View.VISIBLE);
        actionButton.setText(buttonResource);
        actionButton.setVisibility(View.VISIBLE);
        videoRecycler.setVisibility(View.GONE);
    }

    private void showEmptyState(int messageResource, int buttonResource, EmptyAction action) {
        emptyAction = action;
        emptyStateContainer.setVisibility(View.VISIBLE);
        statusIcon.setVisibility(View.VISIBLE);
        progressBar.setVisibility(View.GONE);
        statusText.setText(messageResource);
        statusText.setVisibility(View.VISIBLE);
        if (buttonResource != 0) {
            actionButton.setText(buttonResource);
            actionButton.setVisibility(View.VISIBLE);
        } else {
            actionButton.setVisibility(View.GONE);
        }
        videoRecycler.setVisibility(View.GONE);
    }

    private void toggleFavorite(VideoItem item) {
        String key = item.uri.toString();
        if (!favorites.add(key)) {
            favorites.remove(key);
        }
        preferences.saveFavorites(favorites);
        updateVisibleVideos();
    }

    private void showVideoContextMenu(VideoItem item, View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        boolean isFav = favorites.contains(item.uri.toString());
        menu.getMenu().add(0, 1, 0, R.string.play_video);
        menu.getMenu().add(0, 2, 1, R.string.share_video);
        menu.getMenu().add(0, 3, 2, isFav ? R.string.remove_from_favorites : R.string.add_to_favorites);
        menu.getMenu().add(0, 4, 3, R.string.add_to_playlist);

        PlaylistStore.VideoPlaylist activePlaylist = filterMode == FILTER_PLAYLISTS
                ? playlistStore.getPlaylist(selectedPlaylistId)
                : null;
        int playlistItemIndex = activePlaylist != null
                ? activePlaylist.videoUris.indexOf(item.uri.toString())
                : -1;
        if (playlistItemIndex >= 0) {
            if (playlistItemIndex > 0) {
                menu.getMenu().add(0, 7, 4, R.string.move_up_in_playlist);
            }
            if (playlistItemIndex < activePlaylist.videoUris.size() - 1) {
                menu.getMenu().add(0, 8, 5, R.string.move_down_in_playlist);
            }
            menu.getMenu().add(0, 9, 6, R.string.remove_from_playlist);
        }

        menu.getMenu().add(0, 10, 7, R.string.rename_video);
        menu.getMenu().add(0, 11, 8, filterMode == FILTER_HIDDEN
                ? R.string.unhide_video
                : R.string.hide_video);
        menu.getMenu().add(0, 5, 9, R.string.video_details_title);
        menu.getMenu().add(0, 6, 10, R.string.delete_video);
        menu.setOnMenuItemClickListener(menuItem -> {
            switch (menuItem.getItemId()) {
                case 1:
                    openVideo(item, filterMode == FILTER_PLAYLISTS);
                    return true;
                case 2:
                    shareVideo(item);
                    return true;
                case 3:
                    toggleFavorite(item);
                    return true;
                case 4:
                    showAddToPlaylistDialog(item);
                    return true;
                case 5:
                    LibraryDialogs.showVideoDetailsDialog(
                            this, item, repository.getEffectiveDuration(item));
                    return true;
                case 6:
                    requestDeleteVideos(Collections.singletonList(item.uri));
                    return true;
                case 7:
                    if (activePlaylist != null && playlistStore.moveVideo(
                            activePlaylist.id, playlistItemIndex, playlistItemIndex - 1)) {
                        updateVisibleVideos();
                    }
                    return true;
                case 8:
                    if (activePlaylist != null && playlistStore.moveVideo(
                            activePlaylist.id, playlistItemIndex, playlistItemIndex + 1)) {
                        updateVisibleVideos();
                    }
                    return true;
                case 9:
                    if (activePlaylist != null && playlistStore.removeVideo(
                            activePlaylist.id, item.uri.toString())) {
                        Snackbar.make(videoRecycler,
                                getString(R.string.removed_from_playlist, activePlaylist.name),
                                Snackbar.LENGTH_SHORT).show();
                        rebuildPlaylistUi();
                        updateVisibleVideos();
                    }
                    return true;
                case 10:
                    showRenameVideoDialog(item);
                    return true;
                case 11:
                    toggleHiddenForSingleVideo(item);
                    return true;
                default:
                    return false;
            }
        });
        menu.show();
    }

    private void toggleHiddenForSingleVideo(VideoItem item) {
        String key = item.uri.toString();
        if (filterMode == FILTER_HIDDEN) {
            hiddenUris.remove(key);
            preferences.unhideUri(key);
            if (!item.bucketName.isEmpty() && hiddenFolders.remove(item.bucketName)) {
                preferences.unhideFolder(item.bucketName);
            }
            Snackbar.make(videoRecycler, R.string.batch_unhidden_done, Snackbar.LENGTH_SHORT).show();
        } else {
            hiddenUris.add(key);
            preferences.hideUri(key);
            Snackbar.make(videoRecycler, R.string.batch_hidden_done, Snackbar.LENGTH_SHORT).show();
        }
        rebuildSecondaryBars();
        updateVisibleVideos();
    }

    private void showRenameVideoDialog(VideoItem item) {
        String baseName = item.title;
        int dot = baseName.lastIndexOf('.');
        if (dot > 0) {
            baseName = baseName.substring(0, dot);
        }
        LibraryDialogs.showSingleInputDialog(
                this,
                R.string.rename_video,
                R.string.rename_video_hint,
                baseName,
                newBase -> {
                    String finalName = LibraryPreferences.buildRenamedFilename(item.title, newBase);
                    if (finalName.isEmpty() || finalName.equals(item.title)) {
                        return;
                    }
                    try {
                        pendingRenameUri = item.uri;
                        pendingRenameFilename = finalName;
                        android.app.PendingIntent writeIntent = MediaStore.createWriteRequest(
                                getContentResolver(), Collections.singletonList(item.uri));
                        launchingInternalFlow = true;
                        renameLauncher.launch(
                                new IntentSenderRequest.Builder(writeIntent.getIntentSender()).build());
                    } catch (RuntimeException exception) {
                        launchingInternalFlow = false;
                        pendingRenameUri = null;
                        pendingRenameFilename = null;
                        Log.w(TAG, "Unable to request rename for " + item.uri, exception);
                        Snackbar.make(videoRecycler, R.string.video_rename_failed, Snackbar.LENGTH_SHORT).show();
                    }
                });
    }

    private void shareVideo(VideoItem item) {
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("video/*");
        shareIntent.putExtra(Intent.EXTRA_STREAM, item.uri);
        shareIntent.setClipData(ClipData.newUri(
                getContentResolver(), getString(R.string.video), item.uri));
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        launchingInternalFlow = true;
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_video)));
    }

    private void requestDeleteVideos(List<Uri> uris) {
        if (uris == null || uris.isEmpty()) {
            return;
        }
        try {
            pendingDeleteUris.clear();
            pendingDeleteUris.addAll(uris);
            android.app.PendingIntent pendingIntent = MediaStore.createDeleteRequest(
                    getContentResolver(), uris);
            launchingInternalFlow = true;
            deleteLauncher.launch(
                    new IntentSenderRequest.Builder(pendingIntent.getIntentSender()).build());
        } catch (RuntimeException exception) {
            launchingInternalFlow = false;
            pendingDeleteUris.clear();
            Log.w(TAG, "Unable to delete videos", exception);
            Snackbar.make(videoRecycler, R.string.video_delete_failed, Snackbar.LENGTH_SHORT).show();
        }
    }

    private void openNetworkStream(String url, String title) {
        Intent intent = new Intent(this, VideoActivity.class);
        intent.putExtra(VideoActivity.EXTRA_VIDEO_URI, url);
        intent.putExtra(VideoActivity.EXTRA_VIDEO_TITLE, title);
        intent.putExtra(VideoActivity.EXTRA_PRIVATE_MODE, false);
        launchingInternalFlow = true;
        startActivity(intent);
    }

    private void openVideo(VideoItem item, boolean autoAdvance) {
        Intent intent = new Intent(this, VideoActivity.class);
        intent.putExtra(VideoActivity.EXTRA_VIDEO_URI, item.uri.toString());
        intent.putExtra(VideoActivity.EXTRA_VIDEO_TITLE, item.title);
        intent.putExtra(VideoActivity.EXTRA_VIDEO_SIZE, item.sizeBytes);
        intent.putExtra(VideoActivity.EXTRA_AUTO_ADVANCE, autoAdvance);
        intent.putExtra(VideoActivity.EXTRA_PRIVATE_MODE, filterMode == FILTER_HIDDEN);

        int tappedIndex = visibleVideos.indexOf(item);
        if (tappedIndex >= 0 && !visibleVideos.isEmpty()) {
            int half = MAX_PLAYLIST_SLICE / 2;
            int start = Math.max(0, tappedIndex - half);
            int end = Math.min(visibleVideos.size(), start + MAX_PLAYLIST_SLICE);
            start = Math.max(0, end - MAX_PLAYLIST_SLICE);

            ArrayList<String> uris = new ArrayList<>(end - start);
            ArrayList<String> titles = new ArrayList<>(end - start);
            long[] sizes = new long[end - start];
            for (int i = start; i < end; i++) {
                VideoItem entry = visibleVideos.get(i);
                uris.add(entry.uri.toString());
                titles.add(entry.title);
                sizes[i - start] = entry.sizeBytes;
            }
            intent.putStringArrayListExtra(VideoActivity.EXTRA_PLAYLIST_URIS, uris);
            intent.putStringArrayListExtra(VideoActivity.EXTRA_PLAYLIST_TITLES, titles);
            intent.putExtra(VideoActivity.EXTRA_PLAYLIST_SIZES, sizes);
            intent.putExtra(VideoActivity.EXTRA_PLAYLIST_INDEX, tappedIndex - start);
        }
        launchingInternalFlow = true;
        startActivity(intent);
    }

    private void hideKeyboard() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null && searchInput != null) {
            imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
            searchInput.clearFocus();
        }
    }

    private void registerMediaObserverIfNeeded() {
        if (!observerRegistered && mediaObserver != null) {
            getContentResolver().registerContentObserver(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    true,
                    mediaObserver);
            observerRegistered = true;
        }
    }

    private void unregisterMediaObserver() {
        if (observerRegistered && mediaObserver != null) {
            getContentResolver().unregisterContentObserver(mediaObserver);
            observerRegistered = false;
        }
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (layoutManager != null) {
            layoutManager.setSpanCount(computeSpanCount());
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        int persistedMode = (filterMode == FILTER_HIDDEN
                || filterMode == FILTER_LARGE
                || filterMode == FILTER_DUPLICATES)
                ? FILTER_ALL
                : filterMode;
        outState.putInt(STATE_FILTER_MODE, persistedMode);
        outState.putString(STATE_PLAYLIST_ID, selectedPlaylistId);
        if (searchInput != null) {
            outState.putString(STATE_SEARCH_QUERY, searchInput.getText().toString());
        }
        if (!pendingDeleteUris.isEmpty()) {
            ArrayList<String> deleteList = new ArrayList<>(pendingDeleteUris.size());
            for (Uri uri : pendingDeleteUris) {
                deleteList.add(uri.toString());
            }
            outState.putStringArrayList(STATE_PENDING_DELETE_URIS, deleteList);
        }
        if (pendingRenameUri != null) {
            outState.putString(STATE_PENDING_RENAME_URI, pendingRenameUri.toString());
        }
        if (pendingRenameFilename != null) {
            outState.putString(STATE_PENDING_RENAME_NAME, pendingRenameFilename);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        launchingInternalFlow = false;
        updateLimitedAccessBanner();
        if (hasVideoAccess()) {
            registerMediaObserverIfNeeded();
            if (videos.isEmpty()) {
                loadVideos(true);
            } else {
                rebuildSecondaryBars();
                updateVisibleVideos();
            }
        }
    }

    @Override
    protected void onStop() {
        unregisterMediaObserver();
        mainHandler.removeCallbacks(mediaChangeRefreshRunnable);
        mainHandler.removeCallbacks(debouncedDurationUiRunnable);
        if (filterMode == FILTER_HIDDEN && !isChangingConfigurations() && !launchingInternalFlow) {
            lockPrivateZone();
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacks(searchRunnable);
        mainHandler.removeCallbacks(mediaChangeRefreshRunnable);
        mainHandler.removeCallbacks(debouncedDurationUiRunnable);
        queryExecutor.shutdownNow();
        thumbnailLoader.shutdown();
        repository.release();
        super.onDestroy();
    }

    private static final class GridSpacingDecoration extends RecyclerView.ItemDecoration {
        private final int spacingPx;

        public GridSpacingDecoration(int spacingPx) {
            this.spacingPx = spacingPx;
        }

        @Override
        public void getItemOffsets(
                @NonNull Rect outRect,
                @NonNull View view,
                @NonNull RecyclerView parent,
                @NonNull RecyclerView.State state) {
            RecyclerView.LayoutManager lm = parent.getLayoutManager();
            int spanCount = lm instanceof GridLayoutManager ? ((GridLayoutManager) lm).getSpanCount() : 1;
            int position = parent.getChildAdapterPosition(view);
            if (position == RecyclerView.NO_POSITION) {
                return;
            }
            if (spanCount <= 1) {
                outRect.left = 0;
                outRect.right = 0;
                outRect.top = position == 0 ? 0 : spacingPx / 2;
                outRect.bottom = spacingPx / 2;
            } else {
                int column = position % spanCount;
                outRect.left = column * spacingPx / spanCount;
                outRect.right = spacingPx - (column + 1) * spacingPx / spanCount;
                outRect.top = position < spanCount ? 0 : spacingPx / 2;
                outRect.bottom = spacingPx / 2;
            }
        }
    }
}
