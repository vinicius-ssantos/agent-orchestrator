"""AO-26: verificação somente leitura a partir de política local revisada e GitHub Actions."""
import argparse
import hashlib
import json
import re
import subprocess
import sys

REPO = "vinicius-ssantos/agent-orchestrator"
BUILD = {"Run bash mvnw -B -ntp clean verify", "Run python3 scripts/check_test_reports.py"}
REQUIRED = {
    "cap.yml": {"identidade-cap": {"Identidade contra o broker sintético do CAP (ADR 0012)"}},
    "fundacao.yml": {"java (21)": BUILD, "java (25)": BUILD},
    "planejamento.yml": {"planejamento": {"Validar manifesto e fontes", "Validar OpenSpec",
                                          "Validar gate de evidências sem acesso externo",
                                          "Verificar contratos offline do Codex (AO-17)"}},
    "sdk.yml": {"fixtures": {"Executor contra API simulada", "Imagem do executor recusa chave de API",
                             "Verificar sandbox do executor sem acesso externo"}},
    "imagem.yml": {"imagem": {"Testar e empacotar", "Subir coordenador e worker contra PostgreSQL real",
                              "Scan sem CRITICAL e SBOM", "Construir e verificar o executor Claude"}},
}


class Blocked(Exception):
    pass


def require(condition, message):
    if not condition:
        raise Blocked(message)


def api(path):
    data = subprocess.check_output(["gh", "api", f"repos/{REPO}/{path}"],
                                   timeout=30, stderr=subprocess.DEVNULL)
    return json.loads(data)


def git(*args):
    return subprocess.check_output(["git", "--no-replace-objects", *args],
                                   timeout=30, stderr=subprocess.DEVNULL)


def ref(pr, head, number):
    require(pr["number"] == number and pr["state"] == "open" and pr["merged"] is False
            and pr["draft"] is False, "PR ausente, fechado ou em rascunho")
    require(pr["head"]["repo"]["full_name"] == REPO and pr["base"]["repo"]["full_name"] == REPO
            and pr["base"]["ref"] == "main" and pr["head"]["sha"] == head, "PR fora do escopo ou SHA divergente")
    return pr["head"]["ref"]


def verify_jobs(jobs, required, sha, run):
    require(len(jobs) == len(required) and {j["name"] for j in jobs} == set(required), "jobs incompletos")
    for job in jobs:
        require(job["head_sha"] == sha and job["run_id"] == run["id"]
                and job["run_attempt"] == run["run_attempt"], "job de outra revisão ou tentativa")
        require(job["status"] == "completed" and job["conclusion"] == "success", "job sem sucesso")
        for step in required[job["name"]]:
            matches = [s for s in job["steps"] if s["name"] == step]
            require(len(matches) == 1 and matches[0]["status"] == "completed"
                    and matches[0]["conclusion"] == "success", "etapa obrigatória ausente ou sem sucesso")


def run_set(get, sha, branch, number, base):
    page = get(f"actions/runs?head_sha={sha}&event=pull_request&per_page=100")
    runs = page["workflow_runs"]
    require(len(runs) == page["total_count"], "lista de execuções truncada")
    selected = {}
    for filename in REQUIRED:
        path = ".github/workflows/" + filename
        found = [r for r in runs if r["path"] == path]
        require(len(found) == 1, "workflow ausente ou ambíguo")
        r = found[0]
        require(r["head_sha"] == sha and r["head_branch"] == branch and r["event"] == "pull_request"
                and r["head_repository"]["full_name"] == REPO and r["repository"]["full_name"] == REPO,
                "execução de outra origem")
        require(r["status"] == "completed" and r["conclusion"] == "success", "CI pendente ou sem sucesso")
        links = [p for p in r["pull_requests"] if p["number"] == number and p["head"]["sha"] == sha
                 and p["base"]["sha"] == base]
        require(len(links) == 1, "execução sem vínculo inequívoco ao PR")
        selected[filename] = r
    return selected


def qualify(policy, get=api, read=git):
    sha, number = policy["head"], policy["pr"]
    require(type(number) is int and number > 0 and re.fullmatch("[a-f0-9]{40}", sha), "referência inválida")
    url = f"pulls/{number}"
    pr = get(url)
    branch = ref(pr, sha, number)
    require(pr["base"]["sha"] == policy["base"] and re.fullmatch("[a-f0-9]{40}", policy["base"]),
            "base divergente")
    require(read("rev-parse", "--verify", sha+"^{commit}").decode().strip() == sha, "commit ausente")
    files = policy["files"]
    require(isinstance(files, dict) and 0 < len(files) == pr["changed_files"] <= 100, "escopo incompleto")
    changed = get(url+"/files?per_page=100")
    require(len(changed) == len(files) and {x["filename"] for x in changed} == set(files), "diff fora do escopo")
    for item in changed:
        path = item["filename"]
        require(item["status"] in ("added", "modified") and re.fullmatch(r"[a-zA-Z0-9._/-]+", path)
                and all(part not in ("", ".", "..") for part in path.split("/")), "caminho ou operação inválida")
        entry = read("ls-tree", "-z", sha, "--", path)
        require(entry.startswith((b"100644 blob ", b"100755 blob ")), "arquivo não regular")
        obj = sha+":"+path
        require(read("rev-parse","--verify",obj).decode().strip() == item["sha"], "blob divergente")
        require(hashlib.sha256(read("cat-file","blob",obj)).hexdigest() == files[path], "hash divergente")
    runs = run_set(get, sha, branch, number, policy["base"])
    evidence = {}
    for filename, run in runs.items():
        run_id = run["id"]
        page = get(f"actions/runs/{run_id}/jobs?per_page=100")
        jobs = page["jobs"]
        require(page["total_count"] == len(jobs), "lista de jobs truncada")
        verify_jobs(jobs, REQUIRED[filename], sha, run)
        evidence[filename] = {"run":run_id,"attempt":run["run_attempt"],"jobs":[j["id"] for j in jobs]}
    again = run_set(get, sha, branch, number, policy["base"])
    for name, run in again.items():
        require((run["id"],run["run_attempt"]) == (evidence[name]["run"],evidence[name]["attempt"]),
                "CI alterado durante a verificação")
    latest = get(url)
    require(ref(latest,sha,number) == branch and latest["base"]["sha"] == policy["base"], "base ou branch alterada")
    require(get("git/ref/heads/main")["object"]["sha"] == policy["base"], "main avançou após a revisão")
    return {"repository":REPO,"pr":number,"head":sha,"base":policy["base"],"files":files,"checks":evidence}


def unique_object(pairs):
    obj = dict(pairs)
    require(len(obj) == len(pairs), "chave duplicada na política")
    return obj


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("policy", type=argparse.FileType("r", encoding="utf-8"))
    args = parser.parse_args()
    try:
        print(json.dumps(qualify(json.load(args.policy, object_pairs_hook=unique_object)),sort_keys=True))
    except Blocked as exc:
        sys.exit(f"BLOCKED: {exc}")
    except (KeyError, TypeError, ValueError, OSError, subprocess.SubprocessError):
        sys.exit("BLOCKED: evidência inválida ou indisponível")
