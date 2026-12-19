package com.sundayroom.app.data

object PlaybackResilience {
    const val BUFFER_WARNING_MS = 12_000L

    // Let Media3 retry and rebuild the reserve before abandoning the feed.
    // Steady needs longer than its 12-second rebuffer target to recover.
    fun failoverAfterMs(profile: PlaybackBufferProfile): Long =
        maxOf(30_000L, BUFFER_WARNING_MS + 2L * profile.bufferForPlaybackAfterRebufferMs)

    fun remainingFailoverDelayMs(elapsedMs: Long, profile: PlaybackBufferProfile): Long =
        (failoverAfterMs(profile) - elapsedMs.coerceAtLeast(0L)).coerceAtLeast(0L)


    fun nextRedZoneFallback(
        current: PlaylistChannel,
        channels: List<PlaylistChannel>,
        attemptedUrls: Set<String>
    ): PlaylistChannel? {
        return channels.firstOrNull { channel ->
            channel.url != current.url &&
                channel.url !in attemptedUrls &&
                channel.name.contains("RedZone", ignoreCase = true)
        }
    }
}
