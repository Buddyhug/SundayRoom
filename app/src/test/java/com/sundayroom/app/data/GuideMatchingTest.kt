package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class GuideMatchingTest {
    @Test
    fun guideMatchesRoundTripWithUrlsAndIds() {
        val matches = mapOf("https://provider.test/live?id=7" to "xmltv-redzone")

        assertEquals(matches, GuideMatchCodec.decode(GuideMatchCodec.encode(matches)))
    }
}
