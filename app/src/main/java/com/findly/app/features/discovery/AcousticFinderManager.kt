package com.findly.app.features.discovery

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.findly.app.MainActivity
import com.findly.app.R
import com.findly.app.services.FindlyNotificationChannels
import com.findly.app.services.SoundActionReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Handles authorized Play Sound requests on the Device.
 * Respects Android Do Not Disturb (DND) and audio focus—never silently overrides DND.
 */
class AcousticFinderManager(private val context: Context) {

    private val _isRinging = MutableStateFlow(false)
    val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

    private val _activeRequester = MutableStateFlow<String?>(null)
    val activeRequester: StateFlow<String?> = _activeRequester.asStateFlow()

    private var player: MediaPlayer? = null

    fun startSoundIfAllowed(requesterName: String): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        // Respect Do Not Disturb
        val dndFilter = nm.currentInterruptionFilter
        if (dndFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            dndFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        ) {
            showAlertNotification(requesterName, dndBlocked = true)
            return false
        }
        if (am.ringerMode == AudioManager.RINGER_MODE_SILENT) {
            showAlertNotification(requesterName, dndBlocked = true)
            return false
        }

        stopSound()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
            player = mp
            _isRinging.value = true
            _activeRequester.value = requesterName
            showAlertNotification(requesterName, dndBlocked = false)
            return true
        }
        return false
    }

    fun stopSound() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        _isRinging.value = false
        _activeRequester.value = null
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID)
    }

    private fun showAlertNotification(requesterName: String, dndBlocked: Boolean) {
        val openIntent = PendingIntent.getActivity(
            context,
            101,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getBroadcast(
            context,
            102,
            Intent(context, SoundActionReceiver::class.java).apply { action = SoundActionReceiver.ACTION_STOP_SOUND },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (dndBlocked) {
            "$requesterName requested a sound alert, muted by Do Not Disturb."
        } else {
            "$requesterName is locating this device."
        }

        val notif = NotificationCompat.Builder(context, FindlyNotificationChannels.CHANNEL_ACOUSTIC)
            .setSmallIcon(R.drawable.ic_tile_radar)
            .setContentTitle("Findly Sound Alert")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .setOngoing(!dndBlocked)
            .apply {
                if (!dndBlocked) {
                    addAction(0, "Stop Sound", stopIntent)
                }
            }
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notif)
    }

    companion object {
        const val NOTIFICATION_ID = 4201
    }
}
