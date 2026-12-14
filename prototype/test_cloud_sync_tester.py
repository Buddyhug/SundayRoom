import json
import subprocess
import sys
import unittest
from pathlib import Path

from CloudSyncTester import merge_entity, run_suite


FIXTURE = Path(__file__).with_name("cloud_sync_tester_fixture.json")


class CloudSyncTesterTests(unittest.TestCase):
    def test_fixture_suite_passes(self):
        report = run_suite(json.loads(FIXTURE.read_text(encoding="utf-8")))
        self.assertTrue(report["ok"])
        self.assertEqual("sundayroom.v1", report["api_version"])
        self.assertEqual(6, report["passed"])

    def test_newer_tombstone_cannot_be_resurrected(self):
        winner = merge_entity(
            {"revision": 2, "changedAtMs": 200, "deviceId": "shield", "deleted": False},
            {"revision": 3, "changedAtMs": 100, "deviceId": "phone", "deleted": True},
        )
        self.assertEqual("phone", winner["deviceId"])
        self.assertTrue(winner["deleted"])

    def test_equal_revision_timestamp_tombstone_wins_before_device_tie_break(self):
        winner = merge_entity(
            {"revision": 4, "changedAtMs": 400, "deviceId": "shield", "deleted": False},
            {"revision": 4, "changedAtMs": 400, "deviceId": "phone", "deleted": True},
        )
        self.assertEqual("phone", winner["deviceId"])
        self.assertTrue(winner["deleted"])

    def test_cli_is_machine_readable_and_redacted(self):
        script = Path(__file__).with_name("CloudSyncTester.py")
        result = subprocess.run(
            [sys.executable, str(script), "--fixture", str(FIXTURE), "--json"],
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertEqual(0, result.returncode)
        output = result.stdout.lower()
        self.assertNotIn("password", output)
        self.assertNotIn("http", output)
        self.assertTrue(json.loads(result.stdout)["ok"])


if __name__ == "__main__":
    unittest.main()
