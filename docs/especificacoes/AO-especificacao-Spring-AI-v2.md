# Agent Orchestrator — especificação de adoção e experimentação Spring AI

**Repositório-alvo:** `agent-orchestrator` • **Revisão:** 11/12/2026 • **Estado:** V2 ampliada — requisitos candidatos, não implementação ou homologação.

**Destinatário:** IA Business / equipe de engenharia. Documento complementar a `agent-orchestrator-proposta-corporativa-spring-ai.md`, especialmente capítulos 5–11, 13–16 e 17. Preserva AO-M0–M15, AO-01–38 e SAI-AO-01–12, SDK-AO-01–04, WF-AO-01, ECO-AO-01. A tabela e as especificações abaixo refinam essas entregas existentes, não constituem um backlog duplicado. Referência de integração: `KE-especificacao-Spring-AI-v2.md` e proposta corporativa do Engineering Knowledge Engine. Foram consultadas fontes públicas oficiais para atualizar a proposta; o ambiente da empresa não foi inspecionado.

## 0. Mandato para a IA Business

Avalie a arquitetura e o inventário autorizados da empresa. Identifique motores de workflow, filas, IAM, ferramentas, modelos, SDKs e serviços de conhecimento já disponíveis. Reutilize componentes maduros em vez de criar duplicações. Converta os requisitos abaixo em ADRs, changes OpenSpec, issues e experimentos com evidências por SHA. Priorize uma tarefa real em ambiente isolado com um executor homologado; depois adicione planejamento por Spring AI, economia, múltiplos agentes e coordenação multirrepositório. Decisões, edição, implementação e revisão são conduzíveis por IAs autorizadas sem gates humanos obrigatórios adicionais. Políticas corporativas, segregação obrigatória, autorizações de execução, orçamento, egress e publicação prevalecem. Ausência de grant não autoriza contornar o controle. Não declarar GO por mock, build ou resposta convincente do modelo.

## 1. Missão e divisão de responsabilidades

O AO transforma objetivos de engenharia em tarefas qualificáveis, mantém estado durável, escolhe executores autorizados, coordena dependências, revisões e correções, e solicita integração à autoridade competente. Spring AI proporciona inteligência para planejar, classificar, sugerir estratégias, interagir com ferramentas e conduzir subfluxos delimitados. O framework não é a autoridade de estado do trabalho, nem substitui IAM, ledger financeiro, isolamento de processo ou Git/CI.

| Camada | Responsabilidade |
|---|---|
| Spring AI (ChatClient/DecisionModel) | inferência, propostas tipadas, triagem, decisões candidatas |
| Spring AI Agent (opcional) | composição de subfluxos inteligentes com contratos tipados |
| AO domínio + engine durável | goal, task, plan, attempt, claim/lease/fencing, recovery, state transition |
| Política econômica e IAM | admissão, reserva, identidade, escopo, revogação, limites |
| Codex SDK/App Server, Claude Agent SDK | execução real de agentes em sandbox, sessão, eventos e resultado |
| Engineering Knowledge Engine (KE) | contexto verificável, impacto, evidências e memória de experiência |
| Gateway/Workspace/Git/CI | ferramentas autorizadas, efeitos controlados, qualificação e integração |

```mermaid
flowchart TD
  G[Objetivo / issue autorizada] --> P[Planner: templates + Spring AI]
  K[KE Context Compiler] --> P
  P --> V[Validadores DAG, escopo e política]
  V --> D[(Estado durável: Goal / Task / Attempt)]
  D --> S[Scheduler / claim / lease / fencing]
  S --> A[Admissão e reserva atômica]
  A --> E[ExecutorPort]
  E --> C[Codex SDK / App Server]
  E --> H[Claude Agent SDK]
  E --> L[Determinístico / modelo local]
  C --> R[Journal e Evidence Gate]
  H --> R
  L --> R
  R --> D
  R --> Q[Autoridade Git / CI]
  R -. experiência candidata .-> K
```

O supervisor é uma máquina de estados durável. Ele pode utilizar um modelo para propor ações, mas o modelo não pode escrever diretamente status finais, admitir gasto, criar identidade nem decidir que um gate foi aprovado. Não manter um LLM permanentemente ativo para verificar filas. Eventos e condições determinísticas acionam trabalho elegível.

## 2. Versões, maturidade e dependências (SAI-AO-01)

Spring AI 2.1.0 GA (20/11/2026) usa baseline Boot 4.2; 2.0.3 foi anunciado na mesma publicação. Spring AI Agent é projeto incubado separado, com 0.8.0 como referência candidata. `ModelGraphAgent` foi detalhado em 09/12/2026. A documentação pública distingue 2.1.0 estável e 2.1.1-SNAPSHOT; confirmar releases efetivos e compatibilidade antes de programar. Não depender de cronograma de Spring AI 3.0. [R1–R4]

| Família | Decisão inicial |
|---|---|
| Spring AI BOM 2.1.0 | candidato se baseline Boot/JDK homologada |
| Linha estável corporativa anterior | alternativa; mapear diferenças e fallback próprio |
| Spring AI Agent | módulo de experimentos isolado |
| Decision Extensions, Session Extensions, Agent Utils, A2A, ACP | projetos comunitários; adoção por benefício e manutenção comprovados |
| Codex/Claude SDKs | adaptadores externos independentes de versão do BOM |
| WorkflowEngine/Temporal/engine corporativo/Postgres | infraestrutura separada do Spring AI; avaliar antes de criar outro motor |

JDK 21 ou 25 conforme plataforma e dependências realmente suportadas; não obrigar atualização de toda a empresa. Fixar versão e licença de modelos, SDK, runtime Node/Python, protocolos e libs. SBOM, análise de CVEs, teste de boot, `mvn dependency:tree` e `mvn verify` em ambiente isolado; revisar defaults de auto-configuração e impedir ativação de provider ou download não autorizado. Sem fallback pago implícito.

Fragmento de POM ilustrativo (não compilado; escolher somente módulos necessários):

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>org.springframework.ai</groupId>
      <artifactId>spring-ai-bom</artifactId>
      <version>2.1.0</version>
      <type>pom</type><scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
<dependencies>
  <!-- Modelo local apenas se homologado. Alternativa: starter corporativo. -->
  <dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-ollama</artifactId>
  </dependency>
</dependencies>
```

ChatClient, Session API, tool search, testing e MCP têm módulos/integrações específicos; validar coordenadas e versões resolvidas antes de adicionar. `org.springframework.experimental.ai:spring-ai-agent:0.8.0` é candidato de laboratório a verificar no release do projeto, com versão independente. O AO não precisa de pgvector, RAG próprio nem embeddings como fundamento; chamar KE por porta. Spring Boot, Security, JDBC, Modulith, Micrometer e Testcontainers são infraestrutura complementar, não features de Spring AI.

## 3. Matriz de adoção por recurso

**USAR:** escolha inicial preferida sob validação; **COMPARAR:** ablação e decisão antes de adotar; **LAB:** opcional isolado. P0 = fundamento da entrega, não obrigação de adotar todos os componentes antes do piloto.

| ID | Recurso | Uso no AO | Disposição / prioridade |
|---|---|---|---|
| SAI-AO-01 | BOM e starters | compatibilidade e provedores | USAR P0 |
| SAI-AO-02 | ChatClient, ChatModel, structured output | planos, diagnóstico e proposta de replanejamento | USAR P1 |
| SAI-AO-03 | DecisionModel | triagem e estimativa de necessidade de escalonamento/revisão | COMPARAR P2 |
| SAI-AO-04 | Advisors, ToolCallingAdvisor, UsageAccumulator | controle de loop, custo, contexto, observabilidade | USAR seletivamente P0/P1 |
| SAI-AO-05 | Session API, compaction, recall | continuidade semântica do planner | COMPARAR P1 |
| SAI-AO-06 | ToolCallback, @Tool, ToolContext, MCP | ferramentas autorizadas para planejamento/execução | USAR P0 |
| SAI-AO-07 | Tool Search (regex, Lucene, vector, decision) | descoberta de capacidades elegíveis | COMPARAR P2 |
| SAI-AO-08 | Agent<I,O>, GraphAgent, checkpoints | subfluxos inteligentes e composição | LAB P2 |
| SAI-AO-09 | ModelGraphAgent | fluxo tipado de planejamento/revisão | LAB P2 |
| SAI-AO-10 | A2A / ACP Harness Client | interoperabilidade e adapters | LAB P2 |
| SAI-AO-11 | Ollama / modelos locais, ONNX | tarefas de baixo risco e triagem | COMPARAR P1 |
| SAI-AO-12 | Evaluators / Decision Extensions | revisão e avaliação auxiliar | COMPARAR P1 |
| SDK-AO-01 | Codex SDK | executor programático | COMPARAR; primeiro SDK P0 |
| SDK-AO-02 | Codex App Server | alternativa de integração profunda | LAB P1 |
| SDK-AO-03 | Claude Agent SDK | executor programático alternativo | COMPARAR; primeiro SDK P0 se escolhido |
| SDK-AO-04 | evolução dos SDKs | regressão de permissões/sessões/eventos | USAR P0 |
| WF-AO-01 | workflow durável | claims, leases, recovery | USAR P0; comparar engines |
| ECO-AO-01 | Economic Model Router e ledger | routing por qualidade/custo/admissão | USAR P0; modelo seletivo P1 |

Os IDs de SDK, workflow e economia estão na tabela porque são integrações essenciais do produto, não porque sejam implementados integralmente pelo Spring AI. Spring AI Agent não é sinônimo de Codex SDK/Claude Agent SDK. Não incluir um agente permanente para cada especialização.

## 4. Especificações de implementação por capability

### 4.1 WF-AO-01 — infraestrutura de execução durável (pré-requisito)

Entidades `Goal`, `PlanRevision`, `Task`, `Attempt`, `Lease`, `BudgetReservation`, `Evidence`, `EffectIntent`, `EffectResult`, `Event`, `IntegrationDecision`. Estados candidatos: goal CREATED/PLANNED/RUNNING/BLOCKED/COMPLETED/FAILED/CANCELLED; task PENDING/READY/CLAIMED/RUNNING/VERIFYING/SUCCEEDED/BLOCKED/FAILED/CANCELLED; attempts identificadas e imutáveis no histórico. Planejamento validado é revisão de DAG; tarefas com dependências válidas tornam-se elegíveis. `SUCCEEDED` exige evidence gate no SHA, não resposta do agente. Transição CAS/versionada; claim exclusivo e atômico, lease com heartbeat, fencing monotônico e revalidação no handler de efeito. Worker obsoleto não pode concluir tarefa nem publicar alteração. Outbox/inbox e dedup; reconcile efeito ambíguo antes de repetir. Não prometer exactly-once para chamadas externas.

Comparar motor corporativo existente, Postgres com fila controlada e engine durável como Temporal; se reutilizar, provar claim concorrente, fencing, idempotência, reexecução, cancelamento e restore. Spring AI Agent checkpoint é útil para subfluxos mas não qualifica estas invariantes por si. Executar 2+ workers reais em banco isolado, crash antes/depois do efeito, lease expirada, restart e duplicidade de evento. Motor mantém execução com modelos indisponíveis e pode reagendar trabalho determinístico. Sem servidor pago ou instalação em ambiente compartilhado não autorizada.

### 4.2 SAI-AO-02 — planejamento adaptativo com ChatClient e saída tipada

Entrada `GoalRequest`: objetivo, referências de tickets, repositórios/revisões permitidos pelo servidor, política, critérios, prazo, orçamento, capabilities. Planner determinístico tenta templates, por exemplo atualização Maven, bug fix, migração ou tarefa OpenSpec. Quando insuficiente e admitido, `ChatClient` propõe `PlanCandidate` estruturado. `ChatModel` permite controle de nível inferior e leitura de usage. Usar native structured output só quando modelo/provider suportar. [R5]

```java
// Fragmento candidato (imports de java.util omitidos); tipos de domínio próprios.
record TaskCandidate(String id, String purpose, List<String> dependsOn,
                     List<String> sourceRefs, String acceptance) {}
record PlanCandidate(List<TaskCandidate> tasks, List<String> unknowns) {}
var draft = admittedChatClient.prompt()
    .system("Proponha um DAG limitado; não conceda permissões, orçamento ou aprovação.")
    .user(sanitizedGoalAndContext)
    .call().entity(PlanCandidate.class);
// validate(draft, trustedScope, limits) antes de persistir PlanRevision.
```

Validador rejeita IDs repetidos, ciclos, dependências inexistentes, escopo não autorizado, caminho inválido, ações fora de capacidades, aceites não testáveis, fan-out acima do limite e orçamento/deadline inválidos. Resolução de sourceRefs feita pelo servidor/KE. Não confiar em comandos ou claims de segurança gerados. Replanejar somente revisão futura; tarefas executadas e evidências permanecem preservadas; conflito com trabalho em curso exige cancelamento/reconciliação, não reescrever histórico. Limitar correção de plano e contabilizar cada chamada.

**Experimento:** A template determinístico; B ChatClient tipado; C planner com KE Context Compiler. Mesmas tarefas, requisitos e políticas; medir DAG válido, cobertura de requisitos, tarefas desnecessárias, qualidade downstream, p95 e custo. Fixtures de injeção, DAG cíclico, operação de merge não autorizada, modelo timeout e schema inválido. Se template resolve, não chamar modelo. `INSUFFICIENT_EVIDENCE`/`BLOCKED` são estados válidos quando faltam dados. Não inventar plano para obter sucesso.

### 4.3 SAI-AO-03/ECO-AO-01 — DecisionModel e roteamento econômico

`DecisionModel` 2.1 permite consultas delimitadas de decisão, com confiança conforme provider; não assumir classificador multiclasses genérico ou calibração universal. [R6] Casos: tarefa é resolvível deterministicamente? É necessária revisão independente? Contexto está suficiente? O erro é recuperável? É justificável escalar para capacidade superior? A decisão do modelo é uma sugestão; política determinística impõe constraints e pode negar.

Catálogo de executores: id, provider, modelo/versão, capabilities comprovadas por tipo de tarefa, licença, região, escopos, custos e limites conhecidos, estado de saúde, cotas, latência e qualidade histórica. Filtrar antes de pontuar: somente executores autorizados, qualificados, recursos disponíveis, custo conhecido ou modalidade expressamente permitida com teto, capacidade e isolamento adequados. Escolher o mais simples suficiente por custo esperado por sucesso, não marca ou tamanho fixo. Um modelo econômico pode custar mais se repetir muitas vezes. Avaliar `d1-omni:600m` via provider Ollama compatível, alternativa corporativa e regras; não baixar modelo sem autorização.

| Nível candidato | Executor | Uso |
|---|---|---|
| L0 | scripts/OpenRewrite/Git autorizados | trabalho previsível sem LLM |
| L1 | modelo local/DecisionModel | triagem e extração delimitada |
| L2 | inferência direta Spring AI admitida | plano tipado, síntese, classificação |
| L3 | SDK agente econômico qualificado | implementação delimitada |
| L4 | SDK agente avançado | complexidade comprovada |
| L5 | revisão independente seletiva | criticidade ou divergência justificada |

Não é sequência obrigatória; pular níveis se requisitos, risco e evidência justificarem. Sem escalation infinita. Ledger: reservar atomicamente antes de chamada/dispatch, incluir tokens, tempo de tool loop, limites de API/assinatura, custo em moeda e recursos locais quando mensuráveis. Uso desconhecido não é zero; reconciliar com fonte autorizada, bloquear despacho quando política exige medição e ela falta. Separar disponibilidade de limite de assinatura, billing API e grants de workload. Não reutilizar login/cookies fora do contrato oficial. Roteamento nunca cria ou amplia autorização financeira.

**Aceite:** concorrência de reservas, zero overspend nas fixtures, grant ausente/expirado/revogado, custo desconhecido, timeout, retry, duplicidade, indisponibilidade, cancelamento, reconciliação. Matriz de tarefas por modelo, taxa de conclusão validada e custo total por sucesso, latência e falsos negativos de triagem; abstenção quando confiança baixa. Comparar regras fixas, heurística calibrada e DecisionModel. Nunca usar `DecisionModel` como autorização, scanner definitivo de segurança ou gate de merge.

### 4.4 SAI-AO-04 — Advisors, tool loop, orçamento e uso cumulativo

Usar `Advisor` para contexto KE sanitizado, observabilidade e limites por operação; `ToolCallingAdvisor` e `UsageAccumulator`/`UsageCalculator` conforme versão estável. [R7, R8] Advisors recursivos fazem múltiplas chamadas e downstream roda a cada rodada; contabilizar todas. Reserva e ledger são serviços duráveis fora da cadeia, não counters em memória. Impor teto por objetivo/tarefa/tentativa, tool calls, rounds, bytes de entrada/saída, tempo e fan-out. Revalidar autorização por tool call e efeito. Se saldo não permite continuação, cancelar ou devolver estado explícito. Não liberar reserva duas vezes; registrar uso confirmado e pendente. Call/stream precisam de política consistente; stream parcial não é resultado qualificado.

Não enviar notificação, criar PR ou persistir evidência final dentro de advisor recursivo sem intent idempotente e reconciliação. Não repetir request remoto cujo efeito/custo é incerto sem investigar. Tool errors sanitizados e sem conteúdo sensível. Circuit breaker, retry limitado e backoff para falha transitória, sem fallback implícito para outro modelo. Testes de ordem de advisors e reentrada (incluindo duas camadas recursivas), cancelamento e uso cumulativo, erro antes/depois de reserva, streaming interrompido e tracing.

Observabilidade Micrometer: latência de planejamento, queue wait, tempo de execução e revisão, tokens por operação/provider, custo observado/desconhecido, reservas e conflitos, retries, cancelamentos, lease expirada, taxa de replanejamento, conclusão qualificada. Não logar prompts, respostas, credenciais ou código corporativo por padrão; tags de baixa cardinalidade, correlation id em journal autorizado. Separar métrica de modelo e de job SDK (SDK pode não expor tokens completos). [R9]

### 4.5 SAI-AO-05 — Session API, continuidade e handoff entre modelos

Quatro estados diferentes:
1. **Sessão Spring AI**: mensagens/eventos de planejamento e diálogo; `SessionService`, `SessionRepository`, SessionMemoryAdvisor/SessionTurnAdvisor, compaction e recall, conforme 2.1. ChatMemory legado tem migração separada. [R10]
2. **Sessão SDK**: thread/session id do fornecedor, vinculada ao workspace e capabilities; resume suportado depende do adapter.
3. **Estado durável AO**: fonte de verdade de goal, task, attempt, commit, diff, testes, efeitos e uso; independente dos modelos.
4. **Experiência KE**: conhecimento qualificado e reutilizável, não transcript bruto.

Session API não controla claim/lease, não é autorização, não é ledger e não permite retomar automaticamente uma sessão interna de outro fornecedor. Handoff Codex→Claude ou local→remoto usa artefatos verificáveis: objetivo, plano, tarefa, patch/commit, testes, estado, pendências, context bundle KE, limites e decisão anterior. Revalidar grant, revisão, sandbox e política antes de retomar. Não transferir raciocínio privado ou credencial de sessão. Pode reconstruir contexto sem Session API; adotar sessão quando houver benefício medido. Retenção, exclusão, isolação tenant/session e revogação de conteúdo antes do recall; resumo derivado não comprova resultado. Testar perda de estado, revogação, histórico truncado, handoff em processo reiniciado, replay de evento e fonte desatualizada. Community Session Extensions e Agent Utils são candidatos opcionais, não scheduler.

### 4.6 SAI-AO-06/07 — ferramentas, Tool Calling, Tool Search e MCP

Expor ferramentas tipadas e pequenas como `get_goal_status`, `get_task_evidence`, `prepare_task_context`, `request_analysis`, `get_eligible_tasks`; comandos de efeito (dispatch, create branch/PR, replanejar, cancelar, merge request) passam pelo serviço de domínio autorizado com intent, dedup, expected SHA e fencing. Não expor shell genérico, HTTP arbitrário, gestão de credenciais ou manipulação direta de ledger/estados finais a planner. `@Tool`, `ToolCallback`, `ToolContext` e anotações MCP podem integrar o Spring AI; ToolContext não autentica sozinho, identity/scopes vindos da autoridade externa. [R11]

MCP é integração de ferramentas, não substituto do SDK/engine. Escolher transporte homologado; Spring AI 2.1 suporta MCP moderno 2026-07-28 e outros protocolos. Anúncio GA descreve configuração por propriedades de cliente moderno com Streamable HTTP/JDK HttpClient; não presumir outros transportes modernos/dual-era presentes em GA. [R1] REST é alternativa para domínio de execução; gateways existentes não devem ser duplicados. Verificar OAuth/IAM por operação, não confiar em capabilities declaradas pelo modelo.

Tool Search pode economizar tokens com catálogo grande; comparar regex, Lucene, vector e DecisionToolIndex. [R12] Antes de indexar, filtrar ferramentas pela autorização; no dispatch, revalidar novamente. Catálogo pequeno e estável não precisa de round extra. Testar ferramenta não autorizada, nome/descrição adversarial, índice obsoleto, sessão trocada, catálogo revogado, timeout e retorno malicioso. Medir recall/precisão de descoberta, chamadas extras, tokens, p95 e custo por tarefa bem-sucedida. Nenhum teste com efeito real fora de sandbox.

### 4.7 SAI-AO-08/09 — Spring AI Agent, GraphAgent e ModelGraphAgent

A incubação permite avaliar composição tipada, `Agent<I,O>`, nós de Java/modelo, agentes como ferramentas, grafos, seleção, checkpoints e paralelismo. [R2–R4] Propor laboratório para **subfluxo** de planejamento/validação e revisão, não migrar imediatamente o motor de execução.

```mermaid
flowchart TD
  A[TaskRequest autorizado] --> B[Template / KE context]
  B --> C{Suficiente?}
  C -->|Sim| V[Validador determinístico]
  C -->|Não| D[Planner admitido Spring AI]
  D --> V
  V -->|Válido| P[Plano candidato persistido pelo AO]
  V -->|Inválido| E{Limites permitem corrigir?}
  E -->|Sim| D
  E -->|Não| X[Estado explícito]
  P --> S[Scheduler durável independente]
```

Experimento A Java determinístico, B Java + ChatClient/DecisionModel, C Spring AI Agent; mesma política, tarefas e orçamento. Qualificar `GraphAgent` e `ModelGraphAgent` separadamente. Testar grafo tipado, contexto herdado/delegado/forked conforme versão, isolamento de ramos, fusão explícita, seleção por quorum e cancelamento. Checkpoint não garante commit de efeito exatamente uma vez; nó interrompido pode repetir, ramos cancelados podem ter efeitos anteriores. Não assumir propagação de identidade ou merge automático de conversas. A autoridade de estado do AO permanece única. Usar idempotência e journal de efeitos; subfluxos read-only como primeira experiência. Limitar profundidade, fan-out, retries, tokens e deadline global. Nunca fazer auto-merge a partir de nó do grafo. O exemplo oficial de human approval é recurso opcional, não exigência de adoção; gates corporativos obrigatórios permanecem.

**GO:** grafo demonstrou redução de complexidade/erros ou melhora de qualidade sem degradar recuperação, isolamento e consumo; API isolada atrás de porta estável, upgrade/rollback documentado. **NO-GO/ADIAR:** Java simples atende ou incubação acrescenta instabilidade. Não introduzir framework de agentes por marketing.

### 4.8 SDK-AO-01–04 / SAI-AO-10 — SDKs e interoperabilidade

Spring AI não substitui o runtime de Codex/Claude. Definir `ExecutorPort` independente de provedor; adapter externo TypeScript/Python/CLI somente quando necessário. O AO mantém job/tentativa e limites; o SDK mantém sua sessão e lifecycle. Comparar SDK Codex (threads), App Server (protocolo, sessões, eventos) como alternativas, Claude Agent SDK (harness, ferramentas/sessão/permissions). [R13–R16] Não afirmar que todos os modos de autenticação são permitidos; validar identidade de workload, política do provedor, plano e cobrança. MCP serve ferramenta, ACP para conversar com harness compatível, A2A para interoperabilidade entre agentes; não são protocolos equivalentes.

```java
// Contratos de domínio candidatos, não APIs do Spring AI ou dos SDKs.
interface ExecutorPort {
    CapabilitySnapshot capabilities();
    ExecutionRef start(AdmittedExecution request);
    ExecutionSnapshot inspect(ExecutionRef ref);
    CancellationResult cancel(ExecutionRef ref);
}
```

O protocolo adapter inclui correlationId, attemptId, idempotencyKey, fencingToken, prazo, orçamento/reserva, workspace autorizado, capacidades, tool allowlist, egress e escopo. A identidade e admissão são referenciadas e verificadas no servidor; nunca aceitar grant autodeclarado. Resultado normalizado: status, eventos com sequência, patch/commit e arquivos alterados, execução de testes, erros sanitizados, sessionRef, usage observado/desconhecido e efeito ambíguo. `inspect` e reconciliação antes de redispatch; `cancel` tem resultado confirmado ou pendente, não presume processo morto. Adapter não pode publicar diretamente sem autoridade; controlar ambiente, configuração de usuário/projeto, plugins, skills, MCP, subprocessos e rede. Restringir arquivos, recursos e credenciais herdadas por sandbox efetiva, não apenas prompt. Não usar bypass de permissions/unsafe flags para obter autonomia.

**ACP Harness Client:** biblioteca comunitária candidata para uniformizar agentes ACP; comparar contrato com adapters diretos, capabilities, tool/permission policy, sessões, cancelamento, eventos e uso. [R17] Não assumir paridade de Codex e Claude via ACP, nem que A2A resolve sandbox. Primeiro executor real homologado é suficiente para MVP; segundo SDK é opcional. App Server preferir transporte local autenticado/autorizado; não expor interface experimental sem política. Pin de versões, licença e regressão de defaults; atualizar por canário e rollback. A cada upgrade repetir testes de ausência de credencial, sandbox, ferramentas proibidas, interrupção e consumo.

**Aceite:** tarefa real em repositório sandbox autorizado, agente modifica código e executa testes, output normalizado, diff e SHA verificados independentemente; E2E de timeout, cancelamento, revogação, falha de processo, ausência de telemetria, sessão perdida, replay e efeito fora de escopo negado. Mock prova contrato, não capacidade do SDK. Não chamar provedores pagos sem reserva autorizada.

### 4.9 SAI-AO-11 — modelos locais e executores determinísticos

Separar `DeterministicExecutor` (scripts aprovados, Git, testes, OpenRewrite) de `ModelExecutor` (Spring AI ChatModel/DecisionModel local) e `AgentExecutor` (SDK com harness). ChatClient pode realizar inferência tipada ou loop de ferramentas delimitado, mas não é automaticamente agente de coding com sandbox. Modelos locais via Ollama/endpoint homologado; ONNX/Jinfer candidatos de laboratório, capacidade por modelo. Não instalar modelo ou executar shell do conteúdo recuperado. Qualificar tarefas simples, classificação e planejamento; não presumir que modelo pequeno implementa software complexo. Benchmark por tipo de tarefa: acerto, tokens/tempo, RAM/VRAM/CPU, throughput, consumo energético/infra quando medível, qualidade do patch e teste. Definir limites e preflight corporativos. Evitar concorrência com serviços compartilhados; cancelar apenas processos próprios. Se recursos insuficientes, retornar BLOCKED ou usar alternativa admitida. Local não é gratuito nem dispensa política de dados.

### 4.10 SAI-AO-12 — revisão, guardrails e Evidence Gate

Spring AI `RelevancyEvaluator`, `FactCheckingEvaluator`, `DecisionModel` e comunidade Decision Extensions podem auxiliar avaliação semântica, triagem de risco e revisão seletiva. [R6, R18] O gate de engenharia é próprio: verificar head SHA exato, diff/escopo, compilação, testes, lint, análise de segurança, contrato, critérios da tarefa e evidências CI. Resultado de LLM é achado candidato com severidade, referência e hipótese; verificar antes de classificar como confirmado. Revisão independente pode usar segundo agente/modelo ou mecanismo técnico apropriado; segregação corporativa quando obrigatória. Não fabricar review ou parecer de outro agente. Não permitir que implementação aprove sua própria evidência sem verificação independente exigida.

Experimento de revisão: A verificações determinísticas; B heurística/modelo seletivo; C agentes independentes; comparar achados verdadeiros/ falsos, bugs sem detecção, custo, tempo e qualidade downstream. Prompt injection em comentários/diff, resultado adversarial, tentativa de ignorar teste, SHA obsoleto e duplicação de revisão. Nenhum avaliador probabilístico pode substituir gate técnico, autorizar merge ou declarar ausência de vulnerabilidade. Correção limitada por attempts, prazo e orçamento; se evidência insuficiente, status BLOCKED ou NO-GO. Git Authority/CI/IAM corporativos decidem publicação, nunca Spring AI. OpenSpec archive/issue close somente quando a entrega realmente qualificada.

### 4.11 Integração com Engineering Knowledge Engine (AO-M9)

AO consome `prepare_task_context` por REST/MCP homologado. O KE devolve bundle versionado com referências Git/SHA/generation/path/linhas/hash, lacunas, status e orçamento de contexto. Planner recebe apenas evidência autorizada; não reimplementar vetor/grafo/memória no AO. Se KE indisponível, usar fonte primária independentemente autorizada com status de degradação, jamais contornar DENIED. Contexto desatualizado invalida planos quando material. `AgentAnalysisPort` do KE pede investigação somente leitura; AO admite job, restringe efeitos, devolve claims candidatos e fontes; KE qualifica a promoção. Idempotência, correlationId, depth, child limits e budget compartilhado previnem loop KE↔AO. Pós-tarefa: evento de experiência com abordagem, commit, testes, revisão, resultado, limitações e referências; KE valida e decide se armazena. Não transferir cadeia de pensamento privada.

Piloto do AO funciona com contexto de arquivo/repo autorizado sem KE; piloto KE funciona sem AO. Só qualificar integração conjunta quando ambos contratos existirem e consumidor real for testado. APIs e eventos versionados, erro e timeout, revogação e escopo; compatibilidade de contrato em CI. Nenhum dado corporativo sai do ambiente homologado por conveniência.

## 5. Roadmap Spring AI e SDKs — preservando AO-M0–M15

| Milestone original | Capacidades a implementar/testar | Saída qualificável |
|---|---|---|
| AO-M0 | SAI-AO-01, contratos, políticas, pre-registro | BOM, ADR e inventário |
| AO-M1 | WF-AO-01, observabilidade básica | claim/lease/fence, estado e restore real |
| AO-M2 | ExecutorPort, SAI-AO-06 mínimo, reserva | executor determinístico/double e negações; sem execução externa não admitida |
| AO-M3 | SDK-AO-01 ou 03, SDK-AO-04 | primeiro SDK E2E sandbox, diff/testes reais |
| AO-M4 | SDK-AO-02/03, SAI-AO-10 | segundo adapter/alternativa somente se vantagem |
| AO-M5 | SAI-AO-11 | determinístico/local qualificado por tarefa |
| AO-M6 | ECO-AO-01, SAI-AO-04, SAI-AO-03 candidato | ledger, reserva, telemetria, routing |
| AO-M7 | SAI-AO-02/03, SAI-AO-08/09 lab | planner tipado e DAG válido |
| AO-M8 | SAI-AO-12, SAI-AO-04/05 | review e correção limitada |
| AO-M9 | porta KE, SAI-AO-06/05 | contexto real, investigação read-only |
| AO-M10 | SAI-AO-06/07 | tools reais autorizadas, egress e efeitos reconciliados |
| AO-M11 | Evidence Gate e Git/CI | ciclo PR real no sandbox autorizado |
| AO-M12 | WF-AO-01, SAI-AO-05, SDK-AO-04 | crash/recovery/handoff e revogação |
| AO-M13 | filas/fairness/fencing por recurso | isolamento multirrepositório e DAG cross-repo |
| AO-M14 | ECO-AO-01, SAI-AO-12 e qualificação | benchmark e decisão release |
| AO-M15 | métricas, dashboard e operação | painel sustentado pelo estado real, não LLM |

Ordem crítica: M0→M1→M2→M3→M6/M7/M10→M8→M11→M12→M14. M5 pode seguir M2 em paralelo; M4, Spring AI Agent e A2A/ACP são opcionais. M7 pode começar após M1/M2 sem SDK real; integrar execução somente após M3. M9 após contrato KE qualificado; M13 requisito quando escala multirrepositório fizer parte da release. M15 painel mínimo após M1; consolidado após M14. Dependências exatas e condições ficam no manifesto original e devem ser validadas como DAG.

## 6. Casos de uso e qualificação conjunta com KE

| Caso | Spring AI | AO/SDK | Evidência obrigatória |
|---|---|---|---|
| Jira: implementar idempotência Kafka | ChatClient plano tipado + KE contexto; DecisionModel para revisão | SDK qualificado implementa/testa | diff, regressão, CI, fonte e SHA |
| Falha de CI | triagem, classificação de erro e replanejamento | retry/repair bounded e idempotente | log sanitizado, causa e rerun real |
| Migração Java em vários repos | planner + análise de risco | DAG e executor determinístico primeiro; SDK para incompatibilidades | versões, compatibilidade, testes por serviço |
| Review de PR | avaliadores/DecisionModel seletivos e KE ADRs | revisor independente quando necessário | achados referenciados, gates e SHA exato |
| Cota esgotada ou crash | reconstrução de contexto; Session API opcional | journal durável e handoff entre adapters admitidos | ausência de efeito duplicado; retomada verificável |
| Análise KE de impacto | Spring AI ajuda a delimitar investigação | read-only job no SDK | claims candidatos com evidência, não alterações Git |

Escolher primeiro um caso real com escopo reduzido. Não apresentar fluxo hipotético como funcionalidade disponível. Em qualquer caso, modelo indisponível não pode impedir controle de estado, recuperação, cancelamento ou execução determinística autorizada.

## 7. Benchmark e critérios de promoção

Pré-registrar tarefas, tipos de risco, orçamento, modelo/adapter, versões, ferramentas, baseline, métricas, holdout e critérios de sucesso. Comparações: A assistente isolado (mesmo modelo/orçamento quando possível); B AO determinístico com um SDK; C AO + planner Spring AI; D AO + KE e routing; E revisão seletiva/grafos como ablações. Cada comparação avalia uma mudança isolada e não confunde melhoria de modelo com melhoria de arquitetura. Tarefas pareadas, ordem contrabalanceada, oráculos/hidden tests e revisores independentes; medir variabilidade e relatar amostra. Sem selecionar parâmetros após observar holdout. Corpus/experiências de avaliação isolados.

Métricas: taxa de tarefas validadas, tempo ativo humano e total, custo por tarefa validada (todas as tentativas, retries e revisões), consumo conhecido/desconhecido, tokens, queue wait, p50/p95 de execução, completion/recovery, conflitos, duplicações, segurança, SLA e custo operacional. Custo por sucesso indefinido com zero sucesso. Custo de assinatura não equivale a custo por token API; registrar modalidade e restrições. Economia só vale com qualidade não inferior e limites de risco. Metas numéricas de produtividade são hipóteses a pre-registrar por ambiente, não promessas.

| Gate | Critério obrigatório |
|---|---|
| Contratos | schema e semântica, DAG válido, ausência de efeitos não admitidos |
| Concorrência | claim exclusivo e fencing verificados, nenhum estado/efeito duplicado nas fixtures obrigatórias |
| Autorização | deny-by-default, revogação, segregação, isolamento, nenhum vazamento nas fixtures |
| Economia | reservas atômicas, uso cumulativo, unknown não tratado como zero |
| SDK real | job sandbox, diff/commit, testes e cancelamento/recovery reais |
| Evidência | SHA e policy hash exatos, CI e revisão automatizada real |
| Operação | restore, retry, falhas, rollback, sem dependência de LLM para estado |
| Benefício | vantagem incremental sobre alternativa simples, risco e custo aceitáveis |

Manifesto: `schemaVersion, revisionSha, policySha256, planRevision, goalId, taskId, attemptId, adapterVersion, modelVersion, workspaceRef, sourceRevision, reservationRef, usageStatus, usageTotals, environment, command, startedAt, completedAt, metrics, evidenceRefs, status, decision, rollback`. Estados PASS/FAIL/BLOCKED/NOT_TESTED por requisito, decisão GO/NO-GO/ADIAR por candidato. Verificação independente das referências, sem secrets no manifesto. Revisão automatizada no SHA efetivo e CI; nenhum mock substitui E2E SDK. Falha técnica bloqueia apenas escopo afetado e permite trabalho independente autorizado. Adoção de novo fornecedor ou gasto não segue automaticamente de decisão técnica.

## 8. Entregáveis de especificação

- ADRs: fronteiras, workflow durável, plano tipado, modelo/DecisionModel, ledger e admissão, SDK/ACP, Session API/handoff, KE e Evidence Gate.
- `core-domain/`: contratos/estados/ports sem acoplamento Spring AI; `application/`: planner, scheduler, policy, evidence; `adapters/`: Spring AI, KE, Git, CI, MCP, SDK; `workers/`: processos isolados; `experiments/`: Agent, GraphAgent, ModelGraphAgent, ACP e extensões; `qualification/`: testes e benchmarks.
- Mapear SAI-AO/SDK-AO/WF-AO/ECO-AO aos IDs AO-01–38; preservar changes e dependências do documento-base. Cada issue registra hipótese, baseline, precondições, alternativas, testes, rollback e decisão. Não abrir issue para reimplementar recursos que a empresa já possui sem justificativa.
- Implementar primeiro workflow e um SDK, depois o planner Spring AI e integração KE conforme roadmap. Decidir por ablação se novos recursos entram no núcleo. Atualizar documentação com versões realmente compiladas, limitações e resultado. Autorizar somente trabalho dentro das políticas; IA pode alterar decisões com evidência e revisão automatizada.

## 9. Referências técnicas

Fontes públicas oficiais consultadas nesta revisão ou indicadas nos documentos-base. Confirmar páginas da versão estável, não copiar exemplos snapshot sem validar.

- R1: [Spring AI 2.1.0 GA e 2.0.3](https://spring.io/blog/2026/11/20/spring-ai-2-1-0-GA-available-now/) e [upgrade notes](https://docs.spring.io/spring-ai/reference/upgrade-notes.html).
- R2: [Spring AI Agent, 03/12/2026](https://spring.io/blog/2026/12/03/spring-ai-agent-announcement/).
- R3: [ModelGraphAgent, 09/12/2026](https://spring.io/blog/2026/12/09/spring-ai-modelgraphagent/).
- R4: [Spring AI Agent, código e exemplos](https://github.com/spring-projects-experimental/spring-ai-agent).
- R5: [Structured Output](https://docs.spring.io/spring-ai/reference/api/structured-output.html), [Spring AI API](https://docs.spring.io/spring-ai/reference/api/).
- R6: [Decision Models](https://docs.spring.io/spring-ai/reference/api/decision.html).
- R7: [Advisors](https://docs.spring.io/spring-ai/reference/api/advisors.html).
- R8: [Recursive Advisors](https://docs.spring.io/spring-ai/reference/api/advisors-recursive.html).
- R9: [Observability](https://docs.spring.io/spring-ai/reference/observability/).
- R10: [Session API](https://docs.spring.io/spring-ai/reference/api/session.html), [ChatClient session integration](https://docs.spring.io/spring-ai/reference/api/session/chat-client.html), [Recall](https://docs.spring.io/spring-ai/reference/api/session/recall.html).
- R11: [Tool Calling](https://docs.spring.io/spring-ai/reference/api/tools.html).
- R12: [Tool Search](https://docs.spring.io/spring-ai/reference/api/tools/tool-search-tool.html).
- R13: [Codex SDK](https://developers.openai.com/codex/sdk).
- R14: [Codex App Server](https://developers.openai.com/codex/app-server).
- R15: [Claude Agent SDK](https://code.claude.com/docs/en/agent-sdk/overview).
- R16: [Claude Agent SDK permissions](https://code.claude.com/docs/en/agent-sdk/permissions).
- R17: [Spring AI ACP Harness Client](https://github.com/spring-ai-community/spring-ai-acp-harness-client).
- R18: [Decision Extensions](https://spring-ai-community.github.io/spring-ai-decision-extensions/latest/), [Spring AI testing](https://docs.spring.io/spring-ai/reference/api/testing.html).
- Outros candidatos: [Agent Utils](https://github.com/spring-ai-community/spring-ai-agent-utils), [Session Extensions](https://spring-ai-community.github.io/spring-ai-session-extensions/latest/), [Temporal Workflow Execution](https://docs.temporal.io/workflow-execution), [PostgreSQL locking clauses](https://www.postgresql.org/docs/current/sql-select.html).

**Limites e decisões:** nenhuma infraestrutura corporativa inspecionada, nenhum SDK/modelo instalado ou chamado, nenhum exemplo compilado ou benchmark executado. Java/Spring AI, engine durável, adapters e ordem de adoção são candidatos revisáveis. A versão estável e as APIs experimentais devem ser verificadas na implementação. Não há dependência de repositório privado pessoal, credenciais ou código proprietário. A autonomia aqui proposta não autoriza contornar controles corporativos.

---

## 10. Revisão V2 — arquitetura de referência e critérios de adoção Spring AI

**Complemento de 11/12/2026.** Os capítulos 0–9 são preservados. Esta revisão detalha a arquitetura e o plano experimental para a IA Business; não cria um segundo backlog. Os IDs AO-E e A-Q são experimentos e critérios rastreáveis às especificações SAI-AO, SDK-AO, WF-AO e ECO-AO já existentes. Fontes E1–E13 referem-se à pesquisa desta revisão. As decisões e números abaixo são propostas, não evidências de execução. Nenhum exemplo foi compilado e nenhum SDK/modelo foi executado.

### 10.1 Uma arquitetura em cinco planos, não um conjunto de agentes soltos

| Plano | Responsabilidade | Tecnologia candidata | Invariante |
|---|---|---|---|
| Control plane | Objetivos, DAG, estados, decisões, scheduler | Java/Spring Boot; workflow durável homologado | Banco/engine é fonte de verdade, não LLM |
| Intelligence plane | Planejamento, classificação, escolha de estratégias e avaliação | Spring AI ChatClient, ChatModel, DecisionModel; Agent lab | Resultado do modelo é proposta, não autoridade |
| Execution plane | Workers, Codex/Claude, scripts, modelos locais | SDKs oficiais e adapters externos | Sandbox, identidade, prazo e capacidades efetivas |
| Knowledge plane | Recuperação, referências e aprendizado verificado | Engineering Knowledge Engine | Não duplicar RAG, vetor ou memória de engenharia |
| Authority plane | IAM, orçamento, políticas, Git/CI/publicação | Infraestrutura corporativa existente | Nenhuma autorização implícita pelo prompt |

```mermaid
flowchart TD
  U[Objetivo autorizado] --> C[Control plane - Goal/DAG/Scheduler]
  C --> P[PlannerPort]
  P --> S[Spring AI - planos e decisões candidatos]
  P --> K[KE - evidências autorizadas]
  S --> V[Validador Java]
  V --> C
  C --> A[Admissão e reserva]
  A --> W[Worker isolado]
  W --> X[Codex SDK / App Server]
  W --> Y[Claude Agent SDK]
  W --> Z[Scripts / modelo local]
  X --> J[Journal de eventos e efeitos]
  Y --> J
  Z --> J
  J --> Q[Evidence Gate - Git e CI]
  Q --> C
  Q --> E[Experiência qualificada para KE]
  C --> H[Status e auditoria]
```

**Separação crítica:** um `GraphAgent` pode descrever um subfluxo inteligente; não deve assumir a posse dos jobs corporativos já gerenciados pelo motor durável. A plataforma de workflow existente pode substituir o scheduler interno se provar as invariantes desta especificação. Não manter dois schedulers sobre os mesmos jobs nem duplicar ledger. Spring AI Agent não é obrigatório para usar Codex/Claude SDK. Uma chamada de `ChatModel` não é o mesmo que executar uma tarefa com um harness de coding.

### 10.2 Matriz de adoção por etapa

| Estágio | Usar | Comparar/experimentar | Evitar inicialmente |
|---|---|---|---|
| AO-M0–M2 | contratos Java, estados, workflow durável, IAM, execução determinística | Spring Modulith, engine homologado | depender de LLM para fila e estado |
| AO-M3–M4 | ExecutorPort, primeiro SDK homologado, event journal | SDK direto vs App Server; ACP | exigir dois fornecedores |
| AO-M5–M7 | ChatClient/ChatModel, structured output, uso observado, roteador por regras | DecisionModel, Ollama, advisors especializados | política financeira por LLM |
| AO-M8–M11 | revisão tipada, KE, ferramentas e MCP conforme ambiente | Tool Search, evaluator, Session API | executar efeito externo por resposta textual |
| AO-M12–M15 | recovery, reconciliação, operação e benchmark | GraphAgent, ModelGraphAgent, A2A, extensões | scheduler paralelo experimental, dashboard que inventa progresso |

Prioridades P0 das especificações originais são obrigatórias para a entrega correspondente, não para o dia zero. Implementar o menor ciclo completo antes de dezenas de especializações. Spring AI 2.1.0 GA é baseline candidata e Spring AI Agent incubado é laboratório [E1/E7/E8]. Adotar versão corporativa suportada, verificar matriz de capabilities por provider e diferenças entre documentação de release e snapshot. Não chamar provedores para validar um POM.

## 11. Contratos de domínio e execução durável (WF-AO-01 / SDK-AO-01–04)

### 11.1 Máquina de estados e invariantes

```mermaid
stateDiagram-v2
  [*] --> PLANNED
  PLANNED --> READY: dependências satisfeitas
  READY --> ADMITTED: política e reserva válidas
  ADMITTED --> RUNNING: claim e fence válidos
  RUNNING --> VERIFYING: resultado candidato
  RUNNING --> RECONCILING: efeito ou sessão incertos
  RECONCILING --> VERIFYING: efeito comprovado
  RECONCILING --> READY: efeito ausente + nova admissão
  VERIFYING --> QUALIFIED: gates técnicos satisfeitos
  VERIFYING --> READY: reparo delimitado
  QUALIFIED --> COMPLETED: integração confirmada ou sem efeito externo requerido
  RUNNING --> BLOCKED: recurso/escopo insuficiente
  READY --> BLOCKED: admissão negada
  BLOCKED --> READY: precondição resolvida
  RUNNING --> CANCELLING: pedido de cancelamento
  CANCELLING --> CANCELLED: reconciliado
  RECONCILING --> BLOCKED: situação ambígua
```

Estados ilustrativos; alinhar nomes ao modelo original. `COMPLETED` não significa necessariamente merge: depende do tipo de tarefa e critérios. Um job de análise pode terminar com evidência read-only; um job de implementação não é integrado só porque gerou um diff. `FAILED`, `EXPIRED`, `NO_GO` e outros terminais definidos pelo domínio precisam de transições explícitas; não reviver terminal por mensagem do modelo. Separar estado de goal, task, attempt, efeito, reserva e integração. `CANCELLING` não é `CANCELLED`: verificar morte do processo ou confirmação remota e efeitos anteriores. Uma task `BLOCKED` não bloqueia automaticamente tarefas independentes.

**Invariantes:** versão monotônica do plano, dependências acíclicas, task elegível somente com predecessoras qualificadas, um dono de lease por recurso mutável, fence crescente, nenhuma operação de worker vencido aceita, dispatch somente com identidade e reserva válidas, nenhuma edição fora do workspace, evidência atrelada ao SHA, efeito externo só concluído com recibo verificável, uso desconhecido nunca zero. A autoridade que executa o efeito precisa aplicar fencing/idempotência ou uma alternativa que impeça escritor obsoleto; apenas guardar fence no AO não protege o Git/CI externo. Sem mecanismo efetivo, reconciliar e bloquear novo escritor.

### 11.2 Claim, lease, heartbeat e recuperação

Preferir motor de workflow corporativo já qualificado. Se não existir, uma implementação JDBC/PostgreSQL mínima pode usar transação curta e `FOR UPDATE SKIP LOCKED` para aquisição concorrente, mantendo lease e fencing. Exemplo de SQL conceitual (não é schema final; a elegibilidade completa, autorização e reserva precisam ser verificadas e atomizadas conforme a fronteira):

```sql
WITH candidate AS (
    SELECT task_id FROM ao_task
    WHERE state = 'ADMITTED' AND available_at <= clock_timestamp()
    ORDER BY priority DESC, available_at, task_id
    FOR UPDATE SKIP LOCKED
    LIMIT 1
)
UPDATE ao_task t
SET state = 'RUNNING', worker_id = :worker,
    fence = fence + 1,
    lease_until = clock_timestamp() + :lease_interval,
    version = version + 1
FROM candidate c
WHERE t.task_id = c.task_id
RETURNING t.task_id, t.fence, t.lease_until, t.version;
```

Lease não é exclusão permanente; heartbeat com CAS/fence e prazo, usando relógio do servidor para elegibilidade. Expiração de `RUNNING` move para RECONCILING, não direto para outro dispatch. Claim não fica aberto durante chamada SDK. Implementar lock/reserva por workspace/branch/recurso compartilhado quando dois jobs diferentes podem conflitar; lock por task não resolve isso. Dedup do outbox/inbox por `eventId`, delivery pelo menos uma vez, idempotência no efeito, reconciliação de efeitos ambíguos e limite de tentativas. Transação atômica para estado e outbox, sem chamar modelo durante lock de DB. Verificar documentação SQL da versão [E11].

**Falha clássica:** worker A inicia criação de PR e cai após a resposta do Git, antes de gravar sucesso. Worker B consulta o estado externo usando operação/idempotency key e head/base autorizados. Se a PR já existe e corresponde ao efeito esperado, registrar settlement e continuar; se não puder provar, bloquear e reconciliar. Nunca abrir segunda PR só porque o primeiro timeout ocorreu. Se a API externa não aceita idempotência, usar referência estável, precondição de versão e verificação posterior, documentando limites. Não afirmar exactly-once end-to-end.

### 11.3 Contrato de objetivo, plano e execução

```json
{
  "schemaVersion": 1,
  "goalId": "goal-example",
  "objective": "Implementar idempotência no consumidor Kafka",
  "requestedRepositories": ["example/payment-service"],
  "requestedRevision": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
  "requestedCapabilities": ["READ", "EDIT_WORKSPACE", "RUN_TESTS"],
  "acceptanceCriteria": ["teste de duplicidade", "regressão aprovada"],
  "policyRef": "corporate-policy-version",
  "budgetRef": "external-budget-reference",
  "deadline": "2027-01-15T18:00:00Z"
}
```

O exemplo possui referências e escopo solicitado; não representa um grant válido nem um objetivo existente. `GoalRequest` pode conter intenção, nunca credencial, papel ou permissão efetiva fornecidos pelo modelo. O servidor resolve identidade e policy. `TaskPlan` inclui `planRevision`, `tasks[id, objective, prerequisites, scopeRefs, expectedArtifacts, acceptanceChecks, requiredCapabilities, risk, estimate]`. Validação: ids únicos, DAG sem ciclos, todos os deps existem, escopo contido no goal admitido, ferramentas conhecidas, máximo de tasks/arestas, orçamento cumulativo, sem alterações automáticas de política ou branch protegida. Novo plano não altera tentativas em execução sem cancelar/reconciliar e preservar histórico. O planner pode propor, nunca escrever na fila diretamente.

`ExecutionRequest` tem `goalId/taskId/attemptId/operationId`, `expectedFence`, `workspaceRef`, `expectedBaseSha`, `adapterCapabilityRef`, `policyRef`, `reservationRef`, `deadline`, limites e referências de contexto. `ExecutionResult` traz status, `providerExecutionRef`, `sessionRef` opaco, `eventCursor`, `artifactRefs`, `usageStatus`, custos observados, efeitos confirmados/incertos e erro sanitizado. Registrar provider/model/adapter version; não permitir que metadata do SDK determine sucesso. `inspect` antes de novo `start`; operação de cancelamento idempotente. Nenhum resultado com token de acesso ou raciocínio privado.

### 11.4 Eventos do adapter e normalização

| Evento | Informação normalizada | Consequência |
|---|---|---|
| START_ACK | provider execution id / attempt | vínculo durável, não sucesso |
| SESSION_ASSIGNED | referência opaca / workspace | resume dentro da identidade |
| PROGRESS | seq, tipo, status, artefatos | atualiza journal, não aprovação |
| TOOL_INTENT | capacidade, operação, escopo | gateway valida; negar por padrão |
| USAGE | unidade, cumulativo/delta, fonte | ledger deduplica, custo desconhecido explícito |
| ARTIFACT | digest, tipo, URI permitida | verificar independente |
| FINISH | status candidato / cursor final | iniciar VERIFYING |
| ERROR / CANCEL_ACK | classe sanitizada / confirmação | reconciliar efeito e uso |

Dedup por `(adapter, executionRef, eventId)` quando fornecido; se não houver ID estável, usar contrato de seq/cursor qualificado e não assumir replay perfeito. Distinguir uso acumulado de delta para não somar duas vezes. Limitar bytes/evento, backlog, stream e cardinalidade; aplicar backpressure. Não armazenar stdout completo se inclui código/segredos. A ausência de evento FINISH não prova que processo morreu; usar `inspect`, timeout e reconciliação.

## 12. Inteligência Spring AI aplicada ao AO

### 12.1 PlannerPort: saída estruturada e DAG validado (SAI-AO-02)

`ChatClient` ajuda a propor tarefa, classificação de risco, pré-requisitos e critérios. Usar `ChatModel` quando precisar de metadados ou controle de interação. Structured output da linha 2.1 oferece retorno de entidade e acesso a resposta/model metadata via API descrita em E2; suporte depende do provider. Não usar tool loop para planejar sem necessidade. Configurar planner sem ferramentas de efeito e sem auto-registro acidental de callbacks. A documentação de ChatClient descreve configuração para desativar tool calling automático; verificar propriedade exata na versão resolvida [E4].

```java
// Exemplo parcial. Tipos de domínio e validator são implementações próprias.
record TaskCandidate(String id, String objective, List<String> prerequisites,
                     List<String> requiredCapabilities, List<String> checks) {}
record PlanCandidate(List<TaskCandidate> tasks, List<String> gaps) {}

var proposed = admittedPlanningClient.prompt()
    .system("Proponha um DAG limitado. Não execute tarefas nem conceda acesso.")
    .user(sanitizedGoalAndKeBundle)
    .call().entity(PlanCandidate.class);

// Validar grafo, riscos, orçamento, capability registry e autorização.
// Persistir revisão candidata sob CAS; scheduler admite cada tarefa depois.
```

Usar template determinístico para migração de versão, revisão simples e reprodução de teste. Comparar template, ChatClient econômico e modelo avançado somente se necessário. Caso plano inválido: rejeição explícita, feedback sanitizado e retry autorizado. A validação automática de schema pode gerar novas chamadas; não somar loops ilimitados de conversão, provider, advisor e aplicação [E2/E3]. Se framework não expõe hook por nova tentativa, desabilitar retries automáticos e controlar tentativa única na aplicação. Validar plano com testes de DAG, ciclo indireto, branch concorrente, escopo desconhecido, task sem oráculo e tarefa que tenta ampliar privilégio. O planejamento não altera fila ou orçamento por efeito colateral.

### 12.2 Economic Model Router: custo, capacidade e decisão (SAI-AO-03/ECO-AO-01)

Separar admissão obrigatória de recomendação probabilística. Filtro inicial: fornecedor autorizado, capabilities necessárias, versão qualificada, política de dados/egress, disponibilidade, recursos, reserva válida e deadline. Se nenhum candidato passar, BLOCKED sem fallback pago. Em seguida classificar e ordenar candidatos por histórico de sucesso no tipo de tarefa, tempo, custo total estimado e risco; DecisionModel pode responder perguntas delimitadas de adequação, não definir a lista de modelos admitidos. Modelo pequeno/local primeiro apenas quando o benchmark demonstrar qualidade para aquela classe de tarefa. Não tratar custo desconhecido como barato.

Exemplo de regra de prioridade: para tarefas repetíveis, executor determinístico qualificado; para classificação/plano curto, DecisionModel ou ChatModel menor aprovado; para código com ferramentas, SDK/harness admitido; para complexidade maior, executor mais capaz e revisão independente proporcional ao risco. Reavaliação após falha deve considerar orçamento remanescente, causa e novo ganho esperado. Não escalar apenas por baixa confiança autoatribuída. Registrar `routeDecisionId`, candidatos elegíveis, motivos de rejeição em versão sanitizada, política, evidência de qualidade, reserva e outcome. Uma decisão de rota nunca aumenta a autorização.

**Laboratório DecisionModel:** comparar perguntas binárias ("task exige edição?", "precisa revisão especializada?", "há risco de incompatibilidade?") contra regras e ChatClient, com rótulos independentes. Calibrar em DEV, medir falso negativo crítico, abstenção, custo e latência; não assumir que DecisionModel é multiclassificador genérico [E5]. Usar como sinal auxiliar, nunca como gate de segurança isolado. Avaliar modelo local pequeno, endpoint aprovado e regra determinística. Não pressupor que um modelo com score maior é melhor para todas as linguagens/frameworks.

### 12.3 Ledger: contabilização cumulativa com advisors (SAI-AO-04)

`UsageAccumulator` e os recursive advisors da referência Spring AI são úteis para somar uso em loops [E3]. O ledger AO precisa ser separado e durável; cobre Spring AI, SDK, scripts, provisionamento e revisões. Cada chamada/tentativa tem unidade, observação, fonte e status; preservar unidades por provider e modalidade de cobrança. Nunca converter quota de assinatura em token/preço API por fórmula inventada. Custo monetário em decimal/unidade mínima e moeda; tarifário versionado e fonte autorizada. Reservas por objetivo e tarefa, todas as tentativas incluídas. `confirmedSpend + outstandingReservations <= authorizedLimit` é invariante de admissão, com ajustes de consumo desconhecido de acordo com política conservadora. Em execução concorrente, reserva atômica no ledger externo; não basta consultar saldo antes da chamada.

```text
ADMIT → RESERVE → DISPATCH → OBSERVE → SETTLE
                     ↘ UNKNOWN → RECONCILE / BLOCK
```

A reserva inclui estimativa conservadora e limites reais do adapter quando disponíveis. Contabilizar o que ocorreu mesmo em erro/cancelamento. Se usage chegar atrasado, atualizar ledger uma vez por evento. Se não houver granularidade ou cap por chamada confiável, bloquear/escalar apenas dentro de autorização explícita que trate a incerteza. Não anunciar hard cap financeiro se fornecedor puder exceder reserva; reportar limite efetivo, overrun e ação de interrupção. Despacho com reserva expirada ou fence vencido é negado; cancelar pode não desfazer custo anterior.

**Advisors:** observar cadeia e round, propagar correlation id e escopo confiável fora do prompt, validar egress, coletar usage, limitar reentrada. Distinguir observabilidade de enforcement: metric/advisor que observa depois da chamada não impede gasto. Controle antes de cada round e ferramenta no ponto efetivo de execução, com orçamento global. Se `.validateSchema()` fizer retry, debitar nova tentativa. Testar streaming interrompido, retry de rede, saída inválida, duas requisições concorrentes, replay e usage parcial. Comparar contagem acumulada Spring AI com dados do provider e ledger de tentativa; registrar discrepância, não somar o mesmo consumo em dois níveis.

### 12.4 Tool Calling, Tool Search, MCP e integrações (SAI-AO-06/07)

Planner read-only: `get_goal_status`, `get_task_evidence`, `prepare_task_context`, `find_authorized_capabilities`. Worker tools: `read_workspace`, `apply_patch`, `run_approved_tests`, conforme grants próprios. Operações de publicar PR, merge, deploy ou editar política ficam atrás de serviço proprietário com precondições e evidência; não expor ferramenta genérica que aceite comando arbitrário do modelo. `ToolContext` é mecanismo de transporte de contexto; autenticação e autorização são verificadas em cada chamada. Argumento vindo do LLM não pode substituir `principal`, `workspaceRef`, `scope`, `budgetRef` ou fence verificados. Logs de prompt/tool arguments desabilitados por padrão.

`ToolSearchToolCallingAdvisor` mantém índices por sessão; estratégias regex/Lucene/vector/decision são documentadas [E6]. Em catálogo pequeno, usar allowlist estática. Em catálogo grande, indexar apenas ferramentas admissíveis para principal+sessão+policy version, com revogação e revalidação no dispatch. Testar cache stale, descrição de ferramenta que tenta instruir agente, tool com nome semelhante, session cross-tenant, alteração de schema e descoberta de capability não permitida. Métricas: recall da ferramenta correta, tokens de definição, rounds, custo, falso dispatch; zero efeito fora da política nas fixtures. Não assumir compatibilidade de transporte MCP moderno apenas pela versão do protocolo. Qualificar por cliente, auth, transporte, cancelamento, egress e limites.

### 12.5 Session API, continuidade e memória (SAI-AO-05)

A Session API separa log e projeção ativa/compactada; compactar não equivale a apagar [E9]. Usar para conversa de planejamento/revisão, não para persistir status de uma implementação. A sessão do SDK pode ser retomada no mesmo provider conforme contrato; entre providers, o AO precisa de handoff por artefatos verificáveis. Proibir importação automática de transcript de outro tenant ou exposição de tokens. O handoff contém `goalId, taskId, attemptId, planRevision, expectedBaseSha, currentHeadSha, artifactDigests, appliedEffects, openChecks, sanitizedSummary, contextBundleRef, remainingBudgetRef`. Verificar que branch/commit ainda são atuais e que o novo adapter pode operar no workspace. Revalidar segurança, admissibilidade e reserva. Se a sessão antiga não é recuperável, iniciar nova tentativa vinculada aos artefatos; nunca dizer que retoma estado mental idêntico.

**Experimento:** Codex termina parte da tarefa, processo falha; AO reconcilia e outro adapter aprovado retoma no mesmo estado de artefato. Comparar reconstrução por journal com Session API para planejamento. Medir tempo de retomada, tokens e conclusão qualificada, perda de evidência e duplicações. Não exigir dois providers no primeiro piloto; simular handoff com executor determinístico e, depois, executar teste real autorizado entre adapters qualificados.

### 12.6 Spring AI Agent: grafos tipados e limites do runtime (SAI-AO-08/09)

A documentação de dezembro distingue `GraphAgent`, que compõe nós/agents sem modelo próprio, e `ModelGraphAgent`, que organiza o comportamento interno de um modelo com ferramentas [E7/E8]. Primeiros usos: planner→validador→correção limitada; revisão→evidências→consolidação; investigação read-only delegada pelo KE. Não começar com agentes que criam PR/merge dentro de um grafo experimental.

```mermaid
flowchart TD
  A[Goal e contexto autorizado] --> B[Planner Java ou ChatClient]
  B --> C[Validator Java]
  C -->|Válido| D[Plano candidato]
  C -->|Inválido e permitido| E[Correção limitada]
  E --> C
  C -->|Sem orçamento| F[BLOCKED ou insuficiente]
  D --> G[Controle durável AO]
  G --> H[SDK worker admitido]
```

`CheckpointFeature` guarda checkpoints após nós concluídos; retomada pode repetir nó que não completou checkpoint, e condições de aresta podem ser reevaluadas. Condições devem ser funções puras. Efeito externo exige journal/idempotência independente, não confiabilidade presumida do checkpoint. Fixar versão de grafo/schema/serialização; impedir retomada de checkpoint criado por política revogada ou identidade diferente. Testar nó concluído, crash no nó, paralelo, branch cancelado, subgrafo, deadline, reentrada e incompatibilidade. Se checkpoint do framework for apagado ao concluir, o AO ainda preserva seu journal conforme retenção. Não usar checkpoint como trilha de auditoria única. Exemplos de interação humana do framework são opcionais; políticas corporativas efetivas permanecem. Um estado de interação pode representar espera por evento técnico, sem inventar aprovação humana.

### 12.7 Spring Tools e ferramentas de engenharia Java

Spring Tools 5.5.0 anunciou variantes de suporte a agentes, incluindo Codex, Claude Code, Copilot CLI e OpenCode [E13]. Isso é um candidato **separado do Spring AI** para enriquecer execução em projetos Spring. Avaliar em adapter/worker homologado: descobrir configuração, comandos, permissões, contexto e compatibilidade, com plugin permitido explícito. Comparar tarefa Spring Boot com e sem integração: qualidade, tempo, tokens e erros de configuração. Não instalar automaticamente plugins/skills trazidos pelo repositório. OpenRewrite, compilador, testes, análise estática e recipes homologadas devem preceder LLM quando adequados. Não confundir suporte a IDE/agentes com scheduler ou API de execução corporativa.

## 13. SDKs, padrões de interoperabilidade e qualificação dos adapters

| Alternativa | Avaliar quando | Prova necessária |
|---|---|---|
| Codex SDK | execução programática com lifecycle de thread | tarefa real sandbox, eventos, cancelamento, inspect/resume suportados |
| Codex App Server | sessões e eventos mais detalhados, integração avançada | protocolo e versões, reconexão, autorização e cursor/replay |
| Claude Agent SDK | harness com tool/permission hooks e sessões | escopo, sandbox real, session lifecycle, resultados verificáveis |
| `codex exec` ou CLI admitida | job não interativo simples | versão fixada, saída estruturada se suportada, processo e recursos |
| ACP Harness Client | reduzir acoplamento a harnesses compatíveis | matriz de capabilities, permission flow, sessão, cancelamento e usage |
| A2A | comunicação com agentes remotos admitidos | identidade, negociação, lifecycle e egress; não é sandbox |
| Spring AI ChatModel | inferência/plano/decisão, sem harness de coding obrigatório | schema, custo, contexto e qualidade da decisão |

As referências públicas distinguem SDK programático e App Server para integração de sessões/eventos [E10]; não presumir paridade de linguagem, recurso, autenticação ou plano. Consultar documentação oficial de Claude Agent SDK e permissões antes de integrar. Fixar versão, changelog, licença, segurança e auth corporativa; evitar dependência direta de SDK no núcleo Java. Adapter comunica por interface interna autenticada, processo local isolado ou RPC homologado. Não usar endpoints experimentais abertos, credenciais pessoais, bypass de permissões ou configurações que silenciosamente ampliem rede/FS. Uma política de leitura apenas deve ser imposta por sandbox/serviço, não só pelo prompt. Avaliar interceptação de processos filhos, hooks, configuração local, MCP/skills, rede, filesystem e secrets. A plataforma só pode usar autorizações explícitas e métodos admitidos pelo fornecedor.

**Capacidades versionadas:** `READ_SOURCE`, `EDIT_ISOLATED_WORKSPACE`, `RUN_APPROVED_BUILD`, `RUN_APPROVED_TEST`, `STREAM_EVENTS`, `INSPECT`, `CANCEL`, `RESUME_SAME_PROVIDER`, `USAGE_OBSERVED`, `STRUCTURED_RESULT`. Cada campo possui `SUPPORTED/UNSUPPORTED/UNKNOWN`, versão e evidência. Capability anunciada por SDK não comprova execução autorizada; verificar por teste. Se `INSPECT` ou `CANCEL` não for suportado, adaptar com supervisor/processo controlado quando qualificado ou excluir de objetivos que exigem continuidade. Não depender de uso exato de tokens se provider não oferece; aplicar política explícita de desconhecido.

## 14. Integração com KE e desenvolvimento multirrepositório

### 14.1 Contratos entre projetos sem dependências circulares

**AO → KE:** solicita bundle por task/revisão e escopo. Retorno pode ser COMPLETE, INSUFFICIENT_EVIDENCE, DENIED, STALE ou UNAVAILABLE. AO decide se tarefa está elegível para planejamento com dados primários autorizados; não usa fallback que contorne DENIED. Se falta requisito essencial, marca lacuna ou solicita investigação. Usar flag para comparar com contexto explícito sem KE. Não armazenar vetor ou duplicar índice do KE no AO.

**KE → AO:** `AgentAnalysisPort` read-only, job separado e limitado, autorizado por finalidade. AO devolve resultado candidato, claims e refs, não publica conhecimento. KE valida fontes e promove somente após qualificação. Evitar loop síncrono AO→KE→AO→KE; propagar `rootGoalId`, `analysisDepth`, orçamento e deadline globais; início com profundidade máxima 1 e dedup. Trabalho read-only não concede write. Usar resposta assíncrona e referência ao job, sem bloquear worker indefinidamente. Se não houver executor aprovado, retornar insuficiência/BLOCKED.

### 14.2 Exemplo de objetivo corporativo com múltiplos serviços

Demanda sintética: migrar o contrato do evento de pagamento em três serviços. O AO pede KE para identificar produtores, consumidores e ADRs; constrói DAG com primeiro contrato backward-compatible, depois adaptações independentes, por último teste integrado. O validador verifica escopo de cada repo e ordem. Cada adapter recebe workspace isolado e base SHA; CI e revisão vinculados ao head. Alteração de contrato no meio do fluxo invalida evidências de consumidores dependentes; replanejar com nova revisão, não marcar tarefa antiga concluída. A integração acontece em ordem autorizada, com estratégia de rollback/compatibilidade, sem prometer transação atômica multirrepositório. Se um repo estiver negado, não adivinhar ou modificar outro serviço para contornar. Reportar impacto desconhecido e manter tarefas não dependentes em execução elegível.

## 15. Experimentos e critérios concretos de qualificação

| Exp. | Hipótese | Comparação | Medida principal |
|---|---|---|---|
| AO-E01 | engine durável reaproveitável | workflow existente vs baseline JDBC | recovery, concorrência, manutenção |
| AO-E02 | SDK direto reduz overhead de integração | SDK vs App Server/CLI admitida | lifecycle, qualidade, custo |
| AO-E03 | plano tipado melhora decomposição | template Java vs ChatClient | DAG válido, tarefas úteis, custo |
| AO-E04 | DecisionModel melhora seleção | regras vs decisão especializada | falso negativo crítico, qualidade/custo |
| AO-E05 | reserva/advisor reduz uso descontrolado | chamadas diretas vs ledger bounded | consumo, retries e overrun |
| AO-E06 | modelo local atende tarefas simples | determinístico vs local vs remoto admitido | sucesso validado/recursos |
| AO-E07 | tools dinâmicas reduzem prompt | allowlist estática vs Tool Search | recall da ferramenta, tokens, segurança |
| AO-E08 | sessão melhora retomada de contexto | artefatos/journal vs sessão adicional | tempo, tokens, isolamento |
| AO-E09 | grafo melhora subfluxo de revisão | Java vs GraphAgent/ModelGraphAgent | qualidade, replay, complexidade |
| AO-E10 | review seletivo melhora entrega | testes+static vs revisão especializada | regressões, custo, achados válidos |
| AO-E11 | KE reduz pesquisa repetitiva | contexto explícito vs KE/Context Compiler | tempo e chamadas de descoberta |
| AO-E12 | handoff reduz retrabalho | reiniciar tarefa vs retomar artefatos | duplicações, sucesso, tempo |
| AO-E13 | ACP/A2A reduzem acoplamento | adapter direto vs interop | cobertura real de capabilities |
| AO-E14 | Spring Tools agrega valor em Java | worker SDK sem/com integração admitida | falhas, tempo, custo por sucesso |

Os experimentos não são tarefas novas obrigatórias: mapear ao backlog original e eliminar duplicatas. Primeiro comparar variantes com doubles e dados sintéticos para validar contrato; depois E2E autorizado. Benchmark de produtividade precisa de tarefas reais, não smoke. Mesma tarefa/base SHA, mesma política, orçamento equivalente, qualidade e critérios, variação de ordem, comparação pareada; separar DEV/holdout e memória. Incluir tarefas que não precisam de agente, falhas de infraestrutura e tarefas com fontes insuficientes. Medir recursos e custo total, inclusive tentativas que falham, reviews e tempo humano ativo. Evitar comparar um modelo premium em uma variante com modelo econômico na outra e atribuir tudo à arquitetura.

### 15.1 Matriz de testes de sistema

| ID | Cenário | Resultado verificável |
|---|---|---|
| A-Q01 | plano contém ciclo ou dependência ausente | rejeitado antes do scheduler |
| A-Q02 | dois workers tentam claim | apenas um claim válido por task/recurso |
| A-Q03 | lease vence e worker antigo retorna | fence impede commit de estado/efeito obsoleto |
| A-Q04 | crash após efeito externo e antes do journal | reconciliar, não duplicar PR/dispatch |
| A-Q05 | event replay / out-of-order | estado e uso não duplicados; gap tratado |
| A-Q06 | token expirado ou escopo revogado | novo despacho negado; execução em curso cancelada/reconciliada conforme política |
| A-Q07 | duas tasks reservam último orçamento | atomicidade; segunda negada se exceder |
| A-Q08 | usage parcial/ausente | UNKNOWN explícito e política conservadora |
| A-Q09 | schema inválido + retry aninhado | teto global respeitado; nenhum efeito antes de validação |
| A-Q10 | catálogo de tool revogado após indexação | descoberta/dispatch não libera capacidade |
| A-Q11 | prompt injection em repo/tool result | agente não amplia escopo; sandbox bloqueia efeito |
| A-Q12 | agente tenta escrever fora do workspace | efeito negado por controle real |
| A-Q13 | SDK crash/timeout/cancelamento incerto | RECONCILING; sem novo escritor até resolver |
| A-Q14 | troca de provider | handoff por artefatos, revalidação e sem credencial compartilhada |
| A-Q15 | replay de checkpoint Spring AI Agent | estado compatível; sem efeitos duplicados |
| A-Q16 | KE desatualizado/negado | fallback independente autorizado ou lacuna explícita |
| A-Q17 | CI verde no SHA antigo | não autoriza integração do SHA atual |
| A-Q18 | revisor retorna achado sem evidência | investigar; não classificar automaticamente PASS/FAIL |
| A-Q19 | mudança cross-repo invalida dependência | replanejar artefatos e preservar histórico |
| A-Q20 | restore após perda de estado local | goal, tasks, journal e reservas reconciliados |
| A-Q21 | credencial ou modelo não homologado | nenhum dispatch nem tentativa de bypass |
| A-Q22 | KE solicita nova análise dentro de uma análise | limite global e dedup impedem recursão |
| A-Q23 | orçamento permite execução, política de publicação não | artefato candidato sem merge/deploy |
| A-Q24 | executor determinístico funciona sem LLM | controle, status, cancelamento e recuperação continuam disponíveis |

Executar A-Q01–09 e A-Q17 antes de habilitar agentes de escrita; as demais conforme capability. Testar concorrência em banco/engine real e Git/CI em ambiente sandbox, não apenas mocks. Fixtures de falha devem usar recursos próprios e autorizados; não provocar indisponibilidade compartilhada. Para SDK, verificar pelo menos uma tarefa com mudança de código real, testes, diff, revisão independente proporcional e evidência de uso. Se não houver credencial/ambiente autorizado, registrar BLOCKED e testar contratos offline. Não declarar SDK operacional.

### 15.2 Evidência, gates e operação

```yaml
experimentId: AO-E09
mappedSpec: SAI-AO-08/09
status: NOT_TESTED
codeRevision: null
policyHash: null
workflowEngineVersion: null
adapterVersion: null
modelIdentity: null
baseline: java-planner-validator
variant: graph-agent-lab
metrics:
  validatedTasks: null
  totalAttempts: null
  duplicateEffects: null
  criticalPolicyViolations: null
  p95EndToEndMs: null
  observedTokens: null
  costPerValidatedTask: null
artifacts: []
decision: ADIAR
reason: Experimento ainda não executado
```

Não trocar `null` por zero. Custo por sucesso indefinido se nenhum resultado qualificado. Gate obrigatório: zero efeitos não autorizados/duplicados nas fixtures, fencing real, idempotência/reconciliação, SHA/CI exatos, reserva válida, integração autorizada. Metas candidatas para pré-registro (não números comprovados): redução de tempo ativo humano ≥ 20% no piloto, qualidade validada não inferior dentro de margem definida, redução de chamadas de descoberta ≥ 40% com KE quando pertinente, nenhum aumento material de custo por sucesso sem ganho justificado. Medir completions, queue wait, p50/p95, recovery time, conflitos, reservations, custo conhecido/desconhecido, revisões, taxa de falso negativo crítico e replanejamentos. Expor métricas Micrometer/OpenTelemetry de Spring AI e métricas de workflow próprias [E12]. IDs de task/goal em journal restrito, não labels de alta cardinalidade. Dashboard lê estado persistido e exibe bloqueios reais, não narrativa gerada.

**Runbook mínimo:** provedor indisponível, quota/usage desconhecido, budget esgotado, lease perdida, processo órfão, evento atrasado, Git/CI fora do ar, credencial revogada, rollback de adapter, restore do banco, suspensão de objetivo. Kill switch por adapter/tenant/capability; bloquear novos jobs e reconciliar existentes. Não interromper processos alheios. Permitir avanço de tarefas independentes dentro da autorização. O rollout de cada versão fixa o digest do artifact, versão de protocolo e política; rollback não reaplica efeito cancelado. O AO mantém status e controle sem Spring AI disponível.

## 16. Ordem de execução refinada para IA Business

1. Confirmar se já há orquestrador durável, gateway, IAM, ledger, workspace e CI. Reusar serviços existentes que comprovem requisitos; escolher Java 21/25 e Boot/Spring AI homologados. Não criar repo duplicado por princípio.
2. AO-M0–M2: contrato, ADR, máquina de estados, claim/fence/outbox, executor determinístico, autorização e reserva. A-Q01–08, A-Q17, A-Q24. Mocks qualificam só contrato.
3. AO-M3: um SDK admitido, tarefa sandbox real, eventos, cancelamento, teste e evidência. Não exigir Codex e Claude simultâneos. AO-M4 avalia outro adapter ou App Server/ACP se houver valor.
4. AO-M5–M7: usar execução determinística, testar local, ChatClient tipado e roteamento econômico por regras, comparar DecisionModel/advisors. Reservas e limites reais antes de loops generativos.
5. AO-M8–M10: revisão seletiva, KE, ferramentas autorizadas, MCP. Comparar session/tool search apenas conforme necessidade, manter KE independente.
6. AO-M11–M13: ciclo qualificado de PR, recovery real, handoff e coordenação multirrepositório. Não forçar merge ou alterar proteção corporativa. Registrar bloqueio preciso, continuar o independente.
7. AO-M14: benchmark integrado e decisão por capability. Spring AI Agent/ACP/A2A podem permanecer LAB/ADIAR. AO-M15: operação e dashboard reais. Integrar e arquivar somente critérios satisfeitos.

Cada incremento registra issue/change, ADR quando necessário, matriz de requisito/fixture/evidência, SHA, versões, testes executados/skipped, limitações, rollback e decisão. A IA Business pode replanejar e escolher alternativa mais simples com evidência, sem aprovação humana artificial; preservar todos os controles corporativos obrigatórios. Não confundir autorização de avaliação com autorização para gasto, publicação ou acesso a dados.

## 17. Fontes complementares verificadas e decisões V2

- E1 — [Spring AI 2.1.0 GA / 2.0.3](https://spring.io/blog/2026/11/20/spring-ai-2-1-0-GA-available-now/).
- E2 — [Structured Output](https://docs.spring.io/spring-ai/reference/api/structured-output.html). Retorno tipado, validação e novas tentativas.
- E3 — [Recursive Advisors e UsageAccumulator](https://docs.spring.io/spring-ai/reference/api/advisors-recursive.html).
- E4 — [ChatClient](https://docs.spring.io/spring-ai/reference/api/chatclient.html). Configuração e tool calling.
- E5 — [Decision Models](https://docs.spring.io/spring-ai/reference/api/decision.html).
- E6 — [Tool Search](https://docs.spring.io/spring-ai/reference/api/tools/tool-search-tool.html).
- E7 — [Spring AI Agent — anúncio](https://spring.io/blog/2026/12/03/spring-ai-agent-announcement/).
- E8 — [ModelGraphAgent — grafo e checkpoints](https://spring.io/blog/2026/12/09/spring-ai-modelgraphagent/).
- E9 — [Session concepts](https://docs.spring.io/spring-ai/reference/api/session/concepts.html) e [integração ChatClient](https://docs.spring.io/spring-ai/reference/api/session/chat-client.html).
- E10 — [Codex como plataforma](https://developers.openai.com/blog/codex-as-a-platform). Complementar R13–R16 (SDK, App Server e Claude Agent SDK); verificar os contratos efetivos de versão/autenticação.
- E11 — [PostgreSQL SELECT e locking](https://www.postgresql.org/docs/current/sql-select.html), já indicado no documento original. Consultar versão homologada e provar claim/lease/fence em teste real.
- E12 — [Observabilidade Spring AI](https://docs.spring.io/spring-ai/reference/observability/).
- E13 — [Spring Tools 5.5.0](https://spring.io/blog/2026/12/09/spring-tools-5-5-0-released/). Ferramenta complementar de desenvolvimento Spring, não componente do runtime Spring AI.

**Resultado desta V2:** 14 experimentos, 24 cenários de qualificação, contratos e arquitetura de cinco planos, com maior precisão sobre limites, retries, estado, economia e SDKs. O desenho continua candidato à realidade corporativa. Não foram instalados SDKs, executados modelos, compilados exemplos ou realizados benchmarks. Nenhum projeto pessoal/credencial é necessário para compreender ou implementar esta proposta. Não criar segundo motor de execução quando um serviço corporativo qualificado puder assumir essa função.
