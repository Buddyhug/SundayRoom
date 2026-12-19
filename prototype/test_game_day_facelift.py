from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
SOURCE = (ROOT / "app/src/main/java/com/sundayroom/app/MainActivity.kt").read_text()


def function(name):
    return SOURCE.split(f"private fun {name}(", 1)[1].split("\n    }", 1)[0]


class GameDayFaceliftTest(unittest.TestCase):
    def test_player_slots_keep_existing_identity_and_focus(self):
        game = function("buildGameScreen")
        self.assertIn("id = R.id.shield_broadcast_surface", game)
        self.assertIn("onSelect = { enterExpanded() }", game)
        self.assertIn("cardVideoSlot = BroadcastVideoSlot", game)
        self.assertIn("R.id.shield_open_live_guide", game)
        self.assertIn("attachPlayer(cardVideoSlot, expanded = false)", function("showScreen"))
        self.assertIn("attachPlayer(expandedVideoSlot, expanded = true)", function("showScreen"))
        self.assertIn("broadcastFocus.requestFocus()", function("showScreen"))
        self.assertIn("Cinema · full screen", function("buildExpandedScreen"))

    def test_cinema_changes_only_the_visible_player_slot(self):
        show = function("showScreen")
        self.assertIn("attachPlayer(cinemaScreen, expanded = next == Screen.CINEMA)", show)
        self.assertIn("val fullBroadcast = next == Screen.CINEMA || next == Screen.ISLAND", show)
        self.assertIn("cinemaScreen.visibility = if (fullBroadcast)", show)
        self.assertIn("islandOverlay.visibility = if (next == Screen.ISLAND)", show)
        self.assertIn("playerView.hideController()", show)
        self.assertIn("Screen.CINEMA, Screen.ISLAND -> showScreen(Screen.EXPANDED)", SOURCE)
        for op in ("setMediaItem(", "player.prepare(", "player.stop(", "ExoPlayer.Builder("):
            self.assertNotIn(op, show)
            self.assertNotIn(op, function("attachPlayer"))

    def test_island_moves_and_resizes_without_attaching_or_retuning(self):
        island = function("renderFantasyIsland")
        self.assertIn("matchup.status.label", island)
        self.assertIn("islandOverlay.layoutParams = params", island)
        self.assertIn("IslandCorner.BOTTOM_LEFT", island)
        self.assertIn("IslandSize.EXPANDED", island)
        self.assertIn("saveLocalPreference(LOCAL_ISLAND_SETTINGS", function("updateIslandSettings"))
        self.assertIn("addView(islandOverlay", function("buildUi"))
        for name in ("renderFantasyIsland", "updateIslandSettings", "chooseIslandCorner", "showIslandMenu"):
            for op in ("setMediaItem(", "player.prepare(", "player.stop(", "attachPlayer(", "ExoPlayer.Builder("):
                self.assertNotIn(op, function(name), name)

    def test_mini_island_has_only_scores_and_source(self):
        island = function("renderFantasyIsland")
        self.assertIn("IslandSize.MINI -> 204", island)
        self.assertIn("renderMiniIsland(matchup)", island)
        mini = function("renderMiniIsland")
        self.assertIn("MiniIslandLabels.source", mini)
        self.assertIn("matchup.myTeam.score", mini)
        self.assertIn("matchup.opponent.score", mini)
        self.assertIn("matchup.myTeam.name", mini)
        self.assertNotIn("roster(", mini)
        self.assertNotIn("projectedScore", mini)
        self.assertIn("chooseIslandSize()", function("showIslandMenu"))
        for name in ("renderMiniIsland", "chooseIslandSize"):
            for op in ("setMediaItem(", "player.prepare(", "attachPlayer(", "ExoPlayer.Builder("):
                self.assertNotIn(op, function(name))

    def test_fantasy_rebuild_reuses_player_host(self):
        body = function("buildUi")
        self.assertIn("if (::playerHost.isInitialized)", body)
        self.assertIn("(playerHost.parent as? ViewGroup)?.removeView(playerHost)", body)
        self.assertEqual(1, body.count("addView(playerView,"))

    def test_retry_resets_existing_item_without_replacing_media(self):
        retry = function("retryExistingPlayback")
        self.assertIn("player.stop()", retry)
        self.assertIn("player.prepare()", retry)
        self.assertIn("player.seekTo(resumePosition)", retry)
        self.assertNotIn("setMediaItem(", retry)
        self.assertNotIn("ExoPlayer.Builder(", retry)

    def test_presentation_never_tunes_or_builds_player(self):
        for name in ("matchupScorecard", "roster", "showFullMatchupRosters"):
            body = function(name)
            for operation in ("playChannel(", "prepare(", "setMediaItem(", "attachPlayer(", "ExoPlayer.Builder("):
                self.assertNotIn(operation, body, name)

    def test_scorecard_is_clear_about_data_and_does_not_fake_win_probability(self):
        card = function("matchupScorecard")
        self.assertIn("matchup.status.label", card)
        self.assertIn("matchup.status == FantasyDataStatus.SAMPLE", card)
        self.assertIn("GameDayPresentation.scoreShare", card)
        self.assertIn("matchup.myWinProbability?.let", card)
        self.assertIn("Yahoo win estimate", card)
        self.assertIn("limit = 3", function("renderGameMatchupSidebar"))
        self.assertIn("showFullMatchupRosters()", function("renderGameMatchupSidebar"))

    def test_score_alert_does_not_focus_or_touch_player(self):
        alert = function("showScoreAlert")
        self.assertIn("scoreAlertMode.allows", alert)
        self.assertIn("isFocusable = false", alert)
        self.assertIn("isClickable = false", alert)
        self.assertIn("PREVIEW · SAMPLE SCORE CHANGE", alert)
        self.assertIn("postDelayed(dismissScoreAlert, 4500L)", alert)
        self.assertIn("clearScoreAlert()", function("showScreen"))
        for operation in ("requestFocus(", "playChannel(", "prepare(", "setMediaItem(", "attachPlayer(", "buildUi(", "showScreen("):
            self.assertNotIn(operation, alert)
        self.assertIn("if (!isDebuggable) return", function("handleAutomationIntent"))

    def test_yahoo_import_updates_only_fantasy_views(self):
        body = function("applyYahooSnapshot")
        for operation in ("playChannel(", "prepare(", "setMediaItem(", "attachPlayer(", "buildUi(", "showScreen("):
            self.assertNotIn(operation, body)
        self.assertIn("renderFantasyIsland()", body)
        self.assertIn("fantasyRequestGate.begin()", body)


if __name__ == "__main__":
    unittest.main()
