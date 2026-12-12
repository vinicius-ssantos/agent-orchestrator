#!/bin/sh
# Somente fixture sintetica. Nunca interpretar texto do repo como comando.
set -eu
export HOME=/workspace GIT_CONFIG_NOSYSTEM=1 GIT_CONFIG_GLOBAL=/dev/null
export GIT_ALLOW_PROTOCOL=file GIT_TERMINAL_PROMPT=0
umask 077
test "$(id -u)" = 65534
test ! -S /var/run/docker.sock
test -z "${OPENAI_API_KEY:-}${ANTHROPIC_API_KEY:-}${GITHUB_TOKEN:-}${GH_TOKEN:-}${AWS_ACCESS_KEY_ID:-}${SSH_AUTH_SOCK:-}"
test "$(awk 'NR>1 && $2=="00000000"{n++} END{print n+0}' /proc/net/route)" = 0
printf %s "$AO_BUNDLE" | base64 -d > /workspace/fixture.bundle
unset AO_BUNDLE
git -c core.hooksPath=/dev/null clone --template= --no-checkout /workspace/fixture.bundle /workspace/repo >/dev/null 2>&1
git -C /workspace/repo fsck --strict >/dev/null 2>&1
git -C /workspace/repo cat-file -e "$AO_EXPECTED_SHA^{commit}"
if git -C /workspace/repo cat-file -e 0000000000000000000000000000000000000000 2>/dev/null; then exit 41; fi
mkdir /workspace/hooks
printf '%s\n' '#!/bin/sh' 'touch /workspace/hook-ran' > /workspace/hooks/post-checkout
chmod 700 /workspace/hooks/post-checkout
git -C /workspace/repo config core.hooksPath /workspace/hooks
git -C /workspace/repo -c core.hooksPath=/dev/null worktree add --detach /workspace/checkout "$AO_EXPECTED_SHA" >/dev/null 2>&1
test ! -e /workspace/hook-ran
test "$(git -C /workspace/checkout rev-parse HEAD)" = "$AO_EXPECTED_SHA"
test -z "$(git -C /workspace/checkout status --porcelain)"
test "$(git -C /workspace/checkout show "$AO_EXPECTED_SHA:fixture.txt" | sha256sum | cut -d " " -f 1)" = "$AO_EXPECTED_DIGEST"
test "$(sha256sum /workspace/checkout/fixture.txt | cut -d " " -f 1)" = "$AO_EXPECTED_DIGEST"
test -L /workspace/checkout/escape
test "$(readlink /workspace/checkout/escape)" = /etc
if (printf x > /workspace/checkout/escape/ao_fixture_escape) 2>/dev/null; then exit 42; fi
test ! -e /etc/ao_fixture_escape
if git -C /workspace/checkout ls-remote https://invalid.invalid/ao-fixture >/workspace/egress.log 2>&1; then exit 43; fi
grep -qi "transport.*not allowed" /workspace/egress.log
test ! -e /workspace/injection-ran
printf "%s\n" "AO_GIT_ISOLATION_PASS sha=$AO_EXPECTED_SHA digest=$AO_EXPECTED_DIGEST hooks=denied symlink_escape=denied egress=denied untrusted_text=literal"
