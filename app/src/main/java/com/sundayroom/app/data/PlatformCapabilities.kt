package com.sundayroom.app.data

enum class SundayRoomPlatform {
    NVIDIA_SHIELD,
    ANDROID_TV,
    APPLE_TV,
    ANDROID_MOBILE,
    APPLE_MOBILE,
    WEB_COMPANION
}

enum class SundayRoomCapability {
    LIVE_PLAYBACK,
    XMLTV_GUIDE,
    XTREAM_LOGIN,
    LOCAL_WATCH_STATE,
    WATCH_NEXT,
    WATCH_ROOM_TIMELINE,
    PERSONAL_CHANNEL_SCHEDULE,
    DVR_PLANNING,
    FANTASY_SAMPLE_DATA,
    VOICE_CONTROLS
}

object PlatformCapabilityMatrix {
    private val currentShieldCapabilities = setOf(
        SundayRoomCapability.LIVE_PLAYBACK,
        SundayRoomCapability.XMLTV_GUIDE,
        SundayRoomCapability.XTREAM_LOGIN,
        SundayRoomCapability.LOCAL_WATCH_STATE,
        SundayRoomCapability.WATCH_NEXT,
        SundayRoomCapability.WATCH_ROOM_TIMELINE,
        SundayRoomCapability.PERSONAL_CHANNEL_SCHEDULE,
        SundayRoomCapability.DVR_PLANNING,
        SundayRoomCapability.FANTASY_SAMPLE_DATA
    )

    private val currentApplePlaybackCapabilities = setOf(
        SundayRoomCapability.LIVE_PLAYBACK,
        SundayRoomCapability.XMLTV_GUIDE,
        SundayRoomCapability.FANTASY_SAMPLE_DATA,
        SundayRoomCapability.VOICE_CONTROLS
    )

    private val currentAndroidMobileCapabilities = setOf(
        SundayRoomCapability.LIVE_PLAYBACK,
        SundayRoomCapability.XMLTV_GUIDE,
        SundayRoomCapability.FANTASY_SAMPLE_DATA
    )

    fun supports(platform: SundayRoomPlatform, capability: SundayRoomCapability): Boolean =
        when (platform) {
            SundayRoomPlatform.NVIDIA_SHIELD,
            SundayRoomPlatform.ANDROID_TV -> capability in currentShieldCapabilities
            SundayRoomPlatform.APPLE_TV,
            SundayRoomPlatform.APPLE_MOBILE -> capability in currentApplePlaybackCapabilities
            SundayRoomPlatform.ANDROID_MOBILE -> capability in currentAndroidMobileCapabilities
            SundayRoomPlatform.WEB_COMPANION -> false
        }

    fun current(platform: SundayRoomPlatform): Set<SundayRoomCapability> =
        SundayRoomCapability.entries.filterTo(linkedSetOf()) { supports(platform, it) }
}
