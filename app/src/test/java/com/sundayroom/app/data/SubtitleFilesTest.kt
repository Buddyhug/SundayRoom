package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleFilesTest {
    @Test
    fun parsesSrtAndStripsMarkupWithoutChangingTiming() {
        val input = """
            1
            00:00:01,000 --> 00:00:02,500
            <i>Hola</i> mundo

            2
            00:00:03,000 --> 00:00:04,000
            Adiós
        """.trimIndent().toByteArray()

        val outcome = SubtitleFileParser.parse(42, input)

        assertTrue(outcome is SubtitleFileParseOutcome.Parsed)
        val parsed = outcome as SubtitleFileParseOutcome.Parsed
        assertEquals(SubtitleFileFormat.SRT, parsed.format)
        assertEquals("Hola mundo", parsed.cues[0].text)
        assertEquals(1_000, parsed.cues[0].startMs)
        assertEquals(2_500, parsed.cues[0].endMs)
        assertEquals("Adiós", parsed.cues[1].text)
    }

    @Test
    fun parsesWebVttAndSkipsMetadataBlocks() {
        val input = """
            WEBVTT
            Kind: captions

            NOTE
            generated fixture

            00:00:05.250 --> 00:00:06.500 align:start
            Hello from TV
        """.trimIndent().toByteArray()

        val outcome = SubtitleFileParser.parse(7, input)

        assertTrue(outcome is SubtitleFileParseOutcome.Parsed)
        val parsed = outcome as SubtitleFileParseOutcome.Parsed
        assertEquals(SubtitleFileFormat.WEBVTT, parsed.format)
        assertEquals(5_250, parsed.cues.single().startMs)
        assertEquals(6_500, parsed.cues.single().endMs)
    }

    @Test
    fun rejectsInvalidEncodingAndTiming() {
        val invalidEncoding = SubtitleFileParser.parse(1, byteArrayOf(0xC3.toByte(), 0x28))
        val invalidTiming = SubtitleFileParser.parse(
            2,
            "1\n00:00:02,000 --> 00:00:01,000\nBackwards".toByteArray()
        )

        assertTrue(invalidEncoding is SubtitleFileParseOutcome.Rejected)
        assertTrue(invalidTiming is SubtitleFileParseOutcome.Rejected)
    }

    @Test
    fun rejectsWrongHeaderAndOversizedInput() {
        val wrongHeader = SubtitleFileParser.parse(
            3,
            "WEBVTTX\n\n00:00:01.000 --> 00:00:02.000\nNope".toByteArray(),
            SubtitleFileFormat.WEBVTT
        )
        val oversized = SubtitleFileParser.parse(
            4,
            ByteArray(SubtitleFileParser.maxBytes + 1)
        )

        assertTrue(wrongHeader is SubtitleFileParseOutcome.Rejected)
        assertTrue(oversized is SubtitleFileParseOutcome.Rejected)
    }

    @Test
    fun rejectsInvalidFileIdAndBlankCue() {
        val invalidId = SubtitleFileParser.parse(0, "1\n00:00:01,000 --> 00:00:02,000\nText".toByteArray())
        val blankCue = SubtitleFileParser.parse(5, "1\n00:00:01,000 --> 00:00:02,000\n   ".toByteArray())

        assertTrue(invalidId is SubtitleFileParseOutcome.Rejected)
        assertTrue(blankCue is SubtitleFileParseOutcome.Rejected)
    }
}
