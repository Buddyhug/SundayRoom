package com.sundayroom.app.data

data class EncryptedBackupArtifact(
    val apiVersion: String = SUNDAY_ROOM_API_V1,
    val artifactId: String,
    val householdId: String,
    val scope: String,
    val envelope: String,
    val createdAtMs: Long,
    val expiresAtMs: Long? = null
) {
    init {
        require(apiVersion == SUNDAY_ROOM_API_V1) { "unsupported backup API version" }
        requireSafeCloudBackupIdentifier(artifactId, "artifactId")
        requireSafeCloudBackupIdentifier(householdId, "householdId")
        EncryptedBackupCodec.requireSafeScope(scope)
        EncryptedBackupCodec.requireEnvelopeShape(envelope)
        require(createdAtMs >= 0L) { "createdAtMs must not be negative" }
        require(expiresAtMs == null || expiresAtMs > createdAtMs) {
            "expiresAtMs must be later than createdAtMs"
        }
    }

    fun isExpired(nowMs: Long): Boolean {
        require(nowMs >= 0L) { "nowMs must not be negative" }
        return expiresAtMs != null && nowMs >= expiresAtMs
    }

    fun metadata(): EncryptedBackupMetadata = EncryptedBackupMetadata(
        apiVersion = apiVersion,
        artifactId = artifactId,
        householdId = householdId,
        scope = scope,
        createdAtMs = createdAtMs,
        expiresAtMs = expiresAtMs
    )
}

data class EncryptedBackupMetadata(
    val apiVersion: String,
    val artifactId: String,
    val householdId: String,
    val scope: String,
    val createdAtMs: Long,
    val expiresAtMs: Long?
) {
    init {
        require(apiVersion == SUNDAY_ROOM_API_V1) { "unsupported backup API version" }
        requireSafeCloudBackupIdentifier(artifactId, "artifactId")
        requireSafeCloudBackupIdentifier(householdId, "householdId")
        EncryptedBackupCodec.requireSafeScope(scope)
        require(createdAtMs >= 0L) { "createdAtMs must not be negative" }
        require(expiresAtMs == null || expiresAtMs > createdAtMs) {
            "expiresAtMs must be later than createdAtMs"
        }
    }
}

data class CloudBackupMetadata(
    val backupId: String,
    val algorithm: String,
    val keyRef: String,
    val createdAtMs: Long
) {
    init {
        requireSafeCloudBackupIdentifier(backupId, "backupId")
        require(algorithm == "AES-256-GCM") { "unsupported cloud backup algorithm" }
        requireSafeCloudBackupKeyRef(keyRef)
        require(createdAtMs >= 0L) { "createdAtMs must not be negative" }
    }
}

data class CloudBackupEnvelope(
    val backupId: String,
    val algorithm: String,
    val keyRef: String,
    val ciphertextBase64: String,
    val createdAtMs: Long
) {
    init {
        requireSafeCloudBackupIdentifier(backupId, "backupId")
        require(algorithm == "AES-256-GCM") { "unsupported cloud backup algorithm" }
        requireSafeCloudBackupKeyRef(keyRef)
        require(
            ciphertextBase64.length in 32..(EncryptedBackupCodec.MAX_PAYLOAD_BYTES * 3) &&
                ciphertextBase64.matches(Regex("[A-Za-z0-9+/=_-]+"))
        ) { "cloud backup ciphertext is invalid or too large" }
        require(createdAtMs >= 0L) { "createdAtMs must not be negative" }
    }
}

interface EncryptedBackupStore {
    fun put(artifact: EncryptedBackupArtifact, nowMs: Long)

    fun list(householdId: String, nowMs: Long): List<EncryptedBackupMetadata>

    fun get(householdId: String, artifactId: String, nowMs: Long): EncryptedBackupArtifact?

    fun delete(householdId: String, artifactId: String): Boolean
}

class InMemoryEncryptedBackupStore(
    private val maxArtifactsPerHousehold: Int = DEFAULT_MAX_ARTIFACTS_PER_HOUSEHOLD
) : EncryptedBackupStore {
    private val artifacts = linkedMapOf<Pair<String, String>, EncryptedBackupArtifact>()

    init {
        require(maxArtifactsPerHousehold > 0) { "maxArtifactsPerHousehold must be positive" }
    }

    override fun put(artifact: EncryptedBackupArtifact, nowMs: Long) {
        require(nowMs >= 0L) { "nowMs must not be negative" }
        require(!artifact.isExpired(nowMs)) { "expired backup cannot be uploaded" }
        val key = artifact.householdId to artifact.artifactId
        val existing = artifacts[key]
        require(existing == null || existing == artifact) {
            "backup artifact ID already belongs to another artifact"
        }
        artifacts[key] = artifact
        trimHousehold(artifact.householdId)
    }

    override fun list(householdId: String, nowMs: Long): List<EncryptedBackupMetadata> {
        requireSafeCloudBackupIdentifier(householdId, "householdId")
        require(nowMs >= 0L) { "nowMs must not be negative" }
        removeExpired(householdId, nowMs)
        return artifacts.values
            .filter { it.householdId == householdId }
            .sortedWith(compareByDescending<EncryptedBackupArtifact> { it.createdAtMs }.thenBy { it.artifactId })
            .map(EncryptedBackupArtifact::metadata)
    }

    override fun get(
        householdId: String,
        artifactId: String,
        nowMs: Long
    ): EncryptedBackupArtifact? {
        requireSafeCloudBackupIdentifier(householdId, "householdId")
        requireSafeCloudBackupIdentifier(artifactId, "artifactId")
        require(nowMs >= 0L) { "nowMs must not be negative" }
        val artifact = artifacts[householdId to artifactId] ?: return null
        if (artifact.isExpired(nowMs)) {
            artifacts.remove(householdId to artifactId)
            return null
        }
        return artifact
    }

    override fun delete(householdId: String, artifactId: String): Boolean {
        requireSafeCloudBackupIdentifier(householdId, "householdId")
        requireSafeCloudBackupIdentifier(artifactId, "artifactId")
        return artifacts.remove(householdId to artifactId) != null
    }

    private fun removeExpired(householdId: String, nowMs: Long) {
        artifacts.entries.removeIf { (key, artifact) ->
            key.first == householdId && artifact.isExpired(nowMs)
        }
    }

    private fun trimHousehold(householdId: String) {
        val keysToRemove = artifacts.values
            .filter { it.householdId == householdId }
            .sortedWith(compareByDescending<EncryptedBackupArtifact> { it.createdAtMs }.thenBy { it.artifactId })
            .drop(maxArtifactsPerHousehold)
            .map { it.householdId to it.artifactId }
        keysToRemove.forEach(artifacts::remove)
    }

    companion object {
        const val DEFAULT_MAX_ARTIFACTS_PER_HOUSEHOLD = 20
    }
}

private fun requireSafeCloudBackupIdentifier(value: String, fieldName: String) {
    require(value.isNotBlank()) { "$fieldName must not be blank" }
    require(value.length <= 160) { "$fieldName must be 160 characters or fewer" }
    require(!value.contains("://") && value.none(Char::isISOControl)) {
        "$fieldName must not contain a URL or control characters"
    }
}

private fun requireSafeCloudBackupKeyRef(value: String) {
    require(value.isNotBlank() && value.length <= 160) { "keyRef must be bounded and non-blank" }
    require(!value.contains("://") && value.none(Char::isISOControl)) {
        "keyRef must not contain a URL or control characters"
    }
}
