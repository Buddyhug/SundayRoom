package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XmlTvParserTest {
    @Test
    fun matchesProgramsByChannelIdentifier() {
        val guide = XmlTvParser.parse(
            """
            <tv>
              <channel id="redzone"><display-name>NFL RedZone</display-name></channel>
              <programme start="20261211130000 -0500" stop="20261211160000 -0500" channel="redzone">
                <title>Sunday Whiparound</title>
              </programme>
            </tv>
            """.trimIndent()
        )

        val channel = PlaylistChannel("redzone", "NFL RedZone", "https://example.test/live")

        assertEquals("NFL RedZone", guide.channelNames["redzone"])
        assertEquals("Sunday Whiparound", guide.programsFor(channel).single().title)
    }

    @Test
    fun identifiesCurrentAndNextProgramsUsingXmlTvOffsets() {
        val guide = XmlTvParser.parse(
            """
            <tv>
              <channel id="redzone"><display-name>NFL RedZone</display-name></channel>
              <programme start="20261211130000 -0500" stop="20261211160000 -0500" channel="redzone">
                <title>Sunday Whiparound</title>
              </programme>
              <programme start="20261211160000 -0500" stop="20261211190000 -0500" channel="redzone">
                <title>Late Window</title>
              </programme>
            </tv>
            """.trimIndent()
        )
        val channel = PlaylistChannel("redzone", "NFL RedZone", "https://example.test/live")

        assertEquals(
            "Sunday Whiparound",
            guide.currentProgramFor(channel, 1_797_020_000_000L)?.title
        )
        assertEquals(
            "Late Window",
            guide.nextProgramFor(channel, 1_797_020_000_000L)?.title
        )
        assertNull(guide.currentProgramFor(channel, 1_797_040_000_000L))
    }

    @Test
    fun usesManualGuideMappingWhenPlaylistIdDiffers() {
        val guide = XmlTvParser.parse(
            """
            <tv>
              <channel id="provider-redzone"><display-name>NFL RedZone</display-name></channel>
              <programme start="20261211130000 -0500" stop="20261211160000 -0500" channel="provider-redzone">
                <title>Mapped Whiparound</title>
              </programme>
            </tv>
            """.trimIndent()
        )
        val channel = PlaylistChannel("different-id", "My RedZone", "https://example.test/live")

        assertEquals("Mapped Whiparound", guide.programsFor(channel, "provider-redzone").single().title)
    }
}
