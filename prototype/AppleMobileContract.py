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
    return [
        _check("apple_mobile_native_stack", "Swift" in spec and "AVFoundation" in spec),
        _check("apple_mobile_local_first", "without cloud access" in spec),
        _check("apple_mobile_no_stream_relay", "never relay provider streams" in spec),
        _check("apple_mobile_guide_no_retune", "Guide browsing does not retune" in spec),
        _check("apple_mobile_accessibility", "VoiceOver" in spec and "Dynamic Type" in spec),
        _check("apple_mobile_architecture_boundary", "independent native target" in architecture),
        _check("apple_mobile_credentials_boundary", "credentials in source control or logs" in spec),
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
