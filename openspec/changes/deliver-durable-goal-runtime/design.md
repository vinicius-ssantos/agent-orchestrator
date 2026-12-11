# Design - AO-M1

## Dependencias
AO-M0.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-04 #4
DAG versionado e seleção determinística de tarefas elegíveis; validar ciclos, dependência ausente e limite de fan-out; invariantes de revisões.
Aceite: Rejeitar planos inválidos antes do scheduler; testes de concorrência e determinismo; comparar caminho crítico.

### AO-05 #5
PostgreSQL estado autoritativo, migrações versionadas, isolamento, outbox e rollback. Comparar reutilização WorkflowEngine versus JDBC.
Aceite: DB real, migrations up/restore, constraints, concorrência e isolamento; não usar Session API como estado operacional.

### AO-06 #6
Aquisição transacional exclusiva por task/recurso, lease com relógio DB e heartbeat; limitar workers e recursos.
Aceite: Dois workers reais disputando task; somente um claim; lease expirado não autoriza efeito externo ambíguo.

### AO-07 #7
Token monotônico de fencing por tentativa/recurso e CAS por versão; validação nas fronteiras que permitem efeitos.
Aceite: DB real; worker antigo rejeitado em update e efeito protegido; se destino não aceita fence, reconciliar sem novo writer.

### AO-08 #8
Persistir eventos e transições atomically, IDs de eventos, replay e ordenação; outbox/inbox e idempotência.
Aceite: Testes de replay, eventos fora de ordem, crash após commit, sem duplicar estado/uso; journal sanitizado.

### AO-09 #9
Distinguir execução desconhecida e falha; consultar efeito antes de repetir; retries limitados, backoff e dead letter.
Aceite: Crash após efeito externo antes do journal; reconciliação sem duplicar dispatch/PR, limites e cancelamento.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
