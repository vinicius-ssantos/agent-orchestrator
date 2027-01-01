"""Testes offline do agregador do AO-36."""
import json
import unittest

from benchmark_report import load, registered, summarize


def line(variant, task, success, cost, tokens=10):
    return json.dumps({"variant": variant, "task": task, "success": success,
                       "seconds": 2, "tokens": tokens, "cost": cost})


class BenchmarkReportTest(unittest.TestCase):
    def test_failures_cost_and_unknown_is_not_zero(self):
        report = summarize(load([line("A", "t1", True, 1), line("A", "t2", False, 3),
                                 line("B", "t1", True, None, None)]), "A")
        self.assertEqual(report["A"]["cost_per_success"], 4)
        self.assertEqual(report["A"]["success_rate"], 0.5)
        self.assertIsNone(report["B"]["cost_per_success"])
        self.assertIsNone(report["B"]["median_tokens"])
        self.assertFalse(report["B"]["paired"])

    def test_only_the_preregistered_set_counts(self):
        plan = {"baseline": "A", "variants": ["A"], "tasks": ["t1"], "model": "m", "limits": {}}
        runs = load([line("A", "t1", True, 1)])
        self.assertEqual(len(registered(runs, plan)), 64)
        for other in (runs + runs, [], load([line("A", "t2", True, 1)])):
            with self.assertRaises(ValueError):
                registered(other, plan)

    def test_invalid_input_is_refused(self):
        for bad in ['{"variant":"A"}', line("A", "t", True, -1)]:
            with self.assertRaises(ValueError):
                load([bad])
        with self.assertRaises(ValueError):
            summarize(load([line("A", "t", True, 1)]), "Z")


if __name__ == "__main__":
    unittest.main()
