package com.findly.app.features.location

import com.findly.app.security.FindlyCrypto
import com.findly.app.services.DeviceTelemetryPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional end-to-end encrypted (AES-256-GCM) HTTPS relay client for syncing
 * telemetry & location when devices are not on the same home Wi-Fi network.
 */
class CloudRelayManager(private val crypto: FindlyCrypto) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun pushEncryptedTelemetry(
        relayUrl: String,
        targetDeviceId: String,
        payload: DeviceTelemetryPayload
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(relayUrl.startsWith("https://")) { "Relay URL must use HTTPS for security." }
            val secret = crypto.getSharedSecret(targetDeviceId)
                ?: error("No shared cryptographic secret for this device.")
            val plaintext = json.encodeToString(payload)
            val encrypted = crypto.encryptAesGcm(plaintext, secret)
            val body = """{"senderId":"${crypto.getOrCreateLocalDeviceId()}","targetId":"$targetDeviceId","ciphertext":"$encrypted"}"""

            val conn = (URL(relayUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 5000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) "Encrypted telemetry relayed (HTTP $code)"
            else error("Relay returned HTTP $code")
        }
    }
}
