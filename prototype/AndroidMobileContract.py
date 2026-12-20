"""Validate the default Android artifact remains a distinct mobile target."""
import argparse
import json
import re
import shutil
import subprocess
import os
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

def source_checks(root: Path = ROOT) -> list[dict]:
    gradle = (root / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    manifest = (root / "app" / "src" / "main" / "AndroidManifest.xml").read_text(encoding="utf-8")
    activity = (root / "app" / "src" / "main" / "java" / "com" / "sundayroom" / "app" / "MainActivity.kt").read_text(encoding="utf-8")
    mobile_manifest_path = root / "app" / "src" / "mobile" / "AndroidManifest.xml"
    mobile_manifest = mobile_manifest_path.read_text(encoding="utf-8") if mobile_manifest_path.is_file() else ""
    return [
        {"name": "mobile_default_application", "ok": 'applicationId = "com.sundayroom.app"' in gradle},
        {"name": "mobile_default_min_sdk", "ok": "minSdk = 23" in gradle},
        {"name": "mobile_launcher", "ok": "android.intent.action.MAIN" in manifest and "android.intent.category.LAUNCHER" in manifest},
        {"name": "mobile_tv_support_optional", "ok": 'android.software.leanback" android:required="false"' in manifest},
        {"name": "mobile_rotation_enabled", "ok": 'android:screenOrientation="unspecified"' in mobile_manifest},
        {"name": "mobile_resize_enabled", "ok": 'android:resizeableActivity="true"' in mobile_manifest},
        {"name": "mobile_picture_in_picture_enabled", "ok": 'android:supportsPictureInPicture="true"' in mobile_manifest},
        {"name": "mobile_picture_in_picture_guarded", "ok": "if (!isMobileTarget || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return" in activity and "enterPictureInPictureMode(" in activity},
        {"name": "mobile_picture_in_picture_reuses_media_player", "ok": "screen != Screen.MEDIA_PLAYER" in activity and "player.playWhenReady" in activity},
        {"name": "mobile_game_day_stacks", "ok": "orientation = if (isMobileTarget) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL" in activity},
        {"name": "mobile_expanded_stacks", "ok": "if (isMobileTarget) LinearLayout.LayoutParams(-1, 0, 0.58f)" in activity},
        {"name": "mobile_navigation_scrolls", "ok": "HorizontalScrollView(this)" in activity and "if (isMobileTarget)" in activity},
        {"name": "mobile_system_back_callback", "ok": "registerSystemBackCallback()" in activity and "OnBackInvokedDispatcher.PRIORITY_DEFAULT" in activity and "unregisterOnBackInvokedCallback" in activity},
        {"name": "mobile_back_uses_screen_stack", "ok": "private fun handleBackNavigation()" in activity and "Screen.MEDIA_PLAYER -> showScreen(mediaPlayerReturnScreen)" in activity},
    ]

def parse_badging(output: str) -> dict:
    match = re.search(r"^package: name='([^']+)'", output, re.MULTILINE)
    return {"package": match.group(1) if match else None, "launchable": "launchable-activity:" in output}

def artifact_checks(output: str, package: str = "com.sundayroom.app") -> list[dict]:
    parsed = parse_badging(output)
    return [
        {"name": "mobile_artifact_package", "ok": parsed["package"] == package},
        {"name": "mobile_artifact_launcher", "ok": parsed["launchable"]},
    ]

def run_contract(root: Path = ROOT, badging: str | None = None) -> dict:
    checks = source_checks(root)
    if badging is not None:
        checks.extend(artifact_checks(badging))
    return {"ok": all(item["ok"] for item in checks), "checks": checks, "redacted": True}

def apk_badging(apk: Path) -> str | None:
    aapt2 = shutil.which("aapt2") or shutil.which("aapt2.exe")
    for value in (os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT"), "/opt/android-sdk"):
        if not aapt2 and value:
            candidates = sorted(Path(value).glob("build-tools/*/aapt2*"), key=lambda item: item.parent.name, reverse=True)
            if candidates:
                aapt2 = str(candidates[0])
                break
    if not aapt2 or not apk.is_file():
        return None
    result = subprocess.run([aapt2, "dump", "badging", str(apk)], capture_output=True, text=True, check=False, timeout=30)
    return result.stdout if result.returncode == 0 else None

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--badging-file", type=Path)
    parser.add_argument("--apk", type=Path)
    parser.add_argument("--package", default="com.sundayroom.app")
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    badging = args.badging_file.read_text(encoding="utf-8") if args.badging_file else (apk_badging(args.apk) if args.apk else None)
    report = run_contract(badging=badging)
    if badging is not None:
        report["checks"] = source_checks() + artifact_checks(badging, args.package)
        report["ok"] = all(item["ok"] for item in report["checks"])
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report["ok"] else 1

if __name__ == "__main__":
    raise SystemExit(main())
