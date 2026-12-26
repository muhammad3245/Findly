package com.findly.app.features.pairing

import android.app.Activity
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter

/**
 * Optional NFC Tap-to-Pair helper.
 * Reads findly://pair?... URIs from NDEF tags/intents.
 */
object NfcPairingHelper {

    fun isNfcAvailable(activity: Activity): Boolean =
        NfcAdapter.getDefaultAdapter(activity)?.isEnabled == true

    fun buildNdefMessage(pairingUri: String): NdefMessage {
        val record = NdefRecord.createUri(pairingUri)
        return NdefMessage(arrayOf(record))
    }

    fun extractPairingUriFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        val data = intent.dataString
        if (data != null && data.startsWith("findly://pair")) return data
        if (intent.action == NfcAdapter.ACTION_NDEF_DISCOVERED) {
            @Suppress("DEPRECATION")
            val msgs = intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            val firstMsg = msgs?.firstOrNull() as? NdefMessage ?: return null
            for (rec in firstMsg.records) {
                val uri = rec.toUri()?.toString()
                if (uri != null && uri.startsWith("findly://pair")) return uri
            }
        }
        return null
    }
}
