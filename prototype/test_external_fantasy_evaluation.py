import json
import unittest

from ExternalFantasyEvaluation import PROVIDER_GATES, ROOT, run_contract, source_checks


class ExternalFantasyEvaluationTests(unittest.TestCase):
    def test_provider_gates_are_credential_free_and_pending_approval(self):
        report = run_contract(ROOT)
        self.assertTrue(report["ok"])
        self.assertTrue(report["redacted"])
        self.assertFalse(report["network_attempted"])
        self.assertEqual([gate["id"] for gate in PROVIDER_GATES], ["yahoo_fantasy", "sportsdataio"])
        self.assertTrue(all(gate["live_acceptance"] == "blocked_pending_approval" for gate in report["providers"]))
        encoded = json.dumps(report).lower()
        self.assertNotIn("http://", encoded)
        self.assertNotIn("https://", encoded)
        self.assertNotIn("password", encoded)

    def test_source_contract_requires_both_roadmap_gates(self):
        checks = {check["name"]: check["ok"] for check in source_checks(ROOT)}
        self.assertTrue(checks["fantasy_provider_backlog_status"])
        self.assertTrue(checks["fantasy_provider_gate_terms"])


if __name__ == "__main__":
    unittest.main()
