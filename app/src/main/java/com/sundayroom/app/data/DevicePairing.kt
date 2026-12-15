package com.sundayroom.app.data

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class DevicePairingRecord(
    val pairingId: String,
    val householdId: String,
    val deviceId: String,
    val platform: SundayRoomPlatform,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val revokedAtMs: Long? = null
) {
    init {
        requireSafePairingIdentifier(pairingId, "pairingId")
        requireSafePairingIdentifier(householdId, "householdId")
        requireSafePairingIdentifier(deviceId, "deviceId")
        require(createdAtMs >= 0L) { "createdAtMs must not be negative" }
        require(expiresAtMs > createdAtMs) { "expiresAtMs must be after createdAtMs" }
        revokedAtMs?.let {
            require(it >= createdAtMs) { "revokedAtMs must not precede createdAtMs" }
        }
    }

    fun isActiveAt(nowMs: Long): Boolean =
        nowMs >= createdAtMs && nowMs < expiresAtMs && revokedAtMs == null
}

class DevicePairingGrant internal constructor(
    val record: DevicePairingRecord,
    token: CharArray
) {
    private val privateToken = token.copyOf()

    fun <T> withToken(block: (CharArray) -> T): T {
        val requestToken = privateToken.copyOf()
        return try {
            block(requestToken)
        } finally {
            requestToken.fill('\u0000')
        }
    }

    fun clear() {
        privateToken.fill('\u0000')
    }

    override fun toString(): String = "DevicePairingGrant(record=$record)"
}

class InMemoryDevicePairingRegistry(
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val random: SecureRandom = SecureRandom()
) {
    private val records = linkedMapOf<String, StoredPairing>()

    @Synchronized
    fun issue(
        pairingId: String,
        householdId: String,
        deviceId: String,
        platform: SundayRoomPlatform,
        expiresAtMs: Long
    ): DevicePairingGrant {
        require(!records.containsKey(pairingId)) { "pairingId is already in use" }
        val record = DevicePairingRecord(
            pairingId = pairingId,
            householdId = householdId,
            deviceId = deviceId,
            platform = platform,
            createdAtMs = nowMs(),
            expiresAtMs = expiresAtMs
        )
        return storeNew(record)
    }

    @Synchronized
    fun rotate(pairingId: String, expiresAtMs: Long): DevicePairingGrant? {
        val existing = records[pairingId] ?: return null
        if (!existing.record.isActiveAt(nowMs())) return null
        val record = existing.record.copy(
            createdAtMs = nowMs(),
            expiresAtMs = expiresAtMs,
            revokedAtMs = null
        )
        return storeNew(record)
    }

    fun verify(pairingId: String, token: CharArray): Boolean {
        val expectedDigest = synchronized(this) {
            val stored = records[pairingId] ?: return@synchronized null
            if (!stored.record.isActiveAt(nowMs())) return@synchronized null
            stored.digest.copyOf()
        } ?: return false
        val providedDigest = digest(token)
        return try {
            MessageDigest.isEqual(expectedDigest, providedDigest)
        } finally {
            expectedDigest.fill(0)
            providedDigest.fill(0)
        }
    }

    @Synchronized
    fun revoke(pairingId: String): Boolean {
        val existing = records[pairingId] ?: return false
        if (existing.record.revokedAtMs != null) return false
        records[pairingId] = existing.copy(record = existing.record.copy(revokedAtMs = nowMs()))
        return true
    }

    @Synchronized
    fun record(pairingId: String): DevicePairingRecord? = records[pairingId]?.record

    @Synchronized
    fun activeRecords(): List<DevicePairingRecord> = records.values
        .map { it.record }
        .filter { it.isActiveAt(nowMs()) }
        .sortedBy { it.pairingId }

    private fun storeNew(record: DevicePairingRecord): DevicePairingGrant {
        require(record.expiresAtMs > nowMs()) { "pairing must expire in the future" }
        val tokenBytes = ByteArray(TOKEN_BYTES).also(random::nextBytes)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes).toCharArray()
        tokenBytes.fill(0)
        records[record.pairingId] = StoredPairing(record, digest(token))
        return DevicePairingGrant(record, token)
    }

    private fun digest(token: CharArray): ByteArray {
        require(token.isNotEmpty()) { "pairing token must not be empty" }
        require(token.none(Char::isWhitespace)) { "pairing token must not contain whitespace" }
        val bytes = ByteArray(token.size)
        token.forEachIndexed { index, value ->
            require(value.code <= 0x7f) { "pairing token contains unsupported characters" }
            bytes[index] = value.code.toByte()
        }
        return try {
            MessageDigest.getInstance("SHA-256").digest(bytes)
        } finally {
            bytes.fill(0)
        }
    }

    private data class StoredPairing(
        val record: DevicePairingRecord,
        val digest: ByteArray
    )

    private companion object {
        const val TOKEN_BYTES = 32
    }
}

private fun requireSafePairingIdentifier(value: String, fieldName: String) {
    require(value.isNotBlank()) { "$fieldName must not be blank" }
    require(value.length <= 160) { "$fieldName must be 160 characters or fewer" }
    require(!value.contains("://")) { "$fieldName must not contain a URL" }
    require(value.none(Char::isISOControl)) { "$fieldName must not contain control characters" }
}
