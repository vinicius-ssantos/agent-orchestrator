# Banco e processos próprios, somente fixture. Sem SDK/provedor.
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Set-Location $root
$env:JAVA_HOME='C:\Program Files\Java\jdk-21'
$ram=(Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1MB
if($ram -lt 6){throw 'RAM insuficiente para piloto'}
$img='postgres:17-alpine'
docker image inspect $img --format '{{.Id}}'
if($LASTEXITCODE -ne 0){throw 'imagem local ausente; sem pull automatico'}
$name='ao-m1-'+[guid]::NewGuid().ToString('N').Substring(0,12)
$pass=[guid]::NewGuid().ToString('N')
$cid=$null
try {
  $cid=docker run --rm -d --pull never --name $name --memory 512m --cpus 1 -p 127.0.0.1::5432 -e POSTGRES_DB=ao_m1_fixture -e POSTGRES_USER=ao_fixture -e "POSTGRES_PASSWORD=$pass" $img
  if($LASTEXITCODE -ne 0){throw 'docker run'}
  $ready=$false
  for($i=0;$i -lt 45;$i++){
    docker exec $name pg_isready -h 127.0.0.1 -U ao_fixture -d ao_m1_fixture 2>$null | Out-Null
    if($LASTEXITCODE -eq 0){$ready=$true;break}; Start-Sleep -Seconds 1
  }
  if(!$ready){throw 'postgres nao pronto'}
  $mapped=docker port $name 5432/tcp
  if($LASTEXITCODE -ne 0 -or $mapped -notmatch '^127\.0\.0\.1:(\d+)$'){throw 'port'}
  $port=$Matches[1]
  $env:AO_TEST_DSN="jdbc:postgresql://127.0.0.1:$port/ao_m1_fixture"
  $env:AO_TEST_USER='ao_fixture';$env:AO_TEST_PASSWORD=$pass
  .\mvnw.cmd -o -B -ntp clean verify
  if($LASTEXITCODE -ne 0){throw 'testes'}
  py -B scripts/check_test_reports.py
  if($LASTEXITCODE -ne 0){throw 'relatorios'}
  docker exec $name pg_dump -U ao_fixture -d ao_m1_fixture -Fc -f /tmp/ao.dump
  if($LASTEXITCODE -ne 0){throw 'dump'}
  docker exec $name createdb -U ao_fixture ao_m1_restore
  if($LASTEXITCODE -ne 0){throw 'createdb'}
  docker exec $name pg_restore -U ao_fixture -d ao_m1_restore /tmp/ao.dump
  if($LASTEXITCODE -ne 0){throw 'restore'}
  $sql="select (select count(*) from ao_goal)||':'||(select count(*) from ao_task)||':'||(select count(*) from ao_journal)||':'||(select count(*) from ao_local_result)||':'||(select count(*) from ao_evidence)||':'||(select count(*) from ao_schema_version)"
  $original=docker exec $name psql -U ao_fixture -d ao_m1_fixture -At -c $sql
  if($LASTEXITCODE -ne 0){throw 'original'}
  $restored=docker exec $name psql -U ao_fixture -d ao_m1_restore -At -c $sql
  if($LASTEXITCODE -ne 0 -or !$original -or $original -ne $restored){throw 'restore divergence'}
  $tables=@('ao_schema_version','ao_goal','ao_task','ao_dependency','ao_attempt','ao_resource','ao_local_result','ao_evidence','ao_journal','ao_outbox','ao_inbox','ao_budget','ao_grant','ao_admission','ao_execution_event','ao_report','ao_pr','ao_claude','ao_plan_revision')
  foreach($table in $tables){
    $check="select count(*)||':'||md5(coalesce(string_agg(row_to_json(t)::text,E'\n' order by row_to_json(t)::text),'')) from $table t"
    $a=docker exec $name psql -U ao_fixture -d ao_m1_fixture -At -c $check
    if($LASTEXITCODE -ne 0){throw 'source checksum'}
    $b=docker exec $name psql -U ao_fixture -d ao_m1_restore -At -c $check
    if($LASTEXITCODE -ne 0 -or !$a -or $a -ne $b){throw "restore divergence $table"}
  }
  $a=docker exec $name psql -U ao_fixture -d ao_m1_fixture -At -c "select last_value||':'||is_called from ao_fence_seq"
  $b=docker exec $name psql -U ao_fixture -d ao_m1_restore -At -c "select last_value||':'||is_called from ao_fence_seq"
  if($LASTEXITCODE -ne 0 -or !$a -or $a -ne $b){throw 'sequence divergence'}
  Write-Output ("AO_RESTORE_PASS "+$tables.Count+" tabelas e sequence; counts(goal:task:journal:result:evidence:migration)="+$restored)
  docker exec $name psql -U ao_fixture -d ao_m1_fixture -At -c 'select version()'
  Write-Output 'AO_FIXTURE_PASS'
}finally{
  Remove-Item Env:AO_TEST_DSN,Env:AO_TEST_USER,Env:AO_TEST_PASSWORD -ErrorAction SilentlyContinue
  if($cid){docker rm -f $name | Out-Null}
}
