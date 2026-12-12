import csv
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from simulate import R5_STAGES, r5_stage_report, summary


class ProgressionReportTest(unittest.TestCase):
    def row(self, case, outcome, shop):
        return {
            "case": str(case), "seed": str(case + 99), "difficulty": "EASY",
            "gear": "empty", "policy": "ordinary", "target_frame": "RAMMER",
            "outcome": outcome, "ticks": "400" if outcome == "defeat" else "0",
            "end_stage": "6", "purchases": "0", "promotions": "0", "rerolls": "1",
            "spent": "0", "first_cap": "0", "first_unaffordable": "6",
            "longest_unaffordable": "1", "abilities": "0", "calibrated_shops": "0",
            "promotion_spent": "0", "rank_spent": "0", "reroll_spent": "0",
            "shops": shop,
        }

    def visit(self, stage, affordable, income):
        fields = dict.fromkeys(R5_STAGES, "0")
        fields.update(stage=str(stage), frame="RAMMER", capacity="98", owned="50", future="1",
                      stage_ranks=str(affordable), offers=str(affordable), affordable=str(affordable),
                      income=str(income))
        return ":".join(fields.values())

    def test_income_export_contains_only_engine_visits(self):
        native = self.row(0, "defeat", self.visit(6, 0, 27))
        modeled = self.row(1, "modeled", self.visit(6, 1, 42))
        with TemporaryDirectory() as folder:
            output = Path(folder)
            stages = r5_stage_report(output, [native, modeled])
            with (output / "income-profile.csv").open(newline="", encoding="utf-8") as file:
                self.assertEqual(list(csv.DictReader(file)), [{"difficulty": "EASY", "stage": "6", "income": "27"}])
        self.assertEqual(stages[6]["visits"], 2)
        self.assertEqual(stages[6]["affordable"], 1)
        self.assertEqual(stages[6]["cap"], 0)

    def test_sample_fingerprint_changes_with_seed_and_case_order(self):
        first = self.row(0, "defeat", "")
        second = self.row(1, "modeled", "")
        result = summary("progression-validate", [first, second])
        self.assertEqual(result["ticks"], 400)
        self.assertEqual(result["outcomes"], {"defeat": 1, "modeled": 1})
        self.assertNotEqual(result["sample_fingerprint"],
                            summary("progression-validate", [second, first])["sample_fingerprint"])
        self.assertNotEqual(result["sample_fingerprint"],
                            summary("progression-validate", [{**first, "seed": "1000"}, second])["sample_fingerprint"])
