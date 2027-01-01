"""Testes offline do comparador do AO-24."""
import unittest

from decision_report import evaluate


def case(name, truth, rule, model, critical=False):
    return {"case": name, "critical": critical, "truth": truth, "rule": rule, "model": model, "confidence": 1}


class DecisionReportTest(unittest.TestCase):
    def test_gain_without_new_critical_miss_is_only_worth_evaluating(self):
        self.assertEqual(evaluate([case("a", True, False, True)])["verdict"], "AVALIAR")

    def test_a_new_critical_miss_or_no_gain_is_not_adopted(self):
        worse = [case("a", True, True, False, critical=True), case("b", True, False, True), case("c", True, False, True)]
        self.assertEqual(evaluate(worse)["verdict"], "NAO_ADOTAR")
        self.assertEqual(evaluate([case("a", True, True, True)])["verdict"], "NAO_ADOTAR")
        with self.assertRaises(ValueError):
            evaluate([case("a", True, True, True)] * 2)


if __name__ == "__main__":
    unittest.main()
