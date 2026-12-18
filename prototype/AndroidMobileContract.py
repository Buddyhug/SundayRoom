"""Validate the default Android artifact remains a distinct mobile target."""
import argparse
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

def source_checks(root: Path = ROOT) -> list[dict]:
    gradle = (root / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    manifest = (root / "app" / "src" / "main" / "AndroidManifest.xml").read_text(encoding="utf-8")
    return [
        {"name": "mobile_default_application", "ok": 'applicationId = "com.sundayroom.app"' in gradle},
        {"name": "mobile_default_min_sdk", "ok": "minSdk = 23" in gradle},
        {"name": "mobile_launcher", "ok": "android.intent.action.MAIN" in manifest and "android.intent.category.LAUNCHER" in manifest},
        {"name": "mobile_tv_support_optional", "ok": 'android.software.leanback" android:required="false"' in manifest},
    ]

def parse_badging(output: str) -> dict:
    match = re.search(r"^package: name='([^']+)'", output, re.MULTILINE)
    return {"package": match.group(1) if match else None, "launchable": "launchable-activity:" in output}

def artifact_checks(output: str) -> list[dict]:
    parsed = parse_badging(output)
    return [
        {"name": "mobile_artifact_package", "ok": parsed["package"] == "com.sundayroom.app"},
        {"name": "mobile_artifact_launcher", "ok": parsed["launchable"]},
    ]

def run_contract(root: Path = ROOT, badging: str | None = None) -> dict:
    checks = source_checks(root)
    if badging is not None:
        checks.extend(artifact_checks(badging))
    return {"ok": all(item["ok"] for item in checks), "checks": checks, "redacted": True}

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--badging-file", type=Path)
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    badging = args.badging_file.read_text(encoding="utf-8") if args.badging_file else None
    report = run_contract(badging=badging)
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report["ok"] else 1

if __name__ == "__main__":
    raise SystemExit(main())
