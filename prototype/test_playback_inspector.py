import json
import subprocess
import sys
import unittest
from pathlib import Path

from PlaybackInspector import inspect_playback


FIXTURE = Path(__file__).with_name("playback_inspector_fixture.json")


class PlaybackInspectorTests(unittest.TestCase):
    def test_fixture_proves_single_player_and_connection(self):
        payload = json.loads(FIXTURE.read_text(encoding="utf-8"))
        report = inspect_playback(payload)
        self.assertTrue(report["ok"])
        self.assertTrue(report["player_identity_stable"])
        self.assertEqual(1, report["provider_connections_max"])
        self.assertEqual(0, report["layout_retunes"])
        self.assertEqual([1320, 860], report["tune_timings_ms"])

    def test_detects_player_restart_and_second_connection(self):
        payload = {"playerIds": ["media3-player-1", "media3-player-2"], "connectionCounts": [1, 2]}
        report = inspect_playback(payload)
        self.assertFalse(report["ok"])
        self.assertIn("player_identity_changed", report["issues"])
        self.assertIn("multiple_provider_connections", report["issues"])

    def test_redacts_sensitive_fixture_fields(self):
        payload = {
            "playerIds": ["media3-player-1"],
            "connectionCounts": [1],
            "errors": [{"code": "https://provider.invalid/secret?token=hidden", "count": 1}],
            "tracks": {"video": "h264"},
        }
        report = inspect_playback(payload)
        encoded = json.dumps(report).lower()
        self.assertNotIn("provider.invalid", encoded)
        self.assertNotIn("token", encoded)
        self.assertTrue(report["redacted"])

    def test_cli_fixture_is_machine_readable(self):
        script = Path(__file__).with_name("PlaybackInspector.py")
        result = subprocess.run(
            [sys.executable, str(script), "--fixture", str(FIXTURE), "--json"],
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertEqual(0, result.returncode)
        self.assertTrue(json.loads(result.stdout)["ok"])


if __name__ == "__main__":
    unittest.main()
