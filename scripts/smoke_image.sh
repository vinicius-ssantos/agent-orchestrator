#!/usr/bin/env bash
# Fumaça da imagem: migra, delega, submete um DAG e exige conclusão. Banco descartável em 127.0.0.1:5432.
set -euo pipefail
image=$1
port=${AO_SMOKE_PG_PORT:-5432}
cred=$(openssl rand -base64 32 | tr '+/' '-_' | tr -d '=')
env=(--network "${AO_SMOKE_NETWORK:-host}" -e "AO_DB_URL=jdbc:postgresql://127.0.0.1:$port/ao_m1_fixture" -e AO_DB_USER=ao_fixture
     -e AO_DB_PASSWORD=ao_ci_fixture_only -e "AO_GRANT_CREDENTIAL=$cred")
run() { docker run --rm "${env[@]}" "$image" "$@"; }
prefix="ao-smoke-$(openssl rand -hex 8)"
trap 'docker rm -f "$prefix-coordinator" "$prefix-worker" >/dev/null 2>&1 || true' EXIT
id="smoke-$(date +%s)"
run migrate
run delegate "$id" 2 1 >/dev/null
run submit "$id" "$id" 5 a b:a
docker run -d --name "$prefix"-coordinator "${env[@]}" -e AO_PORT=18080 "$image" coordinator >/dev/null
docker run -d --name "$prefix"-worker "${env[@]}" -e AO_PORT=18081 -e AO_WORKER_ID=smoke "$image" worker >/dev/null
state() { run status "$id" | python3 -c 'import json,sys; print(json.load(sys.stdin)["state"])'; }
for _ in $(seq 30); do
  [ "$(state)" = COMPLETED ] && break
  sleep 2
done
run export "$id" | python3 -c 'import json,sys; d=json.load(sys.stdin); assert d["state"]=="COMPLETED" and len(d["evidence"])==2, d["state"]'
curl -fsS http://127.0.0.1:18080/healthz
curl -fsS http://127.0.0.1:18081/healthz
echo "PASS: fumaca da imagem"
