package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelCustomizationCodecTest {
    @Test
    fun roundTripsStableOverlayWithoutPlaybackUrl() {
        val contentId = StableContentIds.channel("m3u", "redzone")
        val customization = ChannelCustomization(
            contentId = contentId,
            customName = "Sunday RedZone",
            customGroup = "My Sports",
            guideChannelId = "guide-redzone",
            hidden = false,
            favorite = true,
            updatedAtMs = 42L
        )

        val encoded = ChannelCustomizationCodec.encode(mapOf(contentId to customization))
        val restored = ChannelCustomizationCodec.decode(encoded).getValue(contentId)

        assertEquals(customization, restored)
        assertTrue(!encoded.contains("http"))
    }

    @Test
    fun rejectsMalformedRowsAndUnsupportedVersions() {
        assertEquals(emptyMap<StableContentId, ChannelCustomization>(), ChannelCustomizationCodec.decode("bad"))
        assertEquals(
            emptyMap<StableContentId, ChannelCustomization>(),
            ChannelCustomizationCodec.decode("sundayroom-channel-customizations-v1\nnot-a-row")
        )
    }
}
