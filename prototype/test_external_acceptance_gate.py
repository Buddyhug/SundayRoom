import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

from ExternalAcceptanceGate import check

class ExternalAcceptanceGateTests(unittest.TestCase):
    def test_backlog_keeps_provider_gates_open(self):
        report = check()
        self.assertTrue(report["ok"], report)

    def test_completed_gate_is_rejected(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "Backlog.md"
            path.write_text("- [x] `FAN-04` approved play-event player-linked\n", encoding="utf-8")
            report = check(path)
        self.assertFalse(report["ok"])
        self.assertTrue(any("FAN-04 must remain open" in failure for failure in report["failures"]))

    def test_missing_checklist_is_rejected(self):
        import ExternalAcceptanceGate
        original = ExternalAcceptanceGate.CHECKLIST
        try:
            ExternalAcceptanceGate.CHECKLIST = Path("missing-acceptance-checklist.md")
            report = check()
        finally:
            ExternalAcceptanceGate.CHECKLIST = original
        self.assertFalse(report["ok"])
        self.assertIn("checklist missing FAN-04", report["failures"])

if __name__ == "__main__":
    unittest.main()
