"""Validação determinística do planejamento, não da implementação."""
import hashlib
import json
import re
from pathlib import Path

root = Path(__file__).resolve().parents[1]
m = json.loads((root / "docs/implementation-order.json").read_text(encoding="utf-8"))
milestones, issues = m["milestones"], m["items"]
assert {x["id"] for x in milestones} == {f"AO-M{i}" for i in range(16)}
assert len(milestones) == 16 and len({x["number"] for x in milestones}) == 16
assert {x["id"] for x in issues} == {f"AO-{i:02}" for i in range(1, 39)}
assert len(issues) == 38 and len({x["number"] for x in issues}) == 38
by_id = {x["id"]: x for x in milestones}
done = set()
while len(done) < len(milestones):
    ready = {x["id"] for x in milestones if x["id"] not in done and set(x["deps"]) <= done}
    assert ready, "Dependência ausente ou ciclo"
    done |= ready
for milestone in milestones:
    base = root / milestone.get("archivePath", "openspec/changes/" + milestone["change"])
    for file in ["proposal.md", "design.md", "tasks.md", f"specs/{milestone['change']}/spec.md"]:
        assert (base / file).is_file(), file
    tasks = (base / "tasks.md").read_text(encoding="utf-8")
    for issue in issues:
        assert issue["milestone"] in by_id
        if issue["milestone"] == milestone["id"]:
            assert re.search(rf"#{issue['number']}\b", tasks)
            assert issue["id"] in tasks
refs = " ".join(x["refs"] for x in issues)
expected = (
    [f"SAI-AO-{i:02}" for i in range(1, 13)]
    + [f"SDK-AO-{i:02}" for i in range(1, 5)]
    + ["WF-AO-01", "ECO-AO-01"]
    + [f"AO-E{i:02}" for i in range(1, 15)]
    + [f"A-Q{i:02}" for i in range(1, 25)]
)
assert all(x in refs for x in expected)
for name, sha in {
    "AO-especificacao-Spring-AI-v2.md": "fd1388df4076e0a21e0e9fb2ce0124c1f00a8a3e",
    "agent-orchestrator-proposta-corporativa-spring-ai.md": "ca84a58fa7c1eee3c4f59be2f5d771c0bc02b6f2",
}.items():
    data = (root / "docs/especificacoes" / name).read_bytes()
    assert hashlib.sha1(f"blob {len(data)}\0".encode() + data).hexdigest() == sha, name
assert "GOAL-B01" in next(x["refs"] for x in issues if x["id"] == "AO-16")
assert "GOAL-B01" in next(x["refs"] for x in issues if x["id"] == "AO-36")
print("PASS: 16 milestones, 38 issues, DAG acíclico, 16 changes, 56 IDs V2, fontes íntegras. Planejamento apenas.")
