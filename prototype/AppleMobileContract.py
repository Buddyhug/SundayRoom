"""Validate the credential-safe Apple mobile planning contract."""
import argparse
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def _check(name: str, ok: bool) -> dict:
    return {"name": name, "ok": ok}


def source_checks(root: Path = ROOT) -> list[dict]:
    spec = (root / "docs" / "Apple-Mobile.md").read_text(encoding="utf-8")
    architecture = (root / "docs" / "Architecture.md").read_text(encoding="utf-8")
    project_path = root / "apple-mobile" / "project.yml"
    source_path = root / "apple-mobile" / "SundayRoomMobile" / "MobileGameDayView.swift"
    guide_path = root / "apple-mobile" / "SundayRoomMobile" / "GuideModels.swift"
    project = project_path.read_text(encoding="utf-8") if project_path.is_file() else ""
    source = source_path.read_text(encoding="utf-8") if source_path.is_file() else ""
    guide = guide_path.read_text(encoding="utf-8") if guide_path.is_file() else ""
    return [
        _check("apple_mobile_native_stack", "Swift" in spec and "AVFoundation" in spec),
        _check("apple_mobile_local_first", "without cloud access" in spec),
        _check("apple_mobile_no_stream_relay", "never relay provider streams" in spec),
        _check("apple_mobile_guide_no_retune", "Guide browsing does not retune" in spec),
        _check("apple_mobile_accessibility", "VoiceOver" in spec and "Dynamic Type" in spec),
        _check("apple_mobile_architecture_boundary", "independent native target" in architecture),
        _check("apple_mobile_credentials_boundary", "credentials in source control or logs" in spec),
        _check("apple_mobile_project", "platform: iOS" in project and "PRODUCT_BUNDLE_IDENTIFIER: com.sundayroom.mobile" in project),
        _check("apple_mobile_avplayer", "let player = AVPlayer()" in source),
        _check("apple_mobile_guide_no_retune_source", "mutating func select(_ id: String) -> GuideSelection" in guide and "if playingID == id" in guide),
        _check("apple_mobile_m3u_xmltv_source", "enum M3UPlaylist" in guide and "enum XMLTVGuide" in guide),
        _check("apple_mobile_caption_selection", "mediaSelectionGroup(forMediaCharacteristic: .legible)" in source and "item.select(group.options[index], in: group)" in source),
        _check("apple_mobile_theme_picker", '@AppStorage("sundayroom.mobile.theme") private var themeID = "classic"' in source and "struct MobileThemePicker: View" in source and "RoomTheme.catalog" in source),
    ]


def run_contract(root: Path = ROOT) -> dict:
    checks = source_checks(root)
    return {"ok": all(check["ok"] for check in checks), "checks": checks, "redacted": True}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=ROOT)
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    report = run_contract(args.repo)
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
