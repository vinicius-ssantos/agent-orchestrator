# Operação da onda 1 (serviço interno)

Um coordenador e um worker sobre o motor de laboratório. Só executa `fixture.hash` (hash determinístico). Não há modelo, SDK, shell, Git, escrita em repositório nem rota pública.

## Configuração

| Variável | Uso |
|---|---|
| `AO_DB_URL`, `AO_DB_USER`, `AO_DB_PASSWORD` | banco próprio do AO |
| `AO_GRANT_CREDENTIAL` | worker e `delegate`; 43 a 128 caracteres base64url; vem de Secret |
| `AO_WORKER_ID` | identidade do worker |
| `AO_PORT` | `/healthz` e `/metrics` (8080) |
| `AO_STEP_DELAY_MS` | só para ensaio de retomada: pausa entre a reserva e o start |

## Comandos do operador

```
java -jar agent-orchestrator.jar migrate
java -jar agent-orchestrator.jar delegate <budget> <unidades> <horas>
java -jar agent-orchestrator.jar submit <objetivo> <budget> <minutos> a b:a
java -jar agent-orchestrator.jar report <objetivo> <budget> <minutos> < validades.txt
java -jar agent-orchestrator.jar status|export|cancel <objetivo>
java -jar agent-orchestrator.jar revoke <grant>
```

Faça backup antes de `migrate`. O `delegate` imprime o identificador do grant, usado no `revoke`.

## Pausar, retomar e conferir consumo (AO-37)

```
java -jar agent-orchestrator.jar pause|resume <objetivo>
java -jar agent-orchestrator.jar budget <budget>
```

Nenhum desses comandos consulta modelo. `pause` só vale para objetivo já ativado pelo coordenador (antes disso responde "transicao negada") e impede novos despachos; o que já foi despachado continua até concluir ou perder o lease, então confirme com `status`. `resume` só vale para objetivo pausado e dentro do prazo, e não cria grant nem orçamento. Para abandonar o objetivo, use `cancel`. `budget` mostra o limite, as unidades reservadas e as gastas do orçamento inteiro; o consumo por tentativa está em `export`, no campo `ledger`. Unidade reservada sem conclusão pode ser um efeito incerto: não a trate como livre.

## Visão geral, teto de execução e recuperação

```
java -jar agent-orchestrator.jar overview
java -jar agent-orchestrator.jar route <budget>
java -jar agent-orchestrator.jar recover <salto-de-fence>
```

`overview` mostra contagens por estado e unidades do tenant, sem identificadores; `/metrics` expõe os mesmos números como `ao_goals`, `ao_tasks` e `ao_budget_units`. Cada réplica informa o total do tenant, então não some entre réplicas. `route` só sugere um executor. `AO_MAX_RUNNING` (0 a 256, 0 sem limite) limita as tentativas em execução no tenant; configure o mesmo valor em todos os workers.

Depois de restaurar um backup, com coordenador e workers parados, execute `recover` com um salto maior que tudo o que o banco anterior possa ter emitido. Ele expira os leases restaurados e avança o fence. A reconciliação segue pelo coordenador; efeito incerto continua retendo a unidade. Não restaura grants revogados depois do backup: revogue-os de novo antes de religar.

A migração V8 é aditiva, mas o binário anterior recusa um banco com ela. Para voltar, restaure o backup anterior à migração.

## Regras de proposta, revisão, análise, experiência e integração

```
java -jar agent-orchestrator.jar propose <objetivo> <budget> <minutos> < proposta.json
java -jar agent-orchestrator.jar review <objetivo> LOW|HIGH <revisor> <achados> <correções>
java -jar agent-orchestrator.jar analyze <budget> < pedido.json
java -jar agent-orchestrator.jar experience <objetivo>
java -jar agent-orchestrator.jar invalidate <dono/repo> <sha-atual> [revogado]
java -jar agent-orchestrator.jar integration < estado.json
```

Nenhum desses comandos chama modelo, KE ou GitHub. `propose` aceita só `{"tasks":[{"id":"a","dependencies":[]}]}` e cria um objetivo de `fixture.hash`, que ainda exige grant. `analyze` aceita `requestId`, `chain`, `repository`, `commitSha`, `capabilities`, `deadline` e `units`; admitir não reserva orçamento nem executa análise. `integration` aceita `expectedHead`, `actualHead`, `baseCurrent`, `requiredChecks`, `checks` (`name`, `sha`, `success`) e `reviewed`; responde os impedimentos e sempre inclui `AUTHORITY_DENIED`, porque o serviço não tem Git Authority. A migração V9 é aditiva, com o mesmo cuidado de rollback da V8.

## Identidade externa do worker (AO-11)

Defina no worker e no shell que executa `delegate*`: `AO_CAP_URL`, `AO_CAP_CA`, `AO_CAP_CERT`, `AO_CAP_TLS_KEY`, `AO_CAP_SIGNING_KEY`, `AO_CAP_ISSUER`, `AO_CAP_SUBJECT`, `AO_CAP_AUDIENCE` e `AO_CAP_TASK`. As quatro primeiras depois da URL são caminhos de arquivo; as chaves são PKCS#8 sem senha e devem ter leitura restrita ao usuário do serviço. Sem nenhuma delas o serviço fica no modo de laboratório; com só parte delas, não inicia.

No CAP, o worker precisa estar inscrito com o mesmo `subject`, e a tarefa precisa listar `identity.verify`. O grant do AO passa a ser emitido para esse `subject`; grants anteriores, emitidos para `operator`, deixam de valer no worker identificado. Falha ou recusa do CAP resulta em zero claim, e o motivo aparece no log. Cada passada do worker consulta o CAP, o que faz o log de auditoria dele crescer.

## Planejamento local da AO-22

Com a migração V7 aplicada, use `plan` para criar um objetivo de leitura a partir de SIMPLE, OPENSPEC, ADR ou OPENSPEC_ADR. Um último argumento opcional identifica o objetivo pai. Para exercitar o replanejamento, mantenha somente o coordenador ativo até registrar a revisão. O exemplo usa um orçamento de laboratório já delegado com pelo menos sete unidades disponíveis.

```sh
java -jar agent-orchestrator.jar plan estudo budget-lab 10 OPENSPEC_ADR
java -jar agent-orchestrator.jar status estudo
java -jar agent-orchestrator.jar replan estudo "$REVISAO" "$SEQUENCIA" "$EVENTO" CONTRACT_CHANGED openspec.spec
java -jar agent-orchestrator.jar export estudo
```

Espere o estado ACTIVE. Use `plan.revision` e `plan.journalSeq` da mesma leitura de status e um UUID novo por evento. Em caso de resposta perdida, repita os mesmos argumentos. Se outro evento avançou a fila, releia o estado e reavalie a necessidade. `NO_PROGRESS` exige a tarefa em `plan.stalled`. `EVIDENCE_REJECTED` exige resultado anterior concluído. O histórico fica em `plans` e a revisão de cada tentativa em `ledger.attempts[].planRevision`. O worker continua exigindo o grant original.

O [ADR 0011](adr/0011-planejamento-versionado.md) descreve o escopo, os limites, a migração e a reversão.

## Limites conhecidos

- A delegação é um grant local criado pelo operador. **Não** há identidade externa qualificada: AO-11 permanece aberta.
- O orçamento conta unidades de laboratório, sem valor monetário: AO-13 permanece aberta.
- AO-12 (workspace, sandbox, egress) não foi implementada.
- Grant com validade de até 7 dias. Sem grant válido ou sem saldo, o worker não reivindica tarefas. O mesmo vale para objetivo de um orçamento diferente do do grant: ele fica parado, sem gastar tentativas, até um worker com o orçamento certo ou até o prazo.
- Operação interrompida depois do start fica `UNKNOWN`, sem retry automático, e segura o workspace até análise. Não há comando para resolvê-la.
- Os recursos são serializados por um único workspace: uma tarefa em execução por vez.

## Retomada

Se o worker morre antes do start, o lease de 30 s expira, o coordenador reconcilia e outro worker tenta de novo (até 3 tentativas). Um worker antigo que acorda depois disso recebe `DENIED`.

## Relatório de validades

Uma linha `nome;AAAA-MM-DD` por credencial (nunca o valor dela); `#` comenta. O texto é montado no comando `report`, guardado em `ao_report` e selado pelo worker sob grant e orçamento. `export` mostra o relatório e `reportSealed`. Itens a menos de 14 dias saem como `ALERTA`, os vencidos como `VENCIDO`. Não há envio de aviso: o operador lê a saída. Exige `migrate` (V4), com backup antes; voltar à imagem anterior é suficiente para o rollback.

## Abrir PR (M9 onda 2, fatia 1)

```
AO_GRANT_CREDENTIAL=... java -jar agent-orchestrator.jar delegate-pr <budget> <unidades> <horas> <dono/repo>
java -jar agent-orchestrator.jar pr <objetivo> <budget> <minutos> <dono/repo> docs/arquivo.md "Título" < texto-novo.md
```

Um worker separado, com `AO_GITHUB_TOKEN` e a credencial desse grant, publica o arquivo numa branch `ao/...` e abre o PR. Ele nunca faz merge. `export` mostra `pullRequest`. Só aceita `.md` na raiz ou em `docs/`, com pedido de até 4096 bytes. Token: fine-grained, um repositório, Contents e Pull requests; a branch principal precisa de ruleset contra push direto. Tentativa incerta mantém uma unidade reservada; delegue com folga.

Regras `pr-regras-v1`, no envio e antes de chamar o GitHub: recusa segredo aparente no título ou texto (tokens GitHub, chaves `sk-`, AKIA, Slack, chave privada, JWT) e os arquivos `AGENTS.md`, `CLAUDE.md` e `SECURITY.md`. São regras locais em lugar do AES, que está em rascunho; a detecção por padrão não pega todo segredo.

### Knowledge Engine no worker de PR (AO-28, opcional)

Sem `AO_KE_URL`, o worker não consulta o KE. Para habilitar, configure no worker de PR a URL base do serviço com a API de tarefas ativa, `AO_KE_REPOSITORY` em minúsculas (dono/repo), `AO_KE_COMMIT` (40 caracteres hexadecimais) e `AO_KE_GENERATION` (64 hexadecimais). Injete `AO_KE_TOKEN` por Secret com grant de leitura para essa mesma revisão e geração. Use HTTPS ou o serviço interno autorizado. Configuração incompleta com URL impede a inicialização.

Antes de abrir um PR novo, o worker lê o SHA da branch de destino no GitHub, inclusive ao retomar uma branch de trabalho existente. Se o SHA diferir do índice, o corpo indica `STALE` e nenhuma consulta sai para o KE. Reindexe e atualize o grant e a configuração juntos. A comparação vale no instante da consulta. A branch pode avançar depois.

O worker envia título e referência da tarefa, sem o conteúdo do arquivo, a `POST /api/v1/tarefa/contexto` em modo lexical. O limite de resposta é 16 KiB em 3 segundos. O worker confere versão, tarefa, repositório, SHA e geração e inclui até dez referências de caminho e linhas no PR. Ainda cabe ao revisor conferir os trechos no Git. Recusa, indisponibilidade ou resposta inválida deixam o PR sem contexto. A autorização do PR é independente.

Para desligar, remova a configuração do KE e reinicie o worker. Validação local com PostgreSQL e GitHub simulado em `PrServiceTest`, além dos testes de contrato em `KeContextTest`. O piloto com grant real do worker, rede da VPS e medição com e sem KE continua pendente.

## Preflight de modelo local (AO-19)

`java -jar agent-orchestrator.jar local-check < pedido.json` recebe `model` (`digest`, `ramBytes`, `vramBytes`, `qualifiedLevel`), `host` (`installedDigest`, `freeRamBytes`, `freeVramBytes`) e `requiredLevel`, e responde as recusas; lista vazia significa que o modelo pode ser tentado. Os números são os informados: o comando não mede a máquina nem executa inferência. A operação determinística continua funcionando sem modelo.

## Catálogo de ferramentas (AO-31)

`tool-admit <nome> <sha256-do-esquema>` responde `true` na primeira admissão e `false` se o nome já existe. `tool-check <nome> <sha256>` responde `ADMITTED`, `UNKNOWN`, `CHANGED` ou `REVOKED`. `tool-revoke <nome>` é definitivo, inclusive para nome nunca admitido. O catálogo não concede grant, não executa ferramenta e ainda não é consultado por nenhum executor. A migração V10 é aditiva; um binário anterior recusa um banco já migrado (`migração futura`), então o rollback exige restaurar o backup.
