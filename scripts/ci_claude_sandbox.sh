#!/usr/bin/env bash
# Apenas o blob autorizado entra por stdin. Sem bind de checkout, .git ou socket.
set -euo pipefail
sha=$(git rev-parse --verify HEAD)
[[ $sha =~ ^[0-9a-f]{40}$ && "$sha" == "${GITHUB_SHA:?}" ]]
[[ $(git ls-tree "$sha" -- README.md | cut -d' ' -f1) == 100644 ]]
[[ $(git cat-file -s "$sha:README.md") -le 32768 ]]
digest=$(git cat-file blob "$sha:README.md" | sha256sum | cut -d' ' -f1)
image=$(docker image inspect "ao-executor:$sha" --format '{{.Id}}')
[[ $image =~ ^sha256:[0-9a-f]{64}$ ]]
id=$(docker create --pull never -i --read-only --network none --cap-drop ALL \
    --security-opt no-new-privileges --user 10001:10001 --memory 768m --cpus 1 --pids-limit 96 \
    --tmpfs /tmp:rw,noexec,nosuid,nodev,size=96m,mode=1777 --workdir /tmp \
    --entrypoint python "$image" -I -B -c "$(cat scripts/fixtures/claude_sandbox.py)" "$digest")
[[ $id =~ ^[0-9a-f]{64}$ ]]
trap 'docker rm -f "$id" >/dev/null' EXIT
git cat-file blob "$sha:README.md" | timeout 90 docker start -ai "$id"
[[ $(docker inspect --format '{{.State.ExitCode}}' "$id") == 0 ]]
docker rm "$id" >/dev/null
trap - EXIT
left=$(docker ps -aq --no-trunc --filter "id=$id")
[[ -z $left ]]
echo "AO_SANDBOX_PASS sha=$sha README.sha256=$digest image=$image cleanup=ok"
