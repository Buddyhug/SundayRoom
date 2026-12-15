package com.sundayroom.app.data

import java.security.SecureRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePairingTest {
    @Test
    fun issueStoresOnlyDigestAndGrantZeroesRequestCopy() {
        val registry = registry(now = 100L)
        val grant = registry.issue(
            pairingId = "pairing-1",
            householdId = "household-1",
            deviceId = "shield-1",
            platform = SundayRoomPlatform.NVIDIA_SHIELD,
            expiresAtMs = 200L
        )
        var token: CharArray? = null
        var request: CharArray? = null
        grant.withToken {
            token = it.copyOf()
            request = it
        }

        assertTrue(registry.verify("pairing-1", token!!))
        assertTrue(request!!.all { it == '\u0000' })
        assertFalse(grant.toString().contains(token!!.concatToString()))
        token!!.fill('\u0000')
    }

    @Test
    fun rotationInvalidatesOldTokenAndKeepsPairingIdentity() {
        var now = 100L
        val registry = InMemoryDevicePairingRegistry({ now }, deterministicRandom())
        val first = registry.issue(
            "pairing-1",
            "household-1",
            "shield-1",
            SundayRoomPlatform.NVIDIA_SHIELD,
            expiresAtMs = 200L
        )
        val oldToken = tokenCopy(first)
        now = 120L
        val rotated = registry.rotate("pairing-1", expiresAtMs = 300L)
        val newToken = tokenCopy(rotated!!)

        assertEquals("pairing-1", rotated.record.pairingId)
        assertFalse(registry.verify("pairing-1", oldToken))
        assertTrue(registry.verify("pairing-1", newToken))
        oldToken.fill('\u0000')
        newToken.fill('\u0000')
    }

    @Test
    fun expiryAndRevocationBlockVerificationAndRotation() {
        var now = 100L
        val registry = InMemoryDevicePairingRegistry({ now }, deterministicRandom())
        val grant = registry.issue(
            "pairing-1",
            "household-1",
            "shield-1",
            SundayRoomPlatform.NVIDIA_SHIELD,
            expiresAtMs = 200L
        )
        val token = tokenCopy(grant)
        now = 200L

        assertFalse(registry.verify("pairing-1", token))
        assertNull(registry.rotate("pairing-1", expiresAtMs = 300L))

        now = 200L
        val active = registry.issue(
            "pairing-2",
            "household-1",
            "phone-1",
            SundayRoomPlatform.ANDROID_MOBILE,
            expiresAtMs = 300L
        )
        val activeToken = tokenCopy(active)
        assertTrue(registry.revoke("pairing-2"))
        assertFalse(registry.revoke("pairing-2"))
        assertFalse(registry.verify("pairing-2", activeToken))
        assertEquals(0, registry.activeRecords().size)
        token.fill('\u0000')
        activeToken.fill('\u0000')
    }

    @Test
    fun invalidPairingInputsAreRejected() {
        val registry = registry(now = 100L)
        assertFails {
            registry.issue("https://pairing", "household-1", "shield-1", SundayRoomPlatform.NVIDIA_SHIELD, 200L)
        }
        assertFails {
            registry.issue("pairing-1", "household-1", "shield-1", SundayRoomPlatform.NVIDIA_SHIELD, 100L)
        }
        val grant = registry.issue(
            "pairing-1",
            "household-1",
            "shield-1",
            SundayRoomPlatform.NVIDIA_SHIELD,
            200L
        )
        assertFails { registry.issue("pairing-1", "household-1", "shield-1", SundayRoomPlatform.NVIDIA_SHIELD, 300L) }
        grant.clear()
    }

    private fun tokenCopy(grant: DevicePairingGrant): CharArray = grant.withToken { it.copyOf() }

    private fun registry(now: Long): InMemoryDevicePairingRegistry =
        InMemoryDevicePairingRegistry({ now }, deterministicRandom())

    private fun deterministicRandom(): SecureRandom = object : SecureRandom() {
        private var nextByte = 8

        override fun nextBytes(bytes: ByteArray) {
            nextByte += 1
            bytes.fill(nextByte.toByte())
        }
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("expected validation failure")
    }
}
