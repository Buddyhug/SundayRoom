"""Validate the credential-safe Apple voice-control boundary."""
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def source_checks(root: Path = ROOT) -> list[dict]:
    text = (root / "docs" / "Apple-Voice.md").read_text(encoding="utf-8")
    tv_intents = (root / "apple-tv" / "SundayRoomTV" / "VoiceIntents.swift").read_text(encoding="utf-8")
    mobile_intents = (root / "apple-mobile" / "SundayRoomMobile" / "VoiceIntents.swift").read_text(encoding="utf-8")
    tv_view = (root / "apple-tv" / "SundayRoomTV" / "GameDayView.swift").read_text(encoding="utf-8")
    mobile_view = (root / "apple-mobile" / "SundayRoomMobile" / "MobileGameDayView.swift").read_text(encoding="utf-8")
    intent_text = f"{tv_intents}\n{mobile_intents}"
    view_text = f"{tv_view}\n{mobile_view}"
    return [
        {"name": "voice_native_intents", "ok": "App Intents" in text and "Siri" in text},
        {"name": "voice_bounded_commands", "ok": "bounded commands" in text},
        {"name": "voice_no_credentials", "ok": "credentials" in text and "intent parameters" in text},
        {"name": "voice_no_retune_browse", "ok": "must not retune" in text},
        {"name": "voice_player_boundary", "ok": "current player and provider connection untouched" in text},
        {"name": "voice_not_translation_backend", "ok": "not a caption translation backend" in text},
        {"name": "voice_intent_definitions", "ok": all(marker in intent_text for marker in ("OpenGameDayIntent", "PausePlaybackIntent", "ShowGuideIntent", "AppShortcutsProvider"))},
        {"name": "voice_foreground_mode", "ok": intent_text.count("static var openAppWhenRun: Bool { true }") == 6},
        {"name": "voice_local_command_router", "ok": "Notification.Name(\"SundayRoomVoiceCommand\")" in intent_text and view_text.count("sundayRoomVoiceCommand") >= 2},
        {"name": "voice_no_sensitive_parameters", "ok": all(marker not in intent_text for marker in ("@Parameter", "URL", "password", "token", "stream"))},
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
