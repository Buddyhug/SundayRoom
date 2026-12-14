package com.sundayroom.app.data

object PlaybackResilience {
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
