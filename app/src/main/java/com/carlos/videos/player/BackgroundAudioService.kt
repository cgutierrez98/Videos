package com.carlos.videos.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.carlos.videos.R
import com.carlos.videos.ui.player.VideoActivity

class BackgroundAudioService : Service() {
    interface PlaybackCallback {
        fun onTogglePlayPause()
        fun onStopBackgroundAudio()
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (ACTION_STOP == action) {
            serviceRunning = false
            callback?.onStopBackgroundAudio()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (ACTION_TOGGLE_PLAY_PAUSE == action) {
            callback?.onTogglePlayPause()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotEmpty() }
            ?: getString(R.string.app_name)
        val playing = intent?.getBooleanExtra(EXTRA_PLAYING, true) ?: true
        val notification = buildNotification(this, title, playing)
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        serviceRunning = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "BackgroundAudioService"
        private const val CHANNEL_ID = "background_audio"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START_OR_UPDATE = "com.carlos.videos.action.BG_AUDIO_UPDATE"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.carlos.videos.action.BG_AUDIO_TOGGLE"
        const val ACTION_STOP = "com.carlos.videos.action.BG_AUDIO_STOP"

        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_PLAYING = "extra_playing"

        @Volatile
        private var callback: PlaybackCallback? = null

        @Volatile
        private var serviceRunning = false

        @JvmStatic
        fun setCallback(cb: PlaybackCallback?) {
            callback = cb
        }

        @JvmStatic
        fun startOrUpdate(context: Context, title: String?, playing: Boolean) {
            val resolvedTitle = title?.takeIf { it.isNotEmpty() } ?: context.getString(R.string.app_name)
            if (serviceRunning) {
                ensureNotificationChannel(context)
                val manager = context.getSystemService(NotificationManager::class.java)
                if (manager != null) {
                    manager.notify(NOTIFICATION_ID, buildNotification(context, resolvedTitle, playing))
                    return
                }
            }
            val intent = Intent(context, BackgroundAudioService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_TITLE, resolvedTitle)
                putExtra(EXTRA_PLAYING, playing)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Unable to start foreground service from current state", e)
            }
        }

        @JvmStatic
        fun stop(context: Context) {
            serviceRunning = false
            context.stopService(Intent(context, BackgroundAudioService::class.java))
        }

        private fun buildNotification(context: Context, title: String, playing: Boolean): Notification {
            val openIntent = Intent(context, VideoActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val contentPending = PendingIntent.getActivity(
                context, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val togglePending = PendingIntent.getService(
                context, 1,
                Intent(context, BackgroundAudioService::class.java).setAction(ACTION_TOGGLE_PLAY_PAUSE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val stopPending = PendingIntent.getService(
                context, 2,
                Intent(context, BackgroundAudioService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val toggleIcon = if (playing) R.drawable.ic_pause else R.drawable.ic_play
            return Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_headphones)
                .setContentTitle(title)
                .setContentText(context.getString(R.string.background_audio_active))
                .setContentIntent(contentPending)
                .setOngoing(playing)
                .addAction(Notification.Action.Builder(toggleIcon, context.getString(R.string.play_pause), togglePending).build())
                .addAction(Notification.Action.Builder(R.drawable.ic_close, context.getString(R.string.bg_audio_stop), stopPending).build())
                .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1))
                .build()
        }

        private fun ensureNotificationChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.bg_audio_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
            manager.createNotificationChannel(channel)
        }
    }
}
