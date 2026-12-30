package com.carlos.videos.ui.player;

import com.carlos.videos.R;
import com.carlos.videos.player.AudioEqualizerController;
import com.carlos.videos.player.BackgroundAudioService;
import com.carlos.videos.data.BookmarkAndStreamStore;
import com.carlos.videos.player.CastController;
import com.carlos.videos.media.FrameCaptureHelper;
import com.carlos.videos.data.LibraryPreferences;
import com.carlos.videos.player.NativePlaybackEngine;
import com.carlos.videos.player.PlaybackEngine;
import com.carlos.videos.player.PlayerGestureController;
import com.carlos.videos.media.SeekPreviewLoader;
import com.carlos.videos.util.SystemBarInsets;
import com.carlos.videos.util.VideoDurationFormatter;
import com.carlos.videos.data.VideoRepository;
import com.carlos.videos.player.VlcPlaybackEngine;
import com.carlos.videos.player.VolumeBoostController;

import android.Manifest;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.format.Formatter;
import android.util.Log;
import android.util.Rational;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.RendererItem;
import org.videolan.libvlc.interfaces.IMedia;
import org.videolan.libvlc.util.VLCVideoLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VideoActivity extends AppCompatActivity {
    private static final String TAG = "VideoActivity";
    public static final String EXTRA_VIDEO_URI = "com.carlos.videos.extra.VIDEO_URI";
    public static final String EXTRA_VIDEO_TITLE = "com.carlos.videos.extra.VIDEO_TITLE";
    public static final String EXTRA_VIDEO_SIZE = "com.carlos.videos.extra.VIDEO_SIZE";
    public static final String EXTRA_PLAYLIST_URIS = "com.carlos.videos.extra.PLAYLIST_URIS";
    public static final String EXTRA_PLAYLIST_TITLES = "com.carlos.videos.extra.PLAYLIST_TITLES";
    public static final String EXTRA_PLAYLIST_SIZES = "com.carlos.videos.extra.PLAYLIST_SIZES";
    public static final String EXTRA_PLAYLIST_INDEX = "com.carlos.videos.extra.PLAYLIST_INDEX";
    public static final String EXTRA_AUTO_ADVANCE = "com.carlos.videos.extra.AUTO_ADVANCE";
    public static final String EXTRA_PRIVATE_MODE = "com.carlos.videos.extra.PRIVATE_MODE";

    private static final String ACTION_PIP_CONTROL = "com.carlos.videos.action.PIP_CONTROL";
    private static final String EXTRA_PIP_CMD = "pip_cmd";
    private static final int PIP_CMD_PREV_OR_REWIND = 1;
    private static final int PIP_CMD_PLAY_PAUSE = 2;
    private static final int PIP_CMD_NEXT_OR_FORWARD = 3;

    private static final String STATE_POSITION = "playback_position";
    private static final long CHROME_HIDE_DELAY_MS = 3000L;
    private static final long CHROME_ANIM_MS = 180L;

    private static final float[] SPEED_OPTIONS = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
    private static final String[] SPEED_LABELS = {"0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x"};

    private View playerRoot;
    private VideoView videoView;
    private VLCVideoLayout vlcLayout;
    private ProgressBar bufferingSpinner;
    private View overlayStack;
    private TextView gestureIndicator;
    private View castingOverlay;
    private TextView castingDeviceText;
    private View playerStatusBadges;
    private TextView sleepTimerBadge;
    private TextView loopBadge;
    private View backgroundAudioOverlay;
    private TextView errorText;
    private TextView titleText;
    private TextView detailsText;
    private View playerHeader;
    private View centerControls;
    private View playerControls;
    private ImageButton prevButton;
    private ImageButton nextButton;
    private TextView rewindButton;
    private TextView forwardButton;
    private ImageButton playPauseButton;
    private View seekPreviewContainer;
    private ImageView seekPreviewImage;
    private TextView seekPreviewTime;
    private SeekBar playerSeek;
    private TextView currentTimeText;
    private TextView totalTimeText;
    private TextView speedButton;
    private ImageButton castButton;
    private ImageButton pipButton;
    private ImageButton eqButton;
    private ImageButton unlockButton;

    private LibraryPreferences preferences;
    private BookmarkAndStreamStore bookmarkAndStreamStore;
    private VideoRepository repository;
    private AudioEqualizerController equalizerController;
    private VolumeBoostController volumeBoostController;
    private SeekPreviewLoader seekPreviewLoader;
    private PlayerGestureController gestureController;
    private CastController castController;

    private NativePlaybackEngine nativeEngine;
    private VlcPlaybackEngine vlcEngine;
    private PlaybackEngine activeEngine;
    private LibVLC libVlc;

    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<File> tempSubtitleFiles = new ArrayList<>();

    private Uri videoUri;
    private String currentTitle;
    private long currentSizeBytes;
    private ArrayList<String> playlistUris;
    private ArrayList<String> playlistTitles;
    private long[] playlistSizes;
    private int playlistIndex = -1;
    private boolean autoAdvance;
    private boolean privateMode;

    private boolean resumeAfterStop;
    private boolean resumeOnAudioFocusGain;
    private long playbackPosition;
    private int videoWidth;
    private int videoHeight;

    private boolean userIsSeeking;
    private boolean chromeVisible = true;
    private boolean controlsLocked;
    private int scaleMode = PlaybackEngine.SCALE_FIT;
    private float playbackSpeed = 1.0f;
    private boolean holdSpeedActive;
    private boolean audioDucked;
    private long seekStepMs = 10_000L;
    private boolean swapBrightnessVolume;

    private boolean loopVideo;
    private long abLoopStartMs = -1L;
    private long abLoopEndMs = -1L;

    private long sleepEndAtMillis;
    private boolean sleepAtEndOfVideo;
    private boolean backgroundAudioMode;
    private String pendingExternalSubtitlePath;
    private String pendingExternalSubtitleName;

    private RendererItem activeRenderer;
    private AlertDialog activeCastDialog;

    private ActivityResultLauncher<String[]> subtitlePickerLauncher;
    private ActivityResultLauncher<String> notificationPermissionLauncher;

    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private boolean hasAudioFocus;
    private boolean noisyReceiverRegistered;
    private boolean pipReceiverRegistered;

    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())
                    && activeRenderer == null) {
                pausePlayback();
            }
        }
    };

    private final BroadcastReceiver pipActionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!ACTION_PIP_CONTROL.equals(intent.getAction()) || !isInPictureInPictureMode()) {
                return;
            }
            int cmd = intent.getIntExtra(EXTRA_PIP_CMD, 0);
            switch (cmd) {
                case PIP_CMD_PLAY_PAUSE:
                    togglePlayPause();
                    break;
                case PIP_CMD_PREV_OR_REWIND:
                    if (hasPrevInPlaylist()) {
                        playPlaylistRelative(-1);
                    } else {
                        seekBy(-seekStepMs);
                    }
                    break;
                case PIP_CMD_NEXT_OR_FORWARD:
                    if (hasNextInPlaylist()) {
                        playPlaylistRelative(1);
                    } else {
                        seekBy(seekStepMs);
                    }
                    break;
                default:
                    break;
            }
        }
    };

    private final Runnable hideChromeRunnable = this::hidePlayerChrome;
    private final Runnable hideUnlockRunnable = () -> {
        if (unlockButton != null && controlsLocked) {
            fadeOutView(unlockButton);
        }
    };
    private final Runnable hideGesturePillRunnable = () -> {
        if (gestureIndicator != null && !holdSpeedActive) {
            fadeOutView(gestureIndicator);
        }
    };
    private final Runnable sleepTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (sleepEndAtMillis <= 0L || isFinishing() || isDestroyed()) {
                return;
            }
            long remaining = sleepEndAtMillis - System.currentTimeMillis();
            if (remaining <= 0L) {
                triggerSleepTimerExpiration();
                return;
            }
            updateStatusBadgesUi();
            mainHandler.postDelayed(this, Math.min(remaining, 30_000L));
        }
    };

    private final PlaybackEngine.Listener engineListener = new PlaybackEngine.Listener() {
        @Override
        public void onPrepared(long durationMs, int width, int height) {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            videoWidth = width;
            videoHeight = height;
            bufferingSpinner.setVisibility(View.GONE);
            errorText.setVisibility(View.GONE);
            if (requestAudioFocus()) {
                activeEngine.play();
            } else {
                updatePlayStateUi(false);
            }
            updateSeekAndTimeUi(playbackPosition, durationMs);
            showPlayerChrome();
            scheduleChromeHide();
        }

        @Override
        public void onPlaying() {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            bufferingSpinner.setVisibility(View.GONE);
            errorText.setVisibility(View.GONE);
            if (activeEngine.isVlc() && pendingExternalSubtitlePath != null) {
                attachPendingExternalSubtitle();
            }
            updatePlayStateUi(true);
            scheduleChromeHide();
        }

        @Override
        public void onPaused() {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            bufferingSpinner.setVisibility(View.GONE);
            updatePlayStateUi(false);
            mainHandler.removeCallbacks(hideChromeRunnable);
            showPlayerChrome();
        }

        @Override
        public void onDurationChanged(long durationMs) {
            if (isFinishing() || isDestroyed() || durationMs <= 0L) {
                return;
            }
            if (!isNetworkUri(videoUri)) {
                preferences.saveLearnedDuration(videoUri.toString(), durationMs);
            }
            updateSeekAndTimeUi(playbackPosition, durationMs);
        }

        @Override
        public void onProgress(long positionMs, long durationMs) {
            if (isFinishing() || isDestroyed() || userIsSeeking) {
                return;
            }
            playbackPosition = positionMs;
            updateSeekAndTimeUi(positionMs, durationMs);
            checkAbLoop(positionMs);
        }

        @Override
        public void onCompleted() {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            mainHandler.removeCallbacks(hideChromeRunnable);
            bufferingSpinner.setVisibility(View.GONE);
            playbackPosition = 0L;
            preferences.clearPlaybackPosition(videoUri);
            if (sleepAtEndOfVideo) {
                triggerSleepTimerExpiration();
                return;
            }
            if (loopVideo) {
                if (requestAudioFocus()) {
                    activeEngine.restartFromBeginning();
                }
                return;
            }
            if (autoAdvance && hasNextInPlaylist()) {
                advanceToNextVideo();
                return;
            }
            updateSeekAndTimeUi(0L, getCurrentDurationMs());
            updatePlayStateUi(false);
            abandonAudioFocus();
            showPlayerChrome();
        }

        @Override
        public void onError() {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (activeEngine != null && !activeEngine.isVlc() && startVlcFallback()) {
                return;
            }
            showError();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SystemBarInsets.configureEdgeToEdge(getWindow());
        setContentView(R.layout.activity_video);

        preferences = new LibraryPreferences(this);
        bookmarkAndStreamStore = new BookmarkAndStreamStore(preferences);
        repository = new VideoRepository(this, preferences);
        equalizerController = new AudioEqualizerController(preferences);
        volumeBoostController = new VolumeBoostController(preferences);
        seekPreviewLoader = new SeekPreviewLoader(this);
        castController = new CastController(this);
        audioManager = getSystemService(AudioManager.class);

        setupActivityLaunchers();
        bindViews();
        initPlaybackEngines();
        refreshGestureSettings();
        SystemBarInsets.applyEdges(playerHeader, true, true, true, false);
        SystemBarInsets.applyEdges(playerControls, true, false, true, true);
        setupControlsAndGestures();
        setupAudioFocus();
        registerPipReceiverIfNeeded();
        updateEqualizerButtonUi();
        updateCastUi();
        updateStatusBadgesUi();

        Intent launchIntent = getIntent();
        String uriValue = extractUriFromIntent(launchIntent);
        if (uriValue == null || uriValue.isEmpty()) {
            finish();
            return;
        }
        readPlaylistFromIntent(launchIntent);
        privateMode = launchIntent.getBooleanExtra(EXTRA_PRIVATE_MODE, false);

        long restoredPosition = savedInstanceState != null
                ? savedInstanceState.getLong(STATE_POSITION, -1L)
                : -1L;
        loadVideo(
                Uri.parse(uriValue),
                launchIntent.getStringExtra(EXTRA_VIDEO_TITLE),
                launchIntent.getLongExtra(EXTRA_VIDEO_SIZE, -1L),
                restoredPosition);
    }

    private void initPlaybackEngines() {
        nativeEngine = new NativePlaybackEngine(
                videoView,
                mainHandler,
                equalizerController,
                volumeBoostController,
                engineListener,
                () -> {
                    if (!isFinishing() && !isDestroyed() && activeEngine == nativeEngine
                            && !nativeEngine.isPrepared() && !startVlcFallback()) {
                        showError();
                    }
                });
        vlcEngine = new VlcPlaybackEngine(
                getContentResolver(),
                vlcLayout,
                mainHandler,
                this::ensureLibVlc,
                equalizerController,
                volumeBoostController,
                engineListener);
        activeEngine = nativeEngine;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent == null) {
            return;
        }
        String uriValue = extractUriFromIntent(intent);
        if (uriValue == null || uriValue.isEmpty()) {
            showPlayerChrome();
            scheduleChromeHide();
            return;
        }
        saveCurrentPosition();
        setIntent(intent);
        readPlaylistFromIntent(intent);
        privateMode = intent.getBooleanExtra(EXTRA_PRIVATE_MODE, false);
        loadVideo(
                Uri.parse(uriValue),
                intent.getStringExtra(EXTRA_VIDEO_TITLE),
                intent.getLongExtra(EXTRA_VIDEO_SIZE, -1L),
                -1L);
    }

    private static String extractUriFromIntent(Intent intent) {
        if (intent == null) {
            return null;
        }
        String uriValue = intent.getStringExtra(EXTRA_VIDEO_URI);
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            uriValue = intent.getData().toString();
        }
        return uriValue;
    }

    private void refreshGestureSettings() {
        int seconds = preferences.getSeekStepSeconds();
        seekStepMs = seconds * 1000L;
        swapBrightnessVolume = preferences.isSwapBrightnessVolume();
        if (rewindButton != null) {
            rewindButton.setText(getString(R.string.rewind_short_format, seconds));
            rewindButton.setContentDescription(getString(R.string.rewind_dynamic_desc, seconds));
        }
        if (forwardButton != null) {
            forwardButton.setText(getString(R.string.forward_short_format, seconds));
            forwardButton.setContentDescription(getString(R.string.forward_dynamic_desc, seconds));
        }
    }

    private void registerPipReceiverIfNeeded() {
        if (!pipReceiverRegistered && isPipSupported()) {
            ContextCompat.registerReceiver(
                    this,
                    pipActionReceiver,
                    new IntentFilter(ACTION_PIP_CONTROL),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
            pipReceiverRegistered = true;
        }
    }

    private void setupActivityLaunchers() {
        subtitlePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                this::onExternalSubtitlePicked);
        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (backgroundAudioMode) {
                        BackgroundAudioService.startOrUpdate(this, currentTitle, isVideoPlaying());
                    }
                });
    }

    private void bindViews() {
        playerRoot = findViewById(R.id.player_root);
        videoView = findViewById(R.id.video_view);
        vlcLayout = findViewById(R.id.vlc_layout);
        bufferingSpinner = findViewById(R.id.buffering_spinner);
        overlayStack = findViewById(R.id.overlay_stack);
        gestureIndicator = findViewById(R.id.gesture_indicator);
        castingOverlay = findViewById(R.id.casting_overlay);
        castingDeviceText = findViewById(R.id.casting_device_text);
        playerStatusBadges = findViewById(R.id.player_status_badges);
        sleepTimerBadge = findViewById(R.id.sleep_timer_badge);
        loopBadge = findViewById(R.id.loop_badge);
        backgroundAudioOverlay = findViewById(R.id.background_audio_overlay);
        errorText = findViewById(R.id.playback_error);
        titleText = findViewById(R.id.player_title);
        detailsText = findViewById(R.id.player_details);
        playerHeader = findViewById(R.id.player_header);
        centerControls = findViewById(R.id.center_controls);
        playerControls = findViewById(R.id.player_controls);
        prevButton = findViewById(R.id.prev_button);
        nextButton = findViewById(R.id.next_button);
        rewindButton = findViewById(R.id.rewind_button);
        forwardButton = findViewById(R.id.forward_button);
        playPauseButton = findViewById(R.id.play_pause_button);
        seekPreviewContainer = findViewById(R.id.seek_preview_container);
        seekPreviewImage = findViewById(R.id.seek_preview_image);
        seekPreviewTime = findViewById(R.id.seek_preview_time);
        playerSeek = findViewById(R.id.player_seek);
        currentTimeText = findViewById(R.id.player_current_time);
        totalTimeText = findViewById(R.id.player_total_time);
        speedButton = findViewById(R.id.speed_button);
        castButton = findViewById(R.id.cast_button);
        pipButton = findViewById(R.id.pip_button);
        eqButton = findViewById(R.id.eq_button);
        unlockButton = findViewById(R.id.unlock_button);
    }

    private void setupControlsAndGestures() {
        findViewById(R.id.back_button).setOnClickListener(view -> finish());
        castButton.setOnClickListener(view -> showCastDialog());
        findViewById(R.id.casting_disconnect_button).setOnClickListener(view -> disconnectRenderer());
        pipButton.setVisibility(isPipSupported() ? View.VISIBLE : View.GONE);
        pipButton.setOnClickListener(view -> enterPipMode());
        findViewById(R.id.player_more_button).setOnClickListener(this::showPlayerMoreMenu);
        findViewById(R.id.return_to_video_button).setOnClickListener(view -> exitBackgroundAudioMode(false));
        sleepTimerBadge.setOnClickListener(view -> showSleepTimerDialog());
        loopBadge.setOnClickListener(view -> showAbLoopDialog());

        prevButton.setOnClickListener(view -> playPlaylistRelative(-1));
        nextButton.setOnClickListener(view -> playPlaylistRelative(1));
        rewindButton.setOnClickListener(view -> seekBy(-seekStepMs));
        forwardButton.setOnClickListener(view -> seekBy(seekStepMs));
        playPauseButton.setOnClickListener(view -> togglePlayPause());

        findViewById(R.id.lock_button).setOnClickListener(view -> setControlsLocked(true));
        unlockButton.setOnClickListener(view -> setControlsLocked(false));
        speedButton.setOnClickListener(view -> showSpeedDialog());
        findViewById(R.id.aspect_button).setOnClickListener(view -> cycleScaleMode());
        findViewById(R.id.tracks_button).setOnClickListener(view -> showTracksDialog());
        eqButton.setOnClickListener(view -> showEqualizerDialog());
        findViewById(R.id.rotate_button).setOnClickListener(view -> toggleOrientation());

        gestureController = new PlayerGestureController(
                this,
                getWindow(),
                audioManager,
                playerRoot,
                videoView,
                vlcLayout,
                new PlayerGestureController.Listener() {
                    @Override
                    public boolean isGestureAllowed() {
                        return !isInPictureInPictureMode() && !userIsSeeking;
                    }

                    @Override
                    public boolean isControlsLocked() {
                        return controlsLocked;
                    }

                    @Override
                    public int getSeekStepMs() {
                        return (int) seekStepMs;
                    }

                    @Override
                    public boolean isSwapBrightnessVolume() {
                        return swapBrightnessVolume;
                    }

                    @Override
                    public void onSingleTap() {
                        if (controlsLocked) {
                            toggleUnlockButton();
                        } else {
                            togglePlayerChrome();
                        }
                    }

                    @Override
                    public void onDoubleTapSeek(int deltaMs) {
                        seekBy(deltaMs);
                        int sec = Math.round(Math.abs(deltaMs) / 1000f);
                        showGesturePill(getString(
                                deltaMs < 0
                                        ? R.string.seek_backward_dynamic
                                        : R.string.seek_forward_dynamic,
                                sec));
                    }

                    @Override
                    public void onHoldSpeedStart() {
                        if (!isVideoPlaying()) {
                            return;
                        }
                        holdSpeedActive = true;
                        applyPlaybackSpeed();
                        showPersistentPill(getString(R.string.hold_speed_pill));
                    }

                    @Override
                    public void onHoldSpeedEnd() {
                        if (!holdSpeedActive) {
                            return;
                        }
                        holdSpeedActive = false;
                        applyPlaybackSpeed();
                        scheduleGesturePillHide();
                    }

                    @Override
                    public void onZoomChanged(float scale) {
                        showGesturePill(getString(R.string.zoom_pill_format, scale));
                    }

                    @Override
                    public void onBrightnessChanged(int percent) {
                        showGesturePill(getString(R.string.brightness_format, percent));
                    }

                    @Override
                    public void onVolumeChanged(int percent) {
                        showGesturePill(getString(R.string.volume_format, percent));
                    }
                });

        View.OnTouchListener surfaceTouch = (view, event) -> gestureController.onTouchEvent(event);
        playerRoot.setOnTouchListener(surfaceTouch);
        videoView.setOnTouchListener(surfaceTouch);
        vlcLayout.setOnTouchListener(surfaceTouch);

        playerSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                long duration = getCurrentDurationMs();
                if (duration > 0L) {
                    long previewTime = duration * progress / 1000L;
                    String formatted = VideoDurationFormatter.format(previewTime);
                    currentTimeText.setText(formatted);
                    seekPreviewTime.setText(formatted);
                    if (SeekPreviewLoader.supportsPreview(videoUri)) {
                        seekPreviewLoader.requestPreview(videoUri, previewTime, bitmap -> {
                            if (userIsSeeking) {
                                seekPreviewImage.setImageBitmap(bitmap);
                                seekPreviewImage.setVisibility(View.VISIBLE);
                            }
                        });
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                userIsSeeking = true;
                mainHandler.removeCallbacks(hideChromeRunnable);
                long duration = getCurrentDurationMs();
                if (duration > 0L) {
                    long previewTime = duration * seekBar.getProgress() / 1000L;
                    seekPreviewTime.setText(VideoDurationFormatter.format(previewTime));
                    seekPreviewImage.setVisibility(View.GONE);
                    seekPreviewContainer.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                seekPreviewLoader.cancelPending();
                seekPreviewContainer.setVisibility(View.GONE);
                long duration = getCurrentDurationMs();
                if (duration > 0L) {
                    long target = duration * seekBar.getProgress() / 1000L;
                    seekToPosition(target);
                }
                userIsSeeking = false;
                scheduleChromeHide();
            }
        });
    }

    private void readPlaylistFromIntent(Intent intent) {
        playlistUris = intent.getStringArrayListExtra(EXTRA_PLAYLIST_URIS);
        playlistTitles = intent.getStringArrayListExtra(EXTRA_PLAYLIST_TITLES);
        playlistSizes = intent.getLongArrayExtra(EXTRA_PLAYLIST_SIZES);
        playlistIndex = intent.getIntExtra(EXTRA_PLAYLIST_INDEX, -1);
        autoAdvance = intent.getBooleanExtra(EXTRA_AUTO_ADVANCE, false);
    }

    private boolean hasPrevInPlaylist() {
        return playlistUris != null && playlistIndex > 0 && playlistIndex < playlistUris.size();
    }

    private boolean hasNextInPlaylist() {
        return playlistUris != null && playlistIndex >= 0 && playlistIndex < playlistUris.size() - 1;
    }

    private void advanceToNextVideo() {
        if (!hasNextInPlaylist()) {
            return;
        }
        int nextIdx = playlistIndex + 1;
        String nextTitle = playlistTitles != null && nextIdx < playlistTitles.size()
                ? playlistTitles.get(nextIdx)
                : "";
        playPlaylistRelative(1);
        if (!nextTitle.isEmpty()) {
            showGesturePill(getString(R.string.next_up_format, nextTitle));
        }
    }

    private void updatePlaylistButtons() {
        boolean hasPlaylist = playlistUris != null && playlistUris.size() > 1 && playlistIndex >= 0;
        prevButton.setVisibility(hasPlaylist ? View.VISIBLE : View.GONE);
        nextButton.setVisibility(hasPlaylist ? View.VISIBLE : View.GONE);
        if (hasPlaylist) {
            boolean canPrev = playlistIndex > 0;
            boolean canNext = playlistIndex < playlistUris.size() - 1;
            prevButton.setEnabled(canPrev);
            nextButton.setEnabled(canNext);
            prevButton.setAlpha(canPrev ? 1.0f : 0.4f);
            nextButton.setAlpha(canNext ? 1.0f : 0.4f);
        }
        updatePipParamsIfSupported();
    }

    private void playPlaylistRelative(int delta) {
        if (playlistUris == null) {
            return;
        }
        int targetIndex = playlistIndex + delta;
        if (targetIndex < 0 || targetIndex >= playlistUris.size()) {
            return;
        }
        saveCurrentPosition();
        playlistIndex = targetIndex;
        Uri nextUri = Uri.parse(playlistUris.get(targetIndex));
        String nextTitle = playlistTitles != null && targetIndex < playlistTitles.size()
                ? playlistTitles.get(targetIndex)
                : null;
        long nextSize = playlistSizes != null && targetIndex < playlistSizes.length
                ? playlistSizes[targetIndex]
                : -1L;
        loadVideo(nextUri, nextTitle, nextSize, -1L);
    }

    public static boolean isNetworkUri(Uri uri) {
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            return false;
        }
        String lower = scheme.toLowerCase(Locale.ROOT);
        return lower.equals("http")
                || lower.equals("https")
                || lower.equals("rtsp")
                || lower.equals("mms");
    }

    private void loadVideo(Uri uri, String title, long sizeBytes, long overridePosition) {
        mainHandler.removeCallbacks(hideChromeRunnable);
        seekPreviewLoader.cancelPending();
        seekPreviewContainer.setVisibility(View.GONE);
        if (gestureController != null) {
            gestureController.cancelActiveHoldSpeed();
            gestureController.resetZoom();
        }
        holdSpeedActive = false;
        if (activeEngine != null) {
            activeEngine.release();
        }

        videoWidth = 0;
        videoHeight = 0;
        abLoopStartMs = -1L;
        abLoopEndMs = -1L;
        nativeEngine.setProgressIntervalMs(500L);

        videoUri = uri;
        boolean networkStream = isNetworkUri(videoUri);
        currentTitle = title;
        if (currentTitle == null && networkStream) {
            currentTitle = BookmarkAndStreamStore.deriveStreamTitle(videoUri.toString());
        }
        currentSizeBytes = sizeBytes;
        playbackPosition = overridePosition >= 0L
                ? overridePosition
                : preferences.getPlaybackPosition(videoUri);
        if (!privateMode && !networkStream) {
            preferences.recordLastPlayed(videoUri, System.currentTimeMillis());
        }

        titleText.setText(currentTitle == null ? getString(R.string.app_name) : currentTitle);
        if (networkStream) {
            detailsText.setText(videoUri.getHost() != null
                    ? videoUri.getHost().toUpperCase(Locale.ROOT)
                    : "STREAM");
        } else {
            detailsText.setText(currentSizeBytes >= 0L
                    ? Formatter.formatFileSize(this, currentSizeBytes)
                    : "");
        }
        errorText.setVisibility(View.GONE);
        bufferingSpinner.setVisibility(View.VISIBLE);
        updateSeekAndTimeUi(0L, 0L);
        updatePlaylistButtons();
        updateStatusBadgesUi();
        showPlayerChrome();

        if (!networkStream && (currentTitle == null || currentSizeBytes < 0L)) {
            Uri targetUri = videoUri;
            ioExecutor.execute(() -> {
                VideoRepository.SingleVideoMetadata metadata = repository.querySingleMetadata(targetUri);
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed() || !targetUri.equals(videoUri)) {
                        return;
                    }
                    if (currentTitle == null) {
                        currentTitle = metadata.title;
                        titleText.setText(currentTitle == null ? getString(R.string.app_name) : currentTitle);
                    }
                    if (currentSizeBytes < 0L && metadata.sizeBytes >= 0L) {
                        currentSizeBytes = metadata.sizeBytes;
                        detailsText.setText(Formatter.formatFileSize(this, currentSizeBytes));
                    }
                    if (activeEngine == nativeEngine && !nativeEngine.isPrepared() && isVlcFormat(currentTitle)) {
                        nativeEngine.cancelFallbackTimeout();
                        if (!startVlcFallback()) {
                            showError();
                        }
                    }
                });
            });
        }

        if (networkStream || activeRenderer != null || backgroundAudioMode || isVlcFormat(currentTitle)) {
            if (!startVlcFallback()) {
                showError();
            }
            return;
        }

        vlcLayout.setVisibility(View.GONE);
        activeEngine = nativeEngine;
        activeEngine.setSpeed(playbackSpeed);
        activeEngine.setScaleMode(scaleMode, playerRoot.getWidth(), playerRoot.getHeight());
        activeEngine.setDucked(audioDucked);
        activeEngine.load(videoUri, playbackPosition, false);
    }

    public static boolean isVlcFormat(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (String extension : new String[]{
                ".avi", ".mkv", ".wmv", ".flv", ".divx", ".xvid",
                ".rmvb", ".ts", ".mpg", ".mpeg", ".vob", ".asf", ".m3u8"
        }) {
            if (lower.endsWith(extension)) {
                return true;
            }
        }
        return false;
    }

    private synchronized LibVLC ensureLibVlc() {
        if (libVlc == null || libVlc.isReleased()) {
            try {
                libVlc = new LibVLC(this, new ArrayList<>());
            } catch (Exception | LinkageError exception) {
                Log.w(TAG, "Unable to initialize LibVLC", exception);
                return null;
            }
        }
        return libVlc;
    }

    private boolean startVlcFallback() {
        if (activeEngine == vlcEngine && vlcEngine.isPrepared()) {
            return false;
        }
        nativeEngine.release();
        activeEngine = vlcEngine;
        bufferingSpinner.setVisibility(View.VISIBLE);

        vlcEngine.setActiveRenderer(activeRenderer);
        vlcEngine.setVideoTrackEnabled(!backgroundAudioMode);
        vlcEngine.setSpeed(holdSpeedActive ? 2.0f : playbackSpeed);
        vlcEngine.setScaleMode(scaleMode, playerRoot.getWidth(), playerRoot.getHeight());
        vlcEngine.setDucked(audioDucked);

        boolean loaded = vlcEngine.load(videoUri, playbackPosition, isNetworkUri(videoUri));
        if (!loaded) {
            return false;
        }
        if (requestAudioFocus()) {
            vlcEngine.play();
        } else {
            bufferingSpinner.setVisibility(View.GONE);
            updatePlayStateUi(false);
        }
        return true;
    }

    private void showPlayerMoreMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        if (gestureController != null && gestureController.isZoomed()) {
            menu.getMenu().add(0, 10, 0, R.string.reset_zoom);
        }
        menu.getMenu().add(0, 8, 1, R.string.bookmarks_menu);
        if (!isNetworkUri(videoUri)) {
            menu.getMenu().add(0, 9, 2, R.string.capture_frame);
        }
        menu.getMenu().add(0, 1, 3, R.string.background_audio);
        menu.getMenu().add(0, 2, 4, R.string.sleep_timer);
        menu.getMenu().add(0, 3, 5, R.string.loop_video)
                .setCheckable(true).setChecked(loopVideo);
        menu.getMenu().add(0, 4, 6, R.string.ab_loop_title);
        menu.getMenu().add(0, 5, 7, R.string.load_external_subtitles);
        menu.getMenu().add(0, 6, 8, R.string.sync_delay_title);
        if (!isNetworkUri(videoUri)) {
            menu.getMenu().add(0, 7, 9, R.string.share_video);
        }
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    enterBackgroundAudioMode();
                    return true;
                case 2:
                    showSleepTimerDialog();
                    return true;
                case 3:
                    loopVideo = !loopVideo;
                    updateStatusBadgesUi();
                    if (loopVideo) {
                        showGesturePill(getString(R.string.loop_video_active));
                    }
                    return true;
                case 4:
                    showAbLoopDialog();
                    return true;
                case 5:
                    launchSubtitlePicker();
                    return true;
                case 6:
                    showSyncDelayDialog();
                    return true;
                case 7:
                    shareVideo();
                    return true;
                case 8:
                    showBookmarksDialog();
                    return true;
                case 9:
                    captureCurrentFrame();
                    return true;
                case 10:
                    if (gestureController != null) {
                        gestureController.resetZoom();
                        applyCurrentScaleMode();
                        showGesturePill(getString(R.string.zoom_pill_format, 1.0f));
                    }
                    return true;
                default:
                    return false;
            }
        });
        menu.show();
    }

    private void showBookmarksDialog() {
        if (videoUri == null) {
            return;
        }
        PlayerDialogs.showBookmarksDialog(
                this,
                bookmarkAndStreamStore,
                videoUri.toString(),
                getCurrentPositionMs(),
                new PlayerDialogs.BookmarkCallbacks() {
                    @Override
                    public void onSeekTo(long positionMs) {
                        seekToPosition(positionMs);
                    }

                    @Override
                    public void onShowMessage(String message) {
                        showGesturePill(message);
                    }
                },
                this::scheduleChromeHide);
    }

    private void showSleepTimerDialog() {
        String[] options = {
                getString(R.string.sleep_timer_off),
                getString(R.string.sleep_timer_15),
                getString(R.string.sleep_timer_30),
                getString(R.string.sleep_timer_45),
                getString(R.string.sleep_timer_60),
                getString(R.string.sleep_timer_end_video)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.sleep_timer)
                .setItems(options, (dialog, which) -> {
                    mainHandler.removeCallbacks(sleepTickRunnable);
                    sleepEndAtMillis = 0L;
                    sleepAtEndOfVideo = false;
                    switch (which) {
                        case 1:
                            scheduleSleepTimerMinutes(15);
                            break;
                        case 2:
                            scheduleSleepTimerMinutes(30);
                            break;
                        case 3:
                            scheduleSleepTimerMinutes(45);
                            break;
                        case 4:
                            scheduleSleepTimerMinutes(60);
                            break;
                        case 5:
                            sleepAtEndOfVideo = true;
                            updateStatusBadgesUi();
                            break;
                        case 0:
                        default:
                            updateStatusBadgesUi();
                            showGesturePill(getString(R.string.sleep_timer_cancelled));
                            break;
                    }
                    scheduleChromeHide();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void scheduleSleepTimerMinutes(int minutes) {
        sleepEndAtMillis = System.currentTimeMillis() + minutes * 60_000L;
        updateStatusBadgesUi();
        mainHandler.postDelayed(sleepTickRunnable, 30_000L);
    }

    private void triggerSleepTimerExpiration() {
        mainHandler.removeCallbacks(sleepTickRunnable);
        sleepEndAtMillis = 0L;
        sleepAtEndOfVideo = false;
        updateStatusBadgesUi();
        pausePlayback();
        showGesturePill(getString(R.string.sleep_timer_finished));
    }

    private void showAbLoopDialog() {
        long currentPos = getCurrentPositionMs();
        String currentLabel = VideoDurationFormatter.format(currentPos);
        List<String> items = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        items.add(getString(R.string.ab_set_a, currentLabel));
        actions.add(() -> {
            abLoopStartMs = currentPos;
            if (abLoopEndMs <= abLoopStartMs + 500L) {
                abLoopEndMs = -1L;
            }
            nativeEngine.setProgressIntervalMs(500L);
            updateStatusBadgesUi();
            showGesturePill(getString(R.string.ab_point_a_set, currentLabel));
        });

        items.add(getString(R.string.ab_set_b, currentLabel));
        actions.add(() -> {
            if (abLoopStartMs < 0L) {
                abLoopStartMs = 0L;
            }
            if (currentPos <= abLoopStartMs + 500L) {
                showGesturePill(getString(R.string.ab_invalid_range));
                return;
            }
            abLoopEndMs = currentPos;
            nativeEngine.setProgressIntervalMs(250L);
            updateStatusBadgesUi();
            seekToPosition(abLoopStartMs);
        });

        if (abLoopStartMs >= 0L || abLoopEndMs >= 0L) {
            items.add(getString(R.string.ab_clear));
            actions.add(() -> {
                abLoopStartMs = -1L;
                abLoopEndMs = -1L;
                nativeEngine.setProgressIntervalMs(500L);
                updateStatusBadgesUi();
            });
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.ab_loop_title)
                .setItems(items.toArray(new String[0]), (dialog, which) -> {
                    actions.get(which).run();
                    scheduleChromeHide();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void checkAbLoop(long currentPosMs) {
        if (abLoopStartMs >= 0L && abLoopEndMs > abLoopStartMs && currentPosMs >= abLoopEndMs) {
            seekToPosition(abLoopStartMs);
        }
    }

    private void updateStatusBadgesUi() {
        boolean showSleep = sleepEndAtMillis > 0L || sleepAtEndOfVideo;
        if (sleepAtEndOfVideo) {
            sleepTimerBadge.setText(R.string.sleep_timer_active_end);
            sleepTimerBadge.setVisibility(View.VISIBLE);
        } else if (sleepEndAtMillis > 0L) {
            long remaining = Math.max(0L, sleepEndAtMillis - System.currentTimeMillis());
            int mins = Math.max(1, (int) Math.ceil(remaining / 60_000.0));
            sleepTimerBadge.setText(getString(R.string.sleep_timer_active_min, mins));
            sleepTimerBadge.setVisibility(View.VISIBLE);
        } else {
            sleepTimerBadge.setVisibility(View.GONE);
        }

        boolean showAb = abLoopStartMs >= 0L && abLoopEndMs > abLoopStartMs;
        boolean showLoop = showAb || loopVideo;
        if (showAb) {
            loopBadge.setText(getString(
                    R.string.ab_badge_format,
                    VideoDurationFormatter.format(abLoopStartMs),
                    VideoDurationFormatter.format(abLoopEndMs)));
            loopBadge.setVisibility(View.VISIBLE);
        } else if (loopVideo) {
            loopBadge.setText(R.string.loop_video_active);
            loopBadge.setVisibility(View.VISIBLE);
        } else {
            loopBadge.setVisibility(View.GONE);
        }

        playerStatusBadges.setVisibility((showSleep || showLoop) ? View.VISIBLE : View.GONE);
    }

    private void enterBackgroundAudioMode() {
        if (backgroundAudioMode) {
            return;
        }
        backgroundAudioMode = true;
        backgroundAudioOverlay.setVisibility(View.VISIBLE);

        BackgroundAudioService.setCallback(new BackgroundAudioService.PlaybackCallback() {
            @Override
            public void onTogglePlayPause() {
                mainHandler.post(VideoActivity.this::togglePlayPause);
            }

            @Override
            public void onStopBackgroundAudio() {
                mainHandler.post(() -> exitBackgroundAudioMode(true));
            }
        });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (activeEngine.isVlc()) {
            activeEngine.setVideoTrackEnabled(false);
        } else {
            saveCurrentPosition();
            if (!startVlcFallback()) {
                backgroundAudioMode = false;
                backgroundAudioOverlay.setVisibility(View.GONE);
                BackgroundAudioService.setCallback(null);
                showError();
                return;
            }
        }
        BackgroundAudioService.startOrUpdate(this, currentTitle, isVideoPlaying());
        updatePipParamsIfSupported();
    }

    private void exitBackgroundAudioMode(boolean stopPlayback) {
        if (!backgroundAudioMode) {
            return;
        }
        backgroundAudioMode = false;
        BackgroundAudioService.setCallback(null);
        BackgroundAudioService.stop(this);
        backgroundAudioOverlay.setVisibility(View.GONE);
        if (activeEngine.isVlc()) {
            activeEngine.setVideoTrackEnabled(true);
            activeEngine.updateVideoSurfaces();
        }
        if (stopPlayback) {
            pausePlayback();
        }
        updatePipParamsIfSupported();
    }

    private void launchSubtitlePicker() {
        subtitlePickerLauncher.launch(new String[]{
                "application/x-subrip",
                "text/vtt",
                "text/plain",
                "application/octet-stream",
                "*/*"
        });
    }

    private void onExternalSubtitlePicked(Uri subtitleUri) {
        if (subtitleUri == null) {
            return;
        }
        ioExecutor.execute(() -> {
            String displayName = queryDisplayName(subtitleUri);
            if (displayName == null || displayName.isEmpty()) {
                displayName = "subtitles.srt";
            }
            String safeName = displayName.replaceAll("[^a-zA-Z0-9._-]", "_");
            File cacheFile = new File(getCacheDir(), "ext_sub_" + System.currentTimeMillis() + "_" + safeName);
            boolean copied = false;
            try (InputStream in = getContentResolver().openInputStream(subtitleUri);
                 FileOutputStream out = new FileOutputStream(cacheFile)) {
                if (in != null) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    copied = true;
                }
            } catch (IOException exception) {
                Log.w(TAG, "Unable to copy external subtitle", exception);
            }

            boolean success = copied;
            String finalName = displayName;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    cacheFile.delete();
                    return;
                }
                if (!success) {
                    cacheFile.delete();
                    showGesturePill(getString(R.string.subtitles_load_failed));
                    return;
                }
                tempSubtitleFiles.add(cacheFile);
                pendingExternalSubtitlePath = cacheFile.getAbsolutePath();
                pendingExternalSubtitleName = finalName;
                if (activeEngine.isVlc()) {
                    attachPendingExternalSubtitle();
                } else {
                    saveCurrentPosition();
                    if (!startVlcFallback()) {
                        showGesturePill(getString(R.string.subtitles_load_failed));
                    }
                }
            });
        });
    }

    private void attachPendingExternalSubtitle() {
        MediaPlayer vlcPlayer = activeEngine.getVlcPlayer();
        if (pendingExternalSubtitlePath == null || vlcPlayer == null || vlcPlayer.isReleased()) {
            return;
        }
        boolean attached = vlcPlayer.addSlave(
                IMedia.Slave.Type.Subtitle,
                Uri.fromFile(new File(pendingExternalSubtitlePath)),
                true);
        String name = pendingExternalSubtitleName == null ? "" : pendingExternalSubtitleName;
        pendingExternalSubtitlePath = null;
        pendingExternalSubtitleName = null;
        showGesturePill(attached
                ? getString(R.string.subtitles_loaded, name)
                : getString(R.string.subtitles_load_failed));
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && !cursor.isNull(idx)) {
                    return cursor.getString(idx);
                }
            }
        } catch (RuntimeException ignored) {
        }
        return uri.getLastPathSegment();
    }

    private void showSyncDelayDialog() {
        PlayerDialogs.showSyncDelayDialog(
                this,
                activeEngine.isVlc(),
                activeEngine.getVlcPlayer(),
                () -> {
                    saveCurrentPosition();
                    startVlcFallback();
                },
                this::scheduleChromeHide);
    }

    private void captureCurrentFrame() {
        FrameCaptureHelper.captureAndSave(
                this,
                videoUri,
                getCurrentPositionMs(),
                activeEngine.isVlc() ? null : videoView,
                ioExecutor,
                mainHandler,
                success -> {
                    if (!isFinishing() && !isDestroyed()) {
                        showGesturePill(getString(success
                                ? R.string.screenshot_saved
                                : R.string.screenshot_failed));
                    }
                });
        scheduleChromeHide();
    }

    private void showEqualizerDialog() {
        PlayerDialogs.showEqualizerDialog(
                this,
                equalizerController,
                volumeBoostController,
                () -> {
                    activeEngine.reapplyAudioEffects();
                    updateEqualizerButtonUi();
                },
                this::scheduleChromeHide);
    }

    private void updateEqualizerButtonUi() {
        boolean active = equalizerController.isEnabled() || volumeBoostController.isBoostActive();
        int color = ContextCompat.getColor(this, active ? R.color.library_accent : R.color.white);
        ImageViewCompat.setImageTintList(eqButton, ColorStateList.valueOf(color));
    }

    private void showCastDialog() {
        LibVLC vlc = ensureLibVlc();
        if (vlc == null) {
            showGesturePill(getString(R.string.cast_failed));
            return;
        }
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_cast, null);
        View activeContainer = content.findViewById(R.id.cast_active_container);
        TextView activeName = content.findViewById(R.id.cast_active_name);
        ProgressBar castProgress = content.findViewById(R.id.cast_progress);
        TextView castStatus = content.findViewById(R.id.cast_status_text);
        LinearLayout devicesContainer = content.findViewById(R.id.cast_devices_container);

        if (activeRenderer != null) {
            activeContainer.setVisibility(View.VISIBLE);
            activeName.setText(getString(R.string.cast_connected_to, activeRenderer.displayName));
        }

        Runnable[] refreshDevicesRef = new Runnable[1];
        refreshDevicesRef[0] = () -> {
            List<RendererItem> renderers = castController.getDiscoveredRenderers();
            devicesContainer.removeAllViews();
            if (renderers.isEmpty()) {
                castStatus.setText(R.string.cast_searching);
                castProgress.setVisibility(View.VISIBLE);
            } else {
                castProgress.setVisibility(View.GONE);
                castStatus.setText(R.string.cast_dialog_title);
                for (RendererItem item : renderers) {
                    View row = buildCastDeviceRow(item);
                    row.setOnClickListener(v -> {
                        connectToRenderer(item);
                        if (activeCastDialog != null) {
                            activeCastDialog.dismiss();
                        }
                    });
                    devicesContainer.addView(row);
                }
            }
        };

        content.findViewById(R.id.cast_disconnect_button).setOnClickListener(v -> {
            disconnectRenderer();
            activeContainer.setVisibility(View.GONE);
            if (activeCastDialog != null) {
                activeCastDialog.dismiss();
            }
        });

        castController.startDiscovery(vlc, renderers -> {
            if (activeCastDialog != null && activeCastDialog.isShowing()) {
                refreshDevicesRef[0].run();
            }
        });
        refreshDevicesRef[0].run();

        mainHandler.postDelayed(() -> {
            if (activeCastDialog != null && activeCastDialog.isShowing()
                    && castController.getDiscoveredRenderers().isEmpty()) {
                castProgress.setVisibility(View.GONE);
                castStatus.setText(R.string.cast_no_devices);
            }
        }, 6000L);

        activeCastDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.cast_dialog_title)
                .setView(content)
                .setNegativeButton(R.string.close, null)
                .create();
        activeCastDialog.setOnDismissListener(d -> {
            castController.stopDiscovery();
            activeCastDialog = null;
            scheduleChromeHide();
        });
        activeCastDialog.show();
    }

    private View buildCastDeviceRow(RendererItem item) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dpToPx(52));
        int hPad = dpToPx(8);
        row.setPadding(hPad, dpToPx(6), hPad, dpToPx(6));

        android.util.TypedValue outValue = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
        row.setBackgroundResource(outValue.resourceId);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_cast);
        ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.library_accent_text)));
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dpToPx(24), dpToPx(24));
        row.addView(icon, iconParams);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textParams.setMarginStart(dpToPx(12));
        row.addView(textCol, textParams);

        TextView name = new TextView(this);
        name.setText(item.displayName);
        name.setTextColor(ContextCompat.getColor(this, R.color.library_text_primary));
        name.setTextSize(15f);
        name.setTypeface(null, Typeface.BOLD);
        textCol.addView(name);

        if (item.type != null && !item.type.isEmpty()) {
            TextView type = new TextView(this);
            type.setText(item.type.toUpperCase(Locale.ROOT));
            type.setTextColor(ContextCompat.getColor(this, R.color.library_text_secondary));
            type.setTextSize(12f);
            textCol.addView(type);
        }
        return row;
    }

    private void connectToRenderer(RendererItem item) {
        if (item == null || !item.retain()) {
            showGesturePill(getString(R.string.cast_failed));
            return;
        }
        releaseActiveRenderer();
        activeRenderer = item;
        updateCastUi();

        saveCurrentPosition();
        if (activeEngine.isVlc()) {
            MediaPlayer vlcPlayer = activeEngine.getVlcPlayer();
            vlcEngine.setActiveRenderer(activeRenderer);
            if (vlcPlayer != null && vlcPlayer.setRenderer(activeRenderer) != 0) {
                showGesturePill(getString(R.string.cast_failed));
                disconnectRenderer();
            }
        } else if (!startVlcFallback()) {
            showGesturePill(getString(R.string.cast_failed));
            disconnectRenderer();
        }
    }

    private void disconnectRenderer() {
        vlcEngine.setActiveRenderer(null);
        activeEngine.updateVideoSurfaces();
        releaseActiveRenderer();
        updateCastUi();
        showGesturePill(getString(R.string.cast_disconnected));
    }

    private void releaseActiveRenderer() {
        if (activeRenderer != null) {
            try {
                activeRenderer.release();
            } catch (Exception ignored) {
            }
            activeRenderer = null;
        }
    }

    private void updateCastUi() {
        boolean connected = activeRenderer != null;
        castButton.setImageResource(connected ? R.drawable.ic_cast_connected : R.drawable.ic_cast);
        int tint = ContextCompat.getColor(this, connected ? R.color.library_accent : R.color.white);
        ImageViewCompat.setImageTintList(castButton, ColorStateList.valueOf(tint));
        if (connected) {
            castingOverlay.setVisibility(View.VISIBLE);
            castingDeviceText.setText(getString(
                    R.string.cast_connected_to, activeRenderer.displayName));
        } else {
            castingOverlay.setVisibility(View.GONE);
        }
        updatePipParamsIfSupported();
    }

    private void togglePlayPause() {
        if (!activeEngine.isPrepared()) {
            return;
        }
        if (activeEngine.isPlaying()) {
            pausePlayback();
        } else if (activeEngine.hasEnded()) {
            if (requestAudioFocus()) {
                activeEngine.restartFromBeginning();
            }
        } else if (requestAudioFocus()) {
            activeEngine.play();
        }
        scheduleChromeHide();
    }

    private void pausePlayback() {
        if (holdSpeedActive) {
            holdSpeedActive = false;
            applyPlaybackSpeed();
            scheduleGesturePillHide();
        }
        activeEngine.pause();
        abandonAudioFocus();
        mainHandler.removeCallbacks(hideChromeRunnable);
        showPlayerChrome();
    }

    private void updatePlayStateUi(boolean playing) {
        playPauseButton.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        updateKeepScreenOn(playing);
        if (backgroundAudioMode) {
            BackgroundAudioService.startOrUpdate(this, currentTitle, playing);
        }
        updatePipParamsIfSupported();
    }

    private void updateKeepScreenOn(boolean keepOn) {
        if (keepOn && !backgroundAudioMode) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void seekBy(long deltaMs) {
        long duration = getCurrentDurationMs();
        long current = getCurrentPositionMs();
        long target = Math.max(0L, current + deltaMs);
        if (duration > 0L) {
            target = Math.min(duration, target);
        }
        seekToPosition(target);
        scheduleChromeHide();
    }

    private void seekToPosition(long targetMs) {
        long clamped = Math.max(0L, targetMs);
        playbackPosition = clamped;
        activeEngine.seekTo(clamped);
        updateSeekAndTimeUi(clamped, getCurrentDurationMs());
    }

    private long getCurrentDurationMs() {
        return activeEngine != null ? activeEngine.getDurationMs() : 0L;
    }

    private long getCurrentPositionMs() {
        return activeEngine != null ? activeEngine.getCurrentPositionMs() : playbackPosition;
    }

    private void updateSeekAndTimeUi(long positionMs, long durationMs) {
        currentTimeText.setText(VideoDurationFormatter.format(positionMs));
        totalTimeText.setText(durationMs > 0L ? VideoDurationFormatter.format(durationMs) : "0:00");
        if (durationMs > 0L) {
            int progress = (int) Math.min(1000L, Math.max(0L, positionMs * 1000L / durationMs));
            playerSeek.setProgress(progress);
        } else {
            playerSeek.setProgress(0);
        }
    }

    private void showPersistentPill(String message) {
        mainHandler.removeCallbacks(hideGesturePillRunnable);
        gestureIndicator.setText(message);
        gestureIndicator.setAlpha(1f);
        gestureIndicator.setVisibility(View.VISIBLE);
    }

    private void showGesturePill(String message) {
        mainHandler.removeCallbacks(hideGesturePillRunnable);
        gestureIndicator.setText(message);
        gestureIndicator.setAlpha(1f);
        gestureIndicator.setVisibility(View.VISIBLE);
        scheduleGesturePillHide();
    }

    private void scheduleGesturePillHide() {
        mainHandler.removeCallbacks(hideGesturePillRunnable);
        if (!holdSpeedActive) {
            mainHandler.postDelayed(hideGesturePillRunnable, 750L);
        }
    }

    private void setControlsLocked(boolean locked) {
        controlsLocked = locked;
        if (locked) {
            if (gestureController != null) {
                gestureController.cancelActiveHoldSpeed();
            }
            hidePlayerChrome();
            unlockButton.setAlpha(1f);
            unlockButton.setVisibility(View.VISIBLE);
            showGesturePill(getString(R.string.controls_locked));
            scheduleUnlockHide();
        } else {
            mainHandler.removeCallbacks(hideUnlockRunnable);
            unlockButton.setVisibility(View.GONE);
            showPlayerChrome();
            scheduleChromeHide();
        }
    }

    private void toggleUnlockButton() {
        if (unlockButton.getVisibility() == View.VISIBLE) {
            mainHandler.removeCallbacks(hideUnlockRunnable);
            fadeOutView(unlockButton);
        } else {
            fadeInView(unlockButton);
            scheduleUnlockHide();
        }
    }

    private void scheduleUnlockHide() {
        mainHandler.removeCallbacks(hideUnlockRunnable);
        mainHandler.postDelayed(hideUnlockRunnable, 2500L);
    }

    private void showSpeedDialog() {
        int currentIndex = 2;
        for (int i = 0; i < SPEED_OPTIONS.length; i++) {
            if (Math.abs(playbackSpeed - SPEED_OPTIONS[i]) < 0.01f) {
                currentIndex = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.playback_speed)
                .setSingleChoiceItems(SPEED_LABELS, currentIndex, (dialog, which) -> {
                    playbackSpeed = SPEED_OPTIONS[which];
                    speedButton.setText(SPEED_LABELS[which]);
                    applyPlaybackSpeed();
                    dialog.dismiss();
                    scheduleChromeHide();
                })
                .show();
    }

    private void applyPlaybackSpeed() {
        activeEngine.setSpeed(holdSpeedActive ? 2.0f : playbackSpeed);
    }

    private void cycleScaleMode() {
        if (gestureController != null && gestureController.isZoomed()) {
            gestureController.resetZoom();
        }
        scaleMode = (scaleMode + 1) % 3;
        applyCurrentScaleMode();
        int labelRes;
        switch (scaleMode) {
            case PlaybackEngine.SCALE_FILL:
                labelRes = R.string.scale_fill;
                break;
            case PlaybackEngine.SCALE_STRETCH:
                labelRes = R.string.scale_stretch;
                break;
            case PlaybackEngine.SCALE_FIT:
            default:
                labelRes = R.string.scale_fit;
                break;
        }
        showGesturePill(getString(labelRes));
        scheduleChromeHide();
    }

    private void applyCurrentScaleMode() {
        if (gestureController != null && gestureController.isZoomed()) {
            return;
        }
        activeEngine.setScaleMode(scaleMode, playerRoot.getWidth(), playerRoot.getHeight());
    }

    private void showTracksDialog() {
        PlayerDialogs.showTracksDialog(
                this,
                activeEngine.isVlc(),
                activeEngine.getVlcPlayer(),
                () -> {
                    saveCurrentPosition();
                    startVlcFallback();
                },
                this::launchSubtitlePicker,
                this::showSyncDelayDialog,
                this::scheduleChromeHide);
    }

    private void toggleOrientation() {
        int current = getResources().getConfiguration().orientation;
        if (current == Configuration.ORIENTATION_LANDSCAPE) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
        scheduleChromeHide();
    }

    private boolean isPipSupported() {
        return getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    private Rational computeClampedPipAspectRatio() {
        Rational aspectRatio = new Rational(16, 9);
        if (videoWidth > 0 && videoHeight > 0) {
            float ratio = (float) videoWidth / videoHeight;
            if (ratio >= 0.42f && ratio <= 2.39f) {
                aspectRatio = new Rational(videoWidth, videoHeight);
            } else if (ratio < 0.42f) {
                aspectRatio = new Rational(42, 100);
            } else {
                aspectRatio = new Rational(239, 100);
            }
        }
        return aspectRatio;
    }

    private RemoteAction buildPipRemoteAction(int requestCode, int iconRes, int titleRes, int cmd) {
        Intent intent = new Intent(ACTION_PIP_CONTROL)
                .setPackage(getPackageName())
                .putExtra(EXTRA_PIP_CMD, cmd);
        PendingIntent pending = PendingIntent.getBroadcast(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String label = getString(titleRes);
        return new RemoteAction(Icon.createWithResource(this, iconRes), label, label, pending);
    }

    private PictureInPictureParams buildPipParams() {
        boolean playing = isVideoPlaying();
        boolean hasPlaylist = playlistUris != null && playlistUris.size() > 1 && playlistIndex >= 0;

        List<RemoteAction> actions = new ArrayList<>(3);
        actions.add(buildPipRemoteAction(
                101,
                hasPlaylist ? R.drawable.ic_skip_previous : R.drawable.ic_replay_10,
                hasPlaylist ? R.string.previous_video : R.string.rewind_10,
                PIP_CMD_PREV_OR_REWIND));
        actions.add(buildPipRemoteAction(
                102,
                playing ? R.drawable.ic_pause : R.drawable.ic_play,
                R.string.play_pause,
                PIP_CMD_PLAY_PAUSE));
        actions.add(buildPipRemoteAction(
                103,
                hasPlaylist ? R.drawable.ic_skip_next : R.drawable.ic_forward_10,
                hasPlaylist ? R.string.next_video : R.string.forward_10,
                PIP_CMD_NEXT_OR_FORWARD));

        boolean autoEnter = preferences.isAutoPipEnabled()
                && playing
                && !backgroundAudioMode
                && activeRenderer == null;

        return new PictureInPictureParams.Builder()
                .setAspectRatio(computeClampedPipAspectRatio())
                .setActions(actions)
                .setAutoEnterEnabled(autoEnter)
                .build();
    }

    private void updatePipParamsIfSupported() {
        if (!isPipSupported() || isFinishing() || isDestroyed()) {
            return;
        }
        try {
            setPictureInPictureParams(buildPipParams());
        } catch (RuntimeException ignored) {
        }
    }

    private void enterPipMode() {
        if (!isPipSupported()) {
            return;
        }
        if (backgroundAudioMode) {
            exitBackgroundAudioMode(false);
        }
        if (gestureController != null && gestureController.isZoomed()) {
            gestureController.resetZoom();
            applyCurrentScaleMode();
        }
        enterPictureInPictureMode(buildPipParams());
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (preferences.isAutoPipEnabled()
                && isPipSupported()
                && isVideoPlaying()
                && !isInPictureInPictureMode()
                && !backgroundAudioMode
                && activeRenderer == null) {
            enterPipMode();
        }
    }

    @Override
    public void onPictureInPictureModeChanged(
            boolean isInPictureInPictureMode,
            @NonNull Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            mainHandler.removeCallbacks(hideChromeRunnable);
            playerHeader.setVisibility(View.GONE);
            centerControls.setVisibility(View.GONE);
            playerControls.setVisibility(View.GONE);
            seekPreviewContainer.setVisibility(View.GONE);
            unlockButton.setVisibility(View.GONE);
            overlayStack.setVisibility(View.GONE);
        } else {
            overlayStack.setVisibility(View.VISIBLE);
            if (!controlsLocked) {
                updateStatusBadgesUi();
                showPlayerChrome();
                scheduleChromeHide();
            }
        }
        playerRoot.post(() -> activeEngine.updateVideoSurfaces());
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        playerRoot.post(() -> {
            if (activeEngine != null) {
                activeEngine.setScaleMode(scaleMode, playerRoot.getWidth(), playerRoot.getHeight());
                activeEngine.updateVideoSurfaces();
            }
        });
        SystemBarInsets.setSystemBarsVisible(getWindow(), playerRoot, chromeVisible && !controlsLocked);
    }

    private void showError() {
        mainHandler.removeCallbacks(hideChromeRunnable);
        bufferingSpinner.setVisibility(View.GONE);
        showPlayerChrome();
        errorText.setText(R.string.video_playback_error);
        errorText.setVisibility(View.VISIBLE);
    }

    private void togglePlayerChrome() {
        if (chromeVisible) {
            hidePlayerChrome();
        } else {
            showPlayerChrome();
            scheduleChromeHide();
        }
    }

    private void showPlayerChrome() {
        if (isInPictureInPictureMode() || controlsLocked) {
            return;
        }
        chromeVisible = true;
        fadeInView(playerHeader);
        fadeInView(centerControls);
        fadeInView(playerControls);
        SystemBarInsets.setSystemBarsVisible(getWindow(), playerRoot, true);
    }

    private void hidePlayerChrome() {
        if (isFinishing() || userIsSeeking || isInPictureInPictureMode()) {
            return;
        }
        if (!controlsLocked && !isVideoPlaying()) {
            showPlayerChrome();
            return;
        }
        chromeVisible = false;
        fadeOutView(playerHeader);
        fadeOutView(centerControls);
        fadeOutView(playerControls);
        SystemBarInsets.setSystemBarsVisible(getWindow(), playerRoot, false);
    }

    private void fadeInView(View view) {
        if (view.getVisibility() == View.VISIBLE && view.getAlpha() >= 0.99f) {
            return;
        }
        view.animate().cancel();
        if (view.getVisibility() != View.VISIBLE) {
            view.setAlpha(0f);
            view.setVisibility(View.VISIBLE);
        }
        view.animate().alpha(1f).setDuration(CHROME_ANIM_MS).withEndAction(null).start();
    }

    private void fadeOutView(View view) {
        if (view.getVisibility() != View.VISIBLE) {
            return;
        }
        view.animate().cancel();
        view.animate()
                .alpha(0f)
                .setDuration(CHROME_ANIM_MS)
                .withEndAction(() -> {
                    view.setVisibility(View.GONE);
                    view.setAlpha(1f);
                })
                .start();
    }

    private void scheduleChromeHide() {
        mainHandler.removeCallbacks(hideChromeRunnable);
        if (isVideoPlaying() && !userIsSeeking && !controlsLocked) {
            mainHandler.postDelayed(hideChromeRunnable, CHROME_HIDE_DELAY_MS);
        }
    }

    private boolean isVideoPlaying() {
        return activeEngine != null && activeEngine.isPlaying();
    }

    private void setupAudioFocus() {
        if (audioManager == null) {
            return;
        }
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build();
        audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(this::onAudioFocusChanged)
                .build();
    }

    private boolean requestAudioFocus() {
        if (audioManager == null || audioFocusRequest == null) {
            return true;
        }
        if (hasAudioFocus) {
            return true;
        }
        int result = audioManager.requestAudioFocus(audioFocusRequest);
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return hasAudioFocus;
    }

    private void abandonAudioFocus() {
        if (audioManager != null && audioFocusRequest != null && hasAudioFocus) {
            audioManager.abandonAudioFocusRequest(audioFocusRequest);
            hasAudioFocus = false;
        }
    }

    private void onAudioFocusChanged(int focusChange) {
        switch (focusChange) {
            case AudioManager.AUDIOFOCUS_LOSS:
                resumeOnAudioFocusGain = false;
                hasAudioFocus = false;
                pausePlayback();
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                resumeOnAudioFocusGain = isVideoPlaying();
                pausePlayback();
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                audioDucked = true;
                activeEngine.setDucked(true);
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                audioDucked = false;
                activeEngine.setDucked(false);
                if (resumeOnAudioFocusGain) {
                    resumeOnAudioFocusGain = false;
                    togglePlayPause();
                }
                break;
            default:
                break;
        }
    }

    private void saveCurrentPosition() {
        if (videoUri == null) {
            return;
        }
        long pos = getCurrentPositionMs();
        long duration = getCurrentDurationMs();
        if (pos > 0L) {
            playbackPosition = pos;
        }
        preferences.savePlaybackPosition(videoUri, playbackPosition, duration);
        if (!privateMode && !isNetworkUri(videoUri)) {
            preferences.recordLastPlayed(videoUri, System.currentTimeMillis());
        }
    }

    private void shareVideo() {
        if (videoUri == null || isNetworkUri(videoUri)) {
            return;
        }
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("video/*");
        shareIntent.putExtra(Intent.EXTRA_STREAM, videoUri);
        shareIntent.setClipData(ClipData.newUri(getContentResolver(), getString(R.string.video), videoUri));
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_video)));
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onStart() {
        super.onStart();
        refreshGestureSettings();
        if (!noisyReceiverRegistered) {
            ContextCompat.registerReceiver(
                    this,
                    noisyReceiver,
                    new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
            noisyReceiverRegistered = true;
        }
        if (resumeAfterStop && activeEngine != null && activeEngine.isPrepared() && requestAudioFocus()) {
            activeEngine.play();
            resumeAfterStop = false;
        }
        scheduleChromeHide();
    }

    @Override
    protected void onPause() {
        saveCurrentPosition();
        super.onPause();
    }

    @Override
    protected void onStop() {
        mainHandler.removeCallbacks(hideChromeRunnable);
        if (gestureController != null) {
            gestureController.cancelActiveHoldSpeed();
        }
        saveCurrentPosition();
        boolean keepBackgroundPlaying = isInPictureInPictureMode()
                || activeRenderer != null
                || backgroundAudioMode;
        if (!keepBackgroundPlaying && activeEngine != null) {
            resumeAfterStop = activeEngine.isPlaying();
            activeEngine.pause();
            updateKeepScreenOn(false);
            abandonAudioFocus();
            if (noisyReceiverRegistered) {
                unregisterReceiver(noisyReceiver);
                noisyReceiverRegistered = false;
            }
        }
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        saveCurrentPosition();
        outState.putLong(STATE_POSITION, playbackPosition);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        if (activeCastDialog != null && activeCastDialog.isShowing()) {
            activeCastDialog.dismiss();
        }
        BackgroundAudioService.setCallback(null);
        if (backgroundAudioMode) {
            BackgroundAudioService.stop(this);
        }
        for (File file : tempSubtitleFiles) {
            if (file != null && file.exists()) {
                file.delete();
            }
        }
        tempSubtitleFiles.clear();
        ioExecutor.shutdownNow();
        seekPreviewLoader.shutdown();
        repository.release();
        castController.release();
        releaseActiveRenderer();
        abandonAudioFocus();
        if (noisyReceiverRegistered) {
            unregisterReceiver(noisyReceiver);
            noisyReceiverRegistered = false;
        }
        if (pipReceiverRegistered) {
            unregisterReceiver(pipActionReceiver);
            pipReceiverRegistered = false;
        }
        nativeEngine.release();
        vlcEngine.release();
        synchronized (this) {
            if (libVlc != null) {
                libVlc.release();
                libVlc = null;
            }
        }
        super.onDestroy();
    }
}
