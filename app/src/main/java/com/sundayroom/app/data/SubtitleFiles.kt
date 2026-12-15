package com.sundayroom.app.data

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

enum class SubtitleFileFormat {
    SRT,
    WEBVTT
}

sealed class SubtitleFileParseOutcome {
    data class Parsed(
        val fileId: Long,
        val format: SubtitleFileFormat,
        val cues: List<CaptionCue>
    ) : SubtitleFileParseOutcome()

    data class Rejected(val reason: String) : SubtitleFileParseOutcome()
}

object SubtitleFileParser {
    const val maxBytes = 2 * 1024 * 1024
    const val maxCues = 2_000
    const val maxTotalCharacters = 100_000
    private const val maxCueDurationMs = 24 * 60 * 60 * 1_000L
    private val timestampPattern = Regex(
        "^\\s*((?:\\d+:)?\\d{2}:\\d{2}[.,]\\d{3})\\s+-->\\s+((?:\\d+:)?\\d{2}:\\d{2}[.,]\\d{3})(?:\\s+.*)?$"
    )
    private val markupPattern = Regex("<[^>]{0,128}>")

    fun parse(fileId: Long, bytes: ByteArray, requestedFormat: SubtitleFileFormat? = null): SubtitleFileParseOutcome {
        if (fileId <= 0) {
            return SubtitleFileParseOutcome.Rejected("subtitle file ID must be positive")
        }
        if (bytes.isEmpty() || bytes.size > maxBytes) {
            return SubtitleFileParseOutcome.Rejected("subtitle file size is out of bounds")
        }
        val text = decodeUtf8(bytes)
            ?: return SubtitleFileParseOutcome.Rejected("subtitle file is not valid UTF-8")
        if (text.contains('\u0000')) {
            return SubtitleFileParseOutcome.Rejected("subtitle file contains invalid control data")
        }
        val normalizedText = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val format = requestedFormat ?: detectFormat(normalizedText)
            ?: return SubtitleFileParseOutcome.Rejected("subtitle format is unsupported")
        if (format == SubtitleFileFormat.WEBVTT && !hasWebVttHeader(normalizedText)) {
            return SubtitleFileParseOutcome.Rejected("WebVTT header is missing")
        }

        val blocks = normalizedText.split(Regex("\\n[ \\t]*\\n"))
        val cues = mutableListOf<CaptionCue>()
        var totalCharacters = 0
        var previousStartMs = -1L
        for (block in blocks) {
            val lines = block.lines().map(String::trimEnd)
            if (lines.isEmpty() || isMetadataBlock(lines.firstOrNull(), format)) {
                continue
            }
            val timingIndex = lines.indexOfFirst { line -> line.contains("-->") }
            if (timingIndex < 0) {
                continue
            }
            val timingMatch = timestampPattern.matchEntire(lines[timingIndex])
                ?: return SubtitleFileParseOutcome.Rejected("subtitle timestamp is invalid")
            val startMs = parseTimestamp(timingMatch.groupValues[1])
                ?: return SubtitleFileParseOutcome.Rejected("subtitle start timestamp is invalid")
            val endMs = parseTimestamp(timingMatch.groupValues[2])
                ?: return SubtitleFileParseOutcome.Rejected("subtitle end timestamp is invalid")
            if (startMs < previousStartMs || endMs <= startMs || endMs - startMs > maxCueDurationMs) {
                return SubtitleFileParseOutcome.Rejected("subtitle cue timing is invalid")
            }
            val cueText = lines.drop(timingIndex + 1)
                .joinToString("\n")
                .replace(markupPattern, "")
                .trim()
            if (cueText.isEmpty()) {
                return SubtitleFileParseOutcome.Rejected("subtitle cue text is blank")
            }
            totalCharacters += cueText.length
            if (totalCharacters > maxTotalCharacters || cues.size >= maxCues) {
                return SubtitleFileParseOutcome.Rejected("subtitle file exceeds parser limits")
            }
            val cue = try {
                CaptionCue(startMs, endMs, cueText)
            } catch (_: IllegalArgumentException) {
                return SubtitleFileParseOutcome.Rejected("subtitle cue text is out of bounds")
            }
            cues += cue
            previousStartMs = startMs
        }
        if (cues.isEmpty()) {
            return SubtitleFileParseOutcome.Rejected("subtitle file has no cues")
        }
        return SubtitleFileParseOutcome.Parsed(fileId, format, cues)
    }

    private fun decodeUtf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun detectFormat(text: String): SubtitleFileFormat? = when {
        hasWebVttHeader(text) -> SubtitleFileFormat.WEBVTT
        text.contains("-->") -> SubtitleFileFormat.SRT
        else -> null
    }

    private fun hasWebVttHeader(text: String): Boolean =
        text == "WEBVTT" || text.startsWith("WEBVTT ") || text.startsWith("WEBVTT\t") || text.startsWith("WEBVTT\n")

    private fun isMetadataBlock(firstLine: String?, format: SubtitleFileFormat): Boolean {
        val value = firstLine?.trim()?.uppercase() ?: return true
        return format == SubtitleFileFormat.WEBVTT &&
            (value == "WEBVTT" || value.startsWith("NOTE") || value.startsWith("STYLE") || value.startsWith("REGION"))
    }

    private fun parseTimestamp(value: String): Long? {
        val normalized = value.replace(',', '.')
        val timeParts = normalized.split(':')
        if (timeParts.size !in 2..3) return null
        val secondsPart = timeParts.last().toDoubleOrNull() ?: return null
        val minutePart = timeParts[timeParts.lastIndex - 1].toLongOrNull() ?: return null
        val hourPart = if (timeParts.size == 3) timeParts.first().toLongOrNull() ?: return null else 0L
        if (minutePart !in 0..59 || secondsPart !in 0.0..<60.0 || hourPart < 0) return null
        return ((hourPart * 60 + minutePart) * 60_000 + (secondsPart * 1_000).toLong())
    }
}
