#!/usr/bin/env bash
# No runner Docker, localhost é o namespace do runner, não o host do daemon.
set -euo pipefail
network=host
if [[ ${RUNNER_ENVIRONMENT:-} == self-hosted ]]; then
  [[ $HOSTNAME =~ ^[0-9a-f]{12}$ ]] || exit 1
  network="container:$HOSTNAME"
fi
db=$(docker run --rm -d --network "$network" -e POSTGRES_DB=ao_m1_fixture \
  -e POSTGRES_USER=ao_fixture -e POSTGRES_PASSWORD=ao_ci_fixture_only \
  postgres@sha256:69bacad2d537e24ac7f3e54cf875c3f0c2e8a985a40db3f63d27ab777748cd67 \
  -c listen_addresses=127.0.0.1)
echo "AO_DB_CONTAINER=$db" >> "$GITHUB_ENV"
echo "AO_SMOKE_NETWORK=$network" >> "$GITHUB_ENV"
for _ in $(seq 60); do
  if docker exec "$db" pg_isready -h 127.0.0.1 -U ao_fixture -d ao_m1_fixture; then exit 0; fi
  sleep 1
done
exit 1
