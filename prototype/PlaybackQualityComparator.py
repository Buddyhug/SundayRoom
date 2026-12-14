"""Compare two redacted SundayRoom playback timeline exports."""
import argparse
import json
from pathlib import Path

from PlaybackTimelineInspector import inspect_timeline


def _delta(candidate: int | None, baseline: int | None) -> int | None:
    if candidate is None or baseline is None:
        return None
    return candidate - baseline


def _gate(name: str, actual: int | None, limit: int | None) -> dict:
    return {
        "name": name,
        "actual": actual,
        "limit": limit,
        "ok": actual is not None and limit is not None and actual <= limit,
    }


def compare_timelines(
    baseline_text: str,
    candidate_text: str,
    max_ready_regression_ms: int = 1_000,
    max_first_frame_regression_ms: int = 1_500,
    max_stall_increase: int = 0,
    max_error_increase: int = 0,
    max_failover_increase: int = 0,
) -> dict:
    baseline = inspect_timeline(baseline_text)
    candidate = inspect_timeline(candidate_text)
    deltas = {
        "first_ready_ms": _delta(candidate["first_ready_ms"], baseline["first_ready_ms"]),
        "first_frame_ms": _delta(candidate["first_frame_ms"], baseline["first_frame_ms"]),
        "stall_count": candidate["stall_count"] - baseline["stall_count"],
        "recovery_count": candidate["recovery_count"] - baseline["recovery_count"],
        "error_count": candidate["error_count"] - baseline["error_count"],
        "failover_count": candidate["failover_count"] - baseline["failover_count"],
        "prepare_count": candidate["prepare_count"] - baseline["prepare_count"],
        "media_item_change_count": candidate["media_item_change_count"] - baseline["media_item_change_count"],
        "surface_move_count": candidate["surface_move_count"] - baseline["surface_move_count"],
        "max_buffered_ahead_ms": _delta(
            candidate["attempts"][0]["max_buffered_ahead_ms"],
            baseline["attempts"][0]["max_buffered_ahead_ms"],
        ),
    }
    gates = [
        {
            "name": "profiles_labeled_and_distinct",
            "actual": (
                baseline.get("profile", "unknown") != "unknown"
                and candidate.get("profile", "unknown") != "unknown"
                and baseline.get("profile") != candidate.get("profile")
            ),
            "limit": True,
            "ok": (
                baseline.get("profile", "unknown") != "unknown"
                and candidate.get("profile", "unknown") != "unknown"
                and baseline.get("profile") != candidate.get("profile")
            ),
        },
        {
            "name": "player_identity_stable",
            "actual": candidate["player_identity"] == baseline["player_identity"],
            "limit": True,
            "ok": candidate["player_identity"] == baseline["player_identity"],
        },
        _gate("first_ready_regression_ms", deltas["first_ready_ms"], max_ready_regression_ms),
        _gate("first_frame_regression_ms", deltas["first_frame_ms"], max_first_frame_regression_ms),
        _gate("stall_increase", deltas["stall_count"], max_stall_increase),
        _gate("error_increase", deltas["error_count"], max_error_increase),
        _gate("failover_increase", deltas["failover_count"], max_failover_increase),
        _gate("prepare_increase", deltas["prepare_count"], 0),
        _gate("media_item_change_increase", deltas["media_item_change_count"], 0),
        _gate("surface_move_increase", deltas["surface_move_count"], 0),
    ]
    ok = baseline["ok"] and candidate["ok"] and all(gate["ok"] for gate in gates)
    return {
        "ok": ok,
        "redacted": True,
        "decision": "candidate_eligible_for_manual_shield_review" if ok else "keep_balanced",
        "baseline": {
            "player_identity": baseline["player_identity"],
            "profile": baseline.get("profile", "unknown"),
            "event_count": baseline["event_count"],
            "attempt_count": baseline["attempt_count"],
            "prepare_count": baseline["prepare_count"],
            "media_item_change_count": baseline["media_item_change_count"],
            "surface_move_count": baseline["surface_move_count"],
        },
        "candidate": {
            "player_identity": candidate["player_identity"],
            "profile": candidate.get("profile", "unknown"),
            "event_count": candidate["event_count"],
            "attempt_count": candidate["attempt_count"],
            "prepare_count": candidate["prepare_count"],
            "media_item_change_count": candidate["media_item_change_count"],
            "surface_move_count": candidate["surface_move_count"],
        },
        "deltas": deltas,
        "gates": gates,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline", type=Path, required=True, help="Redacted Balanced timeline export.")
    parser.add_argument("--candidate", type=Path, required=True, help="Redacted candidate timeline export.")
    parser.add_argument("--max-ready-regression-ms", type=int, default=1_000)
    parser.add_argument("--max-first-frame-regression-ms", type=int, default=1_500)
    parser.add_argument("--max-stall-increase", type=int, default=0)
    parser.add_argument("--max-error-increase", type=int, default=0)
    parser.add_argument("--max-failover-increase", type=int, default=0)
    parser.add_argument("--json", action="store_true", help="Print compact machine-readable output.")
    args = parser.parse_args()
    try:
        report = compare_timelines(
            args.baseline.read_text(encoding="utf-8"),
            args.candidate.read_text(encoding="utf-8"),
            max_ready_regression_ms=args.max_ready_regression_ms,
            max_first_frame_regression_ms=args.max_first_frame_regression_ms,
            max_stall_increase=args.max_stall_increase,
            max_error_increase=args.max_error_increase,
            max_failover_increase=args.max_failover_increase,
        )
    except (OSError, ValueError) as error:
        report = {"ok": False, "error": str(error), "redacted": True}
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report.get("ok") else 1


if __name__ == "__main__":
    raise SystemExit(main())
