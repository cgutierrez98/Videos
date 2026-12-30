package com.carlos.videos.player;

import com.carlos.videos.R;
import com.carlos.videos.ui.player.VideoActivity;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

public final class BackgroundAudioService extends Service {
    private static final String TAG = "BackgroundAudioService";
    private static final String CHANNEL_ID = "background_audio";
    private static final int NOTIFICATION_ID = 4102;

    public static final String ACTION_START_OR_UPDATE = "com.carlos.videos.action.BG_AUDIO_UPDATE";
    public static final String ACTION_TOGGLE_PLAY_PAUSE = "com.carlos.videos.action.BG_AUDIO_TOGGLE";
    public static final String ACTION_STOP = "com.carlos.videos.action.BG_AUDIO_STOP";

    private static final String EXTRA_TITLE = "extra_title";
    private static final String EXTRA_PLAYING = "extra_playing";

    public interface PlaybackCallback {
        public void onTogglePlayPause();

        public void onStopBackgroundAudio();
    }

    private static volatile PlaybackCallback callback;
    private static volatile boolean serviceRunning;

    public static void setCallback(@Nullable PlaybackCallback cb) {
        callback = cb;
    }

    public static void startOrUpdate(Context context, String title, boolean playing) {
        String resolvedTitle = (title == null || title.isEmpty())
                ? context.getString(R.string.app_name)
                : title;
        if (serviceRunning) {
            ensureNotificationChannel(context);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.notify(NOTIFICATION_ID, buildNotification(context, resolvedTitle, playing));
                return;
            }
        }
        Intent intent = new Intent(context, BackgroundAudioService.class);
        intent.setAction(ACTION_START_OR_UPDATE);
        intent.putExtra(EXTRA_TITLE, resolvedTitle);
        intent.putExtra(EXTRA_PLAYING, playing);
        try {
            ContextCompat.startForegroundService(context, intent);
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to start foreground service from current state", exception);
        }
    }

    public static void stop(Context context) {
        serviceRunning = false;
        context.stopService(new Intent(context, BackgroundAudioService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ensureNotificationChannel(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            serviceRunning = false;
            PlaybackCallback cb = callback;
            if (cb != null) {
                cb.onStopBackgroundAudio();
            }
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_TOGGLE_PLAY_PAUSE.equals(action)) {
            PlaybackCallback cb = callback;
            if (cb != null) {
                cb.onTogglePlayPause();
            }
            return START_NOT_STICKY;
        }

        String title = intent != null ? intent.getStringExtra(EXTRA_TITLE) : null;
        if (title == null || title.isEmpty()) {
            title = getString(R.string.app_name);
        }
        boolean playing = intent == null || intent.getBooleanExtra(EXTRA_PLAYING, true);
        Notification notification = buildNotification(this, title, playing);
        startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        serviceRunning = true;
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        serviceRunning = false;
        super.onDestroy();
    }

    private static Notification buildNotification(Context context, String title, boolean playing) {
        Intent openIntent = new Intent(context, VideoActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPending = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        PendingIntent togglePending = PendingIntent.getService(
                context,
                1,
                new Intent(context, BackgroundAudioService.class).setAction(ACTION_TOGGLE_PLAY_PAUSE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        PendingIntent stopPending = PendingIntent.getService(
                context,
                2,
                new Intent(context, BackgroundAudioService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        int toggleIcon = playing ? R.drawable.ic_pause : R.drawable.ic_play;
        return new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_headphones)
                .setContentTitle(title)
                .setContentText(context.getString(R.string.background_audio_active))
                .setContentIntent(contentPending)
                .setOngoing(playing)
                .addAction(new Notification.Action.Builder(
                        toggleIcon,
                        context.getString(R.string.play_pause),
                        togglePending).build())
                .addAction(new Notification.Action.Builder(
                        R.drawable.ic_close,
                        context.getString(R.string.bg_audio_stop),
                        stopPending).build())
                .setStyle(new Notification.MediaStyle().setShowActionsInCompactView(0, 1))
                .build();
    }

    private static void ensureNotificationChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.bg_audio_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
