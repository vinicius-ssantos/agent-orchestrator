"""A qualificação de CI não admite testes de banco ignorados."""
from pathlib import Path
from xml.etree import ElementTree as ET
files = list(Path("target/surefire-reports").glob("TEST-*.xml"))
assert files, "sem relatórios de teste"
suites = [ET.parse(f).getroot() for f in files]
for s in suites:
    for k in ("errors", "failures", "skipped"):
        assert int(s.get(k, "0")) == 0, (s.get("name"), k)
db = [s for s in suites if s.get("name", "").endswith("JdbcGoalStoreTest")]
assert len(db) == 1 and int(db[0].get("tests", "0")) >= 12, "fixture de PostgreSQL ausente"
admission = [s for s in suites if s.get("name", "").endswith("JdbcAdmissionStoreTest")]
assert len(admission) == 1 and int(admission[0].get("tests", "0")) >= 17, "fixture de admissao PostgreSQL ausente"
wave = [s for s in suites if s.get("name", "").endswith("WaveServiceTest")]
assert len(wave) == 1 and int(wave[0].get("tests", "0")) >= 9, "fixture do servico ausente"
pr = [s for s in suites if s.get("name", "").endswith("PrServiceTest")]
assert len(pr) == 1 and int(pr[0].get("tests", "0")) >= 7, "fixture de PR ausente"
claude = [s for s in suites if s.get("name", "").endswith("ClaudeServiceTest")]
assert len(claude) == 1 and int(claude[0].get("tests", "0")) >= 3, "fixture do executor Claude ausente"
print("PASS: testes =", sum(int(s.get("tests", "0")) for s in suites), "PostgreSQL =", db[0].get("tests"))
