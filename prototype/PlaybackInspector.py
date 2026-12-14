"""Inspect redacted Media3 playback fixtures without exposing provider data."""
import argparse
import json
from pathlib import Path


SENSITIVE_KEYS = {
    "url", "uri", "source", "manifest", "password", "token", "username",
    "access_token", "stream", "streamurl", "playbackurl",
}


def _safe_int(value, default=0):
    return value if isinstance(value, int) and not isinstance(value, bool) else default


def _safe_code(value, fallback="unknown"):
    if not isinstance(value, str) or not value.strip() or "http" in value.lower() or "/" in value:
        return fallback
    return value.strip()[:80]


def _safe_label(value, fallback="unavailable"):
    if not isinstance(value, str) or not value.strip():
        return fallback
    lowered = value.lower()
    if "http" in lowered or "://" in value or "?" in value or "@" in value:
        return fallback
    return value.strip()[:100]


def inspect_playback(payload: dict) -> dict:
    if not isinstance(payload, dict):
        raise ValueError("playback fixture must be an object")
    player_ids = payload.get("playerIds", [])
    if not isinstance(player_ids, list):
        raise ValueError("playerIds must be a list")
    normalized_player_ids = [item for item in player_ids if isinstance(item, str) and item.strip()]
    unique_player_ids = sorted(set(normalized_player_ids))
    connection_counts = payload.get("connectionCounts", [])
    if not isinstance(connection_counts, list):
        raise ValueError("connectionCounts must be a list")
    normalized_connections = [_safe_int(value, -1) for value in connection_counts]
    invalid_connections = [value for value in normalized_connections if value < 0]

    buffering = payload.get("buffering", [])
    if not isinstance(buffering, list):
        raise ValueError("buffering must be a list")
    buffering_report = []
    invalid_durations = []
    for item in buffering:
        if not isinstance(item, dict):
            continue
        duration_ms = _safe_int(item.get("durationMs"), -1)
        buffered_ahead_ms = _safe_int(item.get("bufferedAheadMs"), 0)
        if duration_ms < 0 or buffered_ahead_ms < 0:
            invalid_durations.append("buffering")
        buffering_report.append({
            "duration_ms": max(duration_ms, 0),
            "buffered_ahead_ms": max(buffered_ahead_ms, 0),
        })

    tunes = payload.get("tunes", [])
    if not isinstance(tunes, list):
        raise ValueError("tunes must be a list")
    tune_timings = []
    for item in tunes:
        if not isinstance(item, dict):
            continue
        duration_ms = _safe_int(item.get("durationMs"), -1)
        if duration_ms < 0:
            invalid_durations.append("tune")
        tune_timings.append(max(duration_ms, 0))

    transitions = payload.get("layoutTransitions", [])
    if not isinstance(transitions, list):
        raise ValueError("layoutTransitions must be a list")
    layout_retunes = sum(1 for item in transitions if isinstance(item, dict) and item.get("retune") is True)

    errors = payload.get("errors", [])
    if not isinstance(errors, list):
        raise ValueError("errors must be a list")
    error_report = []
    for item in errors:
        if not isinstance(item, dict):
            continue
        error_report.append({
            "code": _safe_code(item.get("code"), "playback_error"),
            "count": max(_safe_int(item.get("count"), 1), 0),
        })

    tracks = payload.get("tracks", {})
    if not isinstance(tracks, dict):
        raise ValueError("tracks must be an object")
    track_report = {
        key: _safe_label(tracks.get(key), "unavailable")
        for key in ("video", "audio", "text")
        if key in tracks
    }

    failovers = payload.get("failovers", [])
    if not isinstance(failovers, list):
        raise ValueError("failovers must be a list")
    failover_report = [
        {
            "label": _safe_label(item.get("label"), "backup_feed"),
            "reason": _safe_code(item.get("reason"), "playback_error"),
        }
        for item in failovers
        if isinstance(item, dict)
    ]

    issues = []
    if len(unique_player_ids) > 1:
        issues.append("player_identity_changed")
    if max(normalized_connections, default=0) > 1:
        issues.append("multiple_provider_connections")
    if invalid_connections:
        issues.append("invalid_connection_count")
    if layout_retunes:
        issues.append("layout_retuned_stream")
    if invalid_durations:
        issues.append("invalid_duration")

    return {
        "ok": not issues,
        "player_identity": unique_player_ids[0] if len(unique_player_ids) == 1 else "unstable",
        "player_identity_stable": len(unique_player_ids) <= 1 and bool(unique_player_ids),
        "provider_connections_max": max(normalized_connections, default=0),
        "layout_transition_count": len(transitions),
        "layout_retunes": layout_retunes,
        "tune_count": len(tune_timings),
        "tune_timings_ms": tune_timings,
        "buffering": buffering_report,
        "load_errors": error_report,
        "tracks": track_report,
        "failovers": failover_report,
        "issues": issues,
        "redacted": True,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fixture", type=Path, required=True, help="Redacted JSON playback fixture.")
    parser.add_argument("--json", action="store_true", help="Print compact machine-readable output.")
    args = parser.parse_args()
    try:
        payload = json.loads(args.fixture.read_text(encoding="utf-8"))
        report = inspect_playback(payload)
    except (OSError, json.JSONDecodeError, ValueError) as error:
        report = {"ok": False, "error": str(error), "redacted": True}
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report.get("ok") else 1


if __name__ == "__main__":
    raise SystemExit(main())
