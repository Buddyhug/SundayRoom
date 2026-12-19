"""Validate the Android TV source and assembled APK contract."""
import argparse
import json
import os
import re
import shutil
import subprocess
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def _check(name: str, ok: bool) -> dict:
    return {"name": name, "ok": ok}


def source_checks(root: Path = ROOT) -> list[dict]:
    gradle = (root / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    manifest = (root / "app" / "src" / "androidTv" / "AndroidManifest.xml").read_text(encoding="utf-8")
    return [
        _check("android_tv_build_type", 'create("androidTv")' in gradle),
        _check("android_tv_package_suffix", 'applicationIdSuffix = ".tv"' in gradle),
        _check("android_tv_debug_fallback", 'matchingFallbacks += listOf("debug")' in gradle),
        _check(
            "android_tv_leanback_required",
            'android:name="android.software.leanback" android:required="true"' in manifest,
        ),
        _check(
            "android_tv_touchscreen_optional",
            'android:name="android.hardware.touchscreen" android:required="false"' in manifest,
        ),
    ]


def parse_badging(output: str) -> dict:
    package_match = re.search(r"^package: name='([^']+)'[^\n]*versionName='([^']+)'", output, re.MULTILINE)
    return {
        "package": package_match.group(1) if package_match else None,
        "label": re.search(r"^application: label='([^']*)'", output, re.MULTILINE).group(1)
        if re.search(r"^application: label='([^']*)'", output, re.MULTILINE) else None,
        "version_name": package_match.group(2) if package_match else None,
        "leanback": "uses-feature: name='android.software.leanback'" in output,
        "touchscreen_optional": "uses-feature-not-required: name='android.hardware.touchscreen'" in output,
        "launchable": "launchable-activity:" in output,
        "leanback_launchable": "leanback-launchable-activity:" in output,
        "banner": "application: label=" in output and " banner='" in output,
    }


def artifact_checks(output: str, beta: bool = False, preview: bool = False) -> list[dict]:
    parsed = parse_badging(output)
    expected_id = "com.sundayroom.app.tv.preview" if preview else "com.sundayroom.app.tv.beta" if beta else "com.sundayroom.app.tv"
    expected_suffix = "-tv-preview" if preview else "-tv-beta" if beta else "-tv"
    expected_label = "Sunday Room Preview" if preview else "Sunday Room Beta" if beta else "Sunday Room"
    return [
        _check("android_tv_application_id", parsed["package"] == expected_id),
        _check("android_tv_version_suffix", isinstance(parsed["version_name"], str) and parsed["version_name"].endswith(expected_suffix)),
        _check("android_tv_application_label", parsed["label"] == expected_label),
        _check("android_tv_leanback_feature", parsed["leanback"]),
        _check("android_tv_touchscreen_feature", parsed["touchscreen_optional"]),
        _check("android_tv_launcher", parsed["launchable"] and parsed["leanback_launchable"]),
        _check("android_tv_banner", parsed["banner"]),
    ]


def find_aapt2(explicit: str | None = None) -> Path | None:
    if explicit:
        candidate = Path(explicit)
        return candidate if candidate.is_file() else None
    on_path = shutil.which("aapt2") or shutil.which("aapt2.exe")
    if on_path:
        return Path(on_path)
    sdk_candidates = [
        Path(value)
        for value in (
            os.environ.get("ANDROID_HOME"),
            os.environ.get("ANDROID_SDK_ROOT"),
            os.environ.get("SUNDAY_ROOM_ANDROID_SDK"),
        )
        if value
    ]
    sdk_candidates.extend(
        [
            Path.home() / "AppData" / "Local" / "Android" / "Sdk",
            Path("/opt/android-sdk"),
            ROOT / "work" / "android-toolchain" / "android-sdk",
        ]
    )
    for sdk in sdk_candidates:
        if not sdk.is_dir():
            continue
        matches = sorted(
            (sdk / "build-tools").glob("*/aapt2*"),
            key=lambda path: path.parent.name,
            reverse=True,
        )
        for candidate in matches:
            if candidate.is_file() and candidate.name in {"aapt2", "aapt2.exe"}:
                return candidate
    return None


def apk_checks(apk: Path, aapt2: Path | None, beta: bool = False, preview: bool = False) -> list[dict]:
    if not apk.is_file():
        return [_check("android_tv_apk_exists", False)]
    if aapt2 is None:
        return [_check("android_tv_aapt2_available", False)]
    try:
        result = subprocess.run(
            [str(aapt2), "dump", "badging", str(apk)],
            capture_output=True,
            text=True,
            timeout=30,
            check=False,
        )
    except (OSError, subprocess.TimeoutExpired):
        return [_check("android_tv_apk_inspectable", False)]
    if result.returncode != 0:
        return [_check("android_tv_apk_inspectable", False)]
    return artifact_checks(result.stdout, beta, preview)


def run_contract(root: Path = ROOT, apk: Path | None = None, aapt2: str | None = None, beta: bool = False, preview: bool = False) -> dict:
    checks = source_checks(root)
    if apk is not None:
        checks.extend(apk_checks(apk, find_aapt2(aapt2), beta, preview))
    return {
        "ok": all(item["ok"] for item in checks),
        "checks": checks,
        "redacted": True,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=ROOT)
    parser.add_argument("--apk", type=Path)
    parser.add_argument("--aapt2")
    variants = parser.add_mutually_exclusive_group()
    variants.add_argument("--beta", action="store_true", help="Validate an isolated TV beta APK")
    variants.add_argument("--preview", action="store_true", help="Validate a Cinema preview APK")
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    report = run_contract(args.repo, args.apk, args.aapt2, args.beta, args.preview)
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
