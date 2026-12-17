import json
import tempfile
import unittest
from pathlib import Path

try:
    from .RoadmapCheckpoint import format_checkpoint, read_checkpoint
except ImportError:
    from RoadmapCheckpoint import format_checkpoint, read_checkpoint


class RoadmapCheckpointTests(unittest.TestCase):
    def test_reads_statuses_by_backlog_phase(self):
        with tempfile.TemporaryDirectory() as directory:
            backlog = Path(directory) / "Backlog.md"
            backlog.write_text(
                """# Backlog

## Now - Phase 1 foundation
- [x] `ARC-01` Stable IDs
- [~] `API-03` Captions

## Next - Phase 2 Cloud foundation
- [ ] `CLD-01` Cloud evaluation
""",
                encoding="utf-8",
            )

            checkpoint = read_checkpoint(backlog)

        self.assertEqual("Phase 1 · Shield alpha", checkpoint.current)
        self.assertEqual(1, checkpoint.completed_items)
        self.assertEqual(3, checkpoint.total_items)
        self.assertEqual(33, checkpoint.completion_percent)
        self.assertEqual(["API-03", "CLD-01"], checkpoint.open_items)
        self.assertEqual(["API-03"], checkpoint.partial_items)
        self.assertEqual(2, checkpoint.delivered_items)
        self.assertEqual(67, checkpoint.delivery_percent)
        self.assertEqual("Phase 1 external integration acceptance: API-03", checkpoint.next_acceptance)
        self.assertEqual(1, checkpoint.open_by_phase["Phase 1 foundation"])
        self.assertEqual(1, checkpoint.partial_by_phase["Phase 1 foundation"])
        self.assertIn("Backlog: 1/3 items complete (33%)", format_checkpoint(checkpoint))
        self.assertIn("Delivered locally: 2/3 items (67%; includes accepted and partial slices)", format_checkpoint(checkpoint))

    def test_json_output_shape_is_serializable(self):
        with tempfile.TemporaryDirectory() as directory:
            backlog = Path(directory) / "Backlog.md"
            backlog.write_text("## Now - Phase 1 foundation\n- [x] `ARC-01` Stable IDs\n", encoding="utf-8")
            checkpoint = read_checkpoint(backlog)

        payload = json.loads(json.dumps(checkpoint.__dict__))
        self.assertEqual(1, payload["completed_items"])
        self.assertEqual(100, payload["completion_percent"])
        self.assertEqual(1, payload["delivered_items"])
        self.assertEqual(100, payload["delivery_percent"])
        self.assertEqual([], payload["open_items"])
        self.assertEqual([], payload["partial_items"])
        self.assertEqual("Phase 2 Cloud foundation acceptance", payload["next_acceptance"])


if __name__ == "__main__":
    unittest.main()
