# Design - AO-M0

## Dependencias
.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-01 #1
Inventariar AES experiments/goal-control, WorkflowEngine, Workspace, Gateway, Git Authority e contratos. Comparar engine existente e JDBC com evidência; fixar JDK/Boot/BOM e licenças. Não importar runtime sem claim/fencing comprovados.
Aceite: Matriz de responsabilidade, teste de compatibilidade compilado, ADR e disposição por componente; snapshot/versões e gaps rastreados.

### AO-02 #2
Definir cinco planos, escopo de autoridade, isolamento, autenticação, orçamento, egress, autonomia e rollback. SDKs ficam atrás de ExecutorPort, não dentro do planner.
Aceite: Threat model e ADRs sem duplicar AES/Gateway/KE; testes de arquitetura e policy fixtures; nenhum gate humano adicional nem permissão presumida.

### AO-03 #3
Schemas versionados, objetivo global hierárquico, plano, task, attempt, evidence, journal; estados, IDs e finalização por evidência, não pela declaração do modelo.
Aceite: Fixtures de schema, transições e versões; cancelamento, pause/resume, rejeição de estados inválidos e idempotência; nenhum efeito externo.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
