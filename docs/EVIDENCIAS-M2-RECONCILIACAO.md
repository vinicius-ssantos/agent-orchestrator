# Evidências de reconciliação AO-M2 — 11/12/2026

Base main a41056ebed8fe9234a5f4aee85df13dd86c0c8fc. Revisão encontrou duas autoridades locais de conclusão, M1 e M2, sem vínculo obrigatório. V3 separa modos de fixture, registra expectativa anterior ao despacho e impede concluir pelo caminho legado. Testes DB reproduzem conclusão integrada, negativa de bypass, recuperação de reserva sem start após revogação, STARTED sem FINISH e retenção de recurso/orçamento, e recibo adulterado.

Execução em PostgreSQL 17.12 real descartável: 35 testes, 23 JDBC, 0 falhas/erros/skips; restore 15 tabelas e sequência, contagens 28:32:189:8:6:3. Migrações V1/V2 preservadas. Nenhum serviço compartilhado alterado. ADR 0008 descreve rollback conservador.

## Autoridades externas observadas (somente leitura)
- Gateway Primary v0.46.3, catálogo f494202ca4657124, paid operations false e max paid calls 0. A ferramenta workspace.task_run está permitida para a sessão consultada, não para uma identidade AO; workspace.describe declara confirmação de content trust. workspace.list retorna dev (READ_ONLY), mcp-dev-workspace e mcp-dev-workspace-m5 (TRUSTED); nenhum workspace AO. Não alterar trust/allowlist ou reaproveitar a credencial da sessão como identidade de workload.
- AES main 5bfcd488719c142cb51a7a66da30eae6681a9f16, experiments/goal-control/financial-grant.mjs: grant escopo fixo AES issue44/PR45/job AE44-model-policy-adversarial-fixtures, origem operator-attestation, paidApiAllowed false, providerVerified false. Não é autorização AO. Não consultar segredos, emitir grant ou modificar conta.
- A-Q06/07/08/09/10/21: reforço local, não qualificação externa. #11 e #13 abertas. #12 exige isolamento integrado e workspace real autorizado. M3 ainda não habilitada.
