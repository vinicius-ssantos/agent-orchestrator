## ADDED Requirements

### Requirement: AO-22 Planejador determinístico e replanejamento versionado
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Templates OpenSpec/ADRs, goal hierarchy, seleção de tarefa, detecção de ausência de progresso e replan por eventos relevantes; fast path para tarefa simples.

#### Scenario: Qualificacao de AO-22
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** DAG válido, tarefas acíclicas, histórico preservado, limite de replan, scheduler sem polling LLM.

#### Scenario: Replanejamento concorrente e replay
- **WHEN** dois eventos disputarem a mesma revisão e sequência do objetivo
- **THEN** o motor SHALL aplicar no máximo uma nova revisão com journal e outbox atômicos
- **AND** uma repetição idêntica recupera a revisão, sem duplicar tentativa, efeito ou consumo

#### Scenario: Contrato alterado após o consumo
- **WHEN** um evento invalidar a dependência de uma tarefa de outro repositório
- **THEN** o motor SHALL preservar a evidência histórica e exigir novas verificações antes de liberar os sucessores afetados
- **AND** o plano não altera tentativas ativas, grant, orçamento, SHA ou estado de reconciliação

#### Scenario: Ausência de progresso e limites
- **WHEN** o operador alegar estagnação sem duas reconciliações sem progresso, exceder três revisões adicionais ou não houver saldo para o trabalho pendente
- **THEN** o motor SHALL recusar a revisão sem alterar o DAG, a fila, o ledger ou o journal
- **AND** nenhuma consulta de status pode disparar trabalho ou inferência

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
