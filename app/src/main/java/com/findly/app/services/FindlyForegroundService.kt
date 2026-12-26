package com.findly.app.services

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.findly.app.FindlyApplication
import com.findly.app.MainActivity
import com.findly.app.R

class FindlyForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as FindlyApplication
        when (intent?.action) {
            ACTION_START_SHARING -> {
                val openIntent = PendingIntent.getActivity(
                    this, 0, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(this, FindlyNotificationChannels.CHANNEL_SHARING)
                    .setSmallIcon(R.drawable.ic_tile_radar)
                    .setContentTitle("Findly Sharing Active")
                    .setContentText("Paired Finders can discover this device over BLE and local Wi-Fi.")
                    .setOngoing(true)
                    .setContentIntent(openIntent)
                    .build()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                app.discoveryEngine.startDeviceSharingMode()
            }

            ACTION_STOP_SHARING -> {
                app.discoveryEngine.stopDeviceSharingMode()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    companion object {
        const val ACTION_START_SHARING = "com.findly.app.START_SHARING"
        const val ACTION_STOP_SHARING = "com.findly.app.STOP_SHARING"
        private const val NOTIFICATION_ID = 4101

        fun startSharing(context: Context) {
            val intent = Intent(context, FindlyForegroundService::class.java).apply {
                action = ACTION_START_SHARING
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopSharing(context: Context) {
            val intent = Intent(context, FindlyForegroundService::class.java).apply {
                action = ACTION_STOP_SHARING
            }
            context.startService(intent)
        }
    }
}
