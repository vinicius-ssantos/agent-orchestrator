"""Verifica os XMLs do Surefire sem depender de assert ou registrar propriedades sensíveis."""
import hashlib
from pathlib import Path
from xml.etree import ElementTree as ET

PREFIX = "br.com.vinicius.orchestrator."
MINIMUM = {
    "domain.ArchitectureTest": 2, "domain.ContractTest": 5, "domain.DagTest": 2, "domain.EconomicRouterTest": 7,
    "domain.TaskLifecycleTest": 4, "persistence.JdbcGoalStoreTest": 15,
    "persistence.JdbcAdmissionStoreTest": 29, "service.WaveServiceTest": 22,
    "service.PrServiceTest": 7, "service.ClaudeServiceTest": 5,
    "domain.DeterministicPlannerTest": 7, "persistence.JdbcPlanStoreTest": 11,
    "service.ClaudeClientTest": 3, "service.KeContextTest": 6, "service.AdvisorUsageTest": 1,
    "domain.GovernanceRulesTest": 6, "service.WorkspaceTest": 4, "service.PlanProposalTest": 2,
}


def verify(directory, minimum=MINIMUM):
    counts, digest = {}, hashlib.sha256()
    for path in sorted(directory.glob("TEST-*.xml")):
        if path.is_symlink() or not path.is_file():
            raise ValueError("referência de relatório inválida")
        data = path.read_bytes()
        root = ET.fromstring(data)
        name = root.get("name", "")
        if root.tag != "testsuite" or not name or name in counts or path.name != f"TEST-{name}.xml":
            raise ValueError("identidade de suíte inválida ou duplicada")
        if any(root.get(key) != "0" for key in ("errors", "failures", "skipped")):
            raise ValueError(f"contadores ausentes ou falha em {name}")
        cases = root.findall("testcase")
        if not cases or str(len(cases)) != root.get("tests") or len({c.get("name") for c in cases}) != len(cases):
            raise ValueError(f"quantidade de testes inconsistente em {name}")
        for case in cases:
            if not case.get("name") or case.get("classname") != name:
                raise ValueError("caso de teste sem identidade")
            if any(child.tag not in {"system-out", "system-err", "properties"} for child in case):
                raise ValueError(f"teste sem sucesso limpo em {name}")
        counts[name] = len(cases)
        digest.update(path.name.encode() + b"\0" + hashlib.sha256(data).digest())
    for suite, expected in minimum.items():
        if counts.get(PREFIX + suite, 0) < expected:
            raise ValueError(f"suíte ausente ou incompleta: {suite}")
    if not counts:
        raise ValueError("sem relatórios")
    return sum(counts.values()), digest.hexdigest()


if __name__ == "__main__":
    total, fingerprint = verify(Path("target/surefire-reports"))
    print(f"PASS: testes = {total} suites_sha256={fingerprint}")
