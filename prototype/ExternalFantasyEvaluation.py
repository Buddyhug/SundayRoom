"""Validate the credential-free Yahoo and SportsDataIO readiness boundary."""
import argparse
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]

PROVIDER_GATES = (
    {
        "id": "yahoo_fantasy",
        "label": "Yahoo Fantasy",
        "approval": "oauth_app_and_account",
        "default_mode": "labeled_sample_fixtures",
        "live_acceptance": "blocked_pending_approval",
    },
    {
        "id": "sportsdataio",
        "label": "SportsDataIO",
        "approval": "license_and_cost",
        "default_mode": "labeled_sample_fixtures",
        "live_acceptance": "blocked_pending_approval",
    },
)


def _check(name: str, ok: bool) -> dict:
    return {"name": name, "ok": ok}


def source_checks(root: Path = ROOT) -> list[dict]:
    gates = (root / "docs" / "Fantasy-Provider-Gates.md").read_text(encoding="utf-8").lower()
    backlog = (root / "docs" / "Backlog.md").read_text(encoding="utf-8").lower()
    required_terms = (
        "yahoo fantasy",
        "sportsdataio",
        "labeled sample fixtures",
        "runtime-only",
        "player-linked events",
        "trial, demo, or scrambled",
        "remain open acceptance gates",
    )
    return [
        _check("fantasy_provider_gate_document", (root / "docs" / "Fantasy-Provider-Gates.md").is_file()),
        _check("fantasy_provider_gate_terms", all(term in gates for term in required_terms)),
        _check("fantasy_provider_backlog_status", "[~] `api-05`" in backlog and "[~] `api-06`" in backlog),
        _check("fantasy_provider_no_url", "http://" not in gates and "https://" not in gates),
        _check("fantasy_provider_no_secret_assignment", "password=" not in gates and "api_key=" not in gates),
    ]


def run_contract(root: Path = ROOT) -> dict:
    checks = source_checks(root)
    return {
        "ok": all(check["ok"] for check in checks),
        "checks": checks,
        "providers": [dict(gate) for gate in PROVIDER_GATES],
        "network_attempted": False,
        "redacted": True,
    }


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
