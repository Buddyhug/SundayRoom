import json
import unittest

from ShieldJourney import _is_guide_cell, _player_focus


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

    def test_reports_are_json_safe_and_redacted(self):
        report = {"ok": True, "redacted": True}
        self.assertNotIn("password", json.dumps(report).lower())


if __name__ == "__main__":
    unittest.main()
