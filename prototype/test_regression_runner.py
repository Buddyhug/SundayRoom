import json
import os
import unittest

from RegressionRunner import run_regression


class RegressionRunnerTests(unittest.TestCase):
    def test_local_regression_runner_passes_without_android(self):
        if os.environ.get("SUNDAY_ROOM_REGRESSION") == "1":
            self.skipTest("runner subprocess discovery")
        report = run_regression(skip_android=True)
        self.assertTrue(report["ok"])
        self.assertEqual(report["check_count"], report["passed"])
        self.assertTrue(report["redacted"])
        self.assertNotIn("password", json.dumps(report).lower())


if __name__ == "__main__":
    unittest.main()
