package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureContractsTest {
    @Test
    fun stableChannelIdsIgnoreFormattingButNeverAcceptPlaybackUrls() {
        assertEquals(
            StableContentIds.channel(" Provider-A ", " Stream-42 "),
            StableContentIds.channel("provider-a", "stream-42")
        )

        try {
            StableContentIds.channel("provider-a", "https://provider.test/live/42")
            throw AssertionError("playback URLs must not become cloud IDs")
        } catch (_: IllegalArgumentException) {
            assertTrue(true)
        }
    }

    @Test
    fun rulesKeepProviderRowsSeparateFromCustomizationsAndFilterSafety() {
        val records = listOf(
            ProviderChannelRecord("a", "1", "News", "News", language = PlaylistLanguage.ENGLISH),
            ProviderChannelRecord("b", "2", "News", "News", language = PlaylistLanguage.ENGLISH),
            ProviderChannelRecord("a", "3", "Late Night", "Adult", isAdult = true)
        )
        val customization = ChannelCustomization(
            contentId = records[0].contentId,
            customName = "My News",
            favorite = true
        )

        val resolved = PlaylistRulesEngine.resolve(
            records,
            mapOf(customization.contentId to customization),
            PlaylistRules(excludeAdult = true, deduplicate = true, sort = PlaylistSort.NAME)
        )

        assertEquals(listOf("My News"), resolved.map { it.name })
        assertTrue(resolved.single().favorite)
        assertFalse(resolved.single().contentId == records[1].contentId)
    }

    @Test
    fun playlistRulesCodecIsVersionedDeterministicAndSafe() {
        val rules = PlaylistRules(
            languageMode = PlaylistLanguageMode.ENGLISH_OR_SUBTITLED_FOREIGN,
            excludeAdult = false,
            deduplicate = false,
            sort = PlaylistSort.GROUP_THEN_NAME
        )

        val encoded = PlaylistRulesCodec.encode(rules)

        assertEquals(rules, PlaylistRulesCodec.decode(encoded))
        assertEquals(encoded, PlaylistRulesCodec.encode(PlaylistRulesCodec.decode(encoded)))
        assertTrue(encoded.startsWith("sundayroom-playlist-rules-v1\n"))
        assertFalse(encoded.contains("://"))
        assertEquals(PlaylistRules(), PlaylistRulesCodec.decode("unknown\n"))
    }

    @Test
    fun newerTombstoneWinsAndResetSuppressesOldHistory() {
        val old = SyncEntity(
            entityType = SyncEntityType.WATCH_STATE,
            entityId = "movie-1",
            profileId = "profile-1",
            version = SyncVersion(1, 100L, "shield"),
            payload = MediaWatchState(positionMs = 1_000L)
        )
        val deleted = old.copy(
            version = SyncVersion(2, 200L, "phone"),
            payload = null,
            deletedAtMs = 200L
        )

        assertTrue(SyncConflictResolver.merge(old, deleted)?.isDeleted == true)
        assertTrue(SyncConflictResolver.isSuppressedByReset(150L, HistoryReset(
            profileId = "profile-1",
            scope = HistoryResetScope.WATCH_HISTORY,
            resetAtMs = 150L,
            issuedAtMs = 160L,
            deviceId = "phone"
        )))
        assertFalse(SyncConflictResolver.isSuppressedByReset(151L, null))
        assertNull(SyncConflictResolver.merge<MediaWatchState>(null, null))
    }

    @Test
    fun equalRevisionAndTimestampTombstoneWinsBeforeDeviceTieBreak() {
        val live = SyncEntity(
            entityType = SyncEntityType.WATCH_STATE,
            entityId = "movie-2",
            profileId = "profile-1",
            version = SyncVersion(4, 400L, "shield"),
            payload = MediaWatchState(positionMs = 2_000L)
        )
        val tombstone = live.copy(
            version = SyncVersion(4, 400L, "phone"),
            payload = null,
            deletedAtMs = 400L
        )

        assertTrue(SyncConflictResolver.merge(live, tombstone)?.isDeleted == true)
    }
}
