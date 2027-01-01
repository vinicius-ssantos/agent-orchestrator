"""AO-33: diz se uma change pode ser arquivada. Somente leitura; não arquiva nem fecha issue."""
import argparse
import json
import re
import subprocess
import sys

from evidence_gate import REPO, REQUIRED, Blocked, api, git, require, verify_jobs


def tasks(change, sha, read):
    require(re.fullmatch("[a-z0-9]+(-[a-z0-9]+)*", change) and change != "archive", "nome de change inválido")
    try:
        text = read("cat-file", "blob", f"{sha}:openspec/changes/{change}/tasks.md").decode()
    except subprocess.SubprocessError:
        raise Blocked("change ausente na main") from None
    marks = re.findall(r"^\s*- \[(.)\] ", text, re.MULTILINE)
    require(marks and all(mark == "x" for mark in marks), "change incompleta")
    references = re.findall(r"^\s*- \[x\] (AO-\d{2}) #(\d+):", text, re.MULTILINE)
    require(references, "change sem issue referenciada")
    return references


def merged(number, main, get):
    require(type(number) is int and number > 0, "referência de PR inválida")
    pr = get(f"pulls/{number}")
    require(pr["number"] == number and pr["merged"] is True and pr["base"]["ref"] == "main"
            and pr["base"]["repo"]["full_name"] == REPO, "merge ausente")
    commit = pr["merge_commit_sha"]
    require(get(f"compare/{commit}...{main}")["status"] in ("ahead", "identical"), "merge fora da main atual")
    return commit


def green(main, get):
    """Só vale CI de push da própria main: execução de outro SHA é evidência antiga."""
    page = get(f"actions/runs?head_sha={main}&event=push&per_page=100")
    runs = page["workflow_runs"]
    require(len(runs) == page["total_count"], "lista de execuções truncada")
    evidence = {}
    for filename, required in REQUIRED.items():
        found = [r for r in runs if r["path"] == ".github/workflows/" + filename]
        require(len(found) == 1, "workflow ausente ou ambíguo")
        run = found[0]
        require(run["head_sha"] == main and run["head_branch"] == "main" and run["status"] == "completed"
                and run["conclusion"] == "success", "CI antigo, pendente ou sem sucesso")
        jobs = get(f"actions/runs/{run['id']}/jobs?per_page=100")
        require(jobs["total_count"] == len(jobs["jobs"]), "lista de jobs truncada")
        verify_jobs(jobs["jobs"], required, main, run)
        evidence[filename] = {"run": run["id"], "attempt": run["run_attempt"]}
    return evidence


def status_line(result):
    """Linha para o STATUS.md a partir de um GO. Não escreve arquivo nem fecha issue."""
    require(result["verdict"] == "GO", "sem GO")
    issues = ", ".join(f"#{n}" for n in result["issues"])
    pulls = ", ".join(f"#{n}" for n in sorted(result["merges"]))
    return f"- `{result['change']}` qualificada em `{result['sha']}` (PR {pulls}); issues {issues}."


def record(path, line):
    """Acrescenta a linha ao arquivo de estado uma única vez. Não faz commit."""
    with open(path, "r+", encoding="utf-8") as target:
        text = target.read()
        if line in text.splitlines():
            return False
        target.write(("" if text.endswith("\n") or not text else "\n") + line + "\n")
        return True


def qualify(change, pulls, get=api, read=git):
    main = get("git/ref/heads/main")["object"]["sha"]
    require(re.fullmatch("[a-f0-9]{40}", main), "referência inválida")
    references = tasks(change, main, read)
    for identifier, number in references:
        issue = get(f"issues/{number}")
        require("pull_request" not in issue and issue["title"].startswith(identifier + ":"),
                "referência de issue inválida")
    require(pulls, "merge ausente")
    merges = {number: merged(number, main, get) for number in pulls}
    checks = green(main, get)
    require(get("git/ref/heads/main")["object"]["sha"] == main, "main avançou durante a verificação")
    return {"verdict": "GO", "change": change, "sha": main, "merges": merges,
            "issues": [int(number) for _, number in references], "checks": checks}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("change")
    parser.add_argument("--pr", type=int, action="append", default=[], help="PR que entregou a change")
    parser.add_argument("--status-line", action="store_true", help="em caso de GO, imprimir a linha do roadmap")
    parser.add_argument("--roadmap", help="em caso de GO, acrescentar a linha a este arquivo")
    args = parser.parse_args()
    try:
        result = qualify(args.change, args.pr)
        if args.roadmap:
            record(args.roadmap, status_line(result))
        print(status_line(result) if args.status_line else json.dumps(result, sort_keys=True))
    except Blocked as exc:
        sys.exit(f"BLOCKED: {exc}")
    except (KeyError, TypeError, ValueError, OSError, subprocess.SubprocessError):
        sys.exit("BLOCKED: evidência inválida ou indisponível")
