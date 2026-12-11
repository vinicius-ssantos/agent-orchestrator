# Evidências AO-M1 — 11/12/2026
Ambiente descartável Windows/JDK21.0.9, PostgreSQL 17.12, imagem local postgres:17-alpine digest sha256:69bacad2d537e24ac7f3e54cf875c3f0c2e8a985a40db3f63d27ab777748cd67, Maven offline. Comando scripts/ao-m1-fixture.ps1. Sem alterações em serviços compartilhados. Qualificação funcional exclusivamente de laboratório.
| Issue | Evidência |
|---|---|
| #4 | DagTest: ordenação estável, caminho crítico 3 em DAG de 4 tarefas, ciclo, dependência ausente, fonte fora do escopo; integração promove após COMPLETED |
| #5 | Migration.apply duas vezes, DB real, scope/tenant, payload/replay, restart, pg_dump/pg_restore e checksum lógico 11 tabelas/seq |
| #6 | Duas conexões concorrentes; único claim para task e único recurso entre goals; lease com relógio do banco; heartbeat |
| #7 | CAS, fence monotônico, revalidação no destino local, lease vencido e forjado rejeitados; retenção de reserva até reconciliação |
| #8 | Journal/outbox transacionais, inbox ordenado, duplicata, evento fora de ordem e tentativa cross-tenant; falha sem evento parcial |
| #9 | Processo filho real grava recibo e termina com exit 72 antes de settlement; processo novo reconcilia, uma tentativa e um resultado/evidência; ausência revalidada, retries limitados/backoff, dead letters, cancelamento e deadline |
Resultados: 24 testes, 0 falhas, 0 erros, 0 skips; 12 testes JDBC/PostgreSQL. Restore: 15 goals, 19 tasks, 112 eventos, 8 resultados, 5 evidências, 1 migration. Todos os 11 conjuntos de linhas e sequência conferidos. Contagens incluem fixtures deliberadamente falhas/pendentes, não produtividade.
Não é evidência de isolamento de workspace, IAM real, autorização financeira, resultado de SDK ou exatamente uma PR remota. O efeito de laboratório ocorre em transação própria e destino que revalida fence; prova remota depende do adapter/autoridade da M2/M3/M11. Inbox registra recibos, não broker externo. Sem benchmark de escala ou superioridade /goal. CI obrigatório executa DB real e rejeita skips.
