package com.findly.app.services

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.findly.app.FindlyApplication
import com.findly.app.MainActivity
import com.findly.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FindlyWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as? FindlyApplication ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val devices = app.database.dao().getPairedDevicesOnce()
            val primary = devices.firstOrNull()

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.findly_widget_layout)
                if (primary != null) {
                    views.setTextViewText(R.id.widget_device_name, primary.displayName)
                    val batteryText = primary.lastBatteryPercent?.let { "$it%" } ?: "--%"
                    views.setTextViewText(R.id.widget_battery, batteryText)
                    val seenText = primary.lastSeenMs?.let {
                        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                        "${primary.lastConnectionState.name} • Last seen ${fmt.format(Date(it))}"
                    } ?: primary.lastConnectionState.name
                    views.setTextViewText(R.id.widget_status, seenText)
                } else {
                    views.setTextViewText(R.id.widget_device_name, "No paired device")
                    views.setTextViewText(R.id.widget_battery, "--%")
                    views.setTextViewText(R.id.widget_status, "Open Findly to pair a device")
                }

                val launchIntent = Intent(context, MainActivity::class.java).apply {
                    putExtra(EXTRA_START_ROUTE, "find_nearby")
                }
                val pi = PendingIntent.getActivity(
                    context,
                    appWidgetId,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_find_button, pi)
                views.setOnClickPendingIntent(R.id.widget_root, pi)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
            pending.finish()
        }
    }

    companion object {
        const val EXTRA_START_ROUTE = "start_route"
    }
}
