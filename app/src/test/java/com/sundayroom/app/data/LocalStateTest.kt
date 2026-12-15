package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class LocalStateTest {
    @Test
    fun snapshotCodecRoundTripsPayloadAndTombstone() {
        val records = listOf(
            LocalStateRecord("watch_state", "movie-1", "line one\nline two", 10L),
            LocalStateRecord("watch_state", "old-movie", null, 12L, deletedAtMs = 12L)
        )

        val decoded = LocalStateSnapshotCodec.decode(LocalStateSnapshotCodec.encode(records))

        assertEquals(records, decoded)
    }

    @Test
    fun snapshotCodecRejectsWrongVersionAndMalformedRows() {
        assertEquals(emptyList<LocalStateRecord>(), LocalStateSnapshotCodec.decode("wrong\n"))
        assertEquals(emptyList<LocalStateRecord>(), LocalStateSnapshotCodec.decode("sundayroom-local-state-v1\nwatch\tstate\tnope\t\t00\n"))
    }

    @Test
    fun watchStateBackupRoundTripsEmptyAndRestoredStates() {
        val states = mapOf("movie-1" to MediaWatchState(positionMs = 1_200L, durationMs = 4_000L))

        assertEquals(states, LocalWatchStateBackupCodec.decode(LocalWatchStateBackupCodec.encode(states, 10L)))
        assertEquals(emptyMap<String, MediaWatchState>(), LocalWatchStateBackupCodec.decode(LocalWatchStateBackupCodec.encode(emptyMap(), 11L)))
    }

    @Test
    fun watchStateBackupRejectsUnsupportedRecordsAndUrls() {
        assertFails {
            LocalWatchStateBackupCodec.decode(
                LocalStateSnapshotCodec.encode(
                    listOf(LocalStateRecord("favorite", "movie-1", "true", 10L))
                )
            )
        }
        assertFails {
            LocalWatchStateBackupCodec.decode(
                LocalStateSnapshotCodec.encode(
                    listOf(LocalStateRecord("watch_state", "media", "movie-1\thttps://example.test\t1\tfalse", 10L))
                )
            )
        }
    }

    @Test
    fun metadataBackupKeepsSafeStateAndOmitsProviderData() {
        val text = LocalMetadataBackupCodec.encode(
            listOf(
                LocalStateRecord("watch_state", "media", "movie-1\t1200\t4000\tfalse", 10L),
                LocalStateRecord("user_preferences", "theme", "true", 11L),
                LocalStateRecord("user_preferences", "companion_url", "http://192.0.2.1:57095/?room=secret", 12L),
                LocalStateRecord("playlist_cache", "playlist", "channel\u001fhttps://provider.example/live/1", 13L)
            )
        )

        val records = LocalMetadataBackupCodec.decode(text)

        assertEquals(
            listOf("user_preferences:theme", "watch_state:media"),
            records.map { "${it.entityType}:${it.entityId}" }
        )
        assertEquals("true", records.single { it.entityId == "theme" }.payload)
    }

    @Test
    fun metadataBackupRejectsTamperedUnsupportedRowsAndUrls() {
        val unsupported = LocalStateSnapshotCodec.encode(
            listOf(LocalStateRecord("user_preferences", "companion_url", "http://192.0.2.1/room", 10L))
        )
        assertFails {
            LocalMetadataBackupCodec.decode("sundayroom-local-metadata-v1\n$unsupported")
        }

        val malformed = "sundayroom-local-metadata-v1\n${LocalStateSnapshotCodec.encode(emptyList())}bad\n"
        assertFails { LocalMetadataBackupCodec.decode(malformed) }
    }

    @Test(expected = IllegalArgumentException::class)
    fun localStateRecordRequiresPayloadOrDeletion() {
        LocalStateRecord("watch_state", "movie-1", null, 10L)
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
            fail("expected validation failure")
        } catch (_: IllegalArgumentException) {
        }
    }
}
