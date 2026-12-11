# Design - AO-M15

## Dependencias
AO-M14. Painel mínimo pode iniciar após M1.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-37 #37
Painel de goals, tasks, DAG, status, journal, recursos e consumo; comandos próprios goal create/status/pause/resume/cancel/budget/replan; Micrometer/OTel sem dados sensíveis.
Aceite: Painel a partir de estado real, acesso escopado, teste de status/cancelamento sem LLM, métricas de baixa cardinalidade e runbook.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
