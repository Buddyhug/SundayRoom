package com.sundayroom.app.data

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface BackupKeyProvider {
    fun <T> withKey(block: (SecretKey) -> T): T?
}

private class StaticBackupKeyProvider(private val key: SecretKey) : BackupKeyProvider {
    override fun <T> withKey(block: (SecretKey) -> T): T = block(key)
}

object EncryptedBackupCodec {
    const val VERSION = "sundayroom-backup-v1"
    private const val NONCE_BYTES = 12
    private const val TAG_BYTES = 16
    const val MAX_PAYLOAD_BYTES = 512 * 1024

    fun requireEnvelopeShape(encoded: String): String {
        require(encoded.toByteArray(Charsets.UTF_8).size <= MAX_PAYLOAD_BYTES * 2) {
            "backup envelope is too large"
        }
        val fields = encoded.removeSuffix("\n").split('\n')
        require(fields.size == 4 && fields[0] == VERSION) {
            "unsupported backup envelope"
        }
        require(fields[2].length == NONCE_BYTES * 2 && fields[2].all { it in "0123456789abcdefABCDEF" }) {
            "backup nonce is invalid"
        }
        require(
            fields[3].length >= TAG_BYTES * 2 &&
                fields[3].length % 2 == 0 &&
                fields[3].all { it in "0123456789abcdefABCDEF" }
        ) {
            "backup ciphertext is invalid"
        }
        require(fields[3].length <= (MAX_PAYLOAD_BYTES + TAG_BYTES) * 2) {
            "backup ciphertext is too large"
        }
        return encoded
    }

    fun encrypt(
        payload: ByteArray,
        key: SecretKey,
        scope: String,
        random: SecureRandom = SecureRandom()
    ): String {
        require(payload.size <= MAX_PAYLOAD_BYTES) { "backup payload is too large" }
        val normalizedScope = requireSafeScope(scope)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce))
        cipher.updateAAD(aad(normalizedScope))
        val ciphertext = cipher.doFinal(payload)
        return listOf(
            VERSION,
            normalizedScope,
            nonce.toHex(),
            ciphertext.toHex()
        ).joinToString("\n") + "\n"
    }

    fun decrypt(encoded: String, key: SecretKey, expectedScope: String): ByteArray {
        requireEnvelopeShape(encoded)
        val normalizedScope = requireSafeScope(expectedScope)
        val fields = encoded.removeSuffix("\n").split('\n')
        require(fields[1] == normalizedScope) { "backup scope does not match" }
        val nonce = fields[2].fromHex()
        val ciphertext = fields[3].fromHex()
        require(nonce?.size == NONCE_BYTES)
        require(ciphertext != null && ciphertext.size >= TAG_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce))
        cipher.updateAAD(aad(normalizedScope))
        return cipher.doFinal(ciphertext)
            .also { require(it.size <= MAX_PAYLOAD_BYTES) { "backup payload is too large" } }
    }

    private fun aad(scope: String): ByteArray = "$VERSION:$scope".toByteArray(Charsets.UTF_8)

    fun requireSafeScope(scope: String): String {
        val normalized = scope.trim()
        require(normalized.isNotBlank() && normalized.length <= 80) {
            "backup scope is invalid"
        }
        require(!normalized.contains("://") && normalized.none(Char::isISOControl)) {
            "backup scope must not contain a URL or control characters"
        }
        return normalized
    }

    private fun ByteArray.toHex(): String = joinToString("") { byte ->
        "%02x".format(byte.toInt() and 0xff)
    }

    private fun String.fromHex(): ByteArray? {
        if (length % 2 != 0 || any { it !in "0123456789abcdefABCDEF" }) return null
        return runCatching {
            ByteArray(length / 2) { index ->
                substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}

data class HouseholdDirectoryRestorePreview(
    val householdId: String,
    val profileIds: List<String>,
    val deviceIds: List<String>
)

data class HouseholdDirectoryRestoreSelection(
    val profileIds: Set<String> = emptySet(),
    val deviceIds: Set<String> = emptySet()
) {
    init {
        profileIds.forEach { requireSafeRestoreIdentifier(it, "profileId") }
        deviceIds.forEach { requireSafeRestoreIdentifier(it, "deviceId") }
    }
}

class EncryptedHouseholdDirectoryStore private constructor(
    private val repository: LocalFirstRepository<String>,
    private val keyProvider: BackupKeyProvider,
    private val entityId: String,
    private val scope: String,
    @Suppress("UNUSED_PARAMETER") marker: Unit
) {

    constructor(
        repository: LocalFirstRepository<String>,
        key: SecretKey,
        entityId: String = "directory",
        scope: String = "household-directory"
    ) : this(repository, StaticBackupKeyProvider(key), entityId, scope, Unit)

    constructor(
        repository: LocalFirstRepository<String>,
        keyProvider: BackupKeyProvider,
        entityId: String = "directory",
        scope: String = "household-directory"
    ) : this(repository, keyProvider, entityId, scope, Unit)

    init {
        require(entityId.isNotBlank()) { "entityId must not be blank" }
    }

    fun load(): HouseholdDirectorySnapshot? = repository.get(entityId)?.let(::decodeEnvelope)

    fun exportArtifact(
        artifactId: String,
        createdAtMs: Long,
        expiresAtMs: Long? = null
    ): EncryptedBackupArtifact? {
        require(createdAtMs >= 0L) { "createdAtMs must not be negative" }
        val envelope = repository.get(entityId) ?: return null
        val snapshot = decodeEnvelope(envelope) ?: return null
        return EncryptedBackupArtifact(
            artifactId = artifactId,
            householdId = snapshot.householdId,
            scope = scope,
            envelope = envelope,
            createdAtMs = createdAtMs,
            expiresAtMs = expiresAtMs
        )
    }

    fun previewArtifact(artifact: EncryptedBackupArtifact): HouseholdDirectoryRestorePreview? =
        decodeArtifact(artifact)?.let { snapshot ->
            HouseholdDirectoryRestorePreview(
                householdId = snapshot.householdId,
                profileIds = snapshot.profiles.map { it.profileId },
                deviceIds = snapshot.devices.map { it.deviceId }
            )
        }

    fun preview(): HouseholdDirectoryRestorePreview? = load()?.let { snapshot ->
        HouseholdDirectoryRestorePreview(
            householdId = snapshot.householdId,
            profileIds = snapshot.profiles.map { it.profileId },
            deviceIds = snapshot.devices.map { it.deviceId }
        )
    }

    fun restoreInto(
        current: HouseholdDirectorySnapshot,
        selection: HouseholdDirectoryRestoreSelection,
        changedAtMs: Long
    ): HouseholdDirectorySnapshot? {
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }
        val backup = load() ?: return null
        val restored = restoreSnapshot(current, backup, selection)
        save(restored, changedAtMs)
        return restored
    }

    fun restoreArtifact(
        artifact: EncryptedBackupArtifact,
        current: HouseholdDirectorySnapshot,
        selection: HouseholdDirectoryRestoreSelection,
        changedAtMs: Long
    ): HouseholdDirectorySnapshot? {
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }
        val backup = decodeArtifact(artifact) ?: return null
        val restored = restoreSnapshot(current, backup, selection)
        save(restored, changedAtMs)
        return restored
    }

    private fun restoreSnapshot(
        current: HouseholdDirectorySnapshot,
        backup: HouseholdDirectorySnapshot,
        selection: HouseholdDirectoryRestoreSelection
    ): HouseholdDirectorySnapshot {
        require(backup.householdId == current.householdId) {
            "backup household does not match the current household"
        }
        require(selection.profileIds.all { profileId ->
            backup.profiles.any { it.profileId == profileId }
        }) { "backup profile selection is invalid" }
        require(selection.deviceIds.all { deviceId ->
            backup.devices.any { it.deviceId == deviceId }
        }) { "backup device selection is invalid" }

        val profilesById = current.profiles.associateBy { it.profileId }.toMutableMap()
        backup.profiles.filter { it.profileId in selection.profileIds }.forEach { profile ->
            profilesById[profile.profileId] = profile
        }
        val devicesById = current.devices.associateBy { it.deviceId }.toMutableMap()
        backup.devices.filter { it.deviceId in selection.deviceIds }.forEach { device ->
            devicesById[device.deviceId] = device
        }
        val profileIds = profilesById.keys
        val restored = LocalHouseholdDirectory(
            current.copy(
                profiles = profilesById.values.toList(),
                devices = devicesById.values.map { device ->
                    device.copy(selectedProfileId = device.selectedProfileId?.takeIf { it in profileIds })
                }
            )
        ).snapshot()
        return restored
    }

    private fun decodeEnvelope(encoded: String): HouseholdDirectorySnapshot? = keyProvider.withKey { key ->
        runCatching {
            val payload = EncryptedBackupCodec.decrypt(encoded, key, scope)
            HouseholdDirectoryCodec.decode(payload.toString(Charsets.UTF_8))
        }.getOrNull()
    }

    private fun decodeArtifact(artifact: EncryptedBackupArtifact): HouseholdDirectorySnapshot? {
        if (artifact.scope != scope) return null
        return decodeEnvelope(artifact.envelope)?.takeIf { it.householdId == artifact.householdId }
    }

    fun save(snapshot: HouseholdDirectorySnapshot, changedAtMs: Long) {
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }
        val saved = keyProvider.withKey { key ->
            val payload = HouseholdDirectoryCodec.encode(snapshot).toByteArray(Charsets.UTF_8)
            repository.put(entityId, EncryptedBackupCodec.encrypt(payload, key, scope), changedAtMs)
            true
        } ?: false
        require(saved) { "backup key is unavailable" }
    }

    fun delete(deletedAtMs: Long) {
        require(deletedAtMs >= 0L) { "deletedAtMs must not be negative" }
        repository.delete(entityId, deletedAtMs)
    }
}

private fun requireSafeRestoreIdentifier(value: String, fieldName: String) {
    require(value.isNotBlank()) { "$fieldName must not be blank" }
    require(value.length <= 160) { "$fieldName must be 160 characters or fewer" }
    require(!value.contains("://")) { "$fieldName must not contain a URL" }
    require(value.none(Char::isISOControl)) { "$fieldName must not contain control characters" }
}
