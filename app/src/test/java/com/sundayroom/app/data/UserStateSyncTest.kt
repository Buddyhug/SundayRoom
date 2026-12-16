package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserStateSyncTest {
    private val channelId = StableContentId("sr1:channel:fixture:news")

    @Test
    fun mapsStableUserStateToSafePortableEntities() {
        val snapshot = UserStateSyncSnapshot(
            favorites = setOf(channelId),
            watchlist = setOf(StableContentId("sr1:movie:fixture:movie-1")),
            watchStates = mapOf(channelId to MediaWatchState(-1, 90_000, false)),
            channelCustomizations = mapOf(
                channelId to ChannelCustomization(
                    contentId = channelId,
                    customName = "Sunday Room News",
                    customGroup = "Favorites",
                    guideChannelId = "news.fixture",
                    favorite = true
                )
            ),
            playlistRules = PlaylistRules(
                languageMode = PlaylistLanguageMode.ENGLISH_OR_SPANISH,
                excludeAdult = true,
                deduplicate = true,
                sort = PlaylistSort.GROUP_THEN_NAME
            )
        )

        val changes = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "shield-1",
            revision = 4,
            changedAtMs = 100,
            previous = UserStateSyncSnapshot(),
            current = snapshot
        )

        assertEquals(5, changes.size)
        assertTrue(changes.all { it.profileId == "profile-1" && !it.isDeleted })
        assertTrue(changes.all { SyncPayloadSafety.requireSafe(it.payload!!) == it.payload })
        assertTrue(changes.none { it.payload!!.contains("://") })
        assertTrue(changes.any { it.entityType == SyncEntityType.FAVORITE })
        assertTrue(changes.any { it.entityType == SyncEntityType.WATCHLIST })
        assertTrue(changes.any { it.entityType == SyncEntityType.WATCH_STATE })
        assertTrue(changes.any { it.entityType == SyncEntityType.CHANNEL_CUSTOMIZATION })
        assertTrue(changes.any { it.entityType == SyncEntityType.PLAYLIST_RULES })
    }

    @Test
    fun removedStateProducesTombstonesWithoutResurrectingContent() {
        val previous = UserStateSyncSnapshot(
            favorites = setOf(channelId),
            watchlist = setOf(channelId),
            watchStates = mapOf(channelId to MediaWatchState(10_000, 20_000, false)),
            channelCustomizations = mapOf(channelId to ChannelCustomization(channelId))
        )

        val changes = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "phone-1",
            revision = 5,
            changedAtMs = 200,
            previous = previous,
            current = UserStateSyncSnapshot()
        )

        assertEquals(4, changes.size)
        assertTrue(changes.all { it.isDeleted && it.payload == null && it.deletedAtMs == 200L })
        assertTrue(changes.all { it.entityId.contains("sr1:channel:fixture:news") })
    }

    @Test
    fun unsafeLogoReferenceIsNotIncludedInSyncPayload() {
        val customization = ChannelCustomization(
            contentId = channelId,
            customName = "Provider News",
            customLogoUrl = "https://provider.example/logo.png"
        )

        val change = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "shield-1",
            revision = 1,
            changedAtMs = 1,
            previous = UserStateSyncSnapshot(),
            current = UserStateSyncSnapshot(channelCustomizations = mapOf(channelId to customization))
        ).single()

        assertFalse(change.payload!!.contains("provider.example"))
        assertFalse(change.payload.contains("password:"))
        assertTrue(change.payload.contains("50726f7669646572"))
    }

    @Test
    fun credentialLikeCustomTextIsOmittedBeforeEncoding() {
        val customization = ChannelCustomization(
            contentId = channelId,
            customName = "password: should never sync"
        )

        val change = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "shield-1",
            revision = 1,
            changedAtMs = 1,
            previous = UserStateSyncSnapshot(),
            current = UserStateSyncSnapshot(channelCustomizations = mapOf(channelId to customization))
        ).single()

        assertFalse(change.payload!!.contains("password"))
        assertFalse(change.payload.contains("70617373776f7264"))
    }

    @Test
    fun identicalSnapshotsProduceNoChanges() {
        val snapshot = UserStateSyncSnapshot(favorites = setOf(channelId))

        assertTrue(
            UserStateSyncMapper.toChanges(
                profileId = "profile-1",
                deviceId = "shield-1",
                revision = 1,
                changedAtMs = 1,
                previous = snapshot,
                current = snapshot
            ).isEmpty()
        )
    }

    @Test
    fun appliesAllUserStateTypesBackIntoAPlatformIndependentSnapshot() {
        val current = UserStateSyncSnapshot(
            favorites = setOf(channelId),
            watchlist = setOf(StableContentId("sr1:movie:fixture:movie-1")),
            watchStates = mapOf(channelId to MediaWatchState(12_000, 60_000, false)),
            channelCustomizations = mapOf(
                channelId to ChannelCustomization(
                    contentId = channelId,
                    customName = "Sunday Room News",
                    customGroup = "Favorites",
                    guideChannelId = "news.fixture",
                    favorite = true,
                    updatedAtMs = 10
                )
            ),
            playlistRules = PlaylistRules(
                languageMode = PlaylistLanguageMode.ENGLISH_OR_SUBTITLED_FOREIGN,
                sort = PlaylistSort.NAME
            )
        )
        val changes = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "shield-1",
            revision = 1,
            changedAtMs = 10,
            previous = UserStateSyncSnapshot(),
            current = current
        )

        val ledger = UserStateSyncApplier.applyRemote(
            UserStateSyncLedger.empty("profile-1"),
            SyncPage(cursor = "cursor-1", changes = changes)
        )

        assertEquals(current, UserStateSyncApplier.snapshot(ledger))
    }

    @Test
    fun newerTombstoneWinsAndPreventsAStaleResurrection() {
        val favorite = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "device-a",
            revision = 2,
            changedAtMs = 100,
            previous = UserStateSyncSnapshot(),
            current = UserStateSyncSnapshot(favorites = setOf(channelId))
        ).single()
        val ledger = UserStateSyncApplier.applyRemote(
            UserStateSyncLedger.empty("profile-1"),
            SyncPage(cursor = null, changes = listOf(favorite))
        )
        val staleUpdate = favorite.copy(version = SyncVersion(1, 200, "device-b"))
        val deleted = favorite.copy(
            version = SyncVersion(3, 300, "device-b"),
            payload = null,
            deletedAtMs = 300
        )

        val afterStale = UserStateSyncApplier.applyRemote(
            ledger,
            SyncPage(cursor = null, changes = listOf(staleUpdate))
        )
        assertEquals(setOf(channelId), UserStateSyncApplier.snapshot(afterStale).favorites)

        val afterDelete = UserStateSyncApplier.applyRemote(
            afterStale,
            SyncPage(cursor = null, changes = listOf(deleted))
        )
        assertTrue(UserStateSyncApplier.snapshot(afterDelete).favorites.isEmpty())

        val afterStaleResurrection = UserStateSyncApplier.applyRemote(
            afterDelete,
            SyncPage(cursor = null, changes = listOf(favorite.copy(version = SyncVersion(2, 400, "device-c"))))
        )
        assertTrue(UserStateSyncApplier.snapshot(afterStaleResurrection).favorites.isEmpty())
    }

    @Test
    fun historyResetSuppressesOldProgressButAllowsNewerProgress() {
        val initial = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "device-a",
            revision = 1,
            changedAtMs = 100,
            previous = UserStateSyncSnapshot(),
            current = UserStateSyncSnapshot(
                watchStates = mapOf(channelId to MediaWatchState(10_000, 20_000, false))
            )
        ).single()
        val withInitial = UserStateSyncApplier.applyRemote(
            UserStateSyncLedger.empty("profile-1"),
            SyncPage(cursor = null, changes = listOf(initial))
        )
        val reset = HistoryReset(
            profileId = "profile-1",
            scope = HistoryResetScope.WATCH_PROGRESS,
            resetAtMs = 100,
            issuedAtMs = 100,
            deviceId = "device-b"
        )
        val afterReset = UserStateSyncApplier.applyRemote(
            withInitial,
            SyncPage(cursor = null, changes = emptyList(), resets = listOf(reset))
        )

        assertTrue(UserStateSyncApplier.snapshot(afterReset).watchStates.isEmpty())

        val newer = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "device-c",
            revision = 2,
            changedAtMs = 101,
            previous = UserStateSyncSnapshot(),
            current = UserStateSyncSnapshot(
                watchStates = mapOf(channelId to MediaWatchState(1_000, 20_000, false))
            )
        ).single()
        val afterNewerProgress = UserStateSyncApplier.applyRemote(
            afterReset,
            SyncPage(cursor = null, changes = listOf(newer))
        )

        assertEquals(
            MediaWatchState(1_000, 20_000, false),
            UserStateSyncApplier.snapshot(afterNewerProgress).watchStates[channelId]
        )
    }

    @Test
    fun malformedRemotePayloadDoesNotReplaceValidState() {
        val valid = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "device-a",
            revision = 1,
            changedAtMs = 100,
            previous = UserStateSyncSnapshot(),
            current = UserStateSyncSnapshot(
                watchStates = mapOf(channelId to MediaWatchState(10_000, 20_000, false))
            )
        ).single()
        val ledger = UserStateSyncApplier.applyRemote(
            UserStateSyncLedger.empty("profile-1"),
            SyncPage(cursor = null, changes = listOf(valid))
        )
        val malformed = valid.copy(
            version = SyncVersion(9, 900, "remote"),
            payload = "sundayroom-user-state-v1\twatch-state\tnot-hex"
        )

        val result = UserStateSyncApplier.applyRemote(
            ledger,
            SyncPage(cursor = "cursor-2", changes = listOf(malformed))
        )

        assertEquals(
            MediaWatchState(10_000, 20_000, false),
            UserStateSyncApplier.snapshot(result).watchStates[channelId]
        )
    }
}
