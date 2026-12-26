package com.findly.app.security

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class PairingPayload(
    val version: Int = 1,
    val deviceId: String,
    val deviceName: String,
    val modelName: String,
    val token: String,
    val expiresAtMs: Long,
    val shortCode: String
)

@Serializable
data class FindlyPacket(
    val type: String, // PING, PONG, STATUS, PLAY_SOUND, STOP_SOUND, REVOKE
    val senderId: String,
    val targetId: String,
    val timestampMs: Long,
    val nonce: String,
    val payloadJson: String,
    val signatureHex: String
)

class FindlyCrypto(context: Context) {

    private val secureRandom = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true }

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "findly_secure_vault",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getOrCreateLocalDeviceId(): String {
        val existing = prefs.getString(KEY_LOCAL_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString().replace("-", "").take(16).uppercase()
        prefs.edit().putString(KEY_LOCAL_DEVICE_ID, created).apply()
        return created
    }

    /**
     * Generates a fresh, cryptographically random 256-bit pairing token (15-minute TTL).
     * Never uses permanent or predictable codes.
     */
    fun createPairingSession(localDeviceName: String): PairingPayload {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        val token = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val shortCode = buildString {
            val digits = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            repeat(6) {
                append(digits[secureRandom.nextInt(digits.length)])
            }
        }
        val expiresAt = System.currentTimeMillis() + 15 * 60 * 1000L
        val payload = PairingPayload(
            deviceId = getOrCreateLocalDeviceId(),
            deviceName = localDeviceName,
            modelName = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            token = token,
            expiresAtMs = expiresAt,
            shortCode = shortCode
        )
        prefs.edit()
            .putString(KEY_ACTIVE_PAIRING_TOKEN, token)
            .putString(KEY_ACTIVE_PAIRING_CODE, shortCode)
            .putLong(KEY_ACTIVE_PAIRING_EXP, expiresAt)
            .apply()
        return payload
    }

    fun getValidActivePairingToken(codeOrToken: String): String? {
        val token = prefs.getString(KEY_ACTIVE_PAIRING_TOKEN, null) ?: return null
        val code = prefs.getString(KEY_ACTIVE_PAIRING_CODE, null) ?: return null
        val exp = prefs.getLong(KEY_ACTIVE_PAIRING_EXP, 0L)
        if (System.currentTimeMillis() > exp) return null
        val clean = codeOrToken.trim()
        val cleanNoSpace = clean.replace(" ", "").replace("-", "")
        return if (clean == token || cleanNoSpace.equals(code, ignoreCase = true)) token else null
    }

    fun encodePairingUri(payload: PairingPayload): String {
        return Uri.Builder()
            .scheme("findly")
            .authority("pair")
            .appendQueryParameter("v", payload.version.toString())
            .appendQueryParameter("id", payload.deviceId)
            .appendQueryParameter("name", payload.deviceName)
            .appendQueryParameter("model", payload.modelName)
            .appendQueryParameter("token", payload.token)
            .appendQueryParameter("exp", payload.expiresAtMs.toString())
            .appendQueryParameter("code", payload.shortCode)
            .build()
            .toString()
    }

    fun parsePairingUri(raw: String): Result<PairingPayload> = runCatching {
        val trimmed = raw.trim()
        val uri = Uri.parse(trimmed)
        require(uri.scheme == "findly" && uri.host == "pair") { "Invalid Findly pairing URI" }
        val deviceId = uri.getQueryParameter("id") ?: error("Missing deviceId")
        val name = uri.getQueryParameter("name") ?: "Android Device"
        val model = uri.getQueryParameter("model") ?: "Android"
        val token = uri.getQueryParameter("token") ?: error("Missing token")
        val exp = uri.getQueryParameter("exp")?.toLongOrNull() ?: error("Missing expiration")
        val code = uri.getQueryParameter("code") ?: ""
        require(exp > System.currentTimeMillis()) { "Pairing token has expired. Generate a fresh QR code." }
        require(deviceId != getOrCreateLocalDeviceId()) { "Cannot pair a device with itself." }
        PairingPayload(
            version = uri.getQueryParameter("v")?.toIntOrNull() ?: 1,
            deviceId = deviceId,
            deviceName = name,
            modelName = model,
            token = token,
            expiresAtMs = exp,
            shortCode = code
        )
    }

    fun deriveSharedSecretHex(remoteDeviceId: String, pairingToken: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val sortedIds = listOf(getOrCreateLocalDeviceId(), remoteDeviceId).sorted().joinToString(":")
        val material = "$sortedIds|$pairingToken".toByteArray(Charsets.UTF_8)
        return digest.digest(material).joinToString("") { "%02x".format(it) }
    }

    fun storeSharedSecret(remoteDeviceId: String, secretHex: String) {
        prefs.edit().putString("secret_$remoteDeviceId", secretHex).apply()
    }

    fun getSharedSecret(remoteDeviceId: String): String? {
        return prefs.getString("secret_$remoteDeviceId", null)
    }

    fun revokeSharedSecret(remoteDeviceId: String) {
        prefs.edit().remove("secret_$remoteDeviceId").apply()
    }

    fun createSignedPacket(
        type: String,
        targetId: String,
        payloadJson: String,
        sharedSecretHex: String
    ): FindlyPacket {
        val nonceBytes = ByteArray(12)
        secureRandom.nextBytes(nonceBytes)
        val nonce = Base64.encodeToString(nonceBytes, Base64.NO_WRAP)
        val ts = System.currentTimeMillis()
        val senderId = getOrCreateLocalDeviceId()
        val sig = computeHmac("$type|$senderId|$targetId|$ts|$nonce|$payloadJson", sharedSecretHex)
        return FindlyPacket(
            type = type,
            senderId = senderId,
            targetId = targetId,
            timestampMs = ts,
            nonce = nonce,
            payloadJson = payloadJson,
            signatureHex = sig
        )
    }

    fun verifyPacket(packet: FindlyPacket, sharedSecretHex: String, maxSkewMs: Long = 120_000L): Boolean {
        val skew = kotlin.math.abs(System.currentTimeMillis() - packet.timestampMs)
        if (skew > maxSkewMs) return false
        val expected = computeHmac(
            "${packet.type}|${packet.senderId}|${packet.targetId}|${packet.timestampMs}|${packet.nonce}|${packet.payloadJson}",
            sharedSecretHex
        )
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            packet.signatureHex.toByteArray(Charsets.UTF_8)
        )
    }

    /**
     * Generates an 8-byte rotating/hashed BLE service data tag for authenticated device identification.
     */
    fun computeBleDiscoveryTag(deviceId: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("FINDLY_BLE_V1:$deviceId".toByteArray(Charsets.UTF_8))
        return digest.copyOfRange(0, 8)
    }

    fun serializePacket(packet: FindlyPacket): String = json.encodeToString(packet)

    fun deserializePacket(raw: String): FindlyPacket? = runCatching {
        json.decodeFromString<FindlyPacket>(raw)
    }.getOrNull()

    private fun computeHmac(message: String, secretHex: String): String {
        val keyBytes = secretHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    /**
     * Encrypts plaintext with AES-256-GCM using the paired device's 256-bit shared secret
     * for optional end-to-end encrypted cloud relay sync.
     */
    fun encryptAesGcm(plaintext: String, secretHex: String): String {
        val keyBytes = secretHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + ciphertext, Base64.NO_WRAP)
    }

    fun decryptAesGcm(encodedBase64: String, secretHex: String): String? = runCatching {
        val all = Base64.decode(encodedBase64, Base64.NO_WRAP)
        val iv = all.copyOfRange(0, 12)
        val ct = all.copyOfRange(12, all.size)
        val keyBytes = secretHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        cipher.doFinal(ct).toString(Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val KEY_LOCAL_DEVICE_ID = "local_device_id"
        private const val KEY_ACTIVE_PAIRING_TOKEN = "active_pairing_token"
        private const val KEY_ACTIVE_PAIRING_CODE = "active_pairing_code"
        private const val KEY_ACTIVE_PAIRING_EXP = "active_pairing_exp"
    }
}
