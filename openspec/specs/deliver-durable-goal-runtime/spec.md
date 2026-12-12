# deliver-durable-goal-runtime Specification

## Purpose
Qualificar o motor duravel deterministico em PostgreSQL, DAG, claim, lease, fencing, journal e reconciliacao de efeito de laboratorio, sem habilitar SDK ou Git externo.

## Requirements

### Requirement: AO-04 DAG e validação de dependências
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. DAG versionado e seleção determinística de tarefas elegíveis; validar ciclos, dependência ausente e limite de fan-out; invariantes de revisões.

#### Scenario: Qualificacao de AO-04
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Rejeitar planos inválidos antes do scheduler; testes de concorrência e determinismo; comparar caminho crítico.

### Requirement: AO-05 Persistência, migrations e invariantes multi-tenant
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. PostgreSQL estado autoritativo, migrações versionadas, isolamento, outbox e rollback. Comparar reutilização WorkflowEngine versus JDBC.

#### Scenario: Qualificacao de AO-05
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** DB real, migrations up/restore, constraints, concorrência e isolamento; não usar Session API como estado operacional.

### Requirement: AO-06 Claim concorrente, lease e heartbeat
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Aquisição transacional exclusiva por task/recurso, lease com relógio DB e heartbeat; limitar workers e recursos.

#### Scenario: Qualificacao de AO-06
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Dois workers reais disputando task; somente um claim; lease expirado não autoriza efeito externo ambíguo.

### Requirement: AO-07 Fencing, CAS e worker obsoleto
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Token monotônico de fencing por tentativa/recurso e CAS por versão; validação nas fronteiras que permitem efeitos.

#### Scenario: Qualificacao de AO-07
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** DB real; worker antigo rejeitado em update e efeito protegido; se destino não aceita fence, reconciliar sem novo writer.

### Requirement: AO-08 Journal, outbox, inbox e deduplicação
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Persistir eventos e transições atomically, IDs de eventos, replay e ordenação; outbox/inbox e idempotência.

#### Scenario: Qualificacao de AO-08
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Testes de replay, eventos fora de ordem, crash após commit, sem duplicar estado/uso; journal sanitizado.

### Requirement: AO-09 Reconciliação de efeitos ambíguos e retries
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Distinguir execução desconhecida e falha; consultar efeito antes de repetir; retries limitados, backoff e dead letter.

#### Scenario: Qualificacao de AO-09
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Crash após efeito externo antes do journal; reconciliação sem duplicar dispatch/PR, limites e cancelamento.
