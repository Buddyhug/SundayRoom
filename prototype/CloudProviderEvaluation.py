"""Validate the credential-free cloud provider evaluation boundary."""
import argparse
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def _check(name: str, ok: bool) -> dict:
    return {"name": name, "ok": ok}


def source_checks(root: Path = ROOT) -> list[dict]:
    evaluation = (root / "docs" / "CloudProviderEvaluation.md").read_text(encoding="utf-8").lower()
    architecture = (root / "docs" / "Architecture.md").read_text(encoding="utf-8").lower()
    required_evaluation_terms = (
        "sundayroom.v1",
        "supabase",
        "self-hosted",
        "local fallback",
        "provider passwords",
        "realtime is an invalidation hint",
        "already encrypted",
        "cloud outage",
    )
    return [
        _check("cloud_evaluation_document", (root / "docs" / "CloudProviderEvaluation.md").is_file()),
        _check("cloud_evaluation_required_terms", all(term in evaluation for term in required_evaluation_terms)),
        _check("cloud_evaluation_architecture_boundary", "cloud never relays television streams" in architecture),
        _check("cloud_evaluation_no_provider_url", "http://" not in evaluation and "https://" not in evaluation),
        _check("cloud_evaluation_no_credentials", "api key" not in evaluation and "password=" not in evaluation),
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
