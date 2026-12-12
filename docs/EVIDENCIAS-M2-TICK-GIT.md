# Evidências AO-M2 — tick e isolamento Git (11/12/2026)

Base main `10639c48231a958537ad5247bc456b2bba01c72f` (PR #45). A mudança acrescenta um ciclo explícito e limitado de execução de hash com grants de fixture pré-provisionados. Não é daemon, scheduler paralelo, integração Gateway ou SDK. A expectativa do resultado é registrada antes do despacho; recuperação consulta ledger e qualifica apenas evidência persistida. Sem trabalho configurado, não adquire tentativa; credencial inválida, sem reserva ou efeito. READY elegível por prioridade/backoff e claim sob lock do goal. Uma colisão de CAS/DB termina o tick, sem retry de despacho implícito.

## Evidência real PostgreSQL

`./scripts/ao-m1-fixture.ps1`: 38 testes, 0 falhas/erros/skips, 26 JDBC (12 motor + 14 admissão). PostgreSQL 17.12. Teste DAG de duas tarefas dependentes, duas instâncias Java do coordenador sobre o mesmo banco, orçamento consumido 2/2, duas evidências. Negativa sem trabalho/sem grant, modo legado rejeitado. Restore 15 tabelas + sequência, contagens goal:task:journal:result:evidence:migration=32:37:213:8:8:3. Unidades sintéticas, não moeda ou chamada a modelo.

## Evidência Git isolado

`./scripts/ao-m2-git-isolation.ps1`: Git 2.53.0 no container local imagem `sha256:89a39214a50b96529a9071713e5fa5168430a1a09a1bac26cd3dc27786d5153f`. Host Git 2.45.1.windows.1. Repo sintético em temp, bundle limitado e entregue como dados, sem mounts do host. Checkout destacado SHA `ac325e0e7a4300d2b9722da2511877440422a235`, digest `fa36fa69f3a0d214c78a99e9b1fb9486e1bd1513821009791ddd9a00e038c1b4` conferido no objeto e arquivo. Hooks negados, symlink /etc negado, egress HTTPS proibido pelo protocolo e rede desativada, texto adversarial tratado literalmente. Rootfs readonly, usuário 65534, cap-drop ALL, no-new-privileges, 256 MiB RAM, 32 PIDs, 0.5 CPU, tmpfs 16 MiB, timeout 25 s. AO_GIT_ISOLATION_PASS e AO_GIT_CLEANUP_PASS. Não prova sandbox de código arbitrário, isolamento SDK ou checkout de repo autorizado real; não usa credenciais ou dados do usuário. A imagem está disponível apenas no laboratório local; não declarar que esse probe executou no CI hospedado.

AO-11/12/13 permanecem abertas. Gateway sem identidade AO qualificada, workspace AO não cadastrado na consulta e sem autorização paga. Nenhum novo gate humano obrigatório, chamada paga ou permissão ampliada. ADR 0009 registra limites e rollback. M2 não arquivada.
