"""Validate the credential-safe Apple voice-control boundary."""
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def source_checks(root: Path = ROOT) -> list[dict]:
    text = (root / "docs" / "Apple-Voice.md").read_text(encoding="utf-8")
    return [
        {"name": "voice_native_intents", "ok": "App Intents" in text and "Siri" in text},
        {"name": "voice_bounded_commands", "ok": "bounded commands" in text},
        {"name": "voice_no_credentials", "ok": "credentials" in text and "intent parameters" in text},
        {"name": "voice_no_retune_browse", "ok": "must not retune" in text},
        {"name": "voice_player_boundary", "ok": "current player and provider connection untouched" in text},
        {"name": "voice_not_translation_backend", "ok": "not a caption translation backend" in text},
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
