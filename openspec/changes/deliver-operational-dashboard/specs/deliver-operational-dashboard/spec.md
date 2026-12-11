## ADDED Requirements

### Requirement: AO-37 Observabilidade, dashboard e runbooks
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Painel de goals, tasks, DAG, status, journal, recursos e consumo; comandos próprios goal create/status/pause/resume/cancel/budget/replan; Micrometer/OTel sem dados sensíveis.

#### Scenario: Qualificacao de AO-37
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Painel a partir de estado real, acesso escopado, teste de status/cancelamento sem LLM, métricas de baixa cardinalidade e runbook.
