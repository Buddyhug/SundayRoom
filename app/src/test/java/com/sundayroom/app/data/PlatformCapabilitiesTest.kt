package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformCapabilitiesTest {
    @Test
    fun shieldAdvertisesTheCurrentNativeFoundation() {
        val current = PlatformCapabilityMatrix.current(SundayRoomPlatform.NVIDIA_SHIELD)

        assertTrue(SundayRoomCapability.LIVE_PLAYBACK in current)
        assertTrue(SundayRoomCapability.DVR_PLANNING in current)
        assertTrue(SundayRoomCapability.WATCH_ROOM_TIMELINE in current)
    }

    @Test
    fun androidTvTargetSharesTheShieldContractUntilDeviceAcceptance() {
        assertEquals(
            PlatformCapabilityMatrix.current(SundayRoomPlatform.NVIDIA_SHIELD),
            PlatformCapabilityMatrix.current(SundayRoomPlatform.ANDROID_TV)
        )
    }

    @Test
    fun unsupportedTargetsRemainExplicitlyUnimplemented() {
        assertFalse(
            PlatformCapabilityMatrix.supports(
                SundayRoomPlatform.APPLE_TV,
                SundayRoomCapability.LIVE_PLAYBACK
            )
        )
        assertFalse(
            PlatformCapabilityMatrix.supports(
                SundayRoomPlatform.WEB_COMPANION,
                SundayRoomCapability.PERSONAL_CHANNEL_SCHEDULE
            )
        )
        assertFalse(
            PlatformCapabilityMatrix.supports(
                SundayRoomPlatform.APPLE_MOBILE,
                SundayRoomCapability.LIVE_PLAYBACK
            )
        )
    }
}
