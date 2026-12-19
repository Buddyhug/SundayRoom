"""Capture a redacted playback timeline from a debug Shield APK."""

from __future__ import annotations

import argparse
import ShieldTarget
import json
import subprocess
import time
from pathlib import Path

from PlaybackTimelineInspector import inspect_timeline


ACTION_SAVE_PLAYBACK_DIAGNOSTICS = "com.sundayroom.app.action.SAVE_PLAYBACK_DIAGNOSTICS"
REMOTE_FILE = "files/sundayroom-playback-timeline.txt"


def _run(adb: str, args: list[str], serial: str | None, timeout: int = 20) -> subprocess.CompletedProcess[str]:
    command = [adb]
    if serial:
        command.extend(["-s", serial])
    command.extend(args)
    return subprocess.run(command, capture_output=True, text=True, timeout=timeout, check=False)


def _summary(report: dict, output: Path) -> dict:
    return {
        "ok": bool(report.get("ok")),
        "redacted": True,
        "output": str(output),
        "profile": report.get("profile", "unknown"),
        "player_identity": report.get("player_identity", "unknown"),
        "event_count": report.get("event_count", 0),
        "attempt_count": report.get("attempt_count", 0),
        "first_ready_ms": report.get("first_ready_ms"),
        "first_frame_ms": report.get("first_frame_ms"),
        "stall_count": report.get("stall_count", 0),
        "error_count": report.get("error_count", 0),
        "failover_count": report.get("failover_count", 0),
    }


def capture_timeline(adb: str, output: Path, serial: str | None = None) -> tuple[int, dict]:
    try:
        state = _run(adb, ["get-state"], serial, timeout=10)
        if state.returncode != 0 or state.stdout.strip() != "device":
            return 2, {"ok": False, "redacted": True, "error": "shield_not_ready"}
        package = ShieldTarget.target(lambda args: _run(adb, args, serial))
        cleared = _run(adb, ["shell", "run-as", package, "rm", "-f", REMOTE_FILE], serial)
        if cleared.returncode:
            return 2, {"ok": False, "redacted": True, "error": "capture_reset_failed"}
        started = _run(
            adb,
            [
                "shell",
                "am",
                "start",
                "-n",
                ShieldTarget.activity(package),
                "-a",
                ACTION_SAVE_PLAYBACK_DIAGNOSTICS,
            ],
            serial,
            timeout=20,
        )
        if started.returncode != 0:
            return 2, {"ok": False, "redacted": True, "error": "capture_action_failed"}
        time.sleep(1.0)
        captured = _run(adb, ["shell", "run-as", package, "cat", REMOTE_FILE], serial, timeout=20)
        if captured.returncode != 0 or not captured.stdout.strip():
            return 1, {"ok": False, "redacted": True, "error": "capture_file_missing"}
        try:
            report = inspect_timeline(captured.stdout)
        except ValueError as error:
            error_name = "timeline_empty" if str(error) == "timeline contains no events" else "invalid_timeline"
            return 1, {"ok": False, "redacted": True, "error": error_name, "output": str(output)}
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(captured.stdout, encoding="utf-8")
        return (0 if report["ok"] else 1), _summary(report, output)
    except (OSError, subprocess.TimeoutExpired):
        return 2, {"ok": False, "redacted": True, "error": "adb_command_failed"}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial")
    parser.add_argument("--output", type=Path, default=Path("sundayroom-playback-timeline.txt"))
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    code, report = capture_timeline(args.adb, args.output, args.serial)
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return code


if __name__ == "__main__":
    raise SystemExit(main())
