package com.watch5.link.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.watch5.link.MainActivity
import com.watch5.link.R
import com.watch5.link.data.Watch5Repository
import com.watch5.link.protocol.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Smart Hybrid background service: keeps BLE alive for instant watch notifications
 * while syncing health data periodically every 2 hours to preserve battery.
 */
class Watch5KeepAliveService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Connected for instant watch alerts"))

        val repo = Watch5Repository.getInstance(applicationContext)
        scope.launch {
            while (true) {
                if (repo.state.value.connectionState == ConnectionState.CONNECTED) {
                    repo.syncWatchNow()
                } else {
                    repo.autoReconnectIfPossible()
                }
                delay(SYNC_INTERVAL_MS)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Watch Connection",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps Real-link connected to your Realme Watch 5 for notifications"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reallink_mark)
            .setContentTitle("Real-link")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "reallink_ble_channel"
        private const val NOTIFICATION_ID = 1005
        private const val SYNC_INTERVAL_MS = 2L * 60L * 60L * 1000L // 2 hours

        fun start(context: Context) {
            val intent = Intent(context, Watch5KeepAliveService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, Watch5KeepAliveService::class.java))
        }
    }
}
