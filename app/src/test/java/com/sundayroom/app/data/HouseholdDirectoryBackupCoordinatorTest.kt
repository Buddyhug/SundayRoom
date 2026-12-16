package com.sundayroom.app.data

import java.security.SecureRandom
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseholdDirectoryBackupCoordinatorTest {
    @Test
    fun uploadPreviewRestoreAndDeleteStayOutsidePlaybackState() {
        val repository = FakeRepository()
        val localStore = EncryptedHouseholdDirectoryStore(repository, testKey())
        localStore.save(
            HouseholdDirectorySnapshot(
                householdId = "household-1",
                profiles = listOf(
                    HouseholdProfile("profile-1", "Restored home"),
                    HouseholdProfile("profile-2", "Restored guest", HouseholdProfileKind.GUEST)
                ),
                devices = listOf(
                    HouseholdDevice(
                        "shield",
                        "Restored Shield",
                        SundayRoomPlatform.NVIDIA_SHIELD,
                        selectedProfileId = "profile-1"
                    )
                )
            ),
            changedAtMs = 10L
        )
        val endpoint = FakeEndpoint()
        val coordinator = HouseholdDirectoryBackupCoordinator(localStore, endpoint) { 100L }

        val uploaded = coordinator.upload(
            artifactId = "backup-1",
            accessToken = "fixture-token".toCharArray(),
            expiresAtMs = 200L
        )

        assertNotNull(uploaded)
        assertFalse(endpoint.artifact!!.envelope.contains("Restored home"))
        assertEquals(listOf("backup-1"), coordinator.list("household-1", "fixture-token".toCharArray()).map { it.artifactId })

        val preview = coordinator.preview("household-1", "backup-1", "fixture-token".toCharArray())
        assertEquals(listOf("profile-1", "profile-2"), preview?.preview?.profileIds)

        val current = HouseholdDirectorySnapshot(
            householdId = "household-1",
            profiles = listOf(
                HouseholdProfile("profile-1", "Current home"),
                HouseholdProfile("profile-3", "Keep me")
            ),
            devices = emptyList()
        )
        val restored = coordinator.restore(
            householdId = "household-1",
            artifactId = "backup-1",
            current = current,
            selection = HouseholdDirectoryRestoreSelection(profileIds = setOf("profile-1")),
            changedAtMs = 110L,
            accessToken = "fixture-token".toCharArray()
        )

        assertEquals("Restored home", restored?.profiles?.first { it.profileId == "profile-1" }?.displayName)
        assertEquals("Keep me", restored?.profiles?.first { it.profileId == "profile-3" }?.displayName)
        assertTrue(coordinator.delete("household-1", "backup-1", "fixture-token".toCharArray()))
        assertNull(coordinator.preview("household-1", "backup-1", "fixture-token".toCharArray()))
    }

    @Test
    fun missingLocalBackupDoesNotCallRemoteAndForeignArtifactDoesNotPreview() {
        val repository = FakeRepository()
        val localStore = EncryptedHouseholdDirectoryStore(repository, testKey())
        val endpoint = FakeEndpoint()
        val coordinator = HouseholdDirectoryBackupCoordinator(localStore, endpoint) { 100L }

        assertNull(coordinator.upload("backup-missing", "fixture-token".toCharArray()))
        assertFalse(endpoint.putCalled)

        endpoint.artifact = EncryptedBackupArtifact(
            artifactId = "foreign-backup",
            householdId = "foreign-household",
            scope = "household-directory",
            envelope = EncryptedBackupCodec.encrypt(
                HouseholdDirectoryCodec.encode(
                    HouseholdDirectorySnapshot(
                        householdId = "household-1",
                        profiles = listOf(HouseholdProfile("profile-1", "Home")),
                        devices = emptyList()
                    )
                ).toByteArray(),
                testKey(),
                "household-directory",
                fixedRandom()
            ),
            createdAtMs = 1L
        )
        assertNull(coordinator.preview("foreign-household", "foreign-backup", "fixture-token".toCharArray()))
    }

    @Test
    fun coordinatorRejectsArtifactReturnedForAnotherHousehold() {
        val repository = FakeRepository()
        val localStore = EncryptedHouseholdDirectoryStore(repository, testKey())
        localStore.save(
            HouseholdDirectorySnapshot(
                householdId = "household-1",
                profiles = listOf(HouseholdProfile("profile-1", "Home")),
                devices = emptyList()
            ),
            changedAtMs = 10L
        )
        val stored = localStore.exportArtifact("backup-1", 20L)!!
        val endpoint = UnsafeEndpoint(stored)
        val coordinator = HouseholdDirectoryBackupCoordinator(localStore, endpoint) { 30L }

        assertTrue(coordinator.list("household-2", "fixture-token".toCharArray()).isEmpty())
        assertNull(coordinator.preview("household-2", "backup-1", "fixture-token".toCharArray()))
        assertNull(
            coordinator.restore(
                householdId = "household-2",
                artifactId = "backup-1",
                current = HouseholdDirectorySnapshot(
                    "household-2",
                    listOf(HouseholdProfile("profile-2", "Other")),
                    emptyList()
                ),
                selection = HouseholdDirectoryRestoreSelection(),
                changedAtMs = 30L,
                accessToken = "fixture-token".toCharArray()
            )
        )
    }

    @Test
    fun pairingGrantAuthorizesBackupOperationsAndZeroesTransportCopies() {
        val repository = FakeRepository()
        val localStore = EncryptedHouseholdDirectoryStore(repository, testKey())
        localStore.save(
            HouseholdDirectorySnapshot(
                householdId = "household-1",
                profiles = listOf(HouseholdProfile("profile-1", "Home")),
                devices = emptyList()
            ),
            changedAtMs = 10L
        )
        val endpoint = FakeEndpoint()
        val coordinator = HouseholdDirectoryBackupCoordinator(localStore, endpoint) { 100L }
        val grant = CompanionDeviceGrant.fromResponse(
            org.json.JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("deviceId", "shield-1")
                .put("householdId", "household-1")
                .put("createdAtMs", 1L)
                .put("deviceToken", "runtime-token")
        )

        assertNotNull(coordinator.upload("backup-1", grant))
        assertEquals(listOf("backup-1"), coordinator.list("household-1", grant).map { it.artifactId })
        assertNotNull(coordinator.preview("household-1", "backup-1", grant))
        val restored = coordinator.restore(
            householdId = "household-1",
            artifactId = "backup-1",
            current = HouseholdDirectorySnapshot(
                householdId = "household-1",
                profiles = listOf(HouseholdProfile("profile-1", "Current")),
                devices = emptyList()
            ),
            selection = HouseholdDirectoryRestoreSelection(profileIds = setOf("profile-1")),
            changedAtMs = 110L,
            grant = grant
        )
        assertEquals("Home", restored?.profiles?.single()?.displayName)
        assertTrue(coordinator.delete("household-1", "backup-1", grant))
        assertTrue(endpoint.seenTokens.isNotEmpty())
        assertTrue(endpoint.seenTokens.all { token -> token.all { it == '\u0000' } })
    }

    @Test(expected = IllegalArgumentException::class)
    fun pairingGrantCannotCrossHouseholds() {
        val repository = FakeRepository()
        val localStore = EncryptedHouseholdDirectoryStore(repository, testKey())
        val coordinator = HouseholdDirectoryBackupCoordinator(localStore, FakeEndpoint()) { 100L }
        val grant = CompanionDeviceGrant.fromResponse(
            org.json.JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("deviceId", "shield-1")
                .put("householdId", "household-1")
                .put("createdAtMs", 1L)
                .put("deviceToken", "runtime-token")
        )

        coordinator.list("household-2", grant)
    }

    private fun testKey(): SecretKeySpec = SecretKeySpec(ByteArray(16) { index -> (index + 1).toByte() }, "AES")

    private fun fixedRandom(): SecureRandom = object : SecureRandom() {
        override fun nextBytes(bytes: ByteArray) {
            bytes.fill(7)
        }
    }

    private class FakeRepository : LocalFirstRepository<String> {
        var value: String? = null

        override fun get(entityId: String): String? = value

        override fun put(entityId: String, value: String, changedAtMs: Long) {
            this.value = value
        }

        override fun delete(entityId: String, deletedAtMs: Long) {
            value = null
        }
    }

    private class FakeEndpoint : AuthenticatedEncryptedBackupEndpoint {
        var artifact: EncryptedBackupArtifact? = null
        var putCalled = false
        val seenTokens = mutableListOf<CharArray>()

        override fun list(householdId: String, accessToken: CharArray): List<EncryptedBackupMetadata> {
            seenTokens += accessToken
            return listOfNotNull(artifact?.takeIf { it.householdId == householdId }?.metadata())
        }

        override fun put(artifact: EncryptedBackupArtifact, accessToken: CharArray): EncryptedBackupMetadata {
            putCalled = true
            seenTokens += accessToken
            this.artifact = artifact
            return artifact.metadata()
        }

        override fun get(
            householdId: String,
            artifactId: String,
            accessToken: CharArray
        ): EncryptedBackupArtifact? {
            seenTokens += accessToken
            return artifact?.takeIf {
                it.householdId == householdId && it.artifactId == artifactId
            }
        }

        override fun delete(householdId: String, artifactId: String, accessToken: CharArray): Boolean {
            seenTokens += accessToken
            val deleted = get(householdId, artifactId, accessToken) != null
            if (deleted) artifact = null
            return deleted
        }
    }

    private class UnsafeEndpoint(
        private val stored: EncryptedBackupArtifact
    ) : AuthenticatedEncryptedBackupEndpoint {
        override fun list(householdId: String, accessToken: CharArray): List<EncryptedBackupMetadata> =
            listOf(stored.metadata())

        override fun put(artifact: EncryptedBackupArtifact, accessToken: CharArray): EncryptedBackupMetadata =
            artifact.metadata()

        override fun get(
            householdId: String,
            artifactId: String,
            accessToken: CharArray
        ): EncryptedBackupArtifact = stored

        override fun delete(householdId: String, artifactId: String, accessToken: CharArray): Boolean = false
    }
}
