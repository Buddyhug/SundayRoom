package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameDayTest {
    @Test
    fun tiedMatchupIsNotReportedAsLeading() {
        val matchup = FantasyFixtures.currentMatchup.copy(
            myTeam = FantasyFixtures.currentMatchup.myTeam.copy(score = 100.0),
            opponent = FantasyFixtures.currentMatchup.opponent.copy(score = 100.0)
        )

        val need = FantasyInsights.whatDoINeed(matchup)

        assertEquals(MatchupState.TIED, need.state)
        assertEquals("Tied at 100.00 points.", need.summary)
        assertEquals(0.0, need.pointsNeeded, 0.001)
    }

    @Test
    fun watchNextConsidersEveryTargetAndPrefersAuthorizedLiveGames() {
        val targets = listOf(
            FantasyWatchTarget(
                gameId = "game-final",
                title = "Final game",
                playerName = "Player One",
                team = FantasyRecapTeam.MY_TEAM,
                gameStatus = FantasyGameStatus.FINAL,
                reason = "Your player finished",
                priority = 5
            ),
            FantasyWatchTarget(
                gameId = "game-live",
                title = "Giants at Eagles",
                playerName = "Player Two",
                team = FantasyRecapTeam.MY_TEAM,
                gameStatus = FantasyGameStatus.LIVE,
                reason = "Your starter is live",
                authorizedChannelId = "channel-1",
                authorizedChannelName = "Giants Game",
                priority = 1
            ),
            FantasyWatchTarget(
                gameId = "game-live",
                title = "Giants at Eagles",
                playerName = "Player Three",
                team = FantasyRecapTeam.OPPONENT,
                gameStatus = FantasyGameStatus.LIVE,
                reason = "Opponent threat is live",
                authorizedChannelId = "channel-1",
                authorizedChannelName = "Giants Game",
                priority = 3
            )
        )

        val selected = FantasyWatchNextSelector.select(targets, currentGameId = "redzone")

        assertEquals(2, selected.size)
        assertEquals("game-live", selected.first().gameId)
        assertTrue(selected.first().hasAuthorizedFeed)
        assertEquals("Player Three", selected.first().playerName)
        assertFalse(selected.any { it.gameId == "redzone" })
    }

    @Test
    fun aLaterAuthorizedTargetIsNotLostToAnEarlierUnmappedPlayer() {
        val unknown = FantasyWatchTarget("game", "Game", "Player A", FantasyRecapTeam.MY_TEAM,
            FantasyGameStatus.LIVE, "Live", priority = 100)
        val mapped = unknown.copy(playerName = "Player B", authorizedChannelId = "channel", priority = 1)
        assertEquals(listOf(mapped), FantasyWatchNextSelector.select(listOf(unknown, mapped)))
        assertTrue(FantasyWatchNextSelector.select(listOf(unknown, mapped), currentGameId = "game").isEmpty())
    }

    @Test
    fun watchReasonsDistinguishBothRostersAndBenchPlayers() {
        val base = FantasyFixtures.currentMatchup
        val mine = base.myTeam.players.first().copy(gameState = FantasyPlayerGameState(
            gameId = "mine", status = FantasyGameStatus.LIVE, isActive = false))
        val theirs = base.opponent.players.first().copy(gameState = FantasyPlayerGameState(
            gameId = "theirs", status = FantasyGameStatus.LIVE, isActive = true))
        val targets = FantasyWatchTargetBuilder.fromMatchup(base.copy(
            myTeam = base.myTeam.copy(players = listOf(mine)),
            opponent = base.opponent.copy(players = listOf(theirs))))
        assertTrue(targets.first().reason.startsWith("Your bench"))
        assertTrue(targets.last().reason.startsWith("Opponent active"))
    }

    @Test
    fun targetBuilderIncludesBothTeamsAndDeduplicatesAtSelection() {
        val targets = FantasyWatchTargetBuilder.fromMatchup(FantasyFixtures.currentMatchup)

        assertEquals(6, targets.size)
        assertTrue(targets.any { it.team == FantasyRecapTeam.MY_TEAM && it.playerName == "Joe Burrow" })
        assertTrue(targets.any { it.team == FantasyRecapTeam.OPPONENT && it.playerName == "Saquon Barkley" })
        assertEquals(3, FantasyWatchNextSelector.select(targets).size)
    }
}
