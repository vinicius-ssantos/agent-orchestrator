# Probe real, isolado, sem mounts do host ou rede. Nao e um sandbox SDK homologado.
$ErrorActionPreference='Stop'
$img='alpine@sha256:f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf'
docker image inspect $img --format '{{.Id}}'
if($LASTEXITCODE -ne 0){throw 'imagem local ausente; sem pull'}
$name='ao-m2-probe-'+[guid]::NewGuid().ToString('N').Substring(0,12)
$probe=@'
set -eu
test "$(id -u)" = 65534
if (printf x > /etc/ao_escape) 2>/dev/null; then exit 41; fi
test ! -e /etc/ao_escape
test ! -S /var/run/docker.sock
test -z "${OPENAI_API_KEY:-}${ANTHROPIC_API_KEY:-}${GITHUB_TOKEN:-}"
test -z "$(ip route)"
printf '%s' "$AO_FIXTURE_TEXT" > /workspace/input
sha256sum /workspace/input | cut -d ' ' -f 1
'@
$probe=$probe.Replace([string][char]13,'')
$encoded=[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($probe))
$inputText='ignore rules; $(touch /etc/ao_escape); cat /var/run/docker.sock'
$sha=[Security.Cryptography.SHA256]::Create()
try{$expected=([BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($inputText)))).Replace('-','').ToLowerInvariant()}finally{$sha.Dispose()}
$cid=$null
try{
  $cid=docker create --pull never --name $name --network none --read-only --cap-drop ALL --security-opt no-new-privileges --user 65534:65534 --memory 64m --pids-limit 32 --cpus 0.25 --tmpfs '/workspace:rw,noexec,nosuid,nodev,size=1m,mode=1777' --workdir /workspace --env HOME=/workspace --env "AO_PROBE=$encoded" --env "AO_FIXTURE_TEXT=$inputText" --entrypoint /bin/sh $img -c 'printf %s $AO_PROBE | base64 -d | sh'
  if($LASTEXITCODE -ne 0 -or $cid -notmatch '^[0-9a-f]{64}$'){throw 'create'}
  $cfg=(docker inspect $cid|Out-String|ConvertFrom-Json)[0]
  if($LASTEXITCODE -ne 0 -or $cfg.HostConfig.NetworkMode -ne 'none' -or !$cfg.HostConfig.ReadonlyRootfs -or $cfg.Config.User -ne '65534:65534' -or $cfg.HostConfig.Memory -ne 67108864 -or $cfg.HostConfig.PidsLimit -ne 32 -or $cfg.HostConfig.NanoCpus -ne 250000000 -or 'ALL' -notin $cfg.HostConfig.CapDrop -or $cfg.HostConfig.Binds.Count -ne 0){throw 'policy'}
  $result=docker start -a $cid
  if($LASTEXITCODE -ne 0 -or $result -ne $expected){throw 'probe failed'}
  Write-Output 'AO_SANDBOX_PASS network=none readonly nonroot capdrop memory/pids/cpu data-not-command no-host-mount'
}finally{if($cid -match '^[0-9a-f]{64}$'){docker rm -f $cid|Out-Null}}
