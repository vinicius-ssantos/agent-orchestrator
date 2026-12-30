# Tasks - AO-M7

## Implementacao e qualificacao
- [x] AO-22 #22: DAG válido, tarefas acíclicas, histórico preservado, limite de replan, scheduler sem polling LLM. Implementação e ensaios locais em `DeterministicPlannerTest`, `JdbcPlanStoreTest` e `WaveServiceTest`. A integração depende da verificação do SHA no PR.
- [ ] AO-23 #23: Comparar template Java e LLM, JSON inválido, retries aninhados e stream incompleto; custo acumulado e nenhuma ação não validada.
- [ ] AO-24 #24: Calibração, falsos negativos críticos, custo/qualidade comparados; não adotar se sem ganho.
- [ ] AO-25 #25: Comparar Java, grafo, replay após crash, eventos concorrentes e efeitos externos; checkpoint não substitui fencing nem journal.
- [ ] Validar OpenSpec strict, testes e evidencias no SHA, revisao automatizada, rollback e integracao. Arquivar somente apos qualificacao; registrar NO-GO/ADIAR para experimentos opcionais.
