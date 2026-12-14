"""Run credential-safe network failure scenarios against playback contracts."""
import argparse
import json
from pathlib import Path


ALLOWED_OUTCOMES = {"success", "loss", "disconnect", "http_error", "timeout"}


def _safe_label(value, fallback="fixture"):
    if not isinstance(value, str) or not value.strip():
        return fallback
    text = value.strip()
    if "http" in text.lower() or "://" in text or "?" in text or "@" in text:
        return fallback
    return text[:80]


def run_scenario(scenario: dict) -> dict:
    name = _safe_label(scenario.get("name"), "network_scenario")
    operations = scenario.get("operations", [])
    if not isinstance(operations, list):
        raise ValueError("operations must be a list")
    current_channel = "sample-redzone"
    catalog_revision = 1
    active_generation = 0
    accepted_generations = []
    stale_responses_discarded = 0
    playback_preserved = True
    browse_retunes = 0
    retry_attempts = 0
    player_ids = []
    connection_counts = []
    pending_delays = []
    issues = []

    for operation in operations:
        if not isinstance(operation, dict):
            raise ValueError("each operation must be an object")
        kind = operation.get("kind")
        player_ids.append(_safe_label(operation.get("playerId"), "media3-player-1"))
        connection_counts.append(operation.get("providerConnections", 1))
        if kind == "browse":
            if operation.get("retune") is True:
                browse_retunes += 1
            continue
        if kind == "delay":
            delay_ms = operation.get("delayMs", 0)
            if not isinstance(delay_ms, int) or delay_ms < 0:
                issues.append("invalid_delay")
            else:
                pending_delays.append(delay_ms)
            continue
        if kind == "refresh_start":
            generation = operation.get("generation")
            if not isinstance(generation, int) or generation < 1:
                issues.append("invalid_generation")
            else:
                active_generation = max(active_generation, generation)
            continue
        if kind == "refresh_response":
            generation = operation.get("generation")
            outcome = operation.get("outcome")
            if not isinstance(generation, int) or generation < 1:
                issues.append("invalid_generation")
                continue
            if outcome not in ALLOWED_OUTCOMES:
                issues.append("invalid_outcome")
                continue
            if generation < active_generation:
                stale_responses_discarded += 1
                continue
            if outcome == "success":
                catalog_revision = operation.get("revision", catalog_revision)
                accepted_generations.append(generation)
            else:
                playback_preserved = playback_preserved and current_channel == "sample-redzone"
            continue
        if kind == "stream_attempt":
            outcome = operation.get("outcome")
            if outcome not in ALLOWED_OUTCOMES:
                issues.append("invalid_outcome")
                continue
            retry_attempts += 1
            if outcome == "success":
                playback_preserved = playback_preserved and current_channel == "sample-redzone"
            else:
                playback_preserved = playback_preserved and operation.get("preserveCurrent", True) is True
            continue
        if kind == "tune":
            if operation.get("retune") is True:
                current_channel = _safe_label(operation.get("channel"), current_channel)
            continue
        issues.append("unknown_operation")

    if len(set(player_ids)) > 1:
        issues.append("player_identity_changed")
    if any(not isinstance(value, int) or value < 1 for value in connection_counts):
        issues.append("invalid_connection_count")
    if max(connection_counts, default=1) > 1:
        issues.append("multiple_provider_connections")
    if browse_retunes:
        issues.append("browse_retuned_stream")
    return {
        "name": name,
        "ok": not issues and playback_preserved,
        "catalog_revision": catalog_revision,
        "active_generation": active_generation,
        "accepted_generations": accepted_generations,
        "stale_responses_discarded": stale_responses_discarded,
        "playback_preserved": playback_preserved,
        "browse_retunes": browse_retunes,
        "retry_attempts": retry_attempts,
        "max_provider_connections": max(connection_counts, default=1),
        "player_identity_stable": len(set(player_ids)) <= 1,
        "max_delay_ms": max(pending_delays, default=0),
        "issues": issues,
        "redacted": True,
    }


def run_suite(payload: dict) -> dict:
    if not isinstance(payload, dict) or not isinstance(payload.get("scenarios"), list):
        raise ValueError("network fixture must contain a scenarios list")
    reports = [run_scenario(item) for item in payload["scenarios"]]
    return {
        "ok": all(report["ok"] for report in reports),
        "scenario_count": len(reports),
        "passed": sum(report["ok"] for report in reports),
        "failed": sum(not report["ok"] for report in reports),
        "scenarios": reports,
        "redacted": True,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fixture", type=Path, required=True, help="Network scenario JSON fixture.")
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
