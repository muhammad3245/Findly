package com.findly.app.features.discovery

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.findly.app.MainActivity
import com.findly.app.R
import com.findly.app.services.FindlyNotificationChannels
import com.findly.app.services.SoundActionReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Handles authorized "Under Cushions" finding alerts on the Device:
 * - Identifiable ringtone (with optional gentle-to-loud escalation)
 * - Camera flashlight strobe (when hardware flash is available)
 * - Rhythmic haptic vibration pulse
 * Respects Android Do Not Disturb (DND) and Silent mode—never silently overrides DND.
 */
class AcousticFinderManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _isRinging = MutableStateFlow(false)
    val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

    private val _activeRequester = MutableStateFlow<String?>(null)
    val activeRequester: StateFlow<String?> = _activeRequester.asStateFlow()

    private var player: MediaPlayer? = null
    private var strobeJob: Job? = null
    private var escalateJob: Job? = null
    private var torchCameraId: String? = null
    private var previousDndFilter: Int? = null

    fun startSoundIfAllowed(
        requesterName: String,
        enableFlashlight: Boolean = true,
        enableHaptic: Boolean = true,
        escalating: Boolean = true,
        allowDndOverride: Boolean = false,
        sosMorse: Boolean = false
    ): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        // Respect Do Not Disturb unless the Device owner explicitly granted Policy Access & opted in
        val dndFilter = nm.currentInterruptionFilter
        if (dndFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            dndFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        ) {
            if (allowDndOverride && nm.isNotificationPolicyAccessGranted) {
                previousDndFilter = dndFilter
                runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL) }
            } else {
                showAlertNotification(requesterName, dndBlocked = true)
                return false
            }
        }
        if (am.ringerMode == AudioManager.RINGER_MODE_SILENT && !(allowDndOverride && nm.isNotificationPolicyAccessGranted)) {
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
                if (escalating) setVolume(0.25f, 0.25f) else setVolume(1.0f, 1.0f)
                start()
            }
            player = mp
            _isRinging.value = true
            _activeRequester.value = requesterName
            showAlertNotification(requesterName, dndBlocked = false)

            if (escalating) {
                escalateJob = scope.launch {
                    val steps = listOf(0.35f, 0.55f, 0.75f, 0.90f, 1.0f)
                    for (vol in steps) {
                        delay(1200L)
                        runCatching { player?.setVolume(vol, vol) }
                    }
                }
            }
            if (enableFlashlight) {
                startFlashlightStrobe(sosMorse)
            }
            if (enableHaptic) {
                startVibrationPulse()
            }
            return true
        }
        return false
    }

    fun triggerFlashOnly(requesterName: String) {
        stopSound()
        _isRinging.value = true
        _activeRequester.value = "$requesterName (Flashlight)"
        startFlashlightStrobe()
        scope.launch {
            delay(10_000L)
            stopSound()
        }
    }

    fun triggerVibrateOnly(requesterName: String) {
        stopSound()
        _isRinging.value = true
        _activeRequester.value = "$requesterName (Silent Buzz)"
        startVibrationPulse()
        scope.launch {
            delay(10_000L)
            stopSound()
        }
    }

    fun stopSound() {
        escalateJob?.cancel()
        escalateJob = null
        strobeJob?.cancel()
        strobeJob = null
        setTorchSafe(false)
        stopVibration()

        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        _isRinging.value = false
        _activeRequester.value = null
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        previousDndFilter?.let { prev ->
            if (nm.isNotificationPolicyAccessGranted) {
                runCatching { nm.setInterruptionFilter(prev) }
            }
            previousDndFilter = null
        }
        nm.cancel(NOTIFICATION_ID)
    }

    private fun startFlashlightStrobe(sosMorse: Boolean = false) {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        torchCameraId = runCatching {
            cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull() ?: return

        strobeJob = scope.launch(Dispatchers.Default) {
            if (sosMorse) {
                val sosDurations = listOf(150L, 150L, 150L, 450L, 450L, 450L, 150L, 150L, 150L)
                while (isActive) {
                    for (d in sosDurations) {
                        if (!isActive) break
                        setTorchSafe(true)
                        delay(d)
                        setTorchSafe(false)
                        delay(150L)
                    }
                    delay(700L)
                }
            } else {
                var on = false
                while (isActive) {
                    on = !on
                    setTorchSafe(on)
                    delay(if (on) 220L else 380L)
                }
            }
        }
    }

    private fun setTorchSafe(enabled: Boolean) {
        val id = torchCameraId ?: return
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        runCatching { cm.setTorchMode(id, enabled) }
    }

    @Suppress("DEPRECATION")
    private fun startVibrationPulse() {
        val pattern = longArrayOf(0, 350, 200, 350, 600)
        val effect = VibrationEffect.createWaveform(pattern, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(effect)
        } else {
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            v?.vibrate(effect)
        }
    }

    @Suppress("DEPRECATION")
    private fun stopVibration() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.cancel()
        } else {
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            v?.cancel()
        }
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
            "$requesterName is locating this device (sound + flash + haptic)."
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
                    addAction(0, "Found It — Stop", stopIntent)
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
