#!/usr/bin/env bash
# Git opera em diretório privado. O SDK só recebe os bytes conferidos por stdin.
set -euo pipefail
export GIT_NO_LAZY_FETCH=1 GIT_ALLOW_PROTOCOL="" GIT_TERMINAL_PROMPT=0
[[ ${GITHUB_REPOSITORY:?} == vinicius-ssantos/agent-orchestrator ]]
sha=$(git --no-replace-objects rev-parse --verify HEAD)
[[ $sha =~ ^[0-9a-f]{40}$ && "$sha" == "${GITHUB_SHA:?}" ]]
[[ $(git --no-replace-objects ls-tree "$sha" -- README.md | cut -d' ' -f1) == 100644 ]]
[[ $(git --no-replace-objects cat-file -s "$sha:README.md") -le 32768 ]]
digest=$(git --no-replace-objects cat-file blob "$sha:README.md" | sha256sum | cut -d' ' -f1)
image=$(docker image inspect "ao-executor:$sha" --format '{{.Id}}')
[[ $image =~ ^sha256:[0-9a-f]{64}$ ]]
id=$(docker create --pull never -i --read-only --network none --ipc none --cap-drop ALL \
    --security-opt no-new-privileges --user 10001:10001 --memory 768m --memory-swap 768m --cpus 1 --pids-limit 96 \
    --tmpfs /tmp/ao-work:rw,noexec,nosuid,nodev,size=96m,mode=0700,uid=10001,gid=10001 \
    --env TMPDIR=/tmp/ao-work --workdir /tmp/ao-work \
    --entrypoint python "$image" -I -B -c "$(cat scripts/fixtures/claude_sandbox.py)" "$digest")
[[ $id =~ ^[0-9a-f]{64}$ ]]
trap 'docker rm -f "$id" >/dev/null' EXIT
python3 -I -B scripts/fixtures/authorized_checkout.py | timeout 90 docker start -ai "$id"
[[ $(docker inspect --format '{{.State.ExitCode}}' "$id") == 0 ]]
docker rm "$id" >/dev/null
trap - EXIT
left=$(docker ps -aq --no-trunc --filter "id=$id")
[[ -z $left ]]
echo "AO_SANDBOX_PASS sha=$sha README.sha256=$digest image=$image cleanup=ok"
