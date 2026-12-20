import unittest
from pathlib import Path


class WiderPlatformEvaluationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.document = (Path(__file__).parents[1] / "docs" / "Wider-Platforms.md").read_text(encoding="utf-8")

    def test_fire_tv_reuses_android_tv_playback_without_google_dependency(self):
        for marker in ("existing Android TV/Media3 client", "androidTv", "amazon.hardware.fire_tv", "Google-only services", "ADB"):
            self.assertIn(marker, self.document)

    def test_macos_has_an_independent_native_playback_boundary(self):
        for marker in ("independent native SwiftUI/macOS client", "AVFoundation `AVPlayer`", "macOS AVKit `AVPlayerView`", "one player owner"):
            self.assertIn(marker, self.document)

    def test_evaluation_does_not_overclaim_build_or_device_acceptance(self):
        self.assertIn("does not claim a Fire TV or macOS build", self.document)
        self.assertIn("remains partial", self.document)


if __name__ == "__main__":
    unittest.main()
