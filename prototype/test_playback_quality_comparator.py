import unittest

from PlaybackQualityComparator import compare_timelines


BASELINE = """sundayroom-playback-timeline-v1
player\tmedia3-player-1
profile\tbalanced
active_attempt\t1
events\t5
event\tATTEMPT_STARTED\t0\t1\tLIVE\t\t0\t0\t0\t\t\t\t\tlive
event\tREADY\t900\t1\tLIVE\tready\t0\t8000\t80\t1080p\ten\toff\t\t
event\tFIRST_FRAME\t1200\t1\tLIVE\tfirst_frame\t0\t8000\t80\t1080p\ten\toff\t\t
event\tSTALL\t8000\t1\tLIVE\t\t0\t0\t0\t\t\t\t\twatchdog
event\tERROR\t9000\t1\tLIVE\t\t0\t0\t0\t\t\t\tERROR_IO\tprovider unavailable
"""

CANDIDATE = BASELINE.replace("events\t5", "events\t5") \
    .replace("profile\tbalanced", "profile\tsteady") \
    .replace("event\tERROR\t9000", "event\tRECOVERED\t9000") \
    .replace("\t1200\t1\tLIVE", "\t1000\t1\tLIVE") \
    .replace("\t900\t1\tLIVE", "\t700\t1\tLIVE")


class PlaybackQualityComparatorTests(unittest.TestCase):
    def test_candidate_can_pass_without_being_promoted(self):
        report = compare_timelines(BASELINE, CANDIDATE)

        self.assertTrue(report["ok"])
        self.assertEqual(report["decision"], "candidate_eligible_for_manual_shield_review")
        self.assertEqual(report["deltas"]["first_ready_ms"], -200)
        self.assertEqual(report["deltas"]["first_frame_ms"], -200)
        self.assertEqual(report["deltas"]["error_count"], -1)

    def test_candidate_with_extra_stall_keeps_balanced(self):
        candidate = CANDIDATE.replace("event\tRECOVERED", "event\tSTALL")
        report = compare_timelines(BASELINE, candidate)

        self.assertFalse(report["ok"])
        self.assertEqual(report["decision"], "keep_balanced")
        self.assertFalse(next(gate for gate in report["gates"] if gate["name"] == "stall_increase")["ok"])

    def test_candidate_with_extra_prepare_keeps_balanced(self):
        candidate = CANDIDATE.replace(
            "active_attempt\t1",
            "active_attempt\t1\nprepare_count\t1",
        )
        report = compare_timelines(BASELINE, candidate)

        self.assertFalse(report["ok"])
        self.assertFalse(next(gate for gate in report["gates"] if gate["name"] == "prepare_increase")["ok"])

    def test_sensitive_timeline_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "sensitive"):
            compare_timelines(BASELINE, CANDIDATE.replace("watchdog", "https://provider.example/live"))


if __name__ == "__main__":
    unittest.main()
