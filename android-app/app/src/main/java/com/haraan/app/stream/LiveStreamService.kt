package com.haraan.app.stream

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.haraan.app.R

/**
 * Keeps the stream's mic running while another screen is open. Android cuts a background app
 * off from the camera and mic unless a foreground service of that type runs; for now this is a
 * microphone service only (the camera type waits on a Play declaration), so keep the streaming
 * screen open and the phone awake to send the picture. The notification
 * says the match is live on YouTube and carries End.
 */
class LiveStreamService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END) {
            LiveStreamEngine.end()
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Microphone only: the camera type needs a Play declaration Haraan has not made
            // yet (see the manifest), so the picture runs while the streaming screen is open.
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(this, title), type)
        }.onFailure {
            // Android refused (no camera/mic permission, or started from the background):
            // never stream without the notification that says we are.
            LiveStreamEngine.end()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // The streamer swiped Haraan away: that ends the stream too, on YouTube as well.
        LiveStreamEngine.end()
        stopSelf()
    }

    companion object {
        private const val NOTIFICATION_ID = 7311
        private const val CHANNEL_ID = "youtube_live"
        private const val ACTION_END = "com.haraan.app.stream.END"
        private const val EXTRA_TITLE = "title"

        fun start(context: Context, title: String) {
            val i = Intent(context, LiveStreamService::class.java).putExtra(EXTRA_TITLE, title)
            runCatching { ContextCompat.startForegroundService(context, i) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LiveStreamService::class.java))
        }

        private fun notification(context: Context, title: String): Notification {
            ensureChannel(context)
            val end = PendingIntent.getService(
                context, 1, Intent(context, LiveStreamService::class.java).setAction(ACTION_END),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val open = PendingIntent.getActivity(
                context, 2,
                LiveStreamActivity.intent(context, LiveStreamEngine.currentMatchId(), title)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle("Live on YouTube")
                .setContentText(title.ifBlank { "Your match is streaming" })
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(open)
                .addAction(0, "End stream", end)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "YouTube Live", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Shown while this phone streams a match to YouTube"
                    }
                )
            }
        }
    }
}
