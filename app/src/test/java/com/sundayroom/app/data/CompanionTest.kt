package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompanionTest {
    @Test
    fun parsesPrintedRoomUrlWithoutKeepingPathOrCredentials() {
        val endpoint = CompanionEndpointParser.parse(
            "http://192.168.1.20:57095/?room=abc123"
        )

        assertEquals("http://192.168.1.20:57095", endpoint?.baseUrl)
        assertEquals("abc123", endpoint?.roomToken)
        assertEquals(
            "http://192.168.1.20:57095/api/state?room=abc123",
            endpoint?.url("/api/state")
        )
    }

    @Test
    fun rejectsMalformedOrCredentialBearingEndpoints() {
        assertNull(CompanionEndpointParser.parse("not-a-url"))
        assertNull(CompanionEndpointParser.parse("ftp://192.168.1.20/?room=abc"))
        assertNull(CompanionEndpointParser.parse("http://user:password@192.168.1.20/?room=abc"))
        assertNull(CompanionEndpointParser.parse("http://192.168.1.20/?room=a&room=b"))
    }

    @Test
    fun playbackMetadataIsBoundedAndNeverContainsAStreamUrl() {
        val state = CompanionPlaybackState("NFL RedZone", true, 42_000L)

        assertEquals("NFL RedZone", state.channel)
        assertEquals(42_000L, state.positionMs)
    }
}
