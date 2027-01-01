"""AO-24: compara a regra determinística com um modelo de decisão sobre casos já rotulados.

Cada linha: {"case","critical":bool,"truth":bool,"rule":bool,"model":bool,"confidence":0..1}.
"true" significa "precisa de escalonamento". Não chama modelo. A regra continua sendo a autoridade.
"""
import json
import sys

FIELDS = {"case", "critical", "truth", "rule", "model", "confidence"}


def evaluate(cases):
    if not cases or len({case["case"] for case in cases}) != len(cases):
        raise ValueError("casos ausentes ou repetidos")
    for case in cases:
        if set(case) != FIELDS or any(type(case[k]) is not bool for k in ("critical", "truth", "rule", "model")) \
                or type(case["confidence"]) not in (int, float) or not 0 <= case["confidence"] <= 1:
            raise ValueError("caso inválido")
    result = {}
    for name in ("rule", "model"):
        result[name] = {
            "accuracy": sum(case[name] == case["truth"] for case in cases) / len(cases),
            "critical_false_negatives": sum(case["critical"] and case["truth"] and not case[name] for case in cases),
        }
    # Brier: distância entre a confiança declarada de acerto e o acerto observado.
    result["model"]["brier"] = sum((case["confidence"] - (case["model"] == case["truth"])) ** 2
                                   for case in cases) / len(cases)
    better = result["model"]["accuracy"] > result["rule"]["accuracy"] \
        and result["model"]["critical_false_negatives"] <= result["rule"]["critical_false_negatives"]
    result["verdict"] = "AVALIAR" if better else "NAO_ADOTAR"
    return result


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("uso: decision_report.py <casos.jsonl>")
    with open(sys.argv[1], encoding="utf-8") as source:
        print(json.dumps(evaluate([json.loads(line) for line in source if line.strip()]), sort_keys=True))
