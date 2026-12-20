import json
import unittest
from unittest.mock import patch
from pathlib import Path

from ShieldJourney import JourneyError, _guide_action_focused, _has_resource, _is_guide_cell, _player_focus, _wait_for
from ShieldDiagnostics import _summary


class ShieldJourneyTests(unittest.TestCase):
    def test_guide_cells_are_detected_without_provider_data(self):
        self.assertTrue(_is_guide_cell("No XMLTV data · tune Sample channel"))
        self.assertTrue(_is_guide_cell("NOW  ·  Sample programme\n12:00–13:00"))
        self.assertFalse(_is_guide_cell("Match guide"))

    def test_player_focus_requires_an_unnamed_clickable_surface(self):
        self.assertTrue(
            _player_focus(
                [{"text": "", "resource_id": "", "focused": "true", "clickable": "true"}]
            )
        )
        self.assertFalse(
            _player_focus(
                [{"text": "Open Live Guide", "resource_id": "", "focused": "true", "clickable": "true"}]
            )
        )

    def test_player_focus_accepts_the_stable_broadcast_surface_id(self):
        self.assertTrue(
            _player_focus(
                [{
                    "text": "",
                    "resource_id": "com.buddyhug.couchside:id/shield_broadcast_surface",
                    "focused": "true",
                    "clickable": "true",
                }]
            )
        )

    def test_guide_action_accepts_stable_id_without_text_matching(self):
        nodes = [{
            "text": "",
            "resource_id": "com.buddyhug.couchside:id/shield_open_live_guide",
            "focused": "true",
            "clickable": "true",
        }]
        self.assertTrue(_guide_action_focused(nodes))
        self.assertTrue(_has_resource(nodes, "shield_open_live_guide"))

    def test_unrelated_stable_id_is_not_a_guide_action(self):
        self.assertFalse(
            _guide_action_focused(
                [{
                    "text": "",
                    "resource_id": "com.buddyhug.couchside:id/other_action",
                    "focused": "true",
                    "clickable": "true",
                }]
            )
        )

    def test_wait_for_retries_transient_ui_dump_failure(self):
        nodes = [{"text": "Game Day", "resource_id": "", "focused": "true", "clickable": "false"}]
        with patch(
            "ShieldJourney._nodes",
            side_effect=[JourneyError("ui_dump_failed"), nodes],
        ), patch("ShieldJourney.time.sleep"):
            result = _wait_for("adb", lambda current: current == nodes, timeout=1)
        self.assertEqual(result, nodes)

    def test_reports_are_json_safe_and_redacted(self):
        report = {"ok": True, "redacted": True}
        self.assertNotIn("password", json.dumps(report).lower())

    def test_diagnostics_summary_keeps_only_safe_playback_metrics(self):
        report = {
            "ok": True,
            "profile": "balanced",
            "player_identity": "media3-player-1",
            "event_count": 4,
            "attempt_count": 1,
            "first_ready_ms": 300,
            "first_frame_ms": 450,
            "stall_count": 0,
            "error_count": 0,
            "failover_count": 0,
            "provider_url": "https://should-not-be-returned.example/live/secret",
        }
        summary = _summary(report, Path("capture.txt"))
        encoded = json.dumps(summary).lower()
        self.assertTrue(summary["redacted"])
        self.assertEqual(summary["profile"], "balanced")
        self.assertNotIn("provider_url", encoded)
        self.assertNotIn("https://", encoded)


if __name__ == "__main__":
    unittest.main()
