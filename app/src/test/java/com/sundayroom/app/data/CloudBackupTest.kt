package com.sundayroom.app.data

import java.security.SecureRandom
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CloudBackupTest {
    @Test
    fun fixtureStoreListsMetadataAndReturnsDecryptableArtifact() {
        val key = testKey()
        val payload = "household metadata".toByteArray()
        val artifact = artifact(
            envelope = EncryptedBackupCodec.encrypt(
                payload = payload,
                key = key,
                scope = "household-directory",
                random = fixedRandom()
            ),
            createdAtMs = 100L,
            expiresAtMs = 200L
        )
        val store = InMemoryEncryptedBackupStore()

        store.put(artifact, nowMs = 100L)

        val listed = store.list("household-1", nowMs = 150L)
        assertEquals(listOf("backup-1"), listed.map { it.artifactId })
        assertEquals("household-directory", listed.single().scope)
        val downloaded = store.get("household-1", "backup-1", nowMs = 150L)
        assertArrayEquals(
            payload,
            EncryptedBackupCodec.decrypt(
                downloaded!!.envelope,
                key,
                expectedScope = "household-directory"
            )
        )
    }

    @Test
    fun expiredArtifactsAreUnavailableAndCannotBeUploaded() {
        val artifact = artifact(expiresAtMs = 200L)
        val store = InMemoryEncryptedBackupStore()
        store.put(artifact, nowMs = 100L)

        assertTrue(store.list("household-1", nowMs = 200L).isEmpty())
        assertNull(store.get("household-1", "backup-1", nowMs = 200L))
        assertFails { store.put(artifact, nowMs = 200L) }
    }

    @Test
    fun retentionKeepsNewestArtifactsPerHousehold() {
        val store = InMemoryEncryptedBackupStore(maxArtifactsPerHousehold = 2)
        listOf(1L, 2L, 3L).forEach { timestamp ->
            store.put(artifact(id = "backup-$timestamp", createdAtMs = timestamp), nowMs = timestamp)
        }

        assertEquals(
            listOf("backup-3", "backup-2"),
            store.list("household-1", nowMs = 3L).map { it.artifactId }
        )
        assertNull(store.get("household-1", "backup-1", nowMs = 3L))
    }

    @Test
    fun householdIsolationAndIdempotentConflictAreEnforced() {
        val store = InMemoryEncryptedBackupStore()
        val original = artifact()
        store.put(original, nowMs = 100L)
        store.put(original, nowMs = 101L)

        assertFalse(store.delete("household-2", "backup-1"))
        assertFails {
            store.put(original.copy(createdAtMs = 101L), nowMs = 101L)
        }
        assertTrue(store.delete("household-1", "backup-1"))
        assertNull(store.get("household-1", "backup-1", nowMs = 101L))
    }

    @Test
    fun unsafeScopeOrEnvelopeCannotEnterCloudArtifact() {
        assertFails { artifact(scope = "https://provider.example/backup") }
        assertFails { artifact(envelope = "plaintext") }
        assertFails { artifact(householdId = "household://secret") }
    }

    private fun artifact(
        id: String = "backup-1",
        householdId: String = "household-1",
        scope: String = "household-directory",
        envelope: String = EncryptedBackupCodec.encrypt(
            payload = "fixture".toByteArray(),
            key = testKey(),
            scope = "household-directory",
            random = fixedRandom()
        ),
        createdAtMs: Long = 100L,
        expiresAtMs: Long? = null
    ): EncryptedBackupArtifact = EncryptedBackupArtifact(
        artifactId = id,
        householdId = householdId,
        scope = scope,
        envelope = envelope,
        createdAtMs = createdAtMs,
        expiresAtMs = expiresAtMs
    )

    private fun testKey(): SecretKeySpec =
        SecretKeySpec(ByteArray(16) { index -> (index + 1).toByte() }, "AES")

    private fun fixedRandom(): SecureRandom = object : SecureRandom() {
        override fun nextBytes(bytes: ByteArray) {
            bytes.fill(7)
        }
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
            fail("expected validation failure")
        } catch (_: IllegalArgumentException) {
        } catch (_: Exception) {
        }
    }
}
