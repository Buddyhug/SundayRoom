package com.sundayroom.app.data

enum class PlaybackBufferProfile(
    val key: String,
    val label: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int
) {
    BALANCED("balanced", "Balanced", 30_000, 120_000, 3_000, 8_000),
    STEADY("steady", "Steady", 45_000, 180_000, 5_000, 12_000),
    LOW_LATENCY("low_latency", "Low latency", 15_000, 60_000, 1_500, 4_000);

    fun next(): PlaybackBufferProfile = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(key: String?): PlaybackBufferProfile = entries.firstOrNull { it.key == key } ?: BALANCED
    }
}
