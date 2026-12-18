import unittest

from AppleMobileContract import ROOT, run_contract, source_checks


class AppleMobileContractTests(unittest.TestCase):
    def test_native_mobile_boundary_is_present(self):
        self.assertTrue(all(check["ok"] for check in source_checks(ROOT)))
        report = run_contract(ROOT)
        self.assertTrue(report["ok"])
        self.assertTrue(report["redacted"])


if __name__ == "__main__":
    unittest.main()
