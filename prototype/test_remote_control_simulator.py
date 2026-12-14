import json
import subprocess
import sys
import unittest
from pathlib import Path

from RemoteControlSimulator import RemoteControlState, run_acceptance, run_events


class RemoteControlSimulatorTests(unittest.TestCase):
    def test_five_cycle_acceptance_preserves_player_and_focus(self):
        report = run_acceptance(5)
        self.assertTrue(report["ok"])
        self.assertTrue(report["browse_preserved_channel"])
        self.assertTrue(report["player_identity_preserved"])
        self.assertEqual(1, report["provider_connections"])
        self.assertEqual("broadcast_card", report["final_focus"])

    def test_guide_select_is_the_only_tune_in_navigation(self):
        state = RemoteControlState()
        state.apply("select_channel", "sample-redzone")
        state.apply("back")
        state.apply("expand")
        state.apply("guide")
        state.apply("browse", "sample-giants")
        self.assertEqual("sample-redzone", state.current_channel)
        self.assertEqual(1, state.retunes)
        state.apply("select_guide", "sample-giants")
        self.assertEqual("sample-giants", state.current_channel)
        self.assertEqual(2, state.retunes)

    def test_fixture_events_are_machine_readable(self):
        report = run_events([
            {"event": "select_channel", "value": "sample-redzone"},
            {"event": "back"},
            {"event": "expand"},
            {"event": "guide"},
            {"event": "browse", "value": "sample-giants"},
            {"event": "back"},
        ])
        self.assertEqual({"game_day", "broadcast_card"}, {report["screen"], report["focus"]})
        self.assertEqual(1, report["provider_connections"])
        self.assertEqual(1, report["retunes"])

    def test_cli_does_not_emit_fixture_urls_or_credentials(self):
        script = Path(__file__).with_name("RemoteControlSimulator.py")
        result = subprocess.run(
            [sys.executable, str(script), "--repeat", "5", "--json"],
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertEqual(0, result.returncode)
        payload = json.loads(result.stdout)
        self.assertTrue(payload["ok"])
        self.assertNotIn("http", result.stdout.lower())
        self.assertNotIn("password", result.stdout.lower())


if __name__ == "__main__":
    unittest.main()
