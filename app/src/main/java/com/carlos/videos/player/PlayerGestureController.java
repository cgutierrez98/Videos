package com.carlos.videos.player;

import android.content.Context;
import android.media.AudioManager;
import android.provider.Settings;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowManager;

public final class PlayerGestureController {
    public interface Listener {
        public boolean isGestureAllowed();

        public boolean isControlsLocked();

        public int getSeekStepMs();

        public boolean isSwapBrightnessVolume();

        public void onSingleTap();

        public void onDoubleTapSeek(int deltaMs);

        public void onHoldSpeedStart();

        public void onHoldSpeedEnd();

        public void onZoomChanged(float scale);

        public void onBrightnessChanged(int percent);

        public void onVolumeChanged(int percent);
    }

    private static final float MIN_ZOOM = 1.0f;
    private static final float MAX_ZOOM = 3.0f;
    private static final float ZOOM_EPSILON = 1.02f;

    private final Context context;
    private final Window window;
    private final AudioManager audioManager;
    private final View containerView;
    private final View targetViewA;
    private final View targetViewB;
    private final Listener listener;
    private final GestureDetector gestureDetector;
    private final ScaleGestureDetector scaleDetector;
    private final int touchSlop;

    private float zoomScale = 1.0f;
    private float panX = 0f;
    private float panY = 0f;

    private boolean holdSpeedActive;
    private boolean draggingVertical;
    private boolean draggingLeftSide;
    private boolean panningZoom;
    private float touchStartX;
    private float touchStartY;
    private float lastTouchX;
    private float lastTouchY;
    private float dragStartValue;

    public PlayerGestureController(
            Context context,
            Window window,
            AudioManager audioManager,
            View containerView,
            View targetViewA,
            View targetViewB,
            Listener listener) {
        this.context = context;
        this.window = window;
        this.audioManager = audioManager;
        this.containerView = containerView;
        this.targetViewA = targetViewA;
        this.targetViewB = targetViewB;
        this.listener = listener;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        this.gestureDetector = new GestureDetector(
                context,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(MotionEvent event) {
                        return true;
                    }

                    @Override
                    public boolean onSingleTapConfirmed(MotionEvent event) {
                        listener.onSingleTap();
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(MotionEvent event) {
                        if (!listener.isGestureAllowed() || listener.isControlsLocked()) {
                            return true;
                        }
                        int width = containerView.getWidth();
                        if (width <= 0) {
                            return true;
                        }
                        int step = listener.getSeekStepMs();
                        if (event.getX() < width / 2f) {
                            listener.onDoubleTapSeek(-step);
                        } else {
                            listener.onDoubleTapSeek(step);
                        }
                        return true;
                    }

                    @Override
                    public void onLongPress(MotionEvent event) {
                        if (!listener.isGestureAllowed()
                                || listener.isControlsLocked()
                                || scaleDetector.isInProgress()
                                || draggingVertical
                                || panningZoom
                                || event.getPointerCount() > 1) {
                            return;
                        }
                        holdSpeedActive = true;
                        listener.onHoldSpeedStart();
                    }
                });

        this.scaleDetector = new ScaleGestureDetector(
                context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScaleBegin(ScaleGestureDetector detector) {
                        if (!listener.isGestureAllowed() || listener.isControlsLocked()) {
                            return false;
                        }
                        if (holdSpeedActive) {
                            holdSpeedActive = false;
                            listener.onHoldSpeedEnd();
                        }
                        draggingVertical = false;
                        panningZoom = false;
                        return true;
                    }

                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        float next = zoomScale * detector.getScaleFactor();
                        zoomScale = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, next));
                        if (zoomScale <= ZOOM_EPSILON) {
                            panX = 0f;
                            panY = 0f;
                        } else {
                            clampPan();
                        }
                        applyTransform();
                        listener.onZoomChanged(zoomScale);
                        return true;
                    }
                });
    }

    public float getZoomScale() {
        return zoomScale;
    }

    public boolean isZoomed() {
        return zoomScale > ZOOM_EPSILON;
    }

    public void resetZoom() {
        zoomScale = 1.0f;
        panX = 0f;
        panY = 0f;
        applyTransform();
    }

    public void cancelActiveHoldSpeed() {
        if (holdSpeedActive) {
            holdSpeedActive = false;
            listener.onHoldSpeedEnd();
        }
    }

    public boolean onTouchEvent(MotionEvent event) {
        if (listener.isGestureAllowed() && !listener.isControlsLocked()) {
            scaleDetector.onTouchEvent(event);
        }
        gestureDetector.onTouchEvent(event);

        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (holdSpeedActive) {
                holdSpeedActive = false;
                listener.onHoldSpeedEnd();
            }
            draggingVertical = false;
            panningZoom = false;
            return true;
        }

        if (!listener.isGestureAllowed() || listener.isControlsLocked()) {
            return true;
        }

        if (scaleDetector.isInProgress() || event.getPointerCount() > 1) {
            draggingVertical = false;
            panningZoom = false;
            return true;
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                touchStartX = event.getX();
                touchStartY = event.getY();
                lastTouchX = touchStartX;
                lastTouchY = touchStartY;
                draggingVertical = false;
                panningZoom = false;
                break;

            case MotionEvent.ACTION_MOVE:
                if (holdSpeedActive) {
                    break;
                }
                float dx = event.getX() - touchStartX;
                float dy = event.getY() - touchStartY;

                if (zoomScale > ZOOM_EPSILON) {
                    if (!panningZoom && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                        panningZoom = true;
                        lastTouchX = event.getX();
                        lastTouchY = event.getY();
                    }
                    if (panningZoom) {
                        panX += event.getX() - lastTouchX;
                        panY += event.getY() - lastTouchY;
                        lastTouchX = event.getX();
                        lastTouchY = event.getY();
                        clampPan();
                        applyTransform();
                    }
                    break;
                }

                if (!draggingVertical
                        && Math.abs(dy) > touchSlop * 1.5f
                        && Math.abs(dy) > Math.abs(dx) * 1.3f) {
                    int width = containerView.getWidth();
                    if (width > 0) {
                        draggingVertical = true;
                        boolean leftHalf = touchStartX < width / 2f;
                        draggingLeftSide = listener.isSwapBrightnessVolume() ? !leftHalf : leftHalf;
                        touchStartY = event.getY();
                        if (draggingLeftSide) {
                            dragStartValue = getCurrentBrightness();
                        } else {
                            dragStartValue = getCurrentVolumeRatio();
                        }
                    }
                }
                if (draggingVertical) {
                    int height = containerView.getHeight();
                    if (height > 0) {
                        float delta = (touchStartY - event.getY()) / (height * 0.65f);
                        float newValue = Math.max(0f, Math.min(1f, dragStartValue + delta));
                        if (draggingLeftSide) {
                            applyBrightness(newValue);
                        } else {
                            applyVolume(newValue);
                        }
                    }
                }
                break;

            default:
                break;
        }
        return true;
    }

    private void clampPan() {
        int width = containerView.getWidth();
        int height = containerView.getHeight();
        float maxPanX = width > 0 ? (zoomScale - 1f) * width * 0.5f : 0f;
        float maxPanY = height > 0 ? (zoomScale - 1f) * height * 0.5f : 0f;
        panX = Math.max(-maxPanX, Math.min(maxPanX, panX));
        panY = Math.max(-maxPanY, Math.min(maxPanY, panY));
    }

    private void applyTransform() {
        applyToView(targetViewA);
        applyToView(targetViewB);
    }

    private void applyToView(View target) {
        if (target == null) {
            return;
        }
        target.setScaleX(zoomScale);
        target.setScaleY(zoomScale);
        target.setTranslationX(panX);
        target.setTranslationY(panY);
    }

    private float getCurrentBrightness() {
        WindowManager.LayoutParams lp = window.getAttributes();
        if (lp.screenBrightness >= 0f) {
            return lp.screenBrightness;
        }
        try {
            int sys = Settings.System.getInt(
                    context.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS);
            return Math.max(0.02f, Math.min(1f, sys / 255f));
        } catch (Settings.SettingNotFoundException exception) {
            return 0.5f;
        }
    }

    private void applyBrightness(float value) {
        float clamped = Math.max(0.02f, Math.min(1f, value));
        WindowManager.LayoutParams lp = window.getAttributes();
        lp.screenBrightness = clamped;
        window.setAttributes(lp);
        listener.onBrightnessChanged(Math.round(clamped * 100f));
    }

    private float getCurrentVolumeRatio() {
        if (audioManager == null) {
            return 0.5f;
        }
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (max <= 0) {
            return 0f;
        }
        int current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        return (float) current / max;
    }

    private void applyVolume(float ratio) {
        if (audioManager == null) {
            return;
        }
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (max <= 0) {
            return;
        }
        int target = Math.round(ratio * max);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
        int percent = Math.round((target * 100f) / max);
        listener.onVolumeChanged(percent);
    }
}
