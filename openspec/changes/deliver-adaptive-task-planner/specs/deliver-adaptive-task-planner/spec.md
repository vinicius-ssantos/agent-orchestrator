## ADDED Requirements

### Requirement: AO-22 Planejador determinístico e replanejamento versionado
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Templates OpenSpec/ADRs, goal hierarchy, seleção de tarefa, detecção de ausência de progresso e replan por eventos relevantes; fast path para tarefa simples.

#### Scenario: Qualificacao de AO-22
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** DAG válido, tarefas acíclicas, histórico preservado, limite de replan, scheduler sem polling LLM.

### Requirement: AO-23 Spring AI ChatClient e saída estruturada
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. PlannerPort ChatModel/ChatClient e structured output; validar schema e semântica, scope, DAG, dependências e orçamento antes de admitir.

#### Scenario: Qualificacao de AO-23
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Comparar template Java e LLM, JSON inválido, retries aninhados e stream incompleto; custo acumulado e nenhuma ação não validada.

### Requirement: AO-24 DecisionModel e triagem econômica
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Avaliar DecisionModel e extensões de decisão para complexidade, risco, estratégia e revisão; regra externa continua autoridade.

#### Scenario: Qualificacao de AO-24
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Calibração, falsos negativos críticos, custo/qualidade comparados; não adotar se sem ganho.

### Requirement: AO-25 Spring AI Agent: grafos tipados e replay
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Laboratório Agent/GraphAgent/ModelGraphAgent para subfluxos de planejamento/revisão; checkpoints e contexto isolado.

#### Scenario: Qualificacao de AO-25
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Comparar Java, grafo, replay após crash, eventos concorrentes e efeitos externos; checkpoint não substitui fencing nem journal.
