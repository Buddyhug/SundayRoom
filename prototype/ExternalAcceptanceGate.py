"""Check that provider-gated roadmap items retain explicit acceptance boundaries."""
import argparse
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
REQUIRED = {
    "FAN-04": ("approved", "play-event", "player-linked"),
    "API-03": ("authorized", "OpenSubtitles", "playback"),
    "API-04": ("Whisper-compatible", "authorized", "latency"),
    "API-05": ("access approval", "Yahoo", "OAuth"),
    "API-06": ("license/cost approval", "SportsDataIO", "trial/scrambled"),
}
CHECKLIST = ROOT / "docs" / "External-Integration-Acceptance.md"
SENSITIVE = re.compile(r"(?:https?://|api[-_ ]?key\s*=|password\s*=|bearer\s+[A-Za-z0-9._-]+)", re.IGNORECASE)

def check(backlog: Path = ROOT / "docs" / "Backlog.md") -> dict:
    text = backlog.read_text(encoding="utf-8")
    checklist = CHECKLIST.read_text(encoding="utf-8") if CHECKLIST.exists() else ""
    lines = text.splitlines()
    failures = []
    for item_id, terms in REQUIRED.items():
        matching = [line for line in lines if f"`{item_id}`" in line]
        if not matching:
            failures.append(f"missing {item_id}")
            continue
        item = matching[0]
        if "[ ]" not in item and "[~]" not in item:
            failures.append(f"{item_id} must remain open until external acceptance")
        missing = [term for term in terms if term.lower() not in text.lower()]
        if missing:
            failures.append(f"{item_id} missing boundary terms: {', '.join(missing)}")
        if SENSITIVE.search(item):
            failures.append(f"{item_id} contains a credential or URL-like value")
    for heading in ("FAN-04", "API-03", "API-04", "API-05", "API-06"):
        if f"## {heading}" not in checklist:
            failures.append(f"checklist missing {heading}")
    return {"ok": not failures, "items": list(REQUIRED), "failures": failures, "redacted": True}

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    report = check()
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report["ok"] else 1

if __name__ == "__main__":
    raise SystemExit(main())
