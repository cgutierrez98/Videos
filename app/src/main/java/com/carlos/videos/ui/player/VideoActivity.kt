package com.carlos.videos.ui.player

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.format.Formatter
import android.util.Log
import android.util.Rational
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.VideoView
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import com.carlos.videos.R
import com.carlos.videos.data.BookmarkAndStreamStore
import com.carlos.videos.data.LibraryPreferences
import com.carlos.videos.data.VideoRepository
import com.carlos.videos.media.FrameCaptureHelper
import com.carlos.videos.media.SeekPreviewLoader
import com.carlos.videos.player.AudioEqualizerController
import com.carlos.videos.player.BackgroundAudioService
import com.carlos.videos.player.CastController
import com.carlos.videos.player.NativePlaybackEngine
import com.carlos.videos.player.PlaybackEngine
import com.carlos.videos.player.PlayerGestureController
import com.carlos.videos.player.VlcPlaybackEngine
import com.carlos.videos.player.VolumeBoostController
import com.carlos.videos.ui.theme.VideosTheme
import com.carlos.videos.util.SystemBarInsets
import com.carlos.videos.util.VideoDurationFormatter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.RendererItem
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

class VideoActivity : AppCompatActivity() {

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val tempSubtitleFiles = mutableListOf<File>()

    private lateinit var preferences: LibraryPreferences
    private lateinit var bookmarkAndStreamStore: BookmarkAndStreamStore
    private lateinit var repository: VideoRepository
    private lateinit var equalizerController: AudioEqualizerController
    private lateinit var volumeBoostController: VolumeBoostController
    private lateinit var seekPreviewLoader: SeekPreviewLoader
    private lateinit var castController: CastController
    private var gestureController: PlayerGestureController? = null

    private lateinit var videoContainer: FrameLayout
    private lateinit var videoView: VideoView
    private lateinit var vlcLayout: VLCVideoLayout
    private lateinit var nativeEngine: NativePlaybackEngine
    private lateinit var vlcEngine: VlcPlaybackEngine
    private var activeEngine: PlaybackEngine? = null
    private var libVlc: LibVLC? = null

    private lateinit var subtitlePickerLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var notificationPermissionLauncher: ActivityResultLauncher<String>

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private var noisyReceiverRegistered = false
    private var pipReceiverRegistered = false

    private var videoUri: Uri? = null
    private var currentTitle: String? = null
    private var currentSizeBytes = -1L
    private var playlistUris: ArrayList<String>? = null
    private var playlistTitles: ArrayList<String>? = null
    private var playlistSizes: LongArray? = null
    private var playlistIndex = -1
    private var autoAdvance = false
    private var privateMode = false

    private var resumeAfterStop = false
    private var resumeOnAudioFocusGain = false
    private var playbackPosition = 0L
    private var videoWidth = 0
    private var videoHeight = 0

    private var userIsSeeking = false
    private var chromeVisible = true
    private var controlsLocked = false
    private var scaleMode = PlaybackEngine.SCALE_FIT
    private var playbackSpeed = 1.0f
    private var holdSpeedActive = false
    private var audioDucked = false
    private var seekStepSeconds = 10
    private var swapBrightnessVolume = false

    private var loopVideo = false
    private var abLoopStartMs = -1L
    private var abLoopEndMs = -1L
    private var sleepEndAtMillis = 0L
    private var sleepAtEndOfVideo = false
    private var backgroundAudioMode = false
    private var pendingExternalSubtitlePath: String? = null
    private var pendingExternalSubtitleName: String? = null

    private var activeRenderer: RendererItem? = null
    private var activeCastDialog: AlertDialog? = null

    private var uiState by mutableStateOf(PlayerUiState())

    private val hideChromeRunnable = Runnable { hidePlayerChrome() }
    private val hideUnlockRunnable = Runnable {
        if (controlsLocked) uiState = uiState.copy(showUnlockButton = false)
    }
    private val hideGesturePillRunnable = Runnable {
        if (!holdSpeedActive) uiState = uiState.copy(gesturePillText = "")
    }
    private val sleepTickRunnable = object : Runnable {
        override fun run() {
            if (sleepEndAtMillis <= 0L || isFinishing || isDestroyed) return
            val remaining = sleepEndAtMillis - System.currentTimeMillis()
            if (remaining <= 0L) {
                triggerSleepTimerExpiration()
                return
            }
            updateStatusBadgesUi()
            mainHandler.postDelayed(this, remaining.coerceAtMost(30_000L))
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY == intent.action && activeRenderer == null) {
                pausePlayback()
            }
        }
    }

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (ACTION_PIP_CONTROL != intent.action || !isInPictureInPictureMode) return
            when (intent.getIntExtra(EXTRA_PIP_CMD, 0)) {
                PIP_CMD_PLAY_PAUSE -> togglePlayPause()
                PIP_CMD_PREV_OR_REWIND -> if (hasPrevInPlaylist()) playPlaylistRelative(-1) else seekBy(-seekStepSeconds * 1000L)
                PIP_CMD_NEXT_OR_FORWARD -> if (hasNextInPlaylist()) playPlaylistRelative(1) else seekBy(seekStepSeconds * 1000L)
            }
        }
    }

    private val engineListener = object : PlaybackEngine.Listener {
        override fun onPrepared(durationMs: Long, width: Int, height: Int) {
            if (isFinishing || isDestroyed) return
            videoWidth = width
            videoHeight = height
            uiState = uiState.copy(isBuffering = false, hasError = false, durationMs = durationMs)
            if (requestAudioFocus()) activeEngine?.play() else updatePlayStateUi(false)
            showPlayerChrome()
            scheduleChromeHide()
        }

        override fun onPlaying() {
            if (isFinishing || isDestroyed) return
            uiState = uiState.copy(isBuffering = false, hasError = false)
            if (activeEngine?.isVlc == true && pendingExternalSubtitlePath != null) {
                attachPendingExternalSubtitle()
            }
            updatePlayStateUi(true)
            scheduleChromeHide()
        }

        override fun onPaused() {
            if (isFinishing || isDestroyed) return
            uiState = uiState.copy(isBuffering = false)
            updatePlayStateUi(false)
            mainHandler.removeCallbacks(hideChromeRunnable)
            showPlayerChrome()
        }

        override fun onDurationChanged(durationMs: Long) {
            if (isFinishing || isDestroyed || durationMs <= 0L) return
            val uri = videoUri
            if (uri != null && !isNetworkUri(uri)) {
                preferences.saveLearnedDuration(uri.toString(), durationMs)
            }
            uiState = uiState.copy(durationMs = durationMs)
        }

        override fun onProgress(positionMs: Long, durationMs: Long) {
            if (isFinishing || isDestroyed || userIsSeeking) return
            playbackPosition = positionMs
            uiState = uiState.copy(currentPositionMs = positionMs, durationMs = if (durationMs > 0L) durationMs else uiState.durationMs)
            checkAbLoop(positionMs)
        }

        override fun onCompleted() {
            if (isFinishing || isDestroyed) return
            mainHandler.removeCallbacks(hideChromeRunnable)
            playbackPosition = 0L
            videoUri?.let { preferences.clearPlaybackPosition(it) }
            if (sleepAtEndOfVideo) {
                triggerSleepTimerExpiration()
                return
            }
            if (loopVideo) {
                if (requestAudioFocus()) activeEngine?.restartFromBeginning()
                return
            }
            if (autoAdvance && hasNextInPlaylist()) {
                advanceToNextVideo()
                return
            }
            uiState = uiState.copy(isBuffering = false, currentPositionMs = 0L)
            updatePlayStateUi(false)
            abandonAudioFocus()
            showPlayerChrome()
        }

        override fun onError() {
            if (isFinishing || isDestroyed) return
            if (activeEngine?.isVlc == false && startVlcFallback()) return
            showError()
        }
    }

    private val callbacks = object : PlayerCallbacks {
        override fun onBack() = finish()
        override fun onOpenCast() = showCastDialog()
        override fun onDisconnectCast() = disconnectRenderer()
        override fun onEnterPip() = enterPipMode()
        override fun onMoreMenuAction(actionId: Int) = handleMoreMenuAction(actionId)
        override fun onReturnFromBackgroundAudio() = exitBackgroundAudioMode(false)
        override fun onSleepBadgeClick() = showSleepTimerDialog()
        override fun onLoopBadgeClick() = showAbLoopDialog()
        override fun onPrev() = playPlaylistRelative(-1)
        override fun onNext() = playPlaylistRelative(1)
        override fun onSeekBy(deltaMs: Long) = seekBy(deltaMs)
        override fun onTogglePlayPause() = togglePlayPause()
        override fun onScrubStart(positionMs: Long) {
            userIsSeeking = true
            mainHandler.removeCallbacks(hideChromeRunnable)
            uiState = uiState.copy(
                isScrubbing = true,
                scrubPreviewTimeMs = positionMs,
                scrubPreviewBitmap = null
            )
            requestScrubPreview(positionMs)
        }

        override fun onScrubChange(positionMs: Long) {
            uiState = uiState.copy(scrubPreviewTimeMs = positionMs)
            requestScrubPreview(positionMs)
        }

        override fun onScrubEnd(positionMs: Long) {
            seekPreviewLoader.cancelPending()
            userIsSeeking = false
            uiState = uiState.copy(isScrubbing = false, scrubPreviewBitmap = null)
            seekToPosition(positionMs)
            scheduleChromeHide()
        }

        override fun onLockControls() = setControlsLocked(true)
        override fun onUnlockControls() = setControlsLocked(false)
        override fun onOpenSpeedDialog() = showSpeedDialog()
        override fun onCycleScaleMode() = cycleScaleMode()
        override fun onOpenTracksDialog() = showTracksDialog()
        override fun onOpenEqualizerDialog() = showEqualizerDialog()
        override fun onToggleOrientation() = toggleOrientation()
        override fun onDismissSheet() {
            uiState = uiState.copy(activeSheet = PlayerSheet.NONE)
            scheduleChromeHide()
        }
        override fun onSelectSpeedIndex(index: Int) {
            if (index in SPEED_OPTIONS.indices) {
                playbackSpeed = SPEED_OPTIONS[index]
                uiState = uiState.copy(speedLabel = SPEED_LABELS[index], activeSheet = PlayerSheet.NONE)
                applyPlaybackSpeed()
                scheduleChromeHide()
            }
        }
        override fun onToggleEq(enabled: Boolean) {
            equalizerController.setEnabled(enabled)
            activeEngine?.reapplyAudioEffects()
            syncEqualizerSheetState()
        }
        override fun onSelectEqPreset(preset: Int) {
            equalizerController.setEnabled(true)
            equalizerController.applyPreset(preset)
            activeEngine?.reapplyAudioEffects()
            syncEqualizerSheetState()
        }
        override fun onEqBandChanged(bandIndex: Int, gainDb: Float) {
            if (!equalizerController.isEnabled) equalizerController.setEnabled(true)
            equalizerController.setBandGain(bandIndex, gainDb)
            activeEngine?.reapplyAudioEffects()
            syncEqualizerSheetState()
        }
        override fun onVolumeBoostChanged(percent: Int) {
            volumeBoostController.boostPercent = percent
            activeEngine?.reapplyAudioEffects()
            syncEqualizerSheetState()
        }
        override fun onResetAudio() {
            volumeBoostController.boostPercent = VolumeBoostController.MIN_PERCENT
            equalizerController.resetToFlat()
            activeEngine?.reapplyAudioEffects()
            syncEqualizerSheetState()
        }
        override fun onAdjustAudioDelay(deltaMs: Int) {
            val vlc = activeEngine?.vlcPlayer ?: return
            vlc.audioDelay += deltaMs * 1000L
            syncDelaySheetState()
        }
        override fun onResetAudioDelay() {
            val vlc = activeEngine?.vlcPlayer ?: return
            vlc.audioDelay = 0L
            syncDelaySheetState()
        }
        override fun onAdjustSubDelay(deltaMs: Int) {
            val vlc = activeEngine?.vlcPlayer ?: return
            vlc.spuDelay += deltaMs * 1000L
            syncDelaySheetState()
        }
        override fun onResetSubDelay() {
            val vlc = activeEngine?.vlcPlayer ?: return
            vlc.spuDelay = 0L
            syncDelaySheetState()
        }
        override fun onSwitchToVlcForSync() {
            saveCurrentPosition()
            startVlcFallback()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarInsets.configureEdgeToEdge(window)

        preferences = LibraryPreferences(this)
        bookmarkAndStreamStore = BookmarkAndStreamStore(preferences)
        repository = VideoRepository(this, preferences)
        equalizerController = AudioEqualizerController(preferences)
        volumeBoostController = VolumeBoostController(preferences)
        seekPreviewLoader = SeekPreviewLoader(this)
        castController = CastController(this)
        audioManager = getSystemService(AudioManager::class.java)

        setupActivityLaunchers()
        createVideoViews()
        initPlaybackEngines()
        setupGestureController()
        refreshGestureSettings()
        setupAudioFocus()
        registerPipReceiverIfNeeded()
        updateEqualizerUiFlag()

        val uriValue = extractUriFromIntent(intent)
        if (uriValue.isNullOrEmpty()) {
            finish()
            return
        }
        readPlaylistFromIntent(intent)
        privateMode = intent.getBooleanExtra(EXTRA_PRIVATE_MODE, false)

        setContent {
            VideosTheme(darkTheme = true) {
                PlayerScreen(
                    state = uiState,
                    videoContainer = videoContainer,
                    onAttachSurfaceTouch = { target ->
                        target.setOnTouchListener { _, ev -> gestureController?.onTouchEvent(ev) ?: false }
                    },
                    callbacks = callbacks
                )
            }
        }

        val restoredPos = savedInstanceState?.getLong(STATE_POSITION, -1L) ?: -1L
        loadVideo(
            Uri.parse(uriValue),
            intent.getStringExtra(EXTRA_VIDEO_TITLE),
            intent.getLongExtra(EXTRA_VIDEO_SIZE, -1L),
            restoredPos
        )
    }

    private fun createVideoViews() {
        videoView = VideoView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        }
        vlcLayout = VLCVideoLayout(this).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        videoContainer = FrameLayout(this).apply {
            addView(videoView)
            addView(vlcLayout)
        }
    }

    private fun initPlaybackEngines() {
        nativeEngine = NativePlaybackEngine(
            videoView,
            mainHandler,
            equalizerController,
            volumeBoostController,
            engineListener
        ) {
            if (!isFinishing && !isDestroyed && activeEngine === nativeEngine
                && !nativeEngine.isPrepared && !startVlcFallback()
            ) showError()
        }
        vlcEngine = VlcPlaybackEngine(
            contentResolver,
            vlcLayout,
            mainHandler,
            { ensureLibVlc() },
            equalizerController,
            volumeBoostController,
            engineListener
        )
        activeEngine = nativeEngine
    }

    private fun setupGestureController() {
        gestureController = PlayerGestureController(
            this,
            window,
            audioManager,
            videoContainer,
            videoView,
            vlcLayout,
            object : PlayerGestureController.Listener {
                override fun isGestureAllowed(): Boolean = !isInPictureInPictureMode && !userIsSeeking
                override fun isControlsLocked(): Boolean = controlsLocked
                override fun getSeekStepMs(): Int = seekStepSeconds * 1000
                override fun isSwapBrightnessVolume(): Boolean = swapBrightnessVolume

                override fun onSingleTap() {
                    if (controlsLocked) toggleUnlockButton() else togglePlayerChrome()
                }

                override fun onDoubleTapSeek(deltaMs: Int) {
                    seekBy(deltaMs.toLong())
                    val sec = (abs(deltaMs) / 1000f).roundToInt()
                    showGesturePill(
                        getString(
                            if (deltaMs < 0) R.string.seek_backward_dynamic else R.string.seek_forward_dynamic,
                            sec
                        )
                    )
                }

                override fun onHoldSpeedStart() {
                    if (!isVideoPlaying()) return
                    holdSpeedActive = true
                    applyPlaybackSpeed()
                    showPersistentPill(getString(R.string.hold_speed_pill))
                }

                override fun onHoldSpeedEnd() {
                    if (!holdSpeedActive) return
                    holdSpeedActive = false
                    applyPlaybackSpeed()
                    scheduleGesturePillHide()
                }

                override fun onZoomChanged(scale: Float) {
                    uiState = uiState.copy(isZoomed = scale > 1.02f)
                    showGesturePill(getString(R.string.zoom_pill_format, scale))
                }

                override fun onBrightnessChanged(percent: Int) {
                    showGesturePill(getString(R.string.brightness_format, percent))
                }

                override fun onVolumeChanged(percent: Int) {
                    showGesturePill(getString(R.string.volume_format, percent))
                }
            }
        )
        val listener = View.OnTouchListener { _, ev -> gestureController?.onTouchEvent(ev) ?: false }
        videoContainer.setOnTouchListener(listener)
        videoView.setOnTouchListener(listener)
        vlcLayout.setOnTouchListener(listener)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val uriValue = extractUriFromIntent(intent)
        if (uriValue.isNullOrEmpty()) {
            showPlayerChrome()
            scheduleChromeHide()
            return
        }
        saveCurrentPosition()
        setIntent(intent)
        readPlaylistFromIntent(intent)
        privateMode = intent.getBooleanExtra(EXTRA_PRIVATE_MODE, false)
        loadVideo(
            Uri.parse(uriValue),
            intent.getStringExtra(EXTRA_VIDEO_TITLE),
            intent.getLongExtra(EXTRA_VIDEO_SIZE, -1L),
            -1L
        )
    }

    private fun extractUriFromIntent(intent: Intent?): String? {
        intent ?: return null
        if (Intent.ACTION_VIEW == intent.action && intent.data != null) {
            return intent.data.toString()
        }
        return intent.getStringExtra(EXTRA_VIDEO_URI)
    }

    private fun refreshGestureSettings() {
        seekStepSeconds = preferences.seekStepSeconds
        swapBrightnessVolume = preferences.isSwapBrightnessVolume
        uiState = uiState.copy(seekStepSeconds = seekStepSeconds, isPipSupported = isPipSupported())
    }

    private fun setupActivityLaunchers() {
        subtitlePickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument(), this::onExternalSubtitlePicked)
        notificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (backgroundAudioMode) BackgroundAudioService.startOrUpdate(this, currentTitle, isVideoPlaying())
        }
    }

    private fun registerPipReceiverIfNeeded() {
        if (!pipReceiverRegistered && isPipSupported()) {
            ContextCompat.registerReceiver(this, pipActionReceiver, IntentFilter(ACTION_PIP_CONTROL), ContextCompat.RECEIVER_NOT_EXPORTED)
            pipReceiverRegistered = true
        }
    }

    private fun readPlaylistFromIntent(intent: Intent) {
        playlistUris = intent.getStringArrayListExtra(EXTRA_PLAYLIST_URIS)
        playlistTitles = intent.getStringArrayListExtra(EXTRA_PLAYLIST_TITLES)
        playlistSizes = intent.getLongArrayExtra(EXTRA_PLAYLIST_SIZES)
        playlistIndex = intent.getIntExtra(EXTRA_PLAYLIST_INDEX, -1)
        autoAdvance = intent.getBooleanExtra(EXTRA_AUTO_ADVANCE, false)
    }

    private fun hasPrevInPlaylist(): Boolean = playlistUris != null && playlistIndex > 0 && playlistIndex < playlistUris!!.size
    private fun hasNextInPlaylist(): Boolean = playlistUris != null && playlistIndex >= 0 && playlistIndex < playlistUris!!.size - 1

    private fun updatePlaylistUiFlags() {
        val list = playlistUris
        val hasPlaylist = list != null && list.size > 1 && playlistIndex >= 0
        uiState = uiState.copy(
            hasPlaylist = hasPlaylist,
            canPrev = hasPlaylist && playlistIndex > 0,
            canNext = hasPlaylist && playlistIndex < list!!.size - 1
        )
        updatePipParamsIfSupported()
    }

    private fun advanceToNextVideo() {
        if (!hasNextInPlaylist()) return
        val nextIdx = playlistIndex + 1
        val nextTitle = playlistTitles?.getOrNull(nextIdx).orEmpty()
        playPlaylistRelative(1)
        if (nextTitle.isNotEmpty()) showGesturePill(getString(R.string.next_up_format, nextTitle))
    }

    private fun playPlaylistRelative(delta: Int) {
        val list = playlistUris ?: return
        val targetIdx = playlistIndex + delta
        if (targetIdx < 0 || targetIdx >= list.size) return
        saveCurrentPosition()
        playlistIndex = targetIdx
        loadVideo(
            Uri.parse(list[targetIdx]),
            playlistTitles?.getOrNull(targetIdx),
            playlistSizes?.getOrNull(targetIdx) ?: -1L,
            -1L
        )
    }

    private fun loadVideo(uri: Uri, title: String?, sizeBytes: Long, overridePosition: Long) {
        mainHandler.removeCallbacks(hideChromeRunnable)
        seekPreviewLoader.cancelPending()
        gestureController?.cancelActiveHoldSpeed()
        gestureController?.resetZoom()
        holdSpeedActive = false
        activeEngine?.release()

        videoWidth = 0
        videoHeight = 0
        abLoopStartMs = -1L
        abLoopEndMs = -1L
        nativeEngine.setProgressIntervalMs(500L)

        videoUri = uri
        val networkStream = isNetworkUri(uri)
        currentTitle = title ?: if (networkStream) BookmarkAndStreamStore.deriveStreamTitle(uri.toString()) else null
        currentSizeBytes = sizeBytes
        playbackPosition = if (overridePosition >= 0L) overridePosition else preferences.getPlaybackPosition(uri)
        if (!privateMode && !networkStream) {
            preferences.recordLastPlayed(uri, System.currentTimeMillis())
        }

        val details = when {
            networkStream -> uri.host?.uppercase(Locale.ROOT) ?: "STREAM"
            currentSizeBytes >= 0L -> Formatter.formatFileSize(this, currentSizeBytes)
            else -> ""
        }

        uiState = uiState.copy(
            title = currentTitle ?: getString(R.string.app_name),
            details = details,
            isBuffering = true,
            hasError = false,
            isNetworkStream = networkStream,
            isZoomed = false,
            isScrubbing = false,
            scrubPreviewBitmap = null,
            currentPositionMs = 0L,
            durationMs = 0L
        )
        updatePlaylistUiFlags()
        updateStatusBadgesUi()
        showPlayerChrome()

        if (!networkStream && (currentTitle == null || currentSizeBytes < 0L)) {
            ioExecutor.execute {
                val metadata = repository.querySingleMetadata(uri)
                mainHandler.post {
                    if (isFinishing || isDestroyed || uri != videoUri) return@post
                    if (currentTitle == null) {
                        currentTitle = metadata.title
                        uiState = uiState.copy(title = currentTitle ?: getString(R.string.app_name))
                    }
                    if (currentSizeBytes < 0L && metadata.sizeBytes >= 0L) {
                        currentSizeBytes = metadata.sizeBytes
                        uiState = uiState.copy(details = Formatter.formatFileSize(this, currentSizeBytes))
                    }
                    if (activeEngine === nativeEngine && !nativeEngine.isPrepared && isVlcFormat(currentTitle)) {
                        nativeEngine.cancelFallbackTimeout()
                        if (!startVlcFallback()) showError()
                    }
                }
            }
        }

        if (networkStream || activeRenderer != null || backgroundAudioMode || isVlcFormat(currentTitle)) {
            if (!startVlcFallback()) showError()
            return
        }

        vlcLayout.visibility = View.GONE
        activeEngine = nativeEngine
        activeEngine?.setSpeed(playbackSpeed)
        activeEngine?.setScaleMode(scaleMode, videoContainer.width, videoContainer.height)
        activeEngine?.setDucked(audioDucked)
        activeEngine?.load(uri, playbackPosition, false)
    }

    @Synchronized
    private fun ensureLibVlc(): LibVLC? {
        if (libVlc == null || libVlc!!.isReleased) {
            libVlc = try {
                LibVLC(this, ArrayList())
            } catch (e: Throwable) {
                Log.w(TAG, "Unable to initialize LibVLC", e)
                null
            }
        }
        return libVlc
    }

    private fun startVlcFallback(): Boolean {
        if (activeEngine === vlcEngine && vlcEngine.isPrepared) return false
        nativeEngine.release()
        activeEngine = vlcEngine
        uiState = uiState.copy(isBuffering = true)
        vlcEngine.setActiveRenderer(activeRenderer)
        vlcEngine.setVideoTrackEnabled(!backgroundAudioMode)
        vlcEngine.setSpeed(if (holdSpeedActive) 2.0f else playbackSpeed)
        vlcEngine.setScaleMode(scaleMode, videoContainer.width, videoContainer.height)
        vlcEngine.setDucked(audioDucked)
        val uri = videoUri ?: return false
        if (!vlcEngine.load(uri, playbackPosition, isNetworkUri(uri))) return false
        if (requestAudioFocus()) vlcEngine.play()
        else {
            uiState = uiState.copy(isBuffering = false)
            updatePlayStateUi(false)
        }
        return true
    }

    private fun requestScrubPreview(positionMs: Long) {
        val uri = videoUri ?: return
        if (!SeekPreviewLoader.supportsPreview(uri)) return
        seekPreviewLoader.requestPreview(uri, positionMs) { bitmap ->
            if (userIsSeeking) uiState = uiState.copy(scrubPreviewBitmap = bitmap)
        }
    }

    private fun handleMoreMenuAction(id: Int) {
        when (id) {
            1 -> enterBackgroundAudioMode()
            2 -> showSleepTimerDialog()
            3 -> {
                loopVideo = !loopVideo
                updateStatusBadgesUi()
                if (loopVideo) showGesturePill(getString(R.string.loop_video_active))
            }
            4 -> showAbLoopDialog()
            5 -> subtitlePickerLauncher.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain", "application/octet-stream", "*/*"))
            6 -> showSyncDelaySheet()
            7 -> shareVideo()
            8 -> showBookmarksDialog()
            9 -> captureCurrentFrame()
            10 -> {
                gestureController?.resetZoom()
                uiState = uiState.copy(isZoomed = false)
                applyCurrentScaleMode()
                showGesturePill(getString(R.string.zoom_pill_format, 1.0f))
            }
        }
    }

    private fun showBookmarksDialog() {
        val uri = videoUri ?: return
        PlayerDialogs.showBookmarksDialog(
            this,
            bookmarkAndStreamStore,
            uri.toString(),
            getCurrentPositionMs(),
            object : PlayerDialogs.BookmarkCallbacks {
                override fun onSeekTo(positionMs: Long) = seekToPosition(positionMs)
                override fun onShowMessage(message: String) = showGesturePill(message)
            }
        ) { scheduleChromeHide() }
    }

    private fun showSleepTimerDialog() {
        val options = arrayOf(
            getString(R.string.sleep_timer_off),
            getString(R.string.sleep_timer_15),
            getString(R.string.sleep_timer_30),
            getString(R.string.sleep_timer_45),
            getString(R.string.sleep_timer_60),
            getString(R.string.sleep_timer_end_video)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sleep_timer)
            .setItems(options) { _, which ->
                mainHandler.removeCallbacks(sleepTickRunnable)
                sleepEndAtMillis = 0L
                sleepAtEndOfVideo = false
                when (which) {
                    1 -> scheduleSleepTimerMinutes(15)
                    2 -> scheduleSleepTimerMinutes(30)
                    3 -> scheduleSleepTimerMinutes(45)
                    4 -> scheduleSleepTimerMinutes(60)
                    5 -> { sleepAtEndOfVideo = true; updateStatusBadgesUi() }
                    else -> { updateStatusBadgesUi(); showGesturePill(getString(R.string.sleep_timer_cancelled)) }
                }
                scheduleChromeHide()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun scheduleSleepTimerMinutes(minutes: Int) {
        sleepEndAtMillis = System.currentTimeMillis() + minutes * 60_000L
        updateStatusBadgesUi()
        mainHandler.postDelayed(sleepTickRunnable, 30_000L)
    }

    private fun triggerSleepTimerExpiration() {
        mainHandler.removeCallbacks(sleepTickRunnable)
        sleepEndAtMillis = 0L
        sleepAtEndOfVideo = false
        updateStatusBadgesUi()
        pausePlayback()
        showGesturePill(getString(R.string.sleep_timer_finished))
    }

    private fun showAbLoopDialog() {
        val pos = getCurrentPositionMs()
        val label = VideoDurationFormatter.format(pos)
        val items = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()

        items.add(getString(R.string.ab_set_a, label))
        actions.add {
            abLoopStartMs = pos
            if (abLoopEndMs <= abLoopStartMs + 500L) abLoopEndMs = -1L
            nativeEngine.setProgressIntervalMs(500L)
            updateStatusBadgesUi()
            showGesturePill(getString(R.string.ab_point_a_set, label))
        }
        items.add(getString(R.string.ab_set_b, label))
        actions.add {
            if (abLoopStartMs < 0L) abLoopStartMs = 0L
            if (pos <= abLoopStartMs + 500L) {
                showGesturePill(getString(R.string.ab_invalid_range))
            } else {
                abLoopEndMs = pos
                nativeEngine.setProgressIntervalMs(250L)
                updateStatusBadgesUi()
                seekToPosition(abLoopStartMs)
            }
        }
        if (abLoopStartMs >= 0L || abLoopEndMs >= 0L) {
            items.add(getString(R.string.ab_clear))
            actions.add {
                abLoopStartMs = -1L
                abLoopEndMs = -1L
                nativeEngine.setProgressIntervalMs(500L)
                updateStatusBadgesUi()
            }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ab_loop_title)
            .setItems(items.toTypedArray()) { _, which -> actions[which](); scheduleChromeHide() }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    private fun checkAbLoop(posMs: Long) {
        if (abLoopStartMs >= 0L && abLoopEndMs > abLoopStartMs && posMs >= abLoopEndMs) {
            seekToPosition(abLoopStartMs)
        }
    }

    private fun updateStatusBadgesUi() {
        val sleepText = when {
            sleepAtEndOfVideo -> getString(R.string.sleep_timer_active_end)
            sleepEndAtMillis > 0L -> {
                val rem = (sleepEndAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
                val mins = ceil(rem / 60_000.0).toInt().coerceAtLeast(1)
                getString(R.string.sleep_timer_active_min, mins)
            }
            else -> ""
        }
        val loopText = when {
            abLoopStartMs >= 0L && abLoopEndMs > abLoopStartMs ->
                getString(R.string.ab_badge_format, VideoDurationFormatter.format(abLoopStartMs), VideoDurationFormatter.format(abLoopEndMs))
            loopVideo -> getString(R.string.loop_video_active)
            else -> ""
        }
        val engineBadge = when {
            activeEngine?.isVlc == true -> "VLC"
            activeEngine != null -> "NATIVE"
            else -> ""
        }
        val bookmarks = videoUri?.toString()?.let { key ->
            bookmarkAndStreamStore.getBookmarks(key).map { it.positionMs }
        } ?: emptyList()
        uiState = uiState.copy(
            sleepBadgeText = sleepText,
            loopBadgeText = loopText,
            loopVideo = loopVideo,
            engineLabel = engineBadge,
            abStartMs = abLoopStartMs,
            abEndMs = abLoopEndMs,
            bookmarkPositionsMs = bookmarks
        )
    }

    private fun enterBackgroundAudioMode() {
        if (backgroundAudioMode) return
        backgroundAudioMode = true
        uiState = uiState.copy(backgroundAudioActive = true)
        BackgroundAudioService.setCallback(object : BackgroundAudioService.PlaybackCallback {
            override fun onTogglePlayPause() { mainHandler.post { togglePlayPause() } }
            override fun onStopBackgroundAudio() { mainHandler.post { exitBackgroundAudioMode(true) } }
        })
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (activeEngine?.isVlc == true) {
            activeEngine?.setVideoTrackEnabled(false)
        } else {
            saveCurrentPosition()
            if (!startVlcFallback()) {
                backgroundAudioMode = false
                uiState = uiState.copy(backgroundAudioActive = false)
                BackgroundAudioService.setCallback(null)
                showError()
                return
            }
        }
        BackgroundAudioService.startOrUpdate(this, currentTitle, isVideoPlaying())
        updatePipParamsIfSupported()
    }

    private fun exitBackgroundAudioMode(stopPlayback: Boolean) {
        if (!backgroundAudioMode) return
        backgroundAudioMode = false
        BackgroundAudioService.setCallback(null)
        BackgroundAudioService.stop(this)
        uiState = uiState.copy(backgroundAudioActive = false)
        if (activeEngine?.isVlc == true) {
            activeEngine?.setVideoTrackEnabled(true)
            activeEngine?.updateVideoSurfaces()
        }
        if (stopPlayback) pausePlayback()
        updatePipParamsIfSupported()
    }

    private fun onExternalSubtitlePicked(subtitleUri: Uri?) {
        subtitleUri ?: return
        ioExecutor.execute {
            val displayName = queryDisplayName(subtitleUri).ifEmpty { "subtitles.srt" }
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val cacheFile = File(cacheDir, "ext_sub_${System.currentTimeMillis()}_$safeName")
            val copied = try {
                contentResolver.openInputStream(subtitleUri)?.use { input ->
                    FileOutputStream(cacheFile).use { output -> input.copyTo(output) }
                    true
                } ?: false
            } catch (e: IOException) {
                Log.w(TAG, "Unable to copy external subtitle", e)
                false
            }
            mainHandler.post {
                if (isFinishing || isDestroyed) { cacheFile.delete(); return@post }
                if (!copied) { cacheFile.delete(); showGesturePill(getString(R.string.subtitles_load_failed)); return@post }
                tempSubtitleFiles.add(cacheFile)
                pendingExternalSubtitlePath = cacheFile.absolutePath
                pendingExternalSubtitleName = displayName
                if (activeEngine?.isVlc == true) attachPendingExternalSubtitle()
                else {
                    saveCurrentPosition()
                    if (!startVlcFallback()) showGesturePill(getString(R.string.subtitles_load_failed))
                }
            }
        }
    }

    private fun attachPendingExternalSubtitle() {
        val path = pendingExternalSubtitlePath ?: return
        val vlcPlayer = activeEngine?.vlcPlayer ?: return
        if (vlcPlayer.isReleased) return
        val attached = vlcPlayer.addSlave(IMedia.Slave.Type.Subtitle, Uri.fromFile(File(path)), true)
        val name = pendingExternalSubtitleName.orEmpty()
        pendingExternalSubtitlePath = null
        pendingExternalSubtitleName = null
        showGesturePill(getString(if (attached) R.string.subtitles_loaded else R.string.subtitles_load_failed, name))
    }

    private fun queryDisplayName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !c.isNull(idx)) return c.getString(idx)
                }
            }
        } catch (_: RuntimeException) { }
        return uri.lastPathSegment.orEmpty()
    }

    private fun captureCurrentFrame() {
        val uri = videoUri ?: return
        FrameCaptureHelper.captureAndSave(
            this, uri, getCurrentPositionMs(),
            if (activeEngine?.isVlc == true) null else videoView,
            ioExecutor, mainHandler
        ) { ok ->
            if (!isFinishing && !isDestroyed) {
                showGesturePill(getString(if (ok) R.string.screenshot_saved else R.string.screenshot_failed))
            }
        }
        scheduleChromeHide()
    }

    private fun showEqualizerDialog() {
        syncEqualizerSheetState()
        uiState = uiState.copy(activeSheet = PlayerSheet.EQUALIZER)
    }

    private fun syncEqualizerSheetState() {
        uiState = uiState.copy(
            eqEnabled = equalizerController.isEnabled,
            eqPreset = equalizerController.preset,
            eqBands = equalizerController.bandGains.toList(),
            volumeBoostPercent = volumeBoostController.boostPercent,
            isEqOrBoostActive = equalizerController.isEnabled || volumeBoostController.isBoostActive()
        )
    }

    private fun showSyncDelaySheet() {
        syncDelaySheetState()
        uiState = uiState.copy(activeSheet = PlayerSheet.SYNC_DELAY)
    }

    private fun syncDelaySheetState() {
        val vlc = activeEngine?.vlcPlayer
        val engineBadge = when {
            activeEngine?.isVlc == true -> "VLC"
            activeEngine != null -> "NATIVE"
            else -> ""
        }
        uiState = uiState.copy(
            engineLabel = engineBadge,
            audioDelayMs = if (vlc != null) (vlc.audioDelay / 1000f).toInt() else 0,
            subDelayMs = if (vlc != null) (vlc.spuDelay / 1000f).toInt() else 0
        )
    }

    private fun updateEqualizerUiFlag() {
        uiState = uiState.copy(isEqOrBoostActive = equalizerController.isEnabled || volumeBoostController.isBoostActive())
    }

    private fun showCastDialog() {
        val vlc = ensureLibVlc() ?: run { showGesturePill(getString(R.string.cast_failed)); return }
        val content = LayoutInflater.from(this).inflate(R.layout.dialog_cast, null)
        val activeContainer = content.findViewById<View>(R.id.cast_active_container)
        val activeName = content.findViewById<TextView>(R.id.cast_active_name)
        val castProgress = content.findViewById<ProgressBar>(R.id.cast_progress)
        val castStatus = content.findViewById<TextView>(R.id.cast_status_text)
        val devicesContainer = content.findViewById<LinearLayout>(R.id.cast_devices_container)
        activeRenderer?.let {
            activeContainer.visibility = View.VISIBLE
            activeName.text = getString(R.string.cast_connected_to, it.displayName)
        }
        val refresh = {
            val renderers = castController.discoveredRenderers
            devicesContainer.removeAllViews()
            if (renderers.isEmpty()) {
                castStatus.setText(R.string.cast_searching)
                castProgress.visibility = View.VISIBLE
            } else {
                castProgress.visibility = View.GONE
                castStatus.setText(R.string.cast_dialog_title)
                renderers.forEach { item ->
                    val row = buildCastDeviceRow(item)
                    row.setOnClickListener { connectToRenderer(item); activeCastDialog?.dismiss() }
                    devicesContainer.addView(row)
                }
            }
        }
        content.findViewById<View>(R.id.cast_disconnect_button).setOnClickListener {
            disconnectRenderer()
            activeCastDialog?.dismiss()
        }
        castController.startDiscovery(vlc) { if (activeCastDialog?.isShowing == true) refresh() }
        refresh()
        mainHandler.postDelayed({
            if (activeCastDialog?.isShowing == true && castController.discoveredRenderers.isEmpty()) {
                castProgress.visibility = View.GONE
                castStatus.setText(R.string.cast_no_devices)
            }
        }, 6000L)
        activeCastDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.cast_dialog_title)
            .setView(content)
            .setNegativeButton(R.string.close, null)
            .create()
            .also { d ->
                d.setOnDismissListener { castController.stopDiscovery(); activeCastDialog = null; scheduleChromeHide() }
                d.show()
            }
    }

    private fun buildCastDeviceRow(item: RendererItem): View {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).roundToInt()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            val out = TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
            setBackgroundResource(out.resourceId)
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_cast)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(ContextCompat.getColor(this@VideoActivity, R.color.library_accent_text)))
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(24), dp(24)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = item.displayName
            setTextColor(ContextCompat.getColor(this@VideoActivity, R.color.library_text_primary))
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
        })
        if (!item.type.isNullOrEmpty()) {
            col.addView(TextView(this).apply {
                text = item.type.uppercase(Locale.ROOT)
                setTextColor(ContextCompat.getColor(this@VideoActivity, R.color.library_text_secondary))
                textSize = 12f
            })
        }
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) })
        return row
    }

    private fun connectToRenderer(item: RendererItem) {
        if (!item.retain()) { showGesturePill(getString(R.string.cast_failed)); return }
        releaseActiveRenderer()
        activeRenderer = item
        uiState = uiState.copy(castingDeviceName = item.displayName.orEmpty())
        updatePipParamsIfSupported()
        saveCurrentPosition()
        if (activeEngine?.isVlc == true) {
            vlcEngine.setActiveRenderer(item)
            if (activeEngine?.vlcPlayer?.setRenderer(item) != 0) {
                showGesturePill(getString(R.string.cast_failed))
                disconnectRenderer()
            }
        } else if (!startVlcFallback()) {
            showGesturePill(getString(R.string.cast_failed))
            disconnectRenderer()
        }
    }

    private fun disconnectRenderer() {
        vlcEngine.setActiveRenderer(null)
        activeEngine?.updateVideoSurfaces()
        releaseActiveRenderer()
        uiState = uiState.copy(castingDeviceName = "")
        updatePipParamsIfSupported()
        showGesturePill(getString(R.string.cast_disconnected))
    }

    private fun releaseActiveRenderer() {
        activeRenderer?.let { try { it.release() } catch (_: Exception) { } }
        activeRenderer = null
    }

    private fun togglePlayPause() {
        val engine = activeEngine ?: return
        if (!engine.isPrepared) return
        when {
            engine.isPlaying -> pausePlayback()
            engine.hasEnded() -> if (requestAudioFocus()) engine.restartFromBeginning()
            else -> if (requestAudioFocus()) engine.play()
        }
        scheduleChromeHide()
    }

    private fun pausePlayback() {
        if (holdSpeedActive) {
            holdSpeedActive = false
            applyPlaybackSpeed()
            scheduleGesturePillHide()
        }
        activeEngine?.pause()
        abandonAudioFocus()
        mainHandler.removeCallbacks(hideChromeRunnable)
        showPlayerChrome()
    }

    private fun updatePlayStateUi(playing: Boolean) {
        uiState = uiState.copy(isPlaying = playing)
        if (playing && !backgroundAudioMode) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (backgroundAudioMode) BackgroundAudioService.startOrUpdate(this, currentTitle, playing)
        updatePipParamsIfSupported()
    }

    private fun seekBy(deltaMs: Long) {
        val dur = getCurrentDurationMs()
        val target = (getCurrentPositionMs() + deltaMs).coerceAtLeast(0L).let { if (dur > 0L) it.coerceAtMost(dur) else it }
        seekToPosition(target)
        scheduleChromeHide()
    }

    private fun seekToPosition(targetMs: Long) {
        val clamped = targetMs.coerceAtLeast(0L)
        playbackPosition = clamped
        activeEngine?.seekTo(clamped)
        uiState = uiState.copy(currentPositionMs = clamped)
    }

    private fun getCurrentDurationMs(): Long = activeEngine?.durationMs ?: 0L
    private fun getCurrentPositionMs(): Long = activeEngine?.currentPositionMs ?: playbackPosition
    private fun isVideoPlaying(): Boolean = activeEngine?.isPlaying == true

    private fun showPersistentPill(message: String) {
        mainHandler.removeCallbacks(hideGesturePillRunnable)
        uiState = uiState.copy(gesturePillText = message)
    }

    private fun showGesturePill(message: String) {
        mainHandler.removeCallbacks(hideGesturePillRunnable)
        uiState = uiState.copy(gesturePillText = message)
        scheduleGesturePillHide()
    }

    private fun scheduleGesturePillHide() {
        mainHandler.removeCallbacks(hideGesturePillRunnable)
        if (!holdSpeedActive) mainHandler.postDelayed(hideGesturePillRunnable, 750L)
    }

    private fun setControlsLocked(locked: Boolean) {
        controlsLocked = locked
        if (locked) {
            gestureController?.cancelActiveHoldSpeed()
            hidePlayerChrome()
            uiState = uiState.copy(controlsLocked = true, showUnlockButton = true)
            showGesturePill(getString(R.string.controls_locked))
            scheduleUnlockHide()
        } else {
            mainHandler.removeCallbacks(hideUnlockRunnable)
            uiState = uiState.copy(controlsLocked = false, showUnlockButton = false)
            showPlayerChrome()
            scheduleChromeHide()
        }
    }

    private fun toggleUnlockButton() {
        if (uiState.showUnlockButton) {
            mainHandler.removeCallbacks(hideUnlockRunnable)
            uiState = uiState.copy(showUnlockButton = false)
        } else {
            uiState = uiState.copy(showUnlockButton = true)
            scheduleUnlockHide()
        }
    }

    private fun scheduleUnlockHide() {
        mainHandler.removeCallbacks(hideUnlockRunnable)
        mainHandler.postDelayed(hideUnlockRunnable, 2500L)
    }

    private fun showSpeedDialog() {
        uiState = uiState.copy(activeSheet = PlayerSheet.SPEED)
    }

    private fun applyPlaybackSpeed() {
        activeEngine?.setSpeed(if (holdSpeedActive) 2.0f else playbackSpeed)
    }

    private fun cycleScaleMode() {
        if (gestureController?.isZoomed == true) {
            gestureController?.resetZoom()
            uiState = uiState.copy(isZoomed = false)
        }
        scaleMode = (scaleMode + 1) % 3
        applyCurrentScaleMode()
        val labelRes = when (scaleMode) {
            PlaybackEngine.SCALE_FILL -> R.string.scale_fill
            PlaybackEngine.SCALE_STRETCH -> R.string.scale_stretch
            else -> R.string.scale_fit
        }
        showGesturePill(getString(labelRes))
        scheduleChromeHide()
    }

    private fun applyCurrentScaleMode() {
        if (gestureController?.isZoomed == true) return
        activeEngine?.setScaleMode(scaleMode, videoContainer.width, videoContainer.height)
    }

    private fun showTracksDialog() {
        PlayerDialogs.showTracksDialog(
            this, activeEngine?.isVlc == true, activeEngine?.vlcPlayer,
            { saveCurrentPosition(); startVlcFallback() },
            { subtitlePickerLauncher.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain", "application/octet-stream", "*/*")) },
            { showSyncDelaySheet() },
            { scheduleChromeHide() }
        )
    }

    private fun toggleOrientation() {
        requestedOrientation = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        scheduleChromeHide()
    }

    private fun isPipSupported(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun buildPipParams(): PictureInPictureParams {
        val ratio = if (videoWidth > 0 && videoHeight > 0) {
            val f = videoWidth.toFloat() / videoHeight
            when {
                f < 0.42f -> Rational(42, 100)
                f > 2.39f -> Rational(239, 100)
                else -> Rational(videoWidth, videoHeight)
            }
        } else Rational(16, 9)
        val playing = isVideoPlaying()
        val hasPlaylist = playlistUris != null && playlistUris!!.size > 1 && playlistIndex >= 0
        fun action(req: Int, icon: Int, title: Int, cmd: Int): RemoteAction {
            val pi = PendingIntent.getBroadcast(
                this, req,
                Intent(ACTION_PIP_CONTROL).setPackage(packageName).putExtra(EXTRA_PIP_CMD, cmd),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val label = getString(title)
            return RemoteAction(Icon.createWithResource(this, icon), label, label, pi)
        }
        val autoEnter = preferences.isAutoPipEnabled && playing && !backgroundAudioMode && activeRenderer == null
        return PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(
                listOf(
                    action(101, if (hasPlaylist) R.drawable.ic_skip_previous else R.drawable.ic_replay_10, if (hasPlaylist) R.string.previous_video else R.string.rewind_10, PIP_CMD_PREV_OR_REWIND),
                    action(102, if (playing) R.drawable.ic_pause else R.drawable.ic_play, R.string.play_pause, PIP_CMD_PLAY_PAUSE),
                    action(103, if (hasPlaylist) R.drawable.ic_skip_next else R.drawable.ic_forward_10, if (hasPlaylist) R.string.next_video else R.string.forward_10, PIP_CMD_NEXT_OR_FORWARD)
                )
            )
            .setAutoEnterEnabled(autoEnter)
            .build()
    }

    private fun updatePipParamsIfSupported() {
        if (!isPipSupported() || isFinishing || isDestroyed) return
        try { setPictureInPictureParams(buildPipParams()) } catch (_: RuntimeException) { }
    }

    private fun enterPipMode() {
        if (!isPipSupported()) return
        if (backgroundAudioMode) exitBackgroundAudioMode(false)
        if (gestureController?.isZoomed == true) {
            gestureController?.resetZoom()
            uiState = uiState.copy(isZoomed = false)
            applyCurrentScaleMode()
        }
        enterPictureInPictureMode(buildPipParams())
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (preferences.isAutoPipEnabled && isPipSupported() && isVideoPlaying()
            && !isInPictureInPictureMode && !backgroundAudioMode && activeRenderer == null
        ) enterPipMode()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            mainHandler.removeCallbacks(hideChromeRunnable)
            uiState = uiState.copy(inPipMode = true, isScrubbing = false)
        } else {
            uiState = uiState.copy(inPipMode = false)
            if (!controlsLocked) { showPlayerChrome(); scheduleChromeHide() }
        }
        videoContainer.post { activeEngine?.updateVideoSurfaces() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        videoContainer.post {
            activeEngine?.setScaleMode(scaleMode, videoContainer.width, videoContainer.height)
            activeEngine?.updateVideoSurfaces()
        }
        SystemBarInsets.setSystemBarsVisible(window, videoContainer, chromeVisible && !controlsLocked)
    }

    private fun showError() {
        mainHandler.removeCallbacks(hideChromeRunnable)
        uiState = uiState.copy(isBuffering = false, hasError = true)
        showPlayerChrome()
    }

    private fun togglePlayerChrome() {
        if (chromeVisible) hidePlayerChrome() else { showPlayerChrome(); scheduleChromeHide() }
    }

    private fun showPlayerChrome() {
        if (isInPictureInPictureMode || controlsLocked) return
        chromeVisible = true
        uiState = uiState.copy(chromeVisible = true)
        SystemBarInsets.setSystemBarsVisible(window, videoContainer, true)
    }

    private fun hidePlayerChrome() {
        if (isFinishing || userIsSeeking || isInPictureInPictureMode) return
        if (!controlsLocked && !isVideoPlaying()) { showPlayerChrome(); return }
        chromeVisible = false
        uiState = uiState.copy(chromeVisible = false)
        SystemBarInsets.setSystemBarsVisible(window, videoContainer, false)
    }

    private fun scheduleChromeHide() {
        mainHandler.removeCallbacks(hideChromeRunnable)
        if (isVideoPlaying() && !userIsSeeking && !controlsLocked) {
            mainHandler.postDelayed(hideChromeRunnable, CHROME_HIDE_DELAY_MS)
        }
    }

    private fun setupAudioFocus() {
        val manager = audioManager ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> { resumeOnAudioFocusGain = false; hasAudioFocus = false; pausePlayback() }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { resumeOnAudioFocusGain = isVideoPlaying(); pausePlayback() }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> { audioDucked = true; activeEngine?.setDucked(true) }
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        audioDucked = false
                        activeEngine?.setDucked(false)
                        if (resumeOnAudioFocusGain) { resumeOnAudioFocusGain = false; togglePlayPause() }
                    }
                }
            }
            .build()
        if (manager == null) return
    }

    private fun requestAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        val req = audioFocusRequest ?: return true
        if (hasAudioFocus) return true
        hasAudioFocus = manager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        val req = audioFocusRequest ?: return
        if (hasAudioFocus) { manager.abandonAudioFocusRequest(req); hasAudioFocus = false }
    }

    private fun saveCurrentPosition() {
        val uri = videoUri ?: return
        val pos = getCurrentPositionMs()
        val dur = getCurrentDurationMs()
        if (pos > 0L) playbackPosition = pos
        preferences.savePlaybackPosition(uri, playbackPosition, dur)
        if (!privateMode && !isNetworkUri(uri)) preferences.recordLastPlayed(uri, System.currentTimeMillis())
    }

    private fun shareVideo() {
        val uri = videoUri ?: return
        if (isNetworkUri(uri)) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(contentResolver, getString(R.string.video), uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share_video)))
    }

    override fun onStart() {
        super.onStart()
        refreshGestureSettings()
        if (!noisyReceiverRegistered) {
            ContextCompat.registerReceiver(this, noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
            noisyReceiverRegistered = true
        }
        if (resumeAfterStop && activeEngine?.isPrepared == true && requestAudioFocus()) {
            activeEngine?.play()
            resumeAfterStop = false
        }
        scheduleChromeHide()
    }

    override fun onPause() {
        saveCurrentPosition()
        super.onPause()
    }

    override fun onStop() {
        mainHandler.removeCallbacks(hideChromeRunnable)
        gestureController?.cancelActiveHoldSpeed()
        saveCurrentPosition()
        val keepPlaying = isInPictureInPictureMode || activeRenderer != null || backgroundAudioMode
        if (!keepPlaying) {
            resumeAfterStop = activeEngine?.isPlaying == true
            activeEngine?.pause()
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            abandonAudioFocus()
            if (noisyReceiverRegistered) { unregisterReceiver(noisyReceiver); noisyReceiverRegistered = false }
        }
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        saveCurrentPosition()
        outState.putLong(STATE_POSITION, playbackPosition)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        activeCastDialog?.takeIf { it.isShowing }?.dismiss()
        BackgroundAudioService.setCallback(null)
        if (backgroundAudioMode) BackgroundAudioService.stop(this)
        tempSubtitleFiles.forEach { if (it.exists()) it.delete() }
        tempSubtitleFiles.clear()
        ioExecutor.shutdownNow()
        seekPreviewLoader.shutdown()
        repository.release()
        castController.release()
        releaseActiveRenderer()
        abandonAudioFocus()
        if (noisyReceiverRegistered) { unregisterReceiver(noisyReceiver); noisyReceiverRegistered = false }
        if (pipReceiverRegistered) { unregisterReceiver(pipActionReceiver); pipReceiverRegistered = false }
        nativeEngine.release()
        vlcEngine.release()
        synchronized(this) { libVlc?.release(); libVlc = null }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "VideoActivity"
        const val EXTRA_VIDEO_URI = "com.carlos.videos.extra.VIDEO_URI"
        const val EXTRA_VIDEO_TITLE = "com.carlos.videos.extra.VIDEO_TITLE"
        const val EXTRA_VIDEO_SIZE = "com.carlos.videos.extra.VIDEO_SIZE"
        const val EXTRA_PLAYLIST_URIS = "com.carlos.videos.extra.PLAYLIST_URIS"
        const val EXTRA_PLAYLIST_TITLES = "com.carlos.videos.extra.PLAYLIST_TITLES"
        const val EXTRA_PLAYLIST_SIZES = "com.carlos.videos.extra.PLAYLIST_SIZES"
        const val EXTRA_PLAYLIST_INDEX = "com.carlos.videos.extra.PLAYLIST_INDEX"
        const val EXTRA_AUTO_ADVANCE = "com.carlos.videos.extra.AUTO_ADVANCE"
        const val EXTRA_PRIVATE_MODE = "com.carlos.videos.extra.PRIVATE_MODE"

        private const val ACTION_PIP_CONTROL = "com.carlos.videos.action.PIP_CONTROL"
        private const val EXTRA_PIP_CMD = "pip_cmd"
        private const val PIP_CMD_PREV_OR_REWIND = 1
        private const val PIP_CMD_PLAY_PAUSE = 2
        private const val PIP_CMD_NEXT_OR_FORWARD = 3

        private const val STATE_POSITION = "playback_position"
        private const val CHROME_HIDE_DELAY_MS = 3000L
        private val SPEED_OPTIONS = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        private val SPEED_LABELS = arrayOf("0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x")

        @JvmStatic
        fun isNetworkUri(uri: Uri?): Boolean {
            val scheme = uri?.scheme?.lowercase(Locale.ROOT) ?: return false
            return scheme == "http" || scheme == "https" || scheme == "rtsp" || scheme == "mms"
        }

        @JvmStatic
        fun isVlcFormat(name: String?): Boolean {
            val lower = name?.lowercase(Locale.ROOT) ?: return false
            return listOf(".avi", ".mkv", ".wmv", ".flv", ".divx", ".xvid", ".rmvb", ".ts", ".mpg", ".mpeg", ".vob", ".asf", ".m3u8")
                .any { lower.endsWith(it) }
        }
    }
}
