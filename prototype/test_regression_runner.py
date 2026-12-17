import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

from RegressionRunner import _android_environment, _run, run_regression
from RoadmapCheckpoint import read_checkpoint


class RegressionRunnerTests(unittest.TestCase):
    def test_android_environment_honors_explicit_sdk_override(self):
        with TemporaryDirectory() as sdk:
            environment = os.environ.copy()
            environment.pop("ANDROID_HOME", None)
            environment.pop("ANDROID_SDK_ROOT", None)
            environment["SUNDAY_ROOM_ANDROID_SDK"] = sdk
            with patch.dict(os.environ, environment, clear=True):
                configured = _android_environment()

        self.assertEqual(str(Path(sdk)), configured["ANDROID_HOME"])
        self.assertEqual(str(Path(sdk)), configured["ANDROID_SDK_ROOT"])

    def test_failed_tool_reports_only_bounded_tail(self):
        class Failed:
            returncode = 1
            stderr = "line one\nline two\nline three\nline four"
            stdout = ""

        with patch("RegressionRunner.subprocess.run", return_value=Failed()):
            report = _run("example", ["example"])

        self.assertFalse(report["ok"])
        self.assertEqual(report["detail"], "line two line three line four")

    def test_local_regression_runner_passes_without_android(self):
        if os.environ.get("SUNDAY_ROOM_REGRESSION") == "1":
            self.skipTest("runner subprocess discovery")
        report = run_regression(skip_android=True)
        self.assertTrue(report["ok"])
        self.assertEqual(report["check_count"], report["passed"])
        self.assertTrue(report["redacted"])
        checkpoint = read_checkpoint(Path(__file__).resolve().parents[1] / "docs" / "Backlog.md")
        self.assertEqual(report["roadmap"]["completed_items"], checkpoint.completed_items)
        self.assertEqual(report["roadmap"]["total_items"], checkpoint.total_items)
        self.assertNotIn("password", json.dumps(report).lower())

    def test_shield_serial_is_forwarded_to_diagnostics_and_journey(self):
        with patch(
            "RegressionRunner._run",
            return_value={"name": "check", "ok": True, "exit_code": 0},
        ), patch(
            "RegressionRunner._tool",
            return_value={"name": "tool", "ok": True, "exit_code": 0},
        ) as tool:
            report = run_regression(adb="adb.exe", skip_android=True, serial="shield-serial")

        self.assertTrue(report["ok"])
        doctor_args = next(
            call.args[2] for call in tool.call_args_list if call.args[1] == "Doctor.py"
        )
        journey_args = next(
            call.args[2] for call in tool.call_args_list if call.args[1] == "ShieldJourney.py"
        )
        self.assertEqual(doctor_args[-2:], ["--serial", "shield-serial"])
        self.assertEqual(journey_args[-2:], ["--serial", "shield-serial"])

    def test_tv_package_is_forwarded_to_diagnostics_and_journey(self):
        with patch(
            "RegressionRunner._run",
            return_value={"name": "check", "ok": True, "exit_code": 0},
        ), patch(
            "RegressionRunner._tool",
            return_value={"name": "tool", "ok": True, "exit_code": 0},
        ) as tool:
            report = run_regression(
                adb="adb.exe",
                skip_android=True,
                serial="shield-serial",
                package="com.sundayroom.app.tv",
            )

        self.assertTrue(report["ok"])
        doctor_args = next(
            call.args[2] for call in tool.call_args_list if call.args[1] == "Doctor.py"
        )
        journey_args = next(
            call.args[2] for call in tool.call_args_list if call.args[1] == "ShieldJourney.py"
        )
        self.assertEqual(doctor_args[-2:], ["--package", "com.sundayroom.app.tv"])
        self.assertEqual(journey_args[-2:], ["--package", "com.sundayroom.app.tv"])


if __name__ == "__main__":
    unittest.main()
