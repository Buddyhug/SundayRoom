import unittest

from PlaybackTimelineInspector import inspect_timeline


TIMELINE = """sundayroom-playback-timeline-v1
player\tmedia3-player-1
active_attempt\t1
events\t6
event\tATTEMPT_STARTED\t0\t1\tLIVE\t\t0\t0\t0\t\t\t\t\tlive
event\tSTATE_CHANGED\t10\t1\tLIVE\tbuffering\t0\t0\t0\t\t\t\t\t
event\tREADY\t500\t1\tLIVE\tready\t0\t8000\t80\t1080p\ten\toff\t\t
event\tFIRST_FRAME\t700\t1\tLIVE\tfirst_frame\t0\t8000\t80\t1080p\ten\toff\t\t
event\tSTALL\t5000\t1\tLIVE\t\t0\t0\t0\t\t\t\t\twatchdog
event\tRECOVERED\t6500\t1\tLIVE\trecovered\t0\t5000\t50\t\t\t\t\t
"""


class PlaybackTimelineInspectorTests(unittest.TestCase):
    def test_summarizes_startup_stalls_and_recovery(self):
        report = inspect_timeline(TIMELINE)

        self.assertTrue(report["ok"])
        self.assertTrue(report["redacted"])
        self.assertEqual(report["first_ready_ms"], 500)
        self.assertEqual(report["first_frame_ms"], 700)
        self.assertEqual(report["stall_count"], 1)
        self.assertEqual(report["recovery_count"], 1)
        self.assertEqual(report["attempts"][0]["max_buffered_ahead_ms"], 8000)

    def test_summarizes_optional_lifecycle_counters(self):
        timeline = TIMELINE.replace(
            "active_attempt\t1",
            "active_attempt\t1\nprepare_count\t2\nmedia_item_change_count\t1\nsurface_move_count\t4",
        )
        report = inspect_timeline(timeline)

        self.assertEqual(report["prepare_count"], 2)
        self.assertEqual(report["media_item_change_count"], 1)
        self.assertEqual(report["surface_move_count"], 4)

    def test_rejects_provider_data(self):
        with self.assertRaisesRegex(ValueError, "sensitive"):
            inspect_timeline(TIMELINE.replace("watchdog", "https://provider.example/live"))

    def test_rejects_non_monotonic_events(self):
        invalid = TIMELINE.replace("event\tFIRST_FRAME\t700", "event\tFIRST_FRAME\t5")
        with self.assertRaisesRegex(ValueError, "moved backwards"):
            inspect_timeline(invalid)


if __name__ == "__main__":
    unittest.main()
