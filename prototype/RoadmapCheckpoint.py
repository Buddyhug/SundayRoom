"""Print a redacted, machine-readable SundayRoom roadmap checkpoint."""

from __future__ import annotations

import argparse
import json
import re
from dataclasses import asdict, dataclass
from pathlib import Path


CHECKBOX_RE = re.compile(r"^- \[([ xX~])\] `([^`]+)`")
PHASE_RE = re.compile(r"^## (?:Now|Next|Later) - (Phase [^ ]+(?: and [^ ]+)?[^\n]*)")


@dataclass(frozen=True)
class RoadmapCheckpoint:
    current: str
    completed_gate: str
    next_acceptance: str
    remaining_milestones: list[str]
    completed_items: int
    total_items: int
    completion_percent: int
    delivered_items: int
    delivery_percent: int
    open_items: list[str]
    partial_items: list[str]
    open_by_phase: dict[str, int]
    partial_by_phase: dict[str, int]


def read_checkpoint(backlog_path: Path) -> RoadmapCheckpoint:
    lines = backlog_path.read_text(encoding="utf-8").splitlines()
    phase = "Uncategorized"
    items: list[tuple[str, str, str]] = []
    for line in lines:
        phase_match = PHASE_RE.match(line)
        if phase_match:
            phase = phase_match.group(1).strip()
        checkbox_match = CHECKBOX_RE.match(line)
        if checkbox_match:
            items.append((phase, checkbox_match.group(1).lower(), checkbox_match.group(2)))

    open_items = [item_id for _, status, item_id in items if status != "x"]
    partial_items = [item_id for _, status, item_id in items if status == "~"]
    open_by_phase: dict[str, int] = {}
    partial_by_phase: dict[str, int] = {}
    for item_phase, status, _ in items:
        if status != "x":
            open_by_phase[item_phase] = open_by_phase.get(item_phase, 0) + 1
        if status == "~":
            partial_by_phase[item_phase] = partial_by_phase.get(item_phase, 0) + 1

    phase_one_open = [item_id for item_id in open_items if item_id in {"FAN-04", "API-03", "API-04", "API-05", "API-06"}]
    if phase_one_open:
        next_acceptance = "Phase 1 external integration acceptance: " + ", ".join(phase_one_open)
    else:
        next_acceptance = "Phase 2 Cloud foundation acceptance"

    completed_items = sum(status == "x" for _, status, _ in items)
    total_items = len(items)
    completion_percent = round(completed_items * 100 / total_items) if total_items else 0
    delivered_items = completed_items + len(partial_items)
    delivery_percent = round(delivered_items * 100 / total_items) if total_items else 0

    return RoadmapCheckpoint(
        current="Phase 1 · Shield alpha",
        completed_gate="Shield playback, local-first foundation, and provider metadata baseline",
        next_acceptance=next_acceptance,
        remaining_milestones=["2 · Fantasy and Apple TV", "3 · Friends and personal channels", "4 · Recording and richer sports", "5 · Library depth and wider devices", "Cloud and Playlist Studio gates"],
        completed_items=completed_items,
        total_items=total_items,
        completion_percent=completion_percent,
        delivered_items=delivered_items,
        delivery_percent=delivery_percent,
        open_items=open_items,
        partial_items=partial_items,
        open_by_phase=open_by_phase,
        partial_by_phase=partial_by_phase,
    )


def format_checkpoint(checkpoint: RoadmapCheckpoint) -> str:
    lines = [
        "=== Sunday Room Roadmap Checkpoint ===",
        f"Current: {checkpoint.current}",
        f"Completed gate: {checkpoint.completed_gate}",
        f"Next acceptance: {checkpoint.next_acceptance}",
        "Remaining milestones: " + "; ".join(checkpoint.remaining_milestones),
        f"Backlog: {checkpoint.completed_items}/{checkpoint.total_items} items complete ({checkpoint.completion_percent}%)",
        f"Delivered locally: {checkpoint.delivered_items}/{checkpoint.total_items} items ({checkpoint.delivery_percent}%; includes accepted and partial slices)",
        "Partial/local-slice items: " + (", ".join(checkpoint.partial_items) if checkpoint.partial_items else "none"),
        "Open acceptance items: " + (", ".join(checkpoint.open_items) if checkpoint.open_items else "none"),
    ]
    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--backlog",
        type=Path,
        default=Path(__file__).resolve().parents[1] / "docs" / "Backlog.md",
        help="path to the SundayRoom backlog markdown file",
    )
    parser.add_argument("--json", action="store_true", help="emit JSON instead of human-readable text")
    args = parser.parse_args()
    checkpoint = read_checkpoint(args.backlog)
    if args.json:
        print(json.dumps(asdict(checkpoint), sort_keys=True))
    else:
        print(format_checkpoint(checkpoint))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
