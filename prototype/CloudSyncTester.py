"""Test local-first sync semantics without connecting to a cloud service."""
import argparse
import json
from pathlib import Path


SENSITIVE_KEYS = {
    "url", "uri", "password", "token", "access_token", "username",
    "stream", "streamurl", "playbackurl", "playlisturl",
}


def _version(entity):
    return (
        int(entity.get("revision", 0)),
        int(entity.get("changedAtMs", 0)),
        str(entity.get("deviceId", "")),
    )


def merge_entity(local: dict | None, remote: dict | None) -> dict | None:
    if local is None:
        return remote
    if remote is None:
        return local
    if (
        local.get("revision") == remote.get("revision")
        and local.get("changedAtMs") == remote.get("changedAtMs")
        and bool(local.get("deleted")) != bool(remote.get("deleted"))
    ):
        return local if local.get("deleted") else remote
    if _version(local) > _version(remote):
        return local
    if _version(remote) > _version(local):
        return remote
    if local.get("deleted") and not remote.get("deleted"):
        return local
    if remote.get("deleted") and not local.get("deleted"):
        return remote
    return local if str(local.get("deviceId", "")) >= str(remote.get("deviceId", "")) else remote


def is_suppressed(changed_at_ms: int, reset_at_ms: int | None) -> bool:
    return reset_at_ms is not None and changed_at_ms <= reset_at_ms


def contains_sensitive_payload(value) -> bool:
    if isinstance(value, dict):
        for key, child in value.items():
            if str(key).lower() in SENSITIVE_KEYS:
                return True
            if contains_sensitive_payload(child):
                return True
    if isinstance(value, list):
        return any(contains_sensitive_payload(child) for child in value)
    return False


def run_suite(payload: dict) -> dict:
    if not isinstance(payload, dict) or not isinstance(payload.get("scenarios"), list):
        raise ValueError("sync fixture must contain a scenarios list")
    reports = []
    for scenario in payload["scenarios"]:
        if not isinstance(scenario, dict):
            raise ValueError("each sync scenario must be an object")
        kind = scenario.get("kind")
        if kind == "conflict":
            winner = merge_entity(scenario.get("local"), scenario.get("remote"))
            report = {
                "name": scenario.get("name", "conflict"),
                "ok": winner is not None and winner.get("deviceId") == scenario.get("expectedDevice"),
                "winner_device": winner.get("deviceId") if winner else "none",
                "winner_deleted": bool(winner and winner.get("deleted")),
            }
        elif kind == "reset":
            reset_at = scenario.get("resetAtMs")
            old_suppressed = is_suppressed(scenario.get("oldChangedAtMs", 0), reset_at)
            new_suppressed = is_suppressed(scenario.get("newChangedAtMs", 0), reset_at)
            report = {
                "name": scenario.get("name", "reset"),
                "ok": old_suppressed == scenario.get("oldSuppressed") and new_suppressed == scenario.get("newSuppressed"),
                "old_suppressed": old_suppressed,
                "new_suppressed": new_suppressed,
            }
        elif kind == "revocation":
            queued = list(scenario.get("queuedDevices", []))
            revoked = set(scenario.get("revokedDevices", []))
            accepted = [device for device in queued if device not in revoked]
            report = {
                "name": scenario.get("name", "revocation"),
                "ok": accepted == scenario.get("expectedAccepted", []),
                "accepted_devices": accepted,
                "blocked_devices": [device for device in queued if device in revoked],
            }
        elif kind == "payload_safety":
            unsafe = contains_sensitive_payload(scenario.get("payload"))
            report = {
                "name": scenario.get("name", "payload_safety"),
                "ok": unsafe == scenario.get("expectedUnsafe"),
                "unsafe_detected": unsafe,
            }
        else:
            report = {"name": scenario.get("name", "unknown"), "ok": False, "error": "unknown_scenario"}
        reports.append(report)
    return {
        "api_version": "sundayroom.v1",
        "ok": all(report["ok"] for report in reports),
        "scenario_count": len(reports),
        "passed": sum(report["ok"] for report in reports),
        "failed": sum(not report["ok"] for report in reports),
        "scenarios": reports,
        "redacted": True,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fixture", type=Path, required=True, help="Local-first sync scenario JSON fixture.")
    parser.add_argument("--json", action="store_true", help="Print compact machine-readable output.")
    args = parser.parse_args()
    try:
        payload = json.loads(args.fixture.read_text(encoding="utf-8"))
        report = run_suite(payload)
    except (OSError, json.JSONDecodeError, ValueError) as error:
        report = {"ok": False, "error": str(error), "redacted": True}
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report.get("ok") else 1


if __name__ == "__main__":
    raise SystemExit(main())
