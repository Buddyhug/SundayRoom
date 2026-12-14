"""Summarize a redacted SundayRoom playback timeline export."""
import argparse
import json
from collections import defaultdict
from pathlib import Path


FORMAT_VERSION = "sundayroom-playback-timeline-v1"
EVENT_TYPES = {
    "ATTEMPT_STARTED",
    "STATE_CHANGED",
    "READY",
    "FIRST_FRAME",
    "RECOVERED",
    "STALL",
    "ERROR",
    "FAILOVER",
}
SENSITIVE_MARKERS = (
    "http://",
    "https://",
    "rtmp://",
    "rtsp://",
    "password=",
    "passwd=",
    "token=",
    "secret=",
    "authorization=",
    "api_key=",
)
COUNT_METADATA = {
    "prepare_count",
    "media_item_change_count",
    "surface_move_count",
}


def _safe_int(value: str, field: str, allow_blank: bool = True) -> int | None:
    if allow_blank and value == "":
        return None
    try:
        parsed = int(value)
    except (TypeError, ValueError) as error:
        raise ValueError(f"invalid {field}") from error
    if parsed < 0:
        raise ValueError(f"negative {field}")
    return parsed


def _safe_text(value: str, field: str) -> str:
    if any(marker in value.lower() for marker in SENSITIVE_MARKERS):
        raise ValueError(f"sensitive {field}")
    if "\n" in value or "\r" in value or len(value) > 160:
        raise ValueError(f"invalid {field}")
    return value


def inspect_timeline(text: str) -> dict:
    if not isinstance(text, str) or not text.strip():
        raise ValueError("timeline export must not be empty")
    if any(marker in text.lower() for marker in SENSITIVE_MARKERS):
        raise ValueError("timeline contains sensitive provider data")

    lines = [line for line in text.splitlines() if line.strip()]
    if not lines or lines[0].strip() != FORMAT_VERSION:
        raise ValueError("unsupported timeline format")

    metadata = {}
    events = []
    previous_elapsed = -1
    for line in lines[1:]:
        parts = line.split("\t")
        record_type = parts[0]
        if record_type in {"player", "profile", "active_attempt", "events"}:
            if len(parts) != 2:
                raise ValueError("invalid timeline metadata")
            metadata[record_type] = _safe_text(parts[1], record_type)
            continue
        if record_type in COUNT_METADATA:
            if len(parts) != 2:
                raise ValueError("invalid timeline counter")
            metadata[record_type] = str(_safe_int(parts[1], record_type, allow_blank=False))
            continue
        if record_type != "event" or len(parts) != 14:
            raise ValueError("invalid timeline event")
        event_type = _safe_text(parts[1], "event type")
        if event_type not in EVENT_TYPES:
            raise ValueError("unknown timeline event")
        elapsed_ms = _safe_int(parts[2], "elapsed time", allow_blank=False)
        attempt_id = _safe_int(parts[3], "attempt id", allow_blank=False)
        session_kind = _safe_text(parts[4], "session kind")
        if session_kind not in {"LIVE", "VOD"}:
            raise ValueError("unknown session kind")
        state = _safe_text(parts[5], "state")
        position_ms = _safe_int(parts[6], "position", allow_blank=True)
        buffered_ahead_ms = _safe_int(parts[7], "buffer reserve", allow_blank=True)
        buffered_percentage = _safe_int(parts[8], "buffer percentage", allow_blank=True)
        if buffered_percentage is not None and buffered_percentage > 100:
            raise ValueError("invalid buffer percentage")
        for field, value in (
            ("video track", parts[9]),
            ("audio track", parts[10]),
            ("caption track", parts[11]),
            ("error code", parts[12]),
            ("detail", parts[13]),
        ):
            _safe_text(value, field)
        if elapsed_ms < previous_elapsed:
            raise ValueError("timeline time moved backwards")
        previous_elapsed = elapsed_ms
        events.append(
            {
                "event_type": event_type,
                "elapsed_ms": elapsed_ms,
                "attempt_id": attempt_id,
                "session_kind": session_kind,
                "state": state,
                "position_ms": position_ms,
                "buffered_ahead_ms": buffered_ahead_ms,
            }
        )

    if not metadata.get("player"):
        raise ValueError("missing player identity")
    if not events:
        raise ValueError("timeline contains no events")

    attempts = defaultdict(list)
    for event in events:
        attempts[event["attempt_id"]].append(event)

    attempt_reports = []
    for attempt_id in sorted(attempts):
        attempt_events = attempts[attempt_id]
        first_ready = next((event["elapsed_ms"] for event in attempt_events if event["event_type"] == "READY"), None)
        first_frame = next((event["elapsed_ms"] for event in attempt_events if event["event_type"] == "FIRST_FRAME"), None)
        attempt_reports.append(
            {
                "attempt_id": attempt_id,
                "session_kind": attempt_events[0]["session_kind"],
                "event_count": len(attempt_events),
                "first_ready_ms": first_ready,
                "first_frame_ms": first_frame,
                "stall_count": sum(event["event_type"] == "STALL" for event in attempt_events),
                "recovery_count": sum(event["event_type"] == "RECOVERED" for event in attempt_events),
                "error_count": sum(event["event_type"] == "ERROR" for event in attempt_events),
                "failover_count": sum(event["event_type"] == "FAILOVER" for event in attempt_events),
                "max_buffered_ahead_ms": max(
                    (event["buffered_ahead_ms"] or 0 for event in attempt_events),
                    default=0,
                ),
            }
        )

    issues = []
    if metadata.get("events") and metadata["events"].isdigit() and int(metadata["events"]) != len(events):
        issues.append("event_count_mismatch")
    if len({event["attempt_id"] for event in events}) != len(attempt_reports):
        issues.append("attempt_id_collision")
    return {
        "ok": not issues,
        "redacted": True,
        "player_identity": metadata["player"],
        "profile": metadata.get("profile", "unknown"),
        "prepare_count": int(metadata.get("prepare_count", "0")),
        "media_item_change_count": int(metadata.get("media_item_change_count", "0")),
        "surface_move_count": int(metadata.get("surface_move_count", "0")),
        "event_count": len(events),
        "attempt_count": len(attempt_reports),
        "first_ready_ms": next(
            (event["elapsed_ms"] for event in events if event["event_type"] == "READY"),
            None,
        ),
        "first_frame_ms": next(
            (event["elapsed_ms"] for event in events if event["event_type"] == "FIRST_FRAME"),
            None,
        ),
        "stall_count": sum(event["event_type"] == "STALL" for event in events),
        "recovery_count": sum(event["event_type"] == "RECOVERED" for event in events),
        "error_count": sum(event["event_type"] == "ERROR" for event in events),
        "failover_count": sum(event["event_type"] == "FAILOVER" for event in events),
        "attempts": attempt_reports,
        "issues": issues,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--timeline", type=Path, required=True, help="Redacted timeline export.")
    parser.add_argument("--json", action="store_true", help="Print compact machine-readable output.")
    args = parser.parse_args()
    try:
        report = inspect_timeline(args.timeline.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        report = {"ok": False, "error": str(error), "redacted": True}
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report.get("ok") else 1


if __name__ == "__main__":
    raise SystemExit(main())
