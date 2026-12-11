# define-orchestrator-contract Specification

## Purpose
Definir contratos versionados e transicoes puras de objetivos e tarefas, baseline Java/Spring AI e fronteiras de autoridade do AO, sem efeitos externos.

## Requirements

### Requirement: AO-01 Inventário e decisão reutilizar/criar
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Inventariar AES experiments/goal-control, WorkflowEngine, Workspace, Gateway, Git Authority e contratos. Comparar engine existente e JDBC com evidência; fixar JDK/Boot/BOM e licenças. Não importar runtime sem claim/fencing comprovados.

#### Scenario: Qualificacao de AO-01
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Matriz de responsabilidade, teste de compatibilidade compilado, ADR e disposição por componente; snapshot/versões e gaps rastreados.

### Requirement: AO-02 ADRs de fronteiras, threat model e governança
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Definir cinco planos, escopo de autoridade, isolamento, autenticação, orçamento, egress, autonomia e rollback. SDKs ficam atrás de ExecutorPort, não dentro do planner.

#### Scenario: Qualificacao de AO-02
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Threat model e ADRs sem duplicar AES/Gateway/KE; testes de arquitetura e policy fixtures; nenhum gate humano adicional nem permissão presumida.

### Requirement: AO-03 Contratos Goal/Task/Attempt/Evidence e estados
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Schemas versionados, objetivo global hierárquico, plano, task, attempt, evidence, journal; estados, IDs e finalização por evidência, não pela declaração do modelo.

#### Scenario: Qualificacao de AO-03
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Fixtures de schema, transições e versões; cancelamento, pause/resume, rejeição de estados inválidos e idempotência; nenhum efeito externo.
