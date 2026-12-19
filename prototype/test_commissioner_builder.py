"""Synthetic commissioner snapshot validation; no personal league data."""
import copy
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location(
    "commissioner_builder", Path(__file__).resolve().parents[1] / "tools/commissioner/build.py"
)
builder = importlib.util.module_from_spec(spec)
spec.loader.exec_module(builder)


class CommissionerBuilderTest(unittest.TestCase):
    def setUp(self):
        self.snapshot = {
            "year": 2026, "league": "Fixture League",
            "teams": [[1, "A", 2, "1-1", 20, 30], [2, "B", 1, "1-1", 30, 20]],
            "games": [[[1, 2, 10, 20]], [[2, 1, 10, 10]]],
        }

    def test_short_season_and_sorted_standings(self):
        result = builder.validate(self.snapshot)
        self.assertEqual([2, 1], [team[0] for team in result["teams"]])
        self.assertEqual(2, len(result["games"]))
        self.assertIn("Fixture League", builder.build(self.snapshot))
        self.assertNotIn("DATAHERE", builder.build(self.snapshot))

    def test_sensitive_extra_fields_and_script_injection(self):
        self.snapshot["secret"] = "fixture-not-for-export"
        self.snapshot["teams"][0][1] = "</script><script>alert(1)</script>"
        html = builder.build(self.snapshot)
        self.assertNotIn("fixture-not-for-export", html)
        self.assertNotIn("</script><script>", html)
        self.assertIn(r"\u003c/script>", html)

    def test_invalid_results_rejected(self):
        for games in ([], [[]], [[[1, 1, 1, 2]]], [[[1, 3, 1, 2]]],
                      [[[1, 2, 1, 2], [2, 1, 3, 4]]],
                      [[[1, 2, None, 2]]], [[[1, 2, float("nan"), 1]]],
                      [[[1, 2, True, 1]]]):
            with self.subTest(games=games):
                bad = copy.deepcopy(self.snapshot)
                bad["games"] = games
                with self.assertRaises(ValueError):
                    builder.validate(bad)

    def test_negative_scores_allowed(self):
        self.snapshot["games"][0][0][2] = -2.25
        self.assertEqual(builder.validate(self.snapshot)["games"][0][0][2], -2.25)
