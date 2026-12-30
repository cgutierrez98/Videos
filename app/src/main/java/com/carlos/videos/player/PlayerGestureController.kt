package com.carlos.videos.player

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.Window
import kotlin.math.abs
import kotlin.math.roundToInt

class PlayerGestureController(
    private val context: Context,
    private val window: Window,
    private val audioManager: AudioManager?,
    private val containerView: View,
    private val targetViewA: View?,
    private val targetViewB: View?,
    private val listener: Listener
) {
    interface Listener {
        fun isGestureAllowed(): Boolean
        fun isControlsLocked(): Boolean
        fun getSeekStepMs(): Int
        fun isSwapBrightnessVolume(): Boolean
        fun onSingleTap()
        fun onDoubleTapSeek(deltaMs: Int)
        fun onHoldSpeedStart()
        fun onHoldSpeedEnd()
        fun onZoomChanged(scale: Float)
        fun onBrightnessChanged(percent: Int)
        fun onVolumeChanged(percent: Int)
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    var zoomScale = 1.0f
        private set
    private var panX = 0f
    private var panY = 0f

    private var holdSpeedActive = false
    private var draggingVertical = false
    private var draggingLeftSide = false
    private var panningZoom = false
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var dragStartValue = 0f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                if (!listener.isGestureAllowed() || listener.isControlsLocked()) return false
                if (holdSpeedActive) {
                    holdSpeedActive = false
                    listener.onHoldSpeedEnd()
                }
                draggingVertical = false
                panningZoom = false
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoomScale = (zoomScale * detector.scaleFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
                if (zoomScale <= ZOOM_EPSILON) {
                    panX = 0f
                    panY = 0f
                } else {
                    clampPan()
                }
                applyTransform()
                listener.onZoomChanged(zoomScale)
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                listener.onSingleTap()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!listener.isGestureAllowed() || listener.isControlsLocked()) return true
                val width = containerView.width
                if (width <= 0) return true
                val step = listener.getSeekStepMs()
                listener.onDoubleTapSeek(if (e.x < width / 2f) -step else step)
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (!listener.isGestureAllowed() || listener.isControlsLocked()
                    || scaleDetector.isInProgress || draggingVertical || panningZoom || e.pointerCount > 1
                ) return
                holdSpeedActive = true
                listener.onHoldSpeedStart()
            }
        }
    )

    val isZoomed: Boolean
        get() = zoomScale > ZOOM_EPSILON

    fun resetZoom() {
        zoomScale = 1.0f
        panX = 0f
        panY = 0f
        applyTransform()
    }

    fun cancelActiveHoldSpeed() {
        if (holdSpeedActive) {
            holdSpeedActive = false
            listener.onHoldSpeedEnd()
        }
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (listener.isGestureAllowed() && !listener.isControlsLocked()) {
            scaleDetector.onTouchEvent(event)
        }
        gestureDetector.onTouchEvent(event)

        val action = event.actionMasked
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (holdSpeedActive) {
                holdSpeedActive = false
                listener.onHoldSpeedEnd()
            }
            draggingVertical = false
            panningZoom = false
            return true
        }
        if (!listener.isGestureAllowed() || listener.isControlsLocked()) return true
        if (scaleDetector.isInProgress || event.pointerCount > 1) {
            draggingVertical = false
            panningZoom = false
            return true
        }

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.x
                touchStartY = event.y
                lastTouchX = touchStartX
                lastTouchY = touchStartY
                draggingVertical = false
                panningZoom = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (holdSpeedActive) return true
                val dx = event.x - touchStartX
                val dy = event.y - touchStartY
                if (zoomScale > ZOOM_EPSILON) {
                    if (!panningZoom && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        panningZoom = true
                        lastTouchX = event.x
                        lastTouchY = event.y
                    }
                    if (panningZoom) {
                        panX += event.x - lastTouchX
                        panY += event.y - lastTouchY
                        lastTouchX = event.x
                        lastTouchY = event.y
                        clampPan()
                        applyTransform()
                    }
                    return true
                }
                if (!draggingVertical && abs(dy) > touchSlop * 1.5f && abs(dy) > abs(dx) * 1.3f) {
                    val width = containerView.width
                    if (width > 0) {
                        draggingVertical = true
                        val leftHalf = touchStartX < width / 2f
                        draggingLeftSide = if (listener.isSwapBrightnessVolume()) !leftHalf else leftHalf
                        touchStartY = event.y
                        dragStartValue = if (draggingLeftSide) getCurrentBrightness() else getCurrentVolumeRatio()
                    }
                }
                if (draggingVertical && containerView.height > 0) {
                    val delta = (touchStartY - event.y) / (containerView.height * 0.65f)
                    val newValue = (dragStartValue + delta).coerceIn(0f, 1f)
                    if (draggingLeftSide) applyBrightness(newValue) else applyVolume(newValue)
                }
            }
        }
        return true
    }

    private fun clampPan() {
        val maxPanX = if (containerView.width > 0) (zoomScale - 1f) * containerView.width * 0.5f else 0f
        val maxPanY = if (containerView.height > 0) (zoomScale - 1f) * containerView.height * 0.5f else 0f
        panX = panX.coerceIn(-maxPanX, maxPanX)
        panY = panY.coerceIn(-maxPanY, maxPanY)
    }

    private fun applyTransform() {
        applyToView(targetViewA)
        applyToView(targetViewB)
    }

    private fun applyToView(target: View?) {
        target ?: return
        target.scaleX = zoomScale
        target.scaleY = zoomScale
        target.translationX = panX
        target.translationY = panY
    }

    private fun getCurrentBrightness(): Float {
        val lp = window.attributes
        if (lp.screenBrightness >= 0f) return lp.screenBrightness
        return try {
            val sys = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            (sys / 255f).coerceIn(0.02f, 1f)
        } catch (_: Settings.SettingNotFoundException) {
            0.5f
        }
    }

    private fun applyBrightness(value: Float) {
        val clamped = value.coerceIn(0.02f, 1f)
        val lp = window.attributes
        lp.screenBrightness = clamped
        window.attributes = lp
        listener.onBrightnessChanged((clamped * 100f).roundToInt())
    }

    private fun getCurrentVolumeRatio(): Float {
        val am = audioManager ?: return 0.5f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return if (max <= 0) 0f else am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    private fun applyVolume(ratio: Float) {
        val am = audioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return
        val target = (ratio * max).roundToInt()
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        listener.onVolumeChanged((target * 100f / max).roundToInt())
    }

    companion object {
        private const val MIN_ZOOM = 1.0f
        private const val MAX_ZOOM = 3.0f
        private const val ZOOM_EPSILON = 1.02f
    }
}
