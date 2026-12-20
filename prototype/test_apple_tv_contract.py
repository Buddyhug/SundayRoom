import unittest

from AppleTvContract import ROOT, run_contract, source_checks


class AppleTvContractTests(unittest.TestCase):
    def test_native_tv_source_contract_is_present(self):
        self.assertTrue(all(check["ok"] for check in source_checks(ROOT)))
        report = run_contract(ROOT)
        self.assertTrue(report["ok"])
        self.assertTrue(report["redacted"])

    def test_expanded_player_keeps_matchup_sidebar(self):
        checks = {check["name"]: check["ok"] for check in source_checks(ROOT)}
        self.assertTrue(checks["apple_tv_expanded_matchup_sidebar"])
        self.assertTrue(checks["apple_tv_expanded_player_reuses_owner"])

    def test_native_caption_selection_stays_on_current_item(self):
        checks = {check["name"]: check["ok"] for check in source_checks(ROOT)}
        self.assertTrue(checks["apple_tv_native_caption_selection"])


if __name__ == "__main__":
    unittest.main()
