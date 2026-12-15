package com.sundayroom.app.data

class CaptionCueTimeline(
    private val maxCues: Int = SubtitleFileParser.maxCues
) {
    private var cues: List<CaptionCue> = emptyList()

    val hasCues: Boolean
        get() = cues.isNotEmpty()

    fun replace(nextCues: List<CaptionCue>): Boolean {
        if (nextCues.size > maxCues) return false
        if (nextCues.zipWithNext().any { (current, next) -> next.startMs < current.startMs }) return false
        cues = nextCues.toList()
        return true
    }

    fun clear() {
        cues = emptyList()
    }

    fun snapshot(): List<CaptionCue> = cues.toList()

    fun activeAt(positionMs: Long): List<CaptionCue> = cues.filter { cue ->
        positionMs >= cue.startMs && positionMs < cue.endMs
    }
}
