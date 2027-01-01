# Evidências AO-M2 — tick e isolamento Git (11/12/2026)

Base main `10639c48231a958537ad5247bc456b2bba01c72f` (PR #45). A mudança acrescenta um ciclo explícito e limitado de execução de hash com grants de fixture pré-provisionados. Não é daemon, scheduler paralelo, integração Gateway ou SDK. A expectativa do resultado é registrada antes do despacho; recuperação consulta ledger e qualifica apenas evidência persistida. Sem trabalho configurado, não adquire tentativa; credencial inválida, sem reserva ou efeito. READY elegível por prioridade/backoff e claim sob lock do goal. Uma colisão de CAS/DB termina o tick, sem retry de despacho implícito.

## Evidência real PostgreSQL

`./scripts/ao-m1-fixture.ps1`: 38 testes, 0 falhas/erros/skips, 26 JDBC (12 motor + 14 admissão). PostgreSQL 17.12. Teste DAG de duas tarefas dependentes, duas instâncias Java do coordenador sobre o mesmo banco, orçamento consumido 2/2, duas evidências. Negativa sem trabalho/sem grant, modo legado rejeitado. Restore 15 tabelas + sequência, contagens goal:task:journal:result:evidence:migration=32:37:213:8:8:3. Unidades sintéticas, não moeda ou chamada a modelo.

## Evidência Git isolado

`./scripts/ao-m2-git-isolation.ps1`: Git 2.53.0 no container local imagem `sha256:89a39214a50b96529a9071713e5fa5168430a1a09a1bac26cd3dc27786d5153f`. Host Git 2.45.1.windows.1. Repo sintético em temp, bundle limitado e entregue como dados, sem mounts do host. Checkout destacado SHA `ac325e0e7a4300d2b9722da2511877440422a235`, digest `fa36fa69f3a0d214c78a99e9b1fb9486e1bd1513821009791ddd9a00e038c1b4` conferido no objeto e arquivo. Hooks negados, symlink /etc negado, egress HTTPS proibido pelo protocolo e rede desativada, texto adversarial tratado literalmente. Rootfs readonly, usuário 65534, cap-drop ALL, no-new-privileges, 256 MiB RAM, 32 PIDs, 0.5 CPU, tmpfs 16 MiB, timeout 25 s. AO_GIT_ISOLATION_PASS e AO_GIT_CLEANUP_PASS. Não prova sandbox de código arbitrário, isolamento SDK ou checkout de repo autorizado real; não usa credenciais ou dados do usuário. A imagem está disponível apenas no laboratório local; não declarar que esse probe executou no CI hospedado.

AO-11/12/13 permanecem abertas. Gateway sem identidade AO qualificada, workspace AO não cadastrado na consulta e sem autorização paga. Nenhum novo gate humano obrigatório, chamada paga ou permissão ampliada. ADR 0009 registra limites e rollback. M2 não arquivada.

## AO-12 — Ensaio da imagem do executor em CI

O workflow SDK Claude (offline) usa a imagem construída no SHA do evento. O script `scripts/ci_claude_sandbox.sh` exige o repositório do projeto, HEAD igual a GITHUB_SHA e README.md regular com até 32 KiB. No evento de PR o checkout padrão é o merge de teste. Registrar também o head do PR e a base. O escopo é fixo e não aceita caminhos da solicitação.

`scripts/fixtures/authorized_checkout.py` copia apenas os objetos de commit, árvore raiz e blob autorizado para um Git privado temporário. Confere os IDs e tamanhos, cria um worktree destacado com índice restrito, materializa o README e compara cada byte com o blob. Uma lista mínima de variáveis de ambiente e uma pasta vazia de hooks impedem herdar credenciais e executar hooks da origem. O Git temporário não tem acesso a remotos, filtros do projeto ou histórico. O diretório deve ter sido removido antes da transferência por entrada padrão. O executor confere o SHA-256 obtido separadamente do objeto Git.

O teste exige usuário 10001, rootfs somente leitura, tmpfs sem execução em `/tmp/ao-work`, capacidades efetivas vazias, no-new-privileges, cgroup v2 com até uma CPU, 96 PIDs e 768 MiB e apenas loopback. Tenta escrever na pasta pai e por symlink e abrir conexão para uma rede reservada de documentação. As três operações devem falhar. Nenhum checkout, socket Docker ou segredo do host é montado.

Dentro do workspace, o ensaio instala marcadores descartáveis em CLAUDE.md, em uma skill e em um hook SessionStart. O servidor de API de teste pede Write ao SDK real em um destino gravável. O ensaio exige ausência das ferramentas locais e dos marcadores na requisição, resposta de limite de turnos, sentinelas ausentes e README intacto. A imagem recebe apenas um token fictício. O script remove somente o contêiner da execução e verifica sua ausência.

Rodar `python3 -I -O -B scripts/fixtures/test_authorized_checkout.py` e o job do SDK. Exigir AO_WORKTREE_PASS, AO_HOOK_SKILL_DENIAL_PASS, AO_TOOL_DENIAL_PASS e AO_SANDBOX_PASS com os mesmos SHA e digest quando presentes e conferir o sucesso do job. Os testes locais com imagem pré-existente conferem o código do runner e exercitam a API simulada. A qualificação em CI depende da imagem construída no evento. O escopo não inclui o pod da VPS, servidores MCP reais, checkout aberto ou execução de código arbitrário.

Para reverter, suspender a qualificação desse workspace e retirar o incremento em PR. Manter o despacho bloqueado sem prova de isolamento. Não reutilizar um diretório nem remover contêineres compartilhados.

## AO-12 — Qualificação em CI (31/12/2026)

Os cinco checks passaram no head `1aced7d` do PR #64 e, depois das três integrações (#61, #64 e #63), na `main` `2d2725850415661e66187477e56bc9077b203949`. No job `fixtures` (164194796450) dessa revisão da `main`: 7 testes do checkout restrito, AO_WORKTREE_PASS com `cleanup=ok`, AO_HOOK_SKILL_DENIAL_PASS, AO_TOOL_DENIAL_PASS e AO_SANDBOX_PASS, com README SHA-256 `37c1eb2eab4461bc25fc55a3ee91786568744f7ca77e852b92d037f0760bd5b2`. Os jobs Java 21 e 25 registraram 101 testes cada, 22 de admissão, sem falhas nem ignorados.

A prova usa API simulada e um único arquivo autorizado. Ela não cobre o pod da VPS, servidores MCP reais nem checkout aberto. O item principal de AO-12 permanece aberto.


## AO-12 — Estouro de recursos (31/12/2026)

O ensaio passou a tentar estourar os limites, em vez de só ler os valores: processos até `EAGAIN`, escrita além do tmpfs até `ENOSPC` e alocação de 1 GiB em processo filho, encerrado pelo OOM killer (com `--memory-swap` igual à memória). Marcador: `AO_RESOURCE_DENIAL_PASS`. Para CPU, quatro processos ocupados precisam aumentar o contador `nr_throttled` do cgroup.

Na máquina de desenvolvimento o Docker usa cgroup v1: as três provas passaram numa cópia temporária sem as leituras de cgroup v2. O ensaio completo vale somente com o resultado do CI no SHA avaliado. O item principal de AO-12 permanece aberto.

## AO-13 — Conferência do aceite (31/12/2026)

| Item do aceite | Teste |
|---|---|
| Corrida pelo último orçamento | `lastBudgetUnitRaceAcrossGoals` |
| Revogação | `deniesMissingExpiredRevokedAndForgedScope`, `revocationDuringExecutionDeniesEgressAndRetainsUnknownUsage`, `recoveryCancelsUnstartedEvenAfterGrantRevocation` |
| Cancelamento antes e durante a execução | `cancelBeforeStartRefundsOnlyUnspent`, `goalCancellationPreventsStart`, `cancelDuringExecutionRejectsLateResultAndRetainsUnknownUsage` (novo) |
| Excesso e prazo | `excessIsDeniedWithoutReservation`, `deadlinePassedAfterReserveBlocksStart` |
| Desconhecido não é zero | `interruptedAdapterDoesNotRetryOrClaimZeroUsage`, `startedUnknownRetainsWriterAndBudgetAcrossRestart` |
| Sem fallback pago implícito | `runner/claude/test_runner.py::test_refuses_other_billing_modes` e a recusa de chave de API pela imagem no CI |

São provas de laboratório, em unidades sintéticas. Nenhuma mede custo real em um provedor.

## AO-11 e AO-12 — Execução em CI na branch (31/12/2026)

No commit `44a03518d6d29bbccd83e11b7c15fce2a0b1a379`, com gatilho de push temporário para a branch (removido em seguida), os seis checks passaram. Job `fixtures` (164286306036): `AO_RESOURCE_DENIAL_PASS` e `AO_SANDBOX_PASS` com cgroup v2. Job `identidade-cap` (164286305908): as três fases e a limpeza `PASS`, com o CAP em `2e02c81`. Java: 114 testes.

Vale só para esse SHA. A integração exige CI e revisão no SHA do PR. Os itens principais de AO-11 e AO-12 permanecem abertos.
