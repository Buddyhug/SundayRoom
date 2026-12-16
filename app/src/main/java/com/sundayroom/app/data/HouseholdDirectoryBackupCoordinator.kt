package com.sundayroom.app.data

data class RemoteHouseholdBackupPreview(
    val metadata: EncryptedBackupMetadata,
    val preview: HouseholdDirectoryRestorePreview
)

class HouseholdDirectoryBackupCoordinator(
    private val localStore: EncryptedHouseholdDirectoryStore,
    private val endpoint: AuthenticatedEncryptedBackupEndpoint,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    fun list(householdId: String, accessToken: CharArray): List<EncryptedBackupMetadata> =
        endpoint.list(householdId, accessToken)

    fun upload(
        artifactId: String,
        accessToken: CharArray,
        expiresAtMs: Long? = null
    ): EncryptedBackupMetadata? {
        val artifact = localStore.exportArtifact(
            artifactId = artifactId,
            createdAtMs = nowMs(),
            expiresAtMs = expiresAtMs
        ) ?: return null
        return endpoint.put(artifact, accessToken)
    }

    fun preview(
        householdId: String,
        artifactId: String,
        accessToken: CharArray
    ): RemoteHouseholdBackupPreview? {
        val artifact = endpoint.get(householdId, artifactId, accessToken) ?: return null
        if (artifact.isExpired(nowMs())) return null
        val preview = localStore.previewArtifact(artifact) ?: return null
        return RemoteHouseholdBackupPreview(artifact.metadata(), preview)
    }

    fun restore(
        householdId: String,
        artifactId: String,
        current: HouseholdDirectorySnapshot,
        selection: HouseholdDirectoryRestoreSelection,
        changedAtMs: Long,
        accessToken: CharArray
    ): HouseholdDirectorySnapshot? {
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }
        val artifact = endpoint.get(householdId, artifactId, accessToken) ?: return null
        if (artifact.isExpired(changedAtMs)) return null
        return localStore.restoreArtifact(artifact, current, selection, changedAtMs)
    }

    fun delete(householdId: String, artifactId: String, accessToken: CharArray): Boolean =
        endpoint.delete(householdId, artifactId, accessToken)
}
