"""Run the credential-safe Sunday Room regression checks as one report."""
import argparse
import json
import os
import shutil
import subprocess
import sys
from dataclasses import asdict
from pathlib import Path

from RoadmapCheckpoint import read_checkpoint


ROOT = Path(__file__).resolve().parents[1]
PYTHON = Path(sys.executable)
ANDROID_BUILD_TIMEOUT = 600


def _run(name: str, command: list[str], timeout: int = 120, environment: dict | None = None) -> dict:
    try:
        result = subprocess.run(
            command,
            cwd=ROOT,
            capture_output=True,
            text=True,
            timeout=timeout,
            check=False,
            env=environment,
        )
    except (OSError, subprocess.TimeoutExpired) as error:
        return {"name": name, "ok": False, "exit_code": 2, "error": type(error).__name__}
    report = {
        "name": name,
        "ok": result.returncode == 0,
        "exit_code": result.returncode,
    }
    if result.returncode != 0:
        # Keep the machine-readable report useful when a local tool fails, but
        # never return an entire build log or anything beyond the final bounded
        # diagnostic lines.
        output = (result.stderr or result.stdout or "").strip().splitlines()
        if output:
            report["detail"] = " ".join(output[-3:])[-1000:]
    return report


def _tool(name: str, script: str, args: list[str], timeout: int = 120) -> dict:
    command = [str(PYTHON), str(ROOT / "prototype" / script), *args]
    result = _run(name, command, timeout=timeout)
    if result["ok"]:
        result["summary"] = "passed"
    return result


def _browser_regression() -> dict:
    node = shutil.which("node")
    if not node:
        return {"name": "playlist_studio_browser", "ok": True, "skipped": True, "reason": "node_not_found"}
    return _run(
        "playlist_studio_browser",
        [node, str(ROOT / "prototype" / "PlaylistStudioBrowserTest.mjs")],
        # Headless browser startup can be slow on a cold Windows runner while
        # the companion and Chrome profile are initialized together.
        timeout=240,
    )


def _android_environment() -> dict[str, str]:
    environment = os.environ.copy()
    sdk_candidates = [
        Path(environment['ANDROID_HOME']) if environment.get('ANDROID_HOME') else None,
        Path(environment['ANDROID_SDK_ROOT']) if environment.get('ANDROID_SDK_ROOT') else None,
        Path(environment['SUNDAY_ROOM_ANDROID_SDK']) if environment.get('SUNDAY_ROOM_ANDROID_SDK') else None,
        ROOT / 'work' / 'android-toolchain' / 'android-sdk',
        Path.home() / 'AppData' / 'Local' / 'Android' / 'Sdk',
        Path.home() / 'Android' / 'Sdk',
        Path('/opt/android-sdk'),
        Path('/usr/local/lib/android/sdk'),
    ]
    sdk = next((candidate for candidate in sdk_candidates if candidate and candidate.is_dir()), None)
    if sdk:
        environment['ANDROID_HOME'] = str(sdk)
        environment['ANDROID_SDK_ROOT'] = str(sdk)
    if environment.get("JAVA_HOME"):
        return environment
    toolchain_root = ROOT / "work" / "android-toolchain" / "jdk"
    candidates = sorted(
        path for path in toolchain_root.glob("*")
        if (path / "bin" / "java.exe").exists() or (path / "bin" / "java").exists()
    )
    if candidates:
        java_home = candidates[-1]
        environment["JAVA_HOME"] = str(java_home)
        environment["PATH"] = str(java_home / "bin") + os.pathsep + environment.get("PATH", "")
    return environment


def run_regression(adb: str | None = None, skip_android: bool = False, serial: str | None = None) -> dict:
    test_environment = os.environ.copy()
    test_environment["SUNDAY_ROOM_REGRESSION"] = "1"
    checks = [
        _run("prototype_tests", [str(PYTHON), "-m", "unittest", "discover", "-s", "prototype", "-p", "test_*.py"], environment=test_environment),
        _tool("remote_control", "RemoteControlSimulator.py", ["--repeat", "5", "--json"]),
        _tool("playback_inspector", "PlaybackInspector.py", ["--fixture", "prototype/playback_inspector_fixture.json", "--json"]),
        _tool("playback_timeline_inspector", "PlaybackTimelineInspector.py", ["--timeline", "prototype/playback_timeline_fixture.txt", "--json"]),
        _tool("playback_quality_comparator", "PlaybackQualityComparator.py", ["--baseline", "prototype/playback_timeline_fixture.txt", "--candidate", "prototype/playback_timeline_candidate_fixture.txt", "--json"]),
        _tool("network_simulator", "NetworkSimulator.py", ["--fixture", "prototype/network_simulator_fixture.json", "--json"]),
        _tool("cloud_sync_tester", "CloudSyncTester.py", ["--fixture", "prototype/cloud_sync_tester_fixture.json", "--json"]),
        _tool("cloud_backup_tester", "CloudBackupTester.py", ["--json"]),
        _tool(
            "open_subtitles_acceptance",
            "OpenSubtitlesTester.py",
            ["--fixture", "prototype/opensubtitles_fixture.json", "--language", "en", "--json"],
        ),
        _tool("android_tv_contract", "AndroidTvContract.py", ["--json"]),
        _tool("android_mobile_contract", "AndroidMobileContract.py", ["--json"]),
        _tool("apple_tv_contract", "AppleTvContract.py", ["--json"]),
        _tool("apple_mobile_contract", "AppleMobileContract.py", ["--json"]),
        _tool("apple_voice_contract", "AppleVoiceContract.py", ["--json"]),
        _tool("cloud_provider_evaluation", "CloudProviderEvaluation.py", ["--json"]),
        _tool("external_fantasy_evaluation", "ExternalFantasyEvaluation.py", ["--json"]),
        _tool("external_acceptance_gate", "ExternalAcceptanceGate.py", ["--json"]),
        _browser_regression(),
    ]
    if not skip_android:
        gradle_command = (
            [str(ROOT / "gradlew.bat")]
            if os.name == "nt"
            else ["bash", str(ROOT / "gradlew")]
        )
        result = _run(
            "android_unit_tests",
            [
                *gradle_command,
                "testDebugUnitTest",
                "testAndroidTvUnitTest",
                "assembleDebug",
                "assembleAndroidTv",
                "--no-daemon",
                "--console=plain",
                "-Pkotlin.compiler.execution.strategy=in-process",
            ],
            timeout=ANDROID_BUILD_TIMEOUT,
            environment=_android_environment(),
        )
        checks.append(result)
    if adb:
        shield_args = ["shield", "--adb", adb, "--json"]
        if serial:
            shield_args.extend(["--serial", serial])
        checks.append(_tool("shield_smoke", "Doctor.py", shield_args))
        journey_args = ["--adb", adb, "--cycles", "5", "--json"]
        if serial:
            journey_args.extend(["--serial", serial])
        checks.append(
            _tool(
                "shield_journey",
                "ShieldJourney.py",
                journey_args,
                timeout=360,
            )
        )
    roadmap = asdict(read_checkpoint(ROOT / "docs" / "Backlog.md"))
    return {
        "ok": all(check["ok"] for check in checks),
        "checks": checks,
        "check_count": len(checks),
        "passed": sum(check["ok"] for check in checks),
        "failed": sum(not check["ok"] for check in checks),
        "redacted": True,
        "roadmap": roadmap,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", help="Optional ADB executable for the redacted Shield smoke.")
    parser.add_argument("--serial", help="ADB serial when more than one device is connected.")
    parser.add_argument("--skip-android", action="store_true", help="Skip the Gradle unit-test check.")
    parser.add_argument("--json", action="store_true", help="Print compact machine-readable output.")
    args = parser.parse_args()
    report = run_regression(args.adb, args.skip_android, args.serial)
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
