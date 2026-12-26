package com.findly.app.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.findly.app.FindlyApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? FindlyApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val settings = app.preferences.settingsFlow.first()
                if (settings.isDeviceSharingEnabled) {
                    LocationSyncWorker.schedule(context, settings.locationIntervalMinutes)
                }
            }
            pendingResult.finish()
        }
    }
}

class SoundActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_STOP_SOUND) {
            val app = context.applicationContext as? FindlyApplication ?: return
            app.discoveryEngine.acousticFinder.stopSound()
        }
    }

    companion object {
        const val ACTION_STOP_SOUND = "com.findly.app.ACTION_STOP_SOUND"
    }
}
