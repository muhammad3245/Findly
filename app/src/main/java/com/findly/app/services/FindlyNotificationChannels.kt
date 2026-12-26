package com.findly.app.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

object FindlyNotificationChannels {
    const val CHANNEL_SHARING = "findly_sharing"
    const val CHANNEL_FINDING = "findly_finding"
    const val CHANNEL_ACOUSTIC = "findly_acoustic"
    const val CHANNEL_ALERTS = "findly_alerts"

    fun createAll(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_SHARING,
                "Device Sharing",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible indicator when this device is actively sharing availability."
            },
            NotificationChannel(
                CHANNEL_FINDING,
                "Active Finding",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Foreground indicator during an active Find Nearby session."
            },
            NotificationChannel(
                CHANNEL_ACOUSTIC,
                "Sound Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Audible alerts when a paired Finder requests Play Sound."
            },
            NotificationChannel(
                CHANNEL_ALERTS,
                "Device Availability Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for device reconnection, low battery, or revoked pairing."
            }
        )
        nm.createNotificationChannels(channels)
    }
}
