import unittest

from AppleVoiceContract import ROOT, run_contract, source_checks


class AppleVoiceContractTests(unittest.TestCase):
    def test_voice_boundary_is_redacted_and_bounded(self):
        self.assertTrue(all(check["ok"] for check in source_checks(ROOT)))
        report = run_contract(ROOT)
        self.assertTrue(report["ok"])
        self.assertTrue(report["redacted"])


if __name__ == "__main__":
    unittest.main()
