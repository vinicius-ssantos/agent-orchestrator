"""AO-36: agrega execuções já feitas (JSONL). Não executa modelo nem gasta orçamento.

Cada linha: {"variant","task","success":bool,"seconds":n,"tokens":n|null,"cost":n|null}.
Consumo ausente continua desconhecido; variantes só são comparadas nas mesmas tarefas.
"""
import hashlib
import json
import statistics
import sys

FIELDS = {"variant", "task", "success", "seconds", "tokens", "cost"}


def load(lines):
    runs = []
    for line in lines:
        if not line.strip():
            continue
        run = json.loads(line)
        if set(run) != FIELDS or type(run["success"]) is not bool:
            raise ValueError("execução inválida")
        for key in ("seconds", "tokens", "cost"):
            value = run[key]
            if value is None and key != "seconds":
                continue
            if type(value) not in (int, float) or value < 0:
                raise ValueError("medida inválida")
        runs.append(run)
    return runs


def median(values):
    return None if any(v is None for v in values) else statistics.median(values)


def summarize(runs, baseline):
    variants = {}
    for run in runs:
        variants.setdefault(run["variant"], []).append(run)
    if baseline not in variants:
        raise ValueError("base ausente")
    tasks = sorted(run["task"] for run in variants[baseline])
    report = {}
    for name, group in sorted(variants.items()):
        successes = sum(run["success"] for run in group)
        costs = [run["cost"] for run in group]
        total = None if None in costs else sum(costs)
        report[name] = {
            "runs": len(group),
            "paired": sorted(run["task"] for run in group) == tasks,
            "success_rate": successes / len(group),
            "median_seconds": median([run["seconds"] for run in group]),
            "median_tokens": median([run["tokens"] for run in group]),
            # Falhas entram no custo; sem sucesso não há custo por sucesso.
            "cost_per_success": None if total is None or not successes else total / successes,
        }
    return report


def registered(runs, plan):
    """AO-16: só vale o conjunto registrado antes: cada variante em cada tarefa, uma vez, sem extras."""
    if set(plan) != {"baseline", "variants", "tasks", "model", "limits"} or plan["baseline"] not in plan["variants"]:
        raise ValueError("pré-registro inválido")
    expected = sorted((variant, task) for variant in plan["variants"] for task in plan["tasks"])
    if not expected or sorted((run["variant"], run["task"]) for run in runs) != expected:
        raise ValueError("execuções diferem do pré-registro")
    canonical = json.dumps(plan, sort_keys=True, separators=(",", ":")).encode()
    return hashlib.sha256(canonical).hexdigest()


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit("uso: benchmark_report.py <execucoes.jsonl> <pre-registro.json>")
    with open(sys.argv[1], encoding="utf-8") as source, open(sys.argv[2], encoding="utf-8") as registration:
        runs, plan = load(source), json.load(registration)
    digest = registered(runs, plan)
    print(json.dumps({"preregistration_sha256": digest, "variants": summarize(runs, plan["baseline"])},
                     sort_keys=True, indent=2))
