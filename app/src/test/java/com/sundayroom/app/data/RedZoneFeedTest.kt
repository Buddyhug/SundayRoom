package com.sundayroom.app.data

import org.junit.Assert.*
import org.junit.Test

class RedZoneFeedTest {
    private val game = PlaylistChannel("game", "Giants", "https://fixture.invalid/game")
    private val zone = PlaylistChannel("zone", "NFL Red Zone HD", "https://fixture.invalid/z?token=private")
    private val alt = zone.copy(url = "https://fixture.invalid/alt")

    @Test fun guideAndFavoriteOrderCannotOverrideAssignment() {
        val key = RedZoneFeed.key(alt)
        assertEquals(alt, RedZoneFeed.resolve(listOf(game, zone, alt), key))
        assertEquals(alt, RedZoneFeed.resolve(listOf(alt, zone, game), key))
        assertEquals(game, RedZoneFeed.resolve(listOf(zone, game), RedZoneFeed.key(game)))
    }

    @Test fun missingOrBlockedFeedDoesNotStartAnotherChannel() {
        val blocked = zone.copy(group = "Adult")
        val safe = ChannelFilter.filter(listOf(game, blocked), "", ChannelFilter.ALL_GROUP, true)
        assertNull(RedZoneFeed.resolve(safe, RedZoneFeed.key(blocked)))
        assertNull(RedZoneFeed.resolve(listOf(game), null))
    }

    @Test fun firstRunFindsSpacedAndHyphenatedNames() {
        for (name in listOf("NFL REDZONE", "Red-Zone", "NFL Red Zone HD")) {
            val feed = zone.copy(name = name)
            assertEquals(feed, RedZoneFeed.resolve(listOf(game, feed), null))
        }
    }

    @Test fun uniqueFeedSurvivesTokenRotationAndAmbiguityRequiresReselection() {
        val key = RedZoneFeed.key(zone)
        assertTrue(key.matches(Regex("[a-f0-9]{64}[.][a-f0-9]{64}")))
        assertEquals(alt, RedZoneFeed.resolve(listOf(alt), key))
        assertNull(RedZoneFeed.resolve(listOf(alt, alt.copy(url = game.url)), key))
    }
}
