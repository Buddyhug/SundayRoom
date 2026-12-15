package com.sundayroom.app.data

import java.security.SecureRandom
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class EncryptedBackupTest {
    @Test
    fun envelopeRoundTripsWithAuthenticatedScope() {
        val key = testKey()
        val payload = "household data".toByteArray()

        val encoded = EncryptedBackupCodec.encrypt(
            payload = payload,
            key = key,
            scope = "household-directory",
            random = fixedRandom()
        )

        assertArrayEquals(payload, EncryptedBackupCodec.decrypt(encoded, key, "household-directory"))
        assertFalse(encoded.contains("household data"))
    }

    @Test
    fun tamperingOrWrongScopeFailsAuthentication() {
        val key = testKey()
        val encoded = EncryptedBackupCodec.encrypt(
            "private".toByteArray(),
            key,
            "household-directory",
            fixedRandom()
        )
        val tampered = encoded.replace(Regex("[0-9a-f]"), "0")

        assertFails { EncryptedBackupCodec.decrypt(tampered, key, "household-directory") }
        assertFails { EncryptedBackupCodec.decrypt(encoded, key, "other-scope") }
    }

    @Test
    fun invalidEnvelopeAndOversizedPayloadAreRejected() {
        assertFails {
            EncryptedBackupCodec.decrypt("wrong\n", testKey(), "household-directory")
        }
        assertFails {
            EncryptedBackupCodec.encrypt(
                ByteArray(EncryptedBackupCodec.MAX_PAYLOAD_BYTES + 1),
                testKey(),
                "household-directory"
            )
        }
        assertFails {
            EncryptedBackupCodec.encrypt(
                ByteArray(1),
                testKey(),
                "https://provider.example/backup"
            )
        }
    }

    @Test
    fun encryptedHouseholdStoreNeverExposesPlaintextRepositoryValue() {
        val repository = FakeRepository()
        val store = EncryptedHouseholdDirectoryStore(repository, testKey())
        val snapshot = HouseholdDirectorySnapshot(
            householdId = "household-1",
            profiles = listOf(HouseholdProfile("profile-1", "Home")),
            devices = emptyList()
        )

        store.save(snapshot, changedAtMs = 10L)

        assertNotNull(repository.value)
        assertFalse(repository.value.orEmpty().contains("Home"))
        assertFalse(repository.value.orEmpty().contains("household-1"))
        assertNull(EncryptedHouseholdDirectoryStore(repository, wrongKey()).load())
        assertArrayEquals(snapshot.profiles.toTypedArray(), store.load()?.profiles?.toTypedArray())
    }

    private fun testKey(): SecretKeySpec = SecretKeySpec(ByteArray(16) { index -> (index + 1).toByte() }, "AES")

    private fun wrongKey(): SecretKeySpec = SecretKeySpec(ByteArray(16), "AES")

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

    private fun assertFails(block: () -> Unit) {
        try {
            block()
            fail("expected validation failure")
        } catch (_: IllegalArgumentException) {
        } catch (_: Exception) {
        }
    }
}
