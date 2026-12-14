import json
import subprocess
import sys
import unittest
from pathlib import Path

from NetworkSimulator import run_scenario, run_suite


FIXTURE = Path(__file__).with_name("network_simulator_fixture.json")


class NetworkSimulatorTests(unittest.TestCase):
    def test_fixture_suite_passes_all_network_scenarios(self):
        payload = json.loads(FIXTURE.read_text(encoding="utf-8"))
        report = run_suite(payload)
        self.assertTrue(report["ok"])
        self.assertEqual(5, report["passed"])
        self.assertEqual(0, report["failed"])

    def test_stale_response_is_discarded_and_new_response_applies(self):
        report = run_scenario({
            "name": "generation-check",
            "operations": [
                {"kind": "refresh_start", "generation": 1},
                {"kind": "refresh_start", "generation": 2},
                {"kind": "refresh_response", "generation": 1, "outcome": "success", "revision": 2},
                {"kind": "refresh_response", "generation": 2, "outcome": "success", "revision": 3},
            ],
        })
        self.assertTrue(report["ok"])
        self.assertEqual(1, report["stale_responses_discarded"])
        self.assertEqual([2], report["accepted_generations"])
        self.assertEqual(3, report["catalog_revision"])

    def test_failure_cannot_create_second_connection_or_player(self):
        report = run_scenario({
            "name": "bad-provider",
            "operations": [
                {"kind": "stream_attempt", "outcome": "disconnect", "preserveCurrent": True, "playerId": "media3-player-1"},
                {"kind": "stream_attempt", "outcome": "success", "preserveCurrent": True, "playerId": "media3-player-1"},
            ],
        })
        self.assertTrue(report["ok"])
        self.assertEqual(1, report["max_provider_connections"])
        self.assertTrue(report["player_identity_stable"])

    def test_sensitive_labels_are_not_returned(self):
        report = run_scenario({
            "name": "https://provider.invalid/secret",
            "operations": [{"kind": "stream_attempt", "outcome": "success", "playerId": "media3-player-1"}],
        })
        encoded = json.dumps(report).lower()
        self.assertNotIn("provider.invalid", encoded)
        self.assertTrue(report["redacted"])

    def test_cli_fixture_is_machine_readable(self):
        script = Path(__file__).with_name("NetworkSimulator.py")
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
