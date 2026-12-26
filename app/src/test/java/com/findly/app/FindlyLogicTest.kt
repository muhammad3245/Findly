package com.findly.app

import com.findly.app.features.wifi.PairHandshakeRequest
import com.findly.app.features.wifi.PairHandshakeResponse
import com.findly.app.security.FindlyPacket
import com.findly.app.services.DeviceTelemetryPayload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FindlyLogicTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun pairingHandshakeSerializationRoundTrip() {
        val req = PairHandshakeRequest(
            senderId = "ABC12345DEF67890",
            senderName = "Galaxy S25 Ultra",
            senderModel = "Samsung SM-S938U",
            codeOrToken = "A7K9P2"
        )
        val raw = json.encodeToString(req)
        assertTrue(raw.contains("\"PAIR_REQ\""))
        val decoded = json.decodeFromString<PairHandshakeRequest>(raw)
        assertEquals(req, decoded)

        val resp = PairHandshakeResponse(
            accepted = true,
            deviceId = "1122334455667788",
            deviceName = "Hannan",
            modelName = "samsung SM-A155M",
            token = "tok123"
        )
        val respRaw = json.encodeToString(resp)
        val respDecoded = json.decodeFromString<PairHandshakeResponse>(respRaw)
        assertEquals(resp, respDecoded)
    }

    @Test
    fun telemetryAndPacketRoundTrip() {
        val telemetry = DeviceTelemetryPayload(
            deviceId = "1122334455667788",
            deviceName = "Hannan",
            modelName = "SM-A155M",
            batteryPercent = 42,
            bluetoothAvailable = true,
            wifiAvailable = true,
            internetAvailable = true
        )
        val payloadStr = json.encodeToString(telemetry)
        val pkt = FindlyPacket(
            type = "STATUS",
            senderId = "1122334455667788",
            targetId = "ABC12345DEF67890",
            timestampMs = 1700000000000L,
            nonce = "nonce123",
            payloadJson = payloadStr,
            signatureHex = "deadbeef"
        )
        val decodedPkt = json.decodeFromString<FindlyPacket>(json.encodeToString(pkt))
        val decodedTel = json.decodeFromString<DeviceTelemetryPayload>(decodedPkt.payloadJson)
        assertEquals(42, decodedTel.batteryPercent)
        assertEquals("SM-A155M", decodedTel.modelName)
    }
}
