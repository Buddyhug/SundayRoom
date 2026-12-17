import unittest

from CloudProviderEvaluation import ROOT, run_contract, source_checks


class CloudProviderEvaluationTests(unittest.TestCase):
    def test_evaluation_keeps_cloud_behind_local_first_boundaries(self):
        self.assertTrue(all(check["ok"] for check in source_checks(ROOT)))
        report = run_contract(ROOT)
        self.assertTrue(report["ok"])
        self.assertTrue(report["redacted"])


if __name__ == "__main__":
    unittest.main()
