import unittest

from AppleMobileContract import ROOT, run_contract, source_checks


class AppleMobileContractTests(unittest.TestCase):
    def test_native_mobile_boundary_is_present(self):
        self.assertTrue(all(check["ok"] for check in source_checks(ROOT)))
        report = run_contract(ROOT)
        self.assertTrue(report["ok"])
        self.assertTrue(report["redacted"])

    def test_native_mobile_target_has_playback_and_guide_sources(self):
        checks = {check["name"]: check["ok"] for check in source_checks(ROOT)}
        self.assertTrue(checks["apple_mobile_project"])
        self.assertTrue(checks["apple_mobile_avplayer"])
        self.assertTrue(checks["apple_mobile_guide_no_retune_source"])
        self.assertTrue(checks["apple_mobile_m3u_xmltv_source"])
        self.assertTrue(checks["apple_mobile_caption_selection"])
        self.assertTrue(checks["apple_mobile_theme_picker"])


if __name__ == "__main__":
    unittest.main()
