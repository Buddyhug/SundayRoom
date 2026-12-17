package com.sundayroom.app.data

import java.security.SecureRandom
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HouseholdBackupFileCodecTest {
    @Test
    fun roundTripKeepsOnlyEncryptedEnvelopeAndMetadata() {
        val artifact = artifact()

        val encoded = HouseholdBackupFileCodec.encode(artifact)

        assertEquals(artifact, HouseholdBackupFileCodec.decode(encoded))
        assertFalse(encoded.contains("Home"))
        assertFalse(encoded.contains("Living Room"))
    }

    @Test
    fun malformedFilesAndUnsafeExpiryAreRejected() {
        val encoded = HouseholdBackupFileCodec.encode(artifact())

        assertNull(HouseholdBackupFileCodec.decode(encoded.replaceFirst("100", "not-a-time")))
        assertNull(HouseholdBackupFileCodec.decode(encoded.replaceFirst("sundayroom-household-backup-file-v1", "wrong")))
        assertNull(HouseholdBackupFileCodec.decode(encoded.lines().take(6).joinToString("\n")))
    }

    @Test
    fun encryptedEnvelopeDoesNotAcceptPlaintextPayload() {
        val artifact = artifact()

        assertNull(
            HouseholdBackupFileCodec.decode(
                HouseholdBackupFileCodec.encode(artifact).replace(
                    artifact.envelope.encodeForTest(),
                    "plain-text".encodeForTest()
                )
            )
        )
    }

    private fun artifact(): EncryptedBackupArtifact {
        val key = SecretKeySpec(ByteArray(16) { (it + 1).toByte() }, "AES")
        val envelope = EncryptedBackupCodec.encrypt(
            "sundayroom-household-v1\nhousehold\t686f6d65\n".toByteArray(),
            key,
            "household-directory",
            object : SecureRandom() {
                override fun nextBytes(bytes: ByteArray) = bytes.fill(7)
            }
        )
        return EncryptedBackupArtifact(
            artifactId = "backup-1",
            householdId = "home",
            scope = "household-directory",
            envelope = envelope,
            createdAtMs = 100L,
            expiresAtMs = 200L
        )
    }

    private fun String.encodeForTest(): String = toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
