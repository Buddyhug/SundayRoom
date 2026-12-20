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
    fun webCompanionRemainsExplicitlyUnimplementedForPlayback() {
        assertFalse(
            PlatformCapabilityMatrix.supports(
                SundayRoomPlatform.WEB_COMPANION,
                SundayRoomCapability.PERSONAL_CHANNEL_SCHEDULE
            )
        )
    }

    @Test
    fun androidMobileAdvertisesItsLocalPlaybackFoundation() {
        assertTrue(PlatformCapabilityMatrix.supports(SundayRoomPlatform.ANDROID_MOBILE, SundayRoomCapability.LIVE_PLAYBACK))
        assertTrue(PlatformCapabilityMatrix.supports(SundayRoomPlatform.ANDROID_MOBILE, SundayRoomCapability.XMLTV_GUIDE))
        assertTrue(PlatformCapabilityMatrix.supports(SundayRoomPlatform.ANDROID_MOBILE, SundayRoomCapability.FANTASY_SAMPLE_DATA))
        assertFalse(PlatformCapabilityMatrix.supports(SundayRoomPlatform.ANDROID_MOBILE, SundayRoomCapability.XTREAM_LOGIN))
    }

    @Test
    fun appleClientsAdvertiseTheirLocalPlaybackFoundation() {
        for (platform in listOf(SundayRoomPlatform.APPLE_TV, SundayRoomPlatform.APPLE_MOBILE)) {
            assertTrue(PlatformCapabilityMatrix.supports(platform, SundayRoomCapability.LIVE_PLAYBACK))
            assertTrue(PlatformCapabilityMatrix.supports(platform, SundayRoomCapability.XMLTV_GUIDE))
            assertTrue(PlatformCapabilityMatrix.supports(platform, SundayRoomCapability.FANTASY_SAMPLE_DATA))
            assertTrue(PlatformCapabilityMatrix.supports(platform, SundayRoomCapability.VOICE_CONTROLS))
            assertFalse(PlatformCapabilityMatrix.supports(platform, SundayRoomCapability.XTREAM_LOGIN))
        }
    }
}
