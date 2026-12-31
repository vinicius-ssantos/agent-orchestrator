# Design - AO-M7

## Dependencias
AO-M1, AO-M2.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-22 #22
Templates OpenSpec/ADRs, goal hierarchy, seleção de tarefa, detecção de ausência de progresso e replan por eventos relevantes; fast path para tarefa simples.
Aceite: DAG válido, tarefas acíclicas, histórico preservado, limite de replan, scheduler sem polling LLM.

O [ADR 0011](../../../docs/adr/0011-planejamento-versionado.md) define os templates, a hierarquia e o modelo transacional. O comando de revisão recebe apenas o identificador do evento, a observação esperada, a causa e o alvo. A validação do DAG e o lock do motor protegem o despacho. A V7 associa cada tentativa à revisão e preserva o histórico anterior.

### AO-23 #23
PlannerPort ChatModel/ChatClient e structured output; validar schema e semântica, scope, DAG, dependências e orçamento antes de admitir.
Aceite: Comparar template Java e LLM, JSON inválido, retries aninhados e stream incompleto; custo acumulado e nenhuma ação não validada.

### AO-24 #24
Avaliar DecisionModel e extensões de decisão para complexidade, risco, estratégia e revisão; regra externa continua autoridade.
Aceite: Calibração, falsos negativos críticos, custo/qualidade comparados; não adotar se sem ganho.

### AO-25 #25
Laboratório Agent/GraphAgent/ModelGraphAgent para subfluxos de planejamento/revisão; checkpoints e contexto isolado.
Aceite: Comparar Java, grafo, replay após crash, eventos concorrentes e efeitos externos; checkpoint não substitui fencing nem journal.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
