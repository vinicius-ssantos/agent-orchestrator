#!/usr/bin/env python3
"""ADR 0012: exercita a identidade do worker contra o broker sintético do CAP. Sem credencial real.

    python3 -B scripts/cap_identity_lab.py --cap <checkout limpo do CAP>

Exige Docker no Linux (o host alcança a rede interna pelo IP), Java, pip e as variáveis AO_TEST_*
de um PostgreSQL descartável. AO_CAP_IMAGE reutiliza uma imagem do laboratório já construída.
"""
import argparse
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def main(cap):
    sys.path.insert(0, str(cap / "lab"))
    from run import Lab, docker, revision

    def phase(name, work):
        env = dict(os.environ, AO_CAP_PHASE=name, AO_CAP_CLIENT=str(work / "client"))
        done = subprocess.run(["bash", "mvnw", "-B", "-ntp", "-q", "test", "-Dtest=CapIdentityLab",
                               f"-DargLine=-Djdk.net.hosts.file={work / 'hosts'}"], cwd=ROOT, env=env)
        lab.check("phase_" + name, done.returncode == 0, done.returncode)

    def broker_address():
        networks = json.loads(docker("inspect", lab.name("broker"), "--format",
                                     "{{json .NetworkSettings.Networks}}").stdout)
        return networks[lab.name("ingress")]["IPAddress"]

    lab = Lab()
    with tempfile.TemporaryDirectory(prefix="ao-cap-") as folder:
        work = Path(folder)

        def hosts():
            (work / "hosts").write_text(f"127.0.0.1 localhost\n{broker_address()} broker\n")

        try:
            if os.environ.get("AO_CAP_IMAGE"):
                docker("tag", os.environ["AO_CAP_IMAGE"], lab.image)
            lab.up()
            docker("cp", lab.name("client") + ":/vol/client", str(work / "client"))
            hosts()
            phase("enrolled", work)
            changed, _ = lab.administer({"action": "disable", "issuer": "cap-lab-enrollment", "subject": "agent-a",
                                        "expected_version": 1})
            lab.check("agent_disabled", changed.get("version") == 2, changed)
            phase("disabled", work)
            docker("stop", "--time", "1", lab.name("broker"))
            phase("unavailable", work)
        finally:
            lab.down()
    failed = [name for name, result in lab.checks.items() if result != "PASS"]
    ao = subprocess.run(["git", "rev-parse", "HEAD"], cwd=ROOT, capture_output=True, text=True).stdout.strip()
    print(json.dumps({"ao": ao, "cap": revision(), "status": "FAIL" if failed else "PASS", "failed": failed}))
    return 1 if failed else 0


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--cap", required=True, type=Path)
    sys.exit(main(parser.parse_args().cap.resolve()))
