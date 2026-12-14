package com.sundayroom.app.data

enum class MediaKind {
    MOVIE,
    SERIES
}

data class MediaCard(
    val id: String,
    val title: String,
    val kind: MediaKind,
    val subtitle: String,
    val description: String,
    val runtimeLabel: String,
    val progressLabel: String? = null,
    val seasonLabel: String? = null,
    val playbackUrl: String? = null,
    val providerSeriesId: String? = null,
    val providerStreamId: String? = null,
    val providerExtension: String? = null,
    val logoUrl: String? = null,
    val backdropUrl: String? = null
)

data class MediaEpisode(
    val id: String,
    val title: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val description: String,
    val runtimeLabel: String,
    val playbackUrl: String,
    val logoUrl: String? = null
)

object MediaFixtures {
    val movies = listOf(
        MediaCard(
            id = "blue-hour",
            title = "Blue Hour",
            kind = MediaKind.MOVIE,
            subtitle = "A quiet thriller for the late window",
            description = "A night-shift radio producer follows one impossible signal across a city that never quite sleeps.",
            runtimeLabel = "1h 48m",
            progressLabel = "Continue at 42:18"
        ),
        MediaCard(
            id = "soundings",
            title = "Soundings",
            kind = MediaKind.MOVIE,
            subtitle = "Documentary fixture",
            description = "A coastal crew maps the changing sound of the Atlantic from harbor to open water.",
            runtimeLabel = "1h 22m"
        ),
        MediaCard(
            id = "cinema-after-dark",
            title = "Cinema After Dark",
            kind = MediaKind.MOVIE,
            subtitle = "Curated room pick",
            description = "A sample editorial card for the Sunday Room movie shelf.",
            runtimeLabel = "2h 04m"
        )
    )

    val series = listOf(
        MediaCard(
            id = "archer-247",
            title = "Archer 24/7",
            kind = MediaKind.SERIES,
            subtitle = "Season 1 · Episode 4 next",
            description = "The sample series card shows where seasons, episodes, and resume state will live.",
            runtimeLabel = "8 episodes",
            progressLabel = "Continue S1 E4 at 08:12",
            seasonLabel = "Season 1"
        ),
        MediaCard(
            id = "sunday-signals",
            title = "Sunday Signals",
            kind = MediaKind.SERIES,
            subtitle = "Season 1 · New this week",
            description = "A sample episodic shelf item for future provider-backed series playback.",
            runtimeLabel = "6 episodes",
            seasonLabel = "Season 1"
        )
    )
}
