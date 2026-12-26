package com.findly.app.services

import android.content.Context
import android.content.Intent
import com.findly.app.data.ConnectionTimelineEntity
import com.findly.app.data.DiscoveryEventEntity

object DiagnosticsExportHelper {

    fun buildJson(
        capabilities: List<HardwareCapabilityItem>,
        events: List<DiscoveryEventEntity>,
        timeline: List<ConnectionTimelineEntity>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("{")
        sb.appendLine("  \"exportedAtMs\": ${System.currentTimeMillis()},")
        sb.appendLine("  \"capabilities\": [")
        capabilities.forEachIndexed { idx, c ->
            val comma = if (idx < capabilities.lastIndex) "," else ""
            sb.appendLine("    {\"name\": \"${esc(c.name)}\", \"status\": \"${c.status.label}\", \"detail\": \"${esc(c.detail)}\"}$comma")
        }
        sb.appendLine("  ],")
        sb.appendLine("  \"discoveryEvents\": [")
        events.take(50).forEachIndexed { idx, e ->
            val comma = if (idx < events.take(50).lastIndex) "," else ""
            sb.appendLine("    {\"tech\": \"${esc(e.technology)}\", \"status\": \"${esc(e.status)}\", \"rssi\": ${e.signalStrengthDbm ?: "null"}, \"distM\": ${e.distanceMeters ?: "null"}, \"ts\": ${e.timestampMs}}$comma")
        }
        sb.appendLine("  ],")
        sb.appendLine("  \"timeline\": [")
        timeline.take(50).forEachIndexed { idx, t ->
            val comma = if (idx < timeline.take(50).lastIndex) "," else ""
            sb.appendLine("    {\"type\": \"${esc(t.eventType)}\", \"recorded\": ${t.isRecorded}, \"detail\": \"${esc(t.detail)}\", \"ts\": ${t.timestampMs}}$comma")
        }
        sb.appendLine("  ]")
        sb.appendLine("}")
        return sb.toString()
    }

    fun buildCsv(events: List<DiscoveryEventEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("timestamp_ms,technology,status,rssi_dbm,distance_m,notes")
        events.forEach { e ->
            sb.appendLine("${e.timestampMs},\"${esc(e.technology)}\",\"${esc(e.status)}\",${e.signalStrengthDbm ?: ""},${e.distanceMeters ?: ""},\"${esc(e.notes)}\"")
        }
        return sb.toString()
    }

    fun shareText(context: Context, subject: String, content: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, content)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Export Findly Diagnostics"))
    }

    private fun esc(s: String): String = s.replace("\"", "'").replace("\n", " ")
}
