# Agent Orchestrator (AO)
## Proposta técnica corporativa — coordenação autônoma de engenharia, Spring AI e execução via SDKs

**Idioma:** português do Brasil. **Revisão:** 10/12/2026. **Estado:** proposta arquitetural e plano de implementação, não sistema já qualificado. **Público:** IA Business, engenharia de software, plataforma, arquitetura, segurança, DevOps e responsáveis por produtividade.

**Documento complementar:** `engineering-knowledge-engine-proposta-corporativa-spring-ai.md` (Engineering Knowledge Engine — KE), especialmente suas seções 4.3, 5, 7, 8, 10, 15.10–15.14 e 16. Os dois documentos podem ser avaliados juntos, mas cada produto deve ser capaz de entregar valor independentemente. Os contratos, nomes de módulos, códigos de milestones e exemplos abaixo são propostas; não pressupõem infraestrutura corporativa específica nem permissões existentes.

---

## 0. Mandato para a IA Business

Atue como arquiteto de software, engenheiro de plataforma, engenheiro de IA e agente de desenvolvimento sênior. Avalie a viabilidade de construir uma plataforma que coordene o desenvolvimento de software por múltiplos agentes autorizados, utilizando SDKs oficiais de agentes de código, Spring AI e infraestrutura durável. Não se limite a criar um chatbot, uma interface que dispara prompts ou uma coleção de agentes que conversam entre si.

A capacidade primordial é transformar um objetivo de engenharia em um conjunto de trabalhos elegíveis, executá-los com os recursos admitidos, validar evidências, reconciliar efeitos externos e avançar até um critério de conclusão observável ou um bloqueio explícito.

Antes de implementar:

1. Inventarie exclusivamente os projetos, ferramentas, políticas, ambientes e fontes de consumo que esteja autorizado a consultar. Verifique se há plataforma de agentes, motor de workflows, fila durável, gerenciador de workspaces, gateway, IAM, CI, issue tracker e autoridade de integração existentes. Não presuma GitHub, Jira, GitLab, Azure DevOps, AWS ou outro fornecedor.
2. Descubra se o problema já é suficientemente resolvido pelas ferramentas atuais, incluindo agentes de código nativos, automação de CI e plataformas de workflows. Compare estender uma solução existente, criar um módulo e criar um serviço separado. Um novo repositório deve ter justificativa de propriedade e ciclo de vida, não ser uma obrigação.
3. Identifique um caso de uso pequeno e de baixo risco que demonstre a cadeia objetivo → tarefa → execução SDK → testes reais → evidência → resultado. O primeiro piloto pode usar repositório sintético ou sandbox corporativa aprovada.
4. Defina fronteiras, threat model, contratos, política de decisão e orçamento, modelo de estados, requisitos de durabilidade e recuperação. Pré-registre a avaliação de produtividade e os critérios de aceitação.
5. Organize a execução com OpenSpec ou equivalente, ADRs, milestones, issues, DAG legível por máquina, tarefas e CI. Se houver autorização e ferramentas, implemente verticalmente, teste, revise, corrija, integre e arquive entregas qualificadas. Não encerre a atividade apenas com uma proposta de arquitetura se houver condições para construir e testar.
6. Preserve as políticas corporativas vigentes. Não copie dados entre ambientes pessoais e corporativos, não use credenciais pessoais ou fora de escopo, não amplie permissões nem inicie workloads pagos, instalações ou alterações de infraestrutura sem autorização correspondente.
7. Avance atividades independentes quando um provedor, ambiente ou autorização estiver indisponível. Registre `BLOCKED`, `NOT_TESTED`, `NO_GO` ou `DEFERRED` conforme o caso. Não invente evidências, aprovações, disponibilidade ou capacidade de trabalho assíncrono.

**Autonomia de engenharia:** IAs autorizadas devem poder analisar, decidir entre alternativas técnicas permitidas, editar especificações e código, testar, revisar, replanejar e solicitar integrações qualificadas sem gates humanos artificiais. A autonomia não remove aprovações exigidas pela empresa, segurança do SDK, limites financeiros, segregação de funções ou controles legais. Quando uma ação depender de autorização não disponível, bloqueie somente essa ação; não busque caminhos que contornem a decisão de uma autoridade.

**Entregável da avaliação inicial:** mapa da infraestrutura, problemas mensuráveis, alternativas e decisão, arquitetura de referência adaptada, matriz de SDKs e modelos, política de orçamento, ameaça e controles, proposta de piloto, backlog ordenado, custos de operação, riscos, resultados dos primeiros testes e plano de expansão. Quando autorizado, entregue também o primeiro incremento executável.

---

## 1. Visão do produto

### 1.1 Missão

**Coordenar a execução de objetivos de engenharia de software por agentes e ferramentas autorizados, com continuidade, isolamento, controle econômico e evidências verificáveis de conclusão.**

O Agent Orchestrator é um plano de controle de engenharia. Ele recebe um objetivo, determina trabalhos elegíveis, prepara contexto, seleciona executores, aloca recursos, acompanha os resultados, revisa evidências, solicita integrações permitidas e atualiza o estado do objetivo. Ele não precisa ser um agente LLM permanentemente ativo: o núcleo é um serviço determinístico e durável, auxiliado por modelos para decisões semânticas.

Uma tarefa pode durar mais do que uma sessão de chat. A continuidade é propriedade da aplicação implantada e de seus workers reais, não de uma promessa feita por um assistente. O serviço deve sobreviver a reinícios e indisponibilidades dentro dos limites definidos; a aplicação não inicia objetivos indefinidos ou perpetuamente autorrenováveis por padrão.

### 1.2 Problema e valor esperado

| Problema | Capacidade do AO | Resultado a medir |
|---|---|---|
| Desenvolvedor precisa orientar cada passo da IA | Planejamento orientado a objetivos e backlog | Menos intervenções operacionais por tarefa |
| Cada agente redescobre contexto | Integração com KE e contexto por tarefa | Menos tokens e chamadas de descoberta |
| Execuções interrompidas se perdem | Estado durável, leases e reconciliação | Recuperação correta e menor retrabalho |
| Agentes escolhem mudanças conflitantes | DAG, isolamento e controle de escrita por recurso | Menos conflitos e regressões |
| Modelos caros usados indiscriminadamente | Seleção baseada em qualidade e orçamento | Menor custo por tarefa validada |
| Agente relata sucesso sem prova | Verificação de Git, testes, CI e artefatos | Maior taxa de conclusão real |
| Revisões repetem o implementador | Papéis e revisões independentes quando exigidas | Detecção de defeitos e regressões |
| Muitas sessões e ferramentas sem visibilidade | Journal, correlação, estado de objetivo | Auditabilidade e capacidade de interrupção |

### 1.3 Tipos de trabalho

- Investigação somente leitura: analisar arquitetura, logs autorizados, issue ou erro; devolver referências e hipóteses verificáveis.
- Planejamento: decompor objetivos, criar plano, propor ADRs e changes. A autoridade de escopo permanece externa.
- Implementação: corrigir bug, adicionar testes ou implementar requisito em branch/workspace restrito.
- Revisão: avaliar diff e critérios de aceitação no SHA exato, sem alterar silenciosamente a implementação em análise.
- Qualificação: executar verificadores determinísticos e reunir evidências reais.
- Integração: solicitar PR, merge, arquivo de change ou fechamento de issue conforme política existente. Não executar deploy ou publicar release sem autorização específica.
- Operação de objetivos: pausar, cancelar, retomar, replanejar ou aguardar condição técnica/evento permitido.

### 1.4 Fora de escopo

AO não é IAM, gestor de segredos, gateway MCP, banco de conhecimento, Git, CI, ferramenta de tickets, sandbox universal, motor genérico de workflows ou autoridade independente de merge. Pode adaptar esses serviços, nunca ampliar suas permissões. Não treinar modelos, clonar todos os repositórios, fornecer shell irrestrito, coletar raciocínio privado de modelos nem substituir controles de produção.

---

## 2. Relação com Engineering Knowledge Engine e demais componentes

| Componente lógico | Pergunta que responde | Responsabilidade |
|---|---|---|
| Engineering Knowledge Engine | O que precisamos saber? | Conhecimento autorizado, Context Compiler, grafo, impacto, experiência e evidências |
| Agent Orchestrator | Quem executa o quê, quando e com quais recursos? | Objetivos, planejamento, fila, coordenação, orçamento operacional e acompanhamento |
| Padrão de engenharia / políticas | Como devemos trabalhar? | Regras versionadas, ADRs, OpenSpec, requisitos técnicos e critérios de qualidade |
| Motor durável de workflow | Como persistir e retomar trabalho? | Infraestrutura de execução, timers, claims, leases, eventos e reconciliação |
| IAM / gateway corporativo | O que está autorizado? | Identidade, escopo, revogação, ferramentas, egress |
| Workspace / sandbox | Onde executar? | Checkout autorizado, ambiente isolado, limites, comandos e artefatos |
| Runtime de ferramentas | Como invocar operações permitidas? | Ferramentas tipadas, execução e controle de efeitos |
| Git e CI / autoridade de integração | O que pode ser integrado? | Revisões, verificações de CI, merge, proteção e publicação |
| SDKs de agentes | Como realizar uma tarefa semântica de código? | Harness de modelo, ferramentas, sessões e eventos |

Os nomes são responsabilidades lógicas, não uma obrigação de criar nove novos serviços. Uma organização pode já oferecer a maioria delas. Reutilizar contratos e autoridades existentes; não duplicar uma fila ou um gateway só para usar determinado framework.

### 2.1 Fluxo de integração entre os dois produtos

```mermaid
flowchart TD
    U[Objetivo autorizado] --> AO[Agent Orchestrator]
    P[Politicas e especificacoes] --> AO
    AO --> KE[Knowledge Engine / Context Compiler]
    KE --> CT[Contexto e evidencias por revisao]
    CT --> AO
    AO --> W[Worker / adaptador admitido]
    W --> C[Codex SDK ou App Server]
    W --> D[Claude Agent SDK]
    W --> L[Executor local ou deterministico]
    C --> G[Gateway e sandbox autorizados]
    D --> G
    L --> G
    G --> V[Workspace / Git / CI]
    V --> E[Artefatos e evidencias]
    E --> AO
    AO --> I[Autoridade de integracao]
    I --> AO
    AO --> K[Experiencia candidata para KE]
```

O AO é consumidor de `prepare_task_context` do KE. Caso o KE solicite investigação especializada pela porta `AgentAnalysisPort`, o AO recebe um trabalho `ANALYZE_READ_ONLY`, usa a mesma admissão e limites e devolve conclusões candidatas e fontes verificáveis. O KE é responsável por validar e promover o conhecimento, não o agente. O AO não vira a fonte normativa de evidências do KE.

Prevenir ciclo KE→AO→KE: cada objetivo possui `rootGoalId`, `parentRequestId`, orçamento global, deadline, profundidade e conjunto de finalidades permitidas. Uma investigação iniciada pelo KE não pode disparar outra investigação equivalente ou solicitar contexto que recursivamente a dispare. Usar modo de recuperação sem delegação para preparar o contexto do investigador; detectar repetição e retornar `INSUFFICIENT_EVIDENCE` quando necessário.

### 2.2 Integração sem dependência circular de desenvolvimento

O MVP do KE pode ser consumido por IDE ou assistente existente. O MVP do AO pode preparar contexto usando Git, ticket e especificação diretamente, todos autorizados. Quando ambos estiverem qualificados, conectar contratos versionados. Nem o KE nem o AO precisa aguardar a entrega final do outro. Se a empresa já possui um orquestrador homologado, o KE deve aproveitar esse componente e o novo projeto AO pode ser desnecessário.

---

## 3. Cenário de ponta a ponta

Exemplo sintético: um líder técnico solicita implementar retry idempotente em um consumidor de eventos de um serviço Java, atualizar testes e preparar PR. O objetivo possui repositório permitido, branch base, critérios, prazo, teto de tentativas, orçamento, autorização de edição em branch de trabalho e política de integração. Não autoriza deploy.

1. AO autentica o solicitante e grava o objetivo com versão de política e limites. Um objetivo idempotente não é duplicado se a mesma chave e payload forem reenviados.
2. O planejador consulta ticket, especificações e KE (se disponível). Propõe uma DAG: investigar → implementar → testar → revisar → corrigir se necessário → qualificar → solicitar integração.
3. Validador de plano verifica dependências, caminhos permitidos, riscos, recursos, critérios e ausência de ciclos. A saída de LLM não é executada diretamente.
4. Agente de investigação recebe snapshot imutável somente leitura; retorna os contratos e exemplos relevantes. AO verifica referências ou registra lacunas.
5. Scheduler seleciona tarefa elegível, reserva orçamento, aloca workspace e cria tentativa com lease, fencing token e operação de despacho idempotente.
6. Adapter Codex ou Claude executa a tarefa permitida dentro do workspace. O processo recebe apenas credenciais e ferramentas necessárias. Eventos normalizados reportam progresso e consumo observado.
7. A implementação produz diff e SHA candidatos. O executor não se autodeclara aprovado. O AO verifica arquivos modificados, escopo e artefatos.
8. CI/verificador executa a suíte exigida em revisão exata. A revisão usa identidade de execução distinta quando exigido e não recebe autorização de escrita por padrão. Revisão por outro modelo não basta sem testes.
9. Falha verificável gera tarefa de correção limitada, com mesma política e orçamento cumulativo. Se houver conflito, a DAG é atualizada por revisão versionada, sem descartar histórico.
10. Quando todos os requisitos obrigatórios forem demonstrados, solicita integração à autoridade competente. Revalida head SHA, checks, política e autorização. Se o resultado do merge for ambíguo, consulta o estado real antes de repetir.
11. Atualiza ticket/change somente após confirmar efeitos e critérios; registra evidências, uso e limitações. Retorna experiência candidata ao KE.
12. Conclui objetivo se todos os critérios obrigatórios forem atingidos; caso contrário registra bloqueios e atividades ainda elegíveis. Pode finalizar com resultado parcial, sem mascarar pendências.

---

## 4. Arquitetura de referência

```mermaid
flowchart TD
    UI[API / CLI / UI corporativa] --> AUTH[Identidade e politica]
    AUTH --> GO[Goal Service]
    GO --> PLAN[Planner / validador DAG]
    PLAN --> DB[(Estado duravel e journal)]
    DB --> SCH[Scheduler / leases / recursos]
    SCH --> AD[Admissao economica]
    AD --> DIS[Dispatcher / outbox]
    DIS --> CAP[Catalogo de executores]
    CAP --> SDK[Adapters de SDK / workers]
    SDK --> WS[Sandbox / workspace / ferramentas]
    SDK --> EV[Eventos normalizados]
    WS --> AR[Artefatos e testes]
    EV --> DB
    AR --> QUAL[Qualificacao e verificacao]
    QUAL --> DB
    QUAL --> INT[Autoridade Git / CI]
    INT --> DB
    DB --> REC[Reconciliador / watchdog]
    REC --> SCH
    PLAN --> KE[Knowledge Engine opcional]
    PLAN --> AI[Spring AI / modelos admitidos]
    QUAL --> AI
```

### 4.1 Arquitetura inicial: monólito modular com workers isolados

Núcleo Java, API, estado e políticas de domínio; adapters de SDK executados como processos/containers separados sob uma fronteira controlada. Não criar um microsserviço para cada papel de agente. Separar o plano de controle (quem, o quê, estado, admissão) do plano de execução (workspace, SDK e ferramentas).

| Módulo | Responsabilidade |
|---|---|
| `goals` | Registro, escopo, critérios, versão e ciclo de vida de objetivos |
| `planning` | DAG, prioridades, replanejamento, validação semântica/determinística |
| `scheduling` | Elegibilidade, claim, lease, fairness, locks lógicos e limite de concorrência |
| `execution` | Tentativas, adapter port, eventos, heartbeat, cancelamento e resultado |
| `economics` | Catálogo, estimativa, reserva, contabilização, admissão e reconciliação |
| `workspace` | Referências de checkout, sandbox, recursos, artefatos e limpeza |
| `qualification` | Verificação de testes, diff, evidências, revisão e critérios |
| `integration` | Tickets, Git, CI, KE, gateway e autoridade de publicação |
| `recovery` | Journal, outbox, crash recovery, estado ambíguo e reparo |
| `security` | Identidade confiável, política, delegação, revogação e egress |
| `observability` | Métricas, traces, audit trail e painel |

Aplicar dependências de módulos explicitamente. Domínio não importa classes de SDK Codex/Claude nem assume API de fornecedor. Usar portas e contratos versionados; adaptar transportes apenas na infraestrutura.

### 4.2 Stack candidata

| Tecnologia | Finalidade | Condição |
|---|---|---|
| Java 21 ou 25 | Núcleo | Escolher JDK LTS homologado; não exigir upgrade global |
| Spring Boot | Serviço, API, configuração e integração | Versão suportada e compatível com Spring AI |
| Spring Modulith / ArchUnit | Limites de módulos e testes arquiteturais | Comparar com Java modular simples |
| PostgreSQL + migrations | Estado, journal, leases, orçamento e outbox | Reutilizar banco/serviço aprovado, papéis separados |
| Motor de workflow existente ou Temporal | Execução durável genérica | Avaliar antes de construir scheduler próprio |
| Spring AI | Planejamento, classificação, modelos, avaliação e contexto | Opcional em tarefas determinísticas |
| Spring AI Agent | Grafos tipados de subfluxos | Incubação: laboratório separado |
| TypeScript ou Python | Workers dos SDKs oficiais | Um runtime homologado inicialmente, dependências fixadas |
| MCP / API REST / gRPC | Ferramentas e comunicação entre serviços | Um contrato lógico, autorização em todos os transportes |
| Containers/sandbox aprovados | Isolamento de execução | Não assumir Docker privilegiado, rede ou montagem do host |
| Micrometer / OpenTelemetry | Observabilidade | Conteúdo sensível desabilitado por padrão |
| JUnit, Testcontainers, SDK doubles | Testes | DB real e E2E real distinguíveis de mocks |
| OpenSpec, ADRs e CI | Evolução verificável | Adaptar à metodologia corporativa |

Não exigir Redis, Kafka, Kubernetes, múltiplas clouds, grafo de conhecimento próprio, broker dedicado ou motor BPMN no primeiro incremento. A escolha de arquitetura deve considerar custo operacional e capacidade de suporte da empresa.

### 4.3 Alternativas de motor durável

- Aproveitar workflow engine corporativo: preferido se satisfizer claim exclusivo, timers, retries, idempotência, cancelamento, versionamento, autorização e observabilidade.
- PostgreSQL com scheduler simples: opção para piloto de baixa escala; a aplicação assume todos os invariantes e deve prová-los com testes concorrentes e falhas reais.
- Temporal: candidato se houver necessidade de workflows duráveis complexos e capacidade operacional. Avaliar replay determinístico, atividades externas idempotentes, versionamento, cancelamento, limites de histórico e custos de infraestrutura [R10]. Não duplicar scheduler entre Temporal e AO.
- Spring AI Agent: adequado como candidato de composição de agentes e subfluxos inteligentes, não como substituto automático do motor de jobs distribuídos.

Escolher por ADR depois de laboratório. Estado de domínio de objetivo e orçamento permanece explícito mesmo quando a infraestrutura de execução for externa.

---

## 5. Domínio, estados e durabilidade

### 5.1 Entidades principais

| Entidade | Campos essenciais |
|---|---|
| `goal` | tenant, goalId, objetivo, versão, solicitante, scopeRef, policyVersion, deadline, status, critérios |
| `task` | goalId, taskId, tipo, prioridade, requisito, repo/baseSha, recursos, critérios, revisão de plano, status |
| `task_dependency` | predecessor, sucessor, condição de conclusão, versão do plano |
| `attempt` | taskId, attemptId, worker, executor, capabilitySnapshot, lease, fencing token, deadline, status |
| `external_operation` | operationId, tipo, idempotencyKey, efeito pretendido, providerRef, estado de reconciliação |
| `executor_session` | adapter, providerThreadRef, ownerScope, workspaceRef, policyVersion, retention, status |
| `budget_grant_ref` | referência externa de admissão, escopo, expiração, estado observado |
| `budget_ledger` | reserva, estimativa, uso confirmado, custo, desconhecido, tentativa, evento de liquidação |
| `workspace_allocation` | repo, baseSha, branch, pathRef, exclusividade, owner, limpeza |
| `evidence` | origem, base/headSha, artefato/hash, verificador, resultado, política, timestamp |
| `event_journal` / `outbox` / `inbox` | sequência, evento, correlação, causalidade, versão, dedup, despacho |
| `decision_record` | alternativas, escolha, critérios, versão de modelo/prompt/política, evidências e limitações |

Escopo e tenant fazem parte das chaves e filtros. Não persistir bearer tokens ou segredos no ledger, journal ou eventos. Guardar identificadores opacos para serviços de credenciais aprovados. Banco transacional é fonte de verdade do estado AO; Git/CI e provedor são autoridades de seus efeitos externos.

### 5.2 Estados do objetivo

`DRAFT`, `PLANNED`, `ACTIVE`, `PAUSING`, `PAUSED`, `BLOCKED`, `CANCELLING`, `COMPLETED`, `PARTIAL`, `FAILED`, `CANCELLED`.

`COMPLETED` somente quando critérios obrigatórios estiverem verificados e efeitos obrigatórios reconciliados. `PARTIAL` deve enumerar entregas e pendências. `BLOCKED` pode ser reavaliado por eventos e autorizações válidas, sem loop infinito. Cancelamento não implica desfazer efeitos já confirmados. Reabertura de objetivo finalizado exige nova revisão/objetivo e autorização pertinente.

### 5.3 Estados de tarefa e tentativa

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> READY: dependencias satisfeitas
    READY --> CLAIMED: lease e reserva validos
    CLAIMED --> RUNNING: despacho confirmado
    CLAIMED --> RECONCILING: despacho ambiguo
    RUNNING --> RECONCILING: lease expirado ou resultado incerto
    RUNNING --> VERIFYING: artefatos candidatos
    RECONCILING --> VERIFYING: efeito confirmado
    RECONCILING --> RETRY_WAIT: ausencia de efeito comprovada
    RECONCILING --> BLOCKED: efeito desconhecido
    VERIFYING --> SUCCEEDED: requisitos verificados
    VERIFYING --> RETRY_WAIT: falha recuperavel
    VERIFYING --> FAILED: limite ou falha terminal
    RETRY_WAIT --> READY: backoff e admissao
    READY --> BLOCKED: politica ou recurso
    BLOCKED --> READY: condicao resolvida
    RUNNING --> CANCELLING: cancelamento
    CANCELLING --> RECONCILING: efeitos a verificar
    CANCELLING --> CANCELLED: sem efeitos pendentes
```

Tarefa e tentativa têm máquinas distintas: um retry cria nova tentativa, nunca sobrescreve a evidência anterior. A figura simplifica transições; formalizar tabela de transição, evento, guard, efeitos, versão e invariantes. Por exemplo, tarefa cancelada antes do despacho pode ir diretamente a `CANCELLED` e liberar reserva; não deixar `CLAIMED` órfão. `BLOCKED` não é falha definitiva. Um resultado tardio de tentativa antiga não pode mudar estado final da tentativa nova.

### 5.4 Claims, leases e fencing

Se o piloto utilizar PostgreSQL diretamente, selecionar trabalho em transação curta, com predicados de elegibilidade e lock de linha. `FOR UPDATE SKIP LOCKED` é candidato para reduzir contenção entre consumidores de fila [R9]. Não é por si só uma garantia de execução única.

Exemplo SQL conceitual, incompleto até incluir tenant, dependências, orçamento, política, resource locks e outbox na transação:

```sql
WITH candidate AS (
    SELECT id FROM task
    WHERE tenant_id = :tenant
      AND status = 'READY'
      AND not_before <= clock_timestamp()
    ORDER BY priority DESC, created_at, id
    FOR UPDATE SKIP LOCKED
    LIMIT 1
)
UPDATE task t
SET status = 'CLAIMED',
    lease_owner = :worker,
    lease_until = clock_timestamp() + interval '30 seconds',
    fencing_token = fencing_token + 1
FROM candidate c
WHERE t.id = c.id
RETURNING t.id, t.fencing_token, t.lease_until;
```

O tempo de lease de 30 s é apenas exemplo. Usar relógio do banco para decidir validade, renovação condicionada ao owner/token/estado e deadline total. Toda confirmação ou mutação de estado verifica token e versão; fencing deve alcançar o recurso que aceita a escrita ou efeito. Se o serviço externo não suporta fencing, utilizar isolamento, operação idempotente, compare-and-set/expected SHA, consulta de estado e reconciliação; não afirmar proteção distribuída que o recurso não implementa.

Não manter lock de transação durante chamada LLM, rede ou processo SDK. A admissão externa pode usar uma reserva prévia curta e reconciliação de reserva órfã; nunca presumir atomicidade entre dois serviços sem protocolo. Criar tentativa, reserva local e outbox na mesma transação quando estiverem no mesmo banco. Para reserva externa, especificar saga e invariantes de falha.

### 5.5 Reconciliação de efeitos

Usar padrão at-least-once com idempotência e verificação. Exactly-once global não é garantido por queue, checkpoint ou SDK. Cenários:

| Falha | Tratamento |
|---|---|
| Crash antes do envio | Outbox permanece; validar grant novamente antes de enviar |
| Crash após envio, antes da confirmação | Operação ambígua; consultar sessão/job/artefato antes de repetir |
| Lease expira durante execução | Invalidar escrita do worker antigo; reconciliar processo/efeito; não duplicar automaticamente |
| CI termina fora de ordem | Correlacionar workflow run e head SHA, descartar resultado obsoleto |
| Merge ocorreu mas resposta foi perdida | Consultar PR e commit integrado; não criar novo merge |
| Timeout do provedor | Estado de efeito desconhecido até verificar; não assumir custo zero |
| Cancelamento após commit | Registrar commit existente e política de limpeza/reversão separada |
| Banco indisponível | Não despachar sem estado/controle; retomar após verificação de journal |

Backoff exponencial com jitter, máximo de tentativas por classe de erro, circuit breaker por fornecedor/tenant, rate limits, fila de reconciliação e operação de reparo auditada. Erros de autorização e segurança não são transientes por padrão. Não repetir uma ação negada por outra rota.

---

## 6. Planejamento, DAG e seleção de trabalho

### 6.1 Objetivos delimitados

Um objetivo deve possuir resultado verificável, recursos autorizados, tarefas ou espaço de planejamento permitido, operações admitidas, limites de orçamento/tempo/concorrência, critérios obrigatórios, política de integração e condições de parada. O usuário pode fornecer intenção de alto nível, mas o serviço precisa resolvê-la em envelope executável antes de iniciar efeitos externos. Não permitir que modelo amplie o objetivo ou se autorize a criar objetivos filhos sem limite.

### 6.2 Planejador híbrido

Começar com templates determinísticos para bugs, testes, revisão, documentação, feature e investigação. Ler dependências de OpenSpec/roadmap quando disponíveis. Spring AI auxilia decomposição e identificação de riscos, mas retorna somente um plano candidato. Validador verifica:

- IDs únicos, dependências existentes, DAG acíclica, limites de nós/arestas e profundidade.
- Cada tarefa aponta para objetivo, requisito, critério observável e operação permitida.
- Revisões e recursos compatíveis; nenhuma escrita fora do escopo; nenhuma alteração de política pelo próprio plano.
- Trabalho elegível apenas se predecessores obrigatórios comprovados e admissão atual válida.
- Versionamento de planos e concorrência otimista; não remover requisitos obrigatórios durante replanejamento.
- Plano de correção bounded: número máximo de loops, detector de falta de progresso, orçamento e stop conditions. Loop de execução não é ciclo permanente na DAG; novas tarefas de correção são registradas em revisões explícitas.

### 6.3 Concorrência multirrepositório

Começar com um worker e uma tarefa de escrita por repositório/branch lógico. Depois permitir trabalhos em paralelo quando conjuntos de escrita e dependências forem comprovadamente independentes, com worktrees ou clones isolados e cotas por tenant. Bloqueio por arquivo inferido pelo modelo não é prova de independência. Usar reserva de recurso mais conservadora quando impacto desconhecido; ordenar aquisições para evitar deadlock; tratar starvation e prioridades.

Cross-repo não implica atomicidade Git. Para mudanças em contratos e bibliotecas, planejar compatibilidade incremental (expand/migrate/contract), sequência de PRs, releases admitidas e rollback. Verificar bases/head de cada repo e renovar contexto após alterações relevantes.

### 6.4 Papéis de agentes sob demanda

| Papel | Entrega | Ferramentas padrão |
|---|---|---|
| Supervisor lógico | Estado, elegibilidade e próximo passo | Máquina de estados e políticas; não depende de LLM |
| Planejador/arquiteto | Plano candidato, ADR, risco | Leitura de especificações, KE e fontes permitidas |
| Desenvolvedor | Patch/commit candidato | Workspace de escrita limitado, build/test admitidos |
| QA | Testes e resultados | Ambiente isolado, fixtures e verificadores |
| Revisor | Achados com severidade e referência | Snapshot read-only do diff e evidências |
| Segurança | Achados reproduzíveis e controles | Scanners e leitura permitidos |
| DevOps | Diagnóstico de pipeline e proposta | CI/logs autorizados; sem deploy implícito |
| Knowledge Agent | Hipóteses e evidências | Investigação read-only, sem promover fatos |
| Economic Controller | Reserva, seleção e consumo | Regras e telemetria; não cria autorização |

Papéis são tipos de tarefa, não dez processos LLM sempre ativos. O mesmo fornecedor pode atender papéis distintos; quando independência for exigida, garantir execução separada, insumos adequados e ausência de edição direta pelo revisor. Dois agentes que apenas repetem conclusões não constituem validação independente.

---

## 7. Contratos de execução e SDKs de agentes

### 7.1 Porta independente de fornecedor

Um adapter recebe somente um envelope previamente admitido, não um prompt arbitrário vindo da internet. O contrato Java ilustrativo não é implementação completa:

```java
interface AgentExecutorPort {
    ExecutorCapabilities capabilities();
    DispatchReceipt dispatch(AdmittedAttempt attempt);
    ExecutionSnapshot inspect(ExecutionRef execution);
    CancelReceipt cancel(ExecutionRef execution, String operationId);
    // Eventos duráveis e reconciliáveis, por transporte separado se necessário.
}

record ExecutorCapabilities(
    String adapterVersion, boolean readOnly, boolean isolatedWrite,
    boolean resume, boolean cancel, boolean structuredOutput,
    boolean usageReported, boolean toolPolicyEnforced
) {}
```

`AdmittedAttempt` inclui referências confiáveis resolvidas pelo servidor; não disponibilizar endpoint externo que aceite `admitted=true` como prova. `dispatch` deve documentar se retorna confirmação imediata ou estado incerto. Receipts não significam conclusão. Cada adapter declara capacidades ausentes, condições e limitações; scheduler não usa opções incompatíveis. Controle de sessão, timeout e cancelamento variam por SDK e versão.

Envelope conceitual:

```json
{
  "schemaVersion": 1,
  "goalId": "goal-example-01",
  "taskId": "task-02",
  "attemptId": "attempt-01",
  "operationId": "dispatch-example-01",
  "fencingToken": 17,
  "taskType": "IMPLEMENT",
  "objective": "Adicionar teste de idempotencia",
  "scopeRef": "resolved-server-side",
  "workspaceRef": "allocated-workspace-example",
  "baseSha": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
  "contextRef": "authorized-context-bundle",
  "policyVersion": "pilot-v1",
  "budgetReservationRef": "reservation-example",
  "requiredCapabilities": ["ISOLATED_WRITE", "CANCEL"],
  "limits": {"maxTurns": 4, "maxToolCalls": 30, "timeoutMs": 180000}
}
```

Valores são sintéticos; aplicar limites reais homologados, inclusive no sandbox e serviço de ferramenta. Se SDK não consegue aplicar um limite obrigatório, impor externamente e testar, ou excluir capacidade. Limitar stdout/stderr e resultados estruturados; não enviar filesystem path arbitrário fornecido por usuário a subprocesso.

### 7.2 Codex SDK

A documentação oficial consultada em 10/12/2026 descreve execução programática de agentes locais Codex, threads e retomada; apresenta SDK TypeScript e Python. O pacote TypeScript é `@openai/codex-sdk` e a documentação indica Node.js 18 ou superior [R1]. Selecionar runtime Node ainda suportado e homologado, versão fixada e lockfile. Não usar automaticamente a versão mínima apenas por compatibilidade.

Usos: implementação delimitada, investigação de repositório, correção de CI, testes e revisão. Codex é o executor de uma tentativa; não é a fonte de verdade do estado do objetivo. O adapter converte eventos, resultado e usage para contrato comum; persiste referência da thread quando admitida, associada ao tenant, workspace, tentativa e política. Antes de retomar, revalidar autorização, orçamento e snapshot. Não reutilizar sessão de outro usuário ou trabalho por conveniência.

Exemplo TypeScript meramente ilustrativo, seguindo a interface pública de thread. `runInQualifiedSandbox` é uma função proposta da infraestrutura corporativa, não parte do SDK. Ela só permite execução após admissão e isolamento reais. Configuração de `cwd`, sandbox, tool policy, limites, abort e eventos deve ser fixada e compilada conforme a versão escolhida.

```ts
import { Codex } from '@openai/codex-sdk';

async function executeAttempt(attempt: AdmittedAttempt) {
  return runInQualifiedSandbox(attempt, async () => {
    const codex = new Codex();
    const thread = codex.startThread();
    const result = await thread.run(attempt.boundedPrompt);
    return normalizeCandidateResult(result, attempt);
  });
}
```

Esse esqueleto não deve ser executado como está: faltam a fronteira real de execução, credenciais, política, validação, deadline, reconciliação e captura de eventos. Para operação, qualificar start/resume/stream, erros, ausência de credenciais, política efetiva de ferramentas, consumo, timeout, cancelamento, saída inválida e crash após efeito. Não usar saída textual do modelo como prova de que testes passaram.

### 7.3 Codex App Server

Alternativa para integração mais profunda de sessões, eventos e aprovações [R2]. Avaliar protocolo e schema fixados à versão implantada, transporte local controlado, negociação de capacidades, autenticação, requests/responses e notifications. SDK é preferível para jobs simples; App Server é candidato quando a aplicação precisar acompanhar interações ricas, recuperação e interfaces de cliente. Não criar dois adapters de produção sem ganho mensurado.

A documentação atual informa a remoção do comando legado `codex mcp-server`; não projetar integração dependente dele [R1]. O uso de MCP pelo agente para chamar ferramentas é diferente do protocolo que controla o próprio agente. Evitar expor App Server diretamente em rede não confiável. Um approval request deve ser decidido pela política/autoridade corporativa; não configurar aprovação irrestrita para obter autonomia.

### 7.4 Claude Agent SDK

O Claude Agent SDK disponibiliza o harness do Claude Code por Python e TypeScript, com ferramentas, sessões e mecanismos de permissão [R3, R4]. É diferente de apenas chamar o Claude Client SDK ou Spring AI `ChatModel`. O adapter deve limitar as ferramentas de leitura/escrita, controlar configuração, sessões, skills, plugins, MCP, hooks, recursos e telemetria de acordo com a versão efetiva.

Exemplo estrutural Python, com biblioteca oficial e ponto de entrada `query`; funções de admissão e normalização são propostas locais. A versão do SDK deverá ser validada em laboratório. Não habilitar ferramentas padrão sem qualificar sua política.

```python
from claude_agent_sdk import query

async def execute_attempt(attempt):
    # Funções locais propostas: não fazem parte do SDK.
    options = build_verified_sdk_options(attempt)
    async with qualified_sandbox(attempt):
        async for event in query(prompt=attempt.bounded_prompt, options=options):
            await persist_normalized_event(attempt, event)
    return await reconcile_candidate_result(attempt)
```

Configurar permissões por regras, hooks e callback de autorização quando necessário, sempre reforçadas por isolamento do processo e serviços proprietários. Testar precedência das regras, deny, tool injection, acesso de rede, caminhos proibidos, subprocessos, sessão e cancelamento. Checkpoint de arquivos não implica rollback de Git remoto, CI, deploy, rede ou demais efeitos. A versão TypeScript V2 removida indicada na documentação não deve ser baseline; verificar interfaces mantidas. Não assumir que assinatura pessoal ou login de Claude Code autoriza serviço corporativo automatizado. Usar credencial de workload ou modalidade oficialmente admitida pelo provedor e organização.

### 7.5 Outros candidatos e comparação

| Opção | Natureza | Quando avaliar |
|---|---|---|
| Spring AI ChatClient / ChatModel | Inferência direta | Classificação, plano, decisão e interpretação sem necessidade de harness |
| OpenAI Agents SDK / Agents API | Framework/API de agentes distintos do Codex SDK | Se plataforma homologada fornecer capacidade equivalente; avaliar ferramentas e durabilidade |
| Codex SDK | Harness de código | Primeira opção candidata para tarefas automatizadas se autorizado |
| Codex App Server | Protocolo de cliente de agente | Eventos ricos, sessão e controle mais profundo |
| Claude Agent SDK | Harness de código | Alternativa de executor e avaliação multimodelo |
| ACP | Protocolo de comunicação com agentes | Quando houver compatibilidade real e redução de adapters |
| A2A | Interoperabilidade entre agentes/serviços | Delegação remota, se necessária e autorizada |
| MCP | Protocolo de ferramentas e contexto | Acesso tipado a KE, Git, CI e outros serviços admitidos |
| Executor local / determinístico | Processo, script ou modelo local | Tarefas que não exigem um agente remoto |

Não usar todos. O primeiro MVP deve integrar um executor real homologado. O segundo fornecedor é expansão, não condição para validar a cadeia principal.

### 7.6 Matriz de qualificação por adapter

Fixar pacote, versão, licença, runtime, modelo, método de autenticação, modo de cobrança, interface de execução, isolamento, capacidades, limites e data de revisão. Evidências obrigatórias: chamada real autorizada, eventos reais, ferramenta permitida/negada, erro de credencial, saída inválida, consumo observado/desconhecido, cancelamento, crash, retomada (se declarada), workspace e efeito externo verificados. Testes simulados validam contrato; não comprovam comportamento do fornecedor. Alternativa incompatível recebe NO-GO/ADIAR, sem tornar a plataforma inteira dependente dela.

---

## 8. Spring AI como camada de inteligência do orquestrador

A revisão técnica do KE anexada descreve Spring AI 2.1.0 GA e Spring AI Agent 0.8.0 experimental. A publicação oficial de 20/11/2026 confirma a linha GA; o anúncio de 03/12 e o artigo de 09/12 tratam da incubação e de ModelGraphAgent [R5–R7]. Para o AO, usar a mesma distinção. A versão 2.1 está associada à linha Boot 4.2; se a empresa utilizar outra versão suportada, adaptar e revalidar APIs. Não introduzir dependências experimentais obrigatórias.

### 8.1 O que Spring AI resolve e o que não resolve

| Recurso | Aplicação no AO | Não substitui |
|---|---|---|
| `ChatClient` / `ChatModel` | Propor plano e correções, sintetizar status, classificar risco | Máquina de estados e autoridade |
| Structured Output `.entity(...)` | Converter plano/achados em tipos Java | Validação de domínio e evidências |
| `DecisionModel` | Classificação, triagem, encaminhamento e relevância | Admissão financeira, segurança ou garantia de acerto |
| `EmbeddingModel` e RAG | Contexto semântico quando não houver KE ou para catálogo especializado | Base de conhecimento corporativa e ACLs |
| Advisors | Observabilidade, contexto, validações complementares | Enforcement global antes de efeitos |
| Session API | Sessões de planejamento e histórico limitado | Fila durável, lease, orçamento e journal de execução |
| Tool Calling, Tool Search | Acesso a operações tipadas e seleção de ferramentas | Gateway/autorização por ferramenta |
| MCP client/server | Interoperabilidade de ferramentas e contexto | SDK de execução do Codex/Claude |
| `RelevancyEvaluator`, `FactCheckingEvaluator` | Sinais auxiliares para análise e revisão | Testes, hash, CI e avaliação independente |
| Spring AI Agent / GraphAgent / ModelGraphAgent | Subfluxos tipados de investigação, planejamento e avaliação | Motor de workflow distribuído qualificado |

### 8.2 Planejamento tipado com ChatClient

Usar quando template determinístico não for suficiente. Entrada mínima inclui objetivo, requisitos, referências autorizadas, tipos de tarefa e limites. O modelo não recebe credenciais, grant, shell ou ferramentas de publicação por padrão.

```java
record TaskProposal(String id, String type, String objective,
                    java.util.List<String> dependsOn,
                    java.util.List<String> acceptanceCriteria) {}
record CandidatePlan(java.util.List<TaskProposal> tasks,
                     java.util.List<String> unresolvedQuestions) {}

CandidatePlan plan = chatClient.prompt()
    .system("""
        Proponha um plano de engenharia limitado ao objetivo.
        Não conceda permissões nem execute ferramentas.
        Use somente tipos de tarefa admitidos e critérios verificáveis.
        Declare lacunas; não invente fontes ou testes.
        """)
    .user(sanitizedGoalAndContext)
    .call()
    .entity(CandidatePlan.class);

// Validação obrigatória pela aplicação, não implementada no exemplo:
// tipos, DAG, limites, escopo, revisões, riscos, orçamento e critérios.
```

O exemplo utiliza a interface pública de saída estruturada [R8], mas não foi compilado. A conversão para record não garante que o plano seja correto. Validar campos, semântica, quantidade de tarefas, tamanho, operações, dependências, revisões, caminhos e autorização. Aplicar retries pequenos com custo acumulado; saída inválida resulta em replanejamento limitado ou bloqueio. Não encaminhar texto diretamente para executor de comandos.

### 8.3 Decision Models e decisões econômicas

Avaliar decisões menores: tipo de tarefa, complexidade, necessidade de modelo generativo, provável relevância de contexto, classificação de falhas, necessidade de revisão, identificação de falta de progresso. Comparar regras determinísticas, DecisionModel, modelo local pequeno e modelo remoto aprovado. Pré-registrar falsos negativos críticos e capacidade de abstenção. O roteador deve escolher somente dentro do conjunto já admitido; modelo de decisão não cria grant, não autoriza merge, não substitui política de retenção nem altera classificação de dados.

Um modelo local pequeno pode ser suficiente para triagem, mas não para implementação Java extensa. Não adotar uma hierarquia fixa por marca ou tamanho: qualificar modelo por tipo de tarefa, ferramentas, janela, idioma, qualidade, latência, custo e limitações. Integração Ollama/ONNX ou outro serviço local é candidata; medir CPU, RAM, VRAM, concorrência e custo de operação. Local não significa gratuito ou automaticamente autorizado.

### 8.4 Spring AI Agent e grafos tipados

A incubação oferece composição de agentes e grafos; `ModelGraphAgent` permite representar comportamento interno de agentes baseados em modelo [R6–R7]. Experimento para planejar uma tarefa:

```mermaid
flowchart TD
    A[GoalRequest validado] --> B[Template deterministico]
    B --> C{Plano suficiente?}
    C -->|Sim| V[Validador DAG e escopo]
    C -->|Nao| D[Inferencia admitida]
    D --> E[Plano candidato tipado]
    E --> V
    V -->|Valido| F[Persistir revisao de plano]
    V -->|Invalido| G{Limites permitem corrigir?}
    G -->|Sim| D
    G -->|Nao| H[Bloqueio explicito]
    F --> I[Scheduler duravel]
```

O grafo pode usar `Agent<I,O>`, agentes determinísticos, agentes de modelo, nós e arestas tipadas, políticas de seleção e checkpoints conforme a versão. Não inventar APIs: verificar repositório, exemplos, artefatos, tipos e compatibilidade antes de codificar. Isolar em módulo experimental. Spring AI Agent pode oferecer mecanismos de durabilidade, mas o AO precisa provar integração com jobs reais, efeitos, fencing, admissão e retomada. Reexecução de nó interrompido pode ocorrer; não assumir exactly-once, merge automático de contexto entre ramos ou revogação retroativa. Cancelamento de ramo não desfaz efeitos. Limitar fan-out, profundidade, tempo e custo global; validar propagação de contexto e isolamento.

Comparar A: workflow Java determinístico; B: Java + ChatClient/DecisionModel seletivo; C: grafos Spring AI Agent. Mesmo objetivo, ferramentas, autorização, corpus, modelo e orçamento quando aplicável. Medir complexidade, falhas de retomada, qualidade de planos, custo e manutenção. Se B resolver suficientemente, adiar C. Spring AI Agent pode ser útil em subfluxos, enquanto o orquestrador mantém uma única autoridade de estado.

### 8.5 Sessões, memória e contexto

Distinguir quatro estados: sessão do provedor SDK, sessão semântica Spring AI, estado durável AO e memória verificada KE. Cada um possui identidade, retenção e finalidade distinta. A Session API não é substituta de banco de jobs. Não persistir raciocínio privado. Guardar mensagens/artefatos somente conforme política; resumo de sessão é dado derivado não normativo. Vincular threads a workspace, tenant, escopo e versão; invalidar retomada quando contexto mudou de maneira incompatível. Renovar KE context bundle com revisão e orçamento atual; não reutilizar texto obsoleto como prova.

### 8.6 Ferramentas e MCP

Expor ferramentas de alto nível como `get_goal_status`, `get_task_evidence`, `request_analysis` e `prepare_task_context`, se autorizadas. Operações de efeito exigem políticas distintas das leituras. `ToolContext` pode transportar contexto interno, não autentica principal sozinho. Tool Search é descoberta, não autorização. Limitar catálogo a ferramentas permitidas, parâmetros e resultados; evitar shell genérico, HTTP arbitrário, publicação ou gestão de credenciais pelo modelo. REST/MCP devem usar os mesmos serviços e controles. Se um agente invoca uma ferramenta, a ferramenta revalida a identidade, escopo, grant e operação real.

### 8.7 Dependências Maven candidatas

Fragmento ilustrativo para laboratório com Spring Boot e JDK compatíveis. Escolher somente starters homologados, validar BOM e não configurar fallback de provedor pago. Se a empresa não autorizar inferência remota, usar doubles e executor determinístico até autorização correspondente.

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>org.springframework.ai</groupId>
      <artifactId>spring-ai-bom</artifactId>
      <version>2.1.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
<dependencies>
  <!-- Exemplo local, condicionado à homologação. -->
  <dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-ollama</artifactId>
  </dependency>
</dependencies>
```

Outras opções: starters OpenAI/Anthropic homologados, MCP e módulos de sessão conforme a versão. Spring AI Agent possui ciclo de versão independente; avaliar em laboratório separado. Não incluir todos por antecipação. Verificar `dependency:tree`, SBOM, licenças, CVEs, build e testes. Dependência presente não comprova funcionalidade.

---

## 9. Economic Model Router e gestão de orçamento

### 9.1 Estratégia de seleção

1. Resolver tarefas determinísticas com verificadores, Git, scripts e CI quando possível.
2. Filtrar catálogo de executores por autorização, capacidades, disponibilidade, região, classificação dos dados, licença, versão, recursos, deadline e orçamento.
3. Excluir opções com telemetria obrigatória desconhecida, credencial inválida, limite insuficiente ou política incompatível.
4. Entre opções elegíveis, estimar qualidade de conclusão e custo total (não apenas preço por token), com evidência histórica por tipo de tarefa.
5. Reservar orçamento e recursos antes de despachar; atribuir modelo menos caro/complexo que satisfaça o nível de qualidade requerido. Não presumir que local é sempre melhor, nem que modelo caro é sempre mais eficiente.
6. Escalar somente diante de evidência de insuficiência e nova admissão. Não reiniciar orçamento por tentativa ou subagente. Revisão seletiva segue exigência de risco e política, não um segundo LLM obrigatório em toda alteração.

Candidato de função objetivo, após gates obrigatórios:

```text
minimizar custo_esperado_por_tarefa_validada
sujeito a qualidade_minima, prazo, limites, escopo, autorizacao e recursos
```

Probabilidade de sucesso e estimativa de custo devem vir de dados medidos ou ser marcadas desconhecidas. Não gerar probabilidades precisas fictícias. Baseline inicial pode usar regras explícitas e seleção conservadora. Avaliar router aprendido somente após evidência suficiente e holdout separado.

### 9.2 Ledger e reserva

- Orçamento por organização/tenant, objetivo, tarefa, tentativa e período; moeda e unidade de contabilização explícitas. Cota de assinatura, tokens, preço API e custo local são dimensões distintas.
- Autorização financeira proveniente de sistema corporativo ou política confiável, com escopo, validade e revogação. AO gerencia reserva e uso operacional, não emite credencial financeira para si.
- Reserva atômica antes do despacho para evitar oversubscription entre workers. Adotar limites de geração, ferramenta, tempo e concorrência; manter margem para incerteza e reconciliação.
- Ledger append-only de reserva, comprometimento, consumo confirmado, liberação e uso desconhecido; valores monetários com tipo decimal e currency, sem floats de dinheiro.
- Cada evento deduplicado por referência do provedor/adapter/attempt. Diferenciar uso incremental e cumulativo, cache tokens, input/output e retries. Não somar o mesmo evento duas vezes.
- Se consumo não puder ser confirmado, manter reserva/estado desconhecido conforme política até reconciliar; não tratar como zero nem liberar saldo para repetir indefinidamente.
- Se revogação ou limite atingido, impedir novos despachos e solicitar cancelamento das execuções afetadas. Verificar efeitos já ocorridos e custo tardio. Um teto interno não garante que o provedor interrompa cobrança instantaneamente: medir e aplicar margem.

### 9.3 Autenticação e custos dos SDKs

Verificar modalidade oficial de workload e licenciamento contratual com cada fornecedor. Não assumir acesso gratuito, ilimitado ou equivalência entre assinatura de chat, cota de agente e API. Não extrair tokens de sessão, reutilizar conta pessoal ou automatizar login fora dos mecanismos admitidos. Preços, modelos, limites e suporte mudam; não congelar uma tabela comercial desatualizada no código. Registrar fonte, vigência e método de cobrança.

Métrica primária: `custo_total_de_todas_as_tentativas / tarefas_concluidas_e_validadas`. Se não houver sucessos, resultado indefinido. Separar custo amortizado e não amortizado, tempo humano, infraestrutura, preparação de contexto, revisão, retries e cancelamentos. Reportar desconhecidos em vez de produzir ROI fictício.

---

## 10. Segurança e isolamento corporativo

### 10.1 Fronteira de confiança

- Identidade e autorização estabelecidas por IAM/gateway e verificadas no servidor. IDs, grants, `role`, `scope`, `approved` e claims fornecidos no JSON não concedem autoridade.
- Delegação escopada, efêmera, limitada por finalidade, repo, operação, revisão, deadline e política; worker não herda acesso geral da conta do operador. Revalidar em cada efeito relevante e antes de egress.
- Separar control plane, worker, ferramentas, segredos e autoridade de publicação. Menor privilégio e identidades de workload distintas conforme política corporativa. Um agente não pode alterar sua própria allowlist, orçamento, sandbox ou verificador para obter aprovação.
- Processos isolados com filesystem restrito, workspace dedicado, limites CPU/RAM/disco/tempo, rede deny-by-default e allowlist de destinos autorizados. Não montar Docker socket, diretório pessoal, SSH agent ou credenciais do host indiscriminadamente. Subprocessos e ferramentas devem permanecer no mesmo controle de segurança.
- Configuração e plugins/skills/hooks/MCP vindos de repositórios são dados não confiáveis até qualificação. Não carregar automaticamente instruções de terceiros que ampliem ferramentas ou destinos. Impedir injeção de comandos, traversal, symlink, egress indevido e exfiltração.
- Execução read-only deve ser imposta por sandbox e serviços, não apenas prompt. Escrita permitida em branch/workspace não implica push, merge, release ou deploy. Proibir alteração de testes/oráculos ocultos e de políticas de qualificação pela tarefa que está sendo avaliada, salvo tarefa explicitamente distinta e autorizada.
- Logs e traces sanitizados. Não gravar prompts, código, credenciais ou tool results brutos por padrão. Restringir auditoria e retenção; dados derivados podem ser sensíveis. Sem exportar código/dados para modelo ou serviço não homologado.
- Cancelamento, revogação, kill switch por tenant/objetivo/adapter e capacidade de pausar dispatch. Interromper apenas processos próprios e reconciliar efeitos pendentes; não destruir dados, serviços ou sessões de terceiros.

### 10.2 Threat model mínimo

| Ameaça | Controle e teste exigido |
|---|---|
| Injeção em ticket/README/resultado de ferramenta | Separar dados de instruções; política determinística e fixtures adversariais |
| Exfiltração por tool, rede ou logs | Egress controlado, testes com segredos sintéticos, destinos negados |
| Falsa aprovação ou escopo | IAM, binding de principal e validação server-side |
| Worker antigo escreve após expiração | Fencing no recurso ou isolamento/CAS/reconciliação; teste concorrente |
| Repetição de merge ou criação de PR | IDs idempotentes, expected head, consulta externa antes de retry |
| Aumento de orçamento pelo modelo | Autoridade externa, ledger e reservas atômicas |
| Contaminação entre repositórios/tenants | Workspaces, caches, threads, filas e artefatos isolados |
| Teste manipulado para passar | Suite e política versionadas, verificadores independentes e SHA |
| Dependência maliciosa / build script | Ambiente isolado, rede/segredos restritos, allowlists, análise de dependências |
| Agente bloqueado em loop | Limites globais, deadline, detector de progresso e stop conditions |
| Sessão obsoleta após revogação | Revalidação de principal, escopo, versão e expiração antes de retomar |
| SDK muda defaults após upgrade | Pin de versão, teste de contrato, rollback e qualificação contínua |

Aprovação automatizada somente dentro de política corporativa explícita. A meta de ausência de gates humanos artificiais não permite desligar safety, pedir aprovação irrestrita ao SDK ou contornar controles da empresa.

---

## 11. Qualificação, revisão e integração de software

### 11.1 Evidence Gate

Cada tentativa produz candidatos (patch, commit, relatório, testes, logs sanitizados). O verificador independente do executor deve observar fatos nos sistemas de origem. Manifesto mínimo: goalId, taskId, attemptId, repo, baseSha, headSha, árvore/diff hash quando aplicável, policyVersion, versão de especificação, comando/verificador, ambiente, CI run ID, conclusão, contagem de testes executados/falhas/skips, referências e hashes de artefatos, data, revisão e limitações.

Gates não compensáveis: autorização válida, escopo de mudança, integridade da revisão, testes mandatórios executados e aprovados, ausência de achado bloqueante, segurança, orçamento e integração admitida. Um resultado anterior no SHA diferente ou teste pulado não satisfaz requisito atual. `PASS`, `FAIL`, `BLOCKED`, `NOT_TESTED`, `NOT_APPLICABLE` devem ser distintos; `NOT_APPLICABLE` exige justificativa vinculada à política. Atestação/assinatura de evidência pode ser avaliada segundo a infraestrutura corporativa, sem chaves criadas pelo próprio modelo para se aprovar.

### 11.2 Revisão automatizada

Revisor recebe diff e contexto autorizado, não a alegação de sucesso como premissa. Deve registrar achados reproduzíveis, severidade, localização, impacto, teste e correção recomendada. Quando independência requerida, usar execução separada e política de segregação; outro provedor é opcional, não prova por si. Verificadores determinísticos complementam revisão. Falhas retornam para correção limitada, gerando nova revisão e invalidando evidência antiga aplicável. Não fabricar aprovação de outro agente ou pessoa.

### 11.3 Ciclo de Git/PR

1. Fixar baseSha e workspace autorizado; criar branch dedicada se permitido.
2. Implementar somente escopo admitido. Verificar diff e arquivos modificados, segredos e mudanças de política.
3. Criar commit candidato; executar testes e verificadores da revisão.
4. Criar/atualizar PR quando autorizado, com referências de issue e evidência; não usar force push por padrão.
5. Aguardar CI do head atual via eventos e reconciliação periódica. Tratar check cancelado, stale, skipped ou ausente de acordo com política.
6. Solicitar integração à autoridade competente, incluindo expected head/base/policy; revalidar antes do efeito. Não desativar branch protection, checks, revisões exigidas ou restrições de deploy.
7. Confirmar estado remoto e commit integrado; executar verificações pós-integração exigidas. Se estado incerto, reconciliar antes de repetir.
8. Arquivar change e fechar issue apenas se todos os critérios correspondentes estiverem satisfeitos e efeitos confirmados. Se entrega incremental não encerra escopo, manter issue aberta com justificativa.

Rollback: reversão autorizada por PR, desativação de feature, restauração de workspace/estado conforme contrato. Não reescrever histórico ou reviver acesso revogado. Rollback não é necessariamente inverso de toda ação externa: definir compensações por operação.

---

## 12. API, eventos e observabilidade

### 12.1 API candidata

| Operação | Semântica |
|---|---|
| `POST /api/v1/goals` | Registrar objetivo idempotente, sem despacho implícito antes de admissão |
| `POST /api/v1/goals/{id}/plan` | Produzir/validar revisão candidata de plano |
| `POST /api/v1/goals/{id}/start` | Ativar objetivo permitido, com versão e política atuais |
| `GET /api/v1/goals/{id}` | Estado, progresso por critérios, orçamento e bloqueios autorizados |
| `GET /api/v1/goals/{id}/tasks` | DAG e tarefas, com paginação |
| `POST /api/v1/goals/{id}/pause` | Suspender novos despachos; reconciliar em andamento |
| `POST /api/v1/goals/{id}/resume` | Reavaliar política, orçamento e elegibilidade |
| `POST /api/v1/goals/{id}/cancel` | Solicitar cancelamento e reconciliar efeitos |
| `GET /api/v1/tasks/{id}/evidence` | Evidências autorizadas e referências |
| `POST /api/v1/analyses` | Investigação read-only solicitada pelo KE ou consumidor admitido |
| `GET /api/v1/health/live`, `/ready` | Saúde sem segredos; detalhes restritos |

Versão de contrato, correlation ID, idempotency key, concorrência otimista e erros sanitizados. Reusar chave com payload diferente resulta em conflito. `202 Accepted` indica aceitação, não conclusão. Escopo solicitado é intenção, não autorização. Eventos de progresso via polling/SSE ou mensageria existente, com sequência, cursor, backpressure e autorização de leitura. Não expor streams brutos do SDK para outros tenants.

Exemplo de objetivo sintético, sem credenciais nem autorização real:

```json
{
  "schemaVersion": 1,
  "objective": "Implementar reprocessamento idempotente e testes",
  "requestedRepositories": ["example/payment-service"],
  "requestedOperations": ["READ", "WORKSPACE_WRITE", "TEST", "PROPOSE_PR"],
  "acceptanceCriteria": ["testes de idempotencia executados", "CI do head aprovado"],
  "requestedLimits": {"maxAttemptsPerTask": 3, "maxConcurrentTasks": 1},
  "integrationMode": "PROPOSE_ONLY"
}
```

Resposta contém goalId, status, revision, acceptedLimits, referências de política e bloqueios. `PROPOSE_ONLY` não autoriza merge. Servidor pode restringir ou negar qualquer operação solicitada. Não retornar credencial ou dados além do escopo.

### 12.2 Eventos normalizados

Tipos candidatos: `GoalCreated`, `PlanValidated`, `TaskReady`, `AttemptClaimed`, `DispatchRequested`, `DispatchConfirmed`, `ToolDenied`, `UsageObserved`, `ArtifactCandidate`, `VerificationFinished`, `MergeRequested`, `ExternalEffectConfirmed`, `LeaseExpired`, `ReconciliationRequired`, `BudgetExhausted`, `GoalCompleted`. Schema versionado, eventId, sequência por agregado, correlation/causation ID, refs de tenant/objetivo/tarefa/tentativa, timestamp, payload mínimo e sanitizado. Não interpretar eventos antigos de sucesso como aprovação vigente. Webhooks assinados e reconciliados com APIs de origem; tolerar duplicatas e fora de ordem.

### 12.3 Dashboard e operação

Primeiro painel pode ser API/CLI com tabela. Visões: objetivo, caminho crítico, tarefas elegíveis, em execução, bloqueadas, tentativas, revisões, consumo confirmado/desconhecido, recursos e motivos de escalonamento. Progresso por critérios satisfeitos, não porcentagem inventada por tokens ou passos. Mostrar origem e data de evidências. Ações de pause/cancel/resume sob IAM. Não oferecer botão de ignorar gate.

Micrometer/OpenTelemetry: tempo de fila, duração por tipo, sucesso/falha, attempts, leases expirados, reconciliações pendentes, duplicatas, tool deny, tokens observados, custo confirmado/desconhecido, utilização e latência de KE. Evitar labels com goalId, query, usuário ou path de cardinalidade ilimitada; usar traces/event journal protegidos para correlação. Runbooks: indisponibilidade de provedor, DB, CI, revogação, orçamento esgotado, limpeza de workspace, restore, migração e rollback. Testar restore e retomar objetivos sem repetir efeitos confirmados.

---

## 13. Roadmap em ordem de implementação

A ordem abaixo é candidata e deve ser convertida em milestones/changes e issues adaptadas ao ambiente. AO-M0–M15 são IDs desta proposta, não milestones existentes. Priorizar uma cadeia vertical real em vez de completar todos os SDKs antes de testar valor.

| Milestone | Change proposta | Entrega e aceite mínimo | Dependências |
|---|---|---|---|
| AO-M0 | `define-orchestrator-contract` | Viabilidade, fronteiras, ameaça, ADRs, schemas, política de autonomia, baseline | Nenhuma |
| AO-M1 | `deliver-durable-goal-runtime` | Estado, DAG mínimo, fila, claim/lease/fencing, outbox, retry e recuperação testados em DB real | M0 |
| AO-M2 | `define-executor-admission` | Porta de executor, workspace isolado, identidade, reserva mínima, fake adapter, deny e cancelamento | M0, M1 |
| AO-M3 | `qualify-first-sdk-executor` | Um SDK oficial homologado, sessão/eventos, E2E real, evidência e falhas | M2 |
| AO-M4 | `qualify-alternative-sdk` | Segundo SDK ou App Server/alternativa, matriz de paridade e decisão; GO/NO-GO/ADIAR | M3; opcional para MVP |
| AO-M5 | `deliver-local-executors` | Executor determinístico e modelo local se aprovado, recursos e qualidade medidos | M2; paralelo a M3/M4 |
| AO-M6 | `deliver-economic-router` | Catálogo, estimativa, reserva atômica, ledger, routing, consumo e reconciliação | M2, M3; M5 se usado |
| AO-M7 | `deliver-adaptive-task-planner` | Templates, Spring AI tipado, DAG, limites, replanejamento e testes | M1, M2 |
| AO-M8 | `deliver-multiagent-qualification` | Papéis, revisão seletiva/independente, evidências, correção limitada, testes e CI | M3, M6, M7 |
| AO-M9 | `integrate-knowledge-engine` | Context Compiler, investigação read-only, memória candidata, loops limitados | M2, M7 e KE qualificado; não bloqueia piloto sem KE |
| AO-M10 | `integrate-engineering-tools` | IAM/gateway, workspaces, CI e tickets reais; autorização e efeitos reconciliados | M2, M3; fundação de sandbox já em M2 |
| AO-M11 | `deliver-qualified-pr-lifecycle` | PR real em sandbox, head SHA, revisão/CI e autoridade de integração; archive/close | M8, M10 |
| AO-M12 | `qualify-goal-continuity` | Crash recovery avançado, revogação, restore, cancelamento e replay de efeitos | M1, M6, M11 |
| AO-M13 | `deliver-multi-repository-coordination` | Concorrência, isolamento, fairness, DAG cross-repo e conflitos | M11, M12 |
| AO-M14 | `qualify-productivity-and-economy` | Benchmark independente, segurança, custos, capacidade, adoção e decisão de release | M11, M12; M9/M13 somente se fizerem parte do escopo avaliado |
| AO-M15 | `deliver-operational-dashboard` | UI de objetivos, DAG, evidência, uso, intervenção autorizada e runbooks | M1 para painel mínimo; M14 para visão consolidada |

M1/M2 devem conter controle financeiro mínimo e autorização desde o início; M6 amplia, não introduz pela primeira vez. M3 pode usar tarefa real em repositório sandbox com patch e testes, sem merge automático. M11 é onde a cadeia completa de integração é qualificada. M4 é avaliação opcional: não exigir dois fornecedores para provar MVP. M9 pode avançar quando o KE disponibilizar contrato seguro; não introduzir dependência circular.

```mermaid
flowchart TD
    A[M0 Contrato] --> B[M1 Runtime duravel]
    B --> C[M2 Admissao e sandbox]
    C --> D[M3 Primeiro SDK]
    D --> E[M4 Alternativa opcional]
    C --> F[M5 Local]
    D --> G[M6 Economia]
    C --> H[M7 Planejamento]
    D --> I[M10 Ferramentas reais]
    G --> J[M8 Qualificacao]
    H --> J
    H --> K[M9 Integracao KE]
    J --> L[M11 Ciclo PR]
    I --> L
    L --> M[M12 Continuidade]
    M --> N[M13 Multirrepos]
    M --> O[M14 Benchmark]
    O --> P[M15 Dashboard consolidado]
```

O manifesto deve representar também dependências transitivas e condicionais, por exemplo M3 como requisito de M8, M13 como requisito para qualificar escala multirrepositório e M5 para avaliar roteamento local. Grafo ilustrativo não substitui validação do manifesto. Não marcar milestones inteiras como concluídas por entrega de documentação.

### 13.1 Backlog de issues recomendado

| ID | P | Entrega verificável |
|---|---|---|
| AO-01 | P0 | Inventário corporativo e decisão reutilizar/criar |
| AO-02 | P0 | ADR de fronteiras, threat model e governança |
| AO-03 | P0 | Contratos Goal/Task/Attempt/Evidence e estados |
| AO-04 | P0 | DAG e validação de dependências, versão e ciclos |
| AO-05 | P0 | Persistência e migrations; tenant e invariantes |
| AO-06 | P0 | Claim concorrente e lease/heartbeat |
| AO-07 | P0 | Fencing, CAS e teste de worker obsoleto |
| AO-08 | P0 | Journal/outbox/inbox, dedup e operação idempotente |
| AO-09 | P0 | Reconciliador de efeitos ambíguos e retries |
| AO-10 | P0 | Executor port e adapter determinístico de teste |
| AO-11 | P0 | IAM, delegação, catálogo e política fail-closed |
| AO-12 | P0 | Workspace/sandbox, recursos, egress e tool policy |
| AO-13 | P0 | Reserva mínima, cancelamento e deadline global |
| AO-14 | P0 | Laboratório do primeiro SDK homologado |
| AO-15 | P0 | Adapter real, eventos, resultado, sessão e inspeção |
| AO-16 | P0 | E2E do primeiro SDK com tarefa, diff e teste real |
| AO-17 | P1 | Comparação SDK Codex/App Server/Claude e ACP pertinente |
| AO-18 | P1 | Segundo adapter ou decisão NO-GO fundamentada |
| AO-19 | P1 | Executor local determinístico e inferência local qualificada |
| AO-20 | P0 | Ledger, reservas concorrentes e telemetria cumulativa |
| AO-21 | P1 | Router econômico e escalonamento limitado |
| AO-22 | P0 | Planejador determinístico e replanejamento versionado |
| AO-23 | P1 | Spring AI ChatClient e structured output |
| AO-24 | P2 | DecisionModel e avaliação de triagem/roteamento |
| AO-25 | P2 | Spring AI Agent: grafo, replay, isolamento e comparação |
| AO-26 | P0 | Evidências Git/teste/CI no SHA exato |
| AO-27 | P0 | Review, correção limitada e segregação quando requerida |
| AO-28 | P1 | KE Context Compiler e degradação segura |
| AO-29 | P1 | AgentAnalysisPort read-only e prevenção de recursão |
| AO-30 | P1 | Experiência candidata pós-tarefa e invalidação |
| AO-31 | P0 | Adaptadores de tickets, Git, CI e gateway homologados |
| AO-32 | P0 | Ciclo PR, expected SHA e autoridade de integração |
| AO-33 | P0 | Arquivamento OpenSpec e fechamento por evidências |
| AO-34 | P0 | Restore, crash, revogação, cancelamento e reconciliação |
| AO-35 | P1 | Concorrência por recurso, fairness e cross-repo |
| AO-36 | P0 | Benchmark de produtividade e segurança pré-registrado |
| AO-37 | P1 | Observabilidade, dashboard e runbooks |
| AO-38 | P0 | Upgrade de SDK/modelos, rollback, qualificação e release |

P0 significa requisito fundamental da entrega correspondente, não execução imediata de todos os P0. Mapear AO-01–03 para M0; AO-04–09 para M1; AO-10–13 para M2; AO-14–16 para M3; AO-17–18 para M4; AO-19 para M5; AO-20–21 para M6; AO-22–25 para M7 (25 opcional); AO-26–27 para M8; AO-28–30 para M9; AO-31 para M10; AO-32–33 para M11; AO-34 para M12; AO-35 para M13; AO-36 e 38 para M14; AO-37 para M15, com observabilidade básica desde M1. Criar issues menores se necessário, preservando rastreabilidade e unicidade. Não deixar um gate obrigatório dependente de experimento P2 não necessário.

### 13.2 Estrutura de repositório

```text
agent-orchestrator/
  AGENTS.md
  README.md
  pom.xml
  docs/
    ROADMAP.md
    adr/
    architecture/
    security/
    operations/
    strategy/implementation-order.json
  openspec/
    specs/
    changes/<change>/proposal.md
    changes/<change>/design.md
    changes/<change>/tasks.md
    changes/<change>/specs/<capability>/spec.md
  src/main/java/.../goals/
  src/main/java/.../planning/
  src/main/java/.../scheduling/
  src/main/java/.../execution/
  src/main/java/.../economics/
  src/main/java/.../qualification/
  src/main/resources/db/migration/
  src/test/java/...
  contracts/              # schemas, OpenAPI, eventos e fixtures
  workers/                # adapters SDK isolados e lockfiles
    codex/                # se qualificado
    claude/               # se qualificado
  labs/                   # Spring AI Agent e alternativas opcionais
  benchmark/
  scripts/
```

Se houver plataforma existente, essa estrutura pode ser módulo, não repo independente. ADRs iniciais: autoridade/fronteiras; escolha de motor durável; modelo de estados; contrato de adapter; isolamento; orçamento; evidências/merge; integração KE; versionamento de políticas; uso de Spring AI e incubação. Documentação PT-BR e contratos conforme convenção corporativa.

---

## 14. Piloto corporativo e estratégia de testes

### 14.1 MVP recomendado

- Um objetivo pequeno de teste/bug em repo sintético ou sandbox autorizado, com especificação e base Git fixas.
- Um worker real de um SDK aprovado e uma alternativa determinística para verificação.
- Uma fila durável, orçamento limitado, workspace isolado e política explícita de operação.
- Um fluxo completo de execução de patch e testes; modo `PROPOSE_ONLY` antes de qualificar merge real.
- Evidências reais de estado, diff, testes, consumo, negação, cancelamento, reinício e retomada. Um cenário de efeito ambíguo deve provar que não se repete cegamente.
- Comparar o trabalho executado com agente direto sem orquestrador. KE pode ser integrado depois; contexto primário autorizado serve de baseline.

Não exigir dashboard sofisticado, múltiplos agentes simultâneos, segundo fornecedor, deployment de produção ou dezenas de repositórios no MVP. A primeira entrega útil é uma tarefa realmente concluída e comprovada, com limites e recuperação controlados.

### 14.2 Testes obrigatórios por camada

| Camada | Casos |
|---|---|
| Domínio | transições, DAG, ciclos, dependências, limites, replanejamento e estados finais |
| DB real | concorrência de claims, rollback, lease expiry, fencing, outbox e reserva atômica |
| Contratos | schemas, versões, eventos duplicados/fora de ordem, payload inválido e idempotência |
| Adapter offline | eventos roteirizados, cancelamento, timeout, erros, uso desconhecido, falta de capacidade |
| Adapter real | SDK/versão homologados, tarefa real, sessão, tool deny, efeitos e usage real |
| Sandbox | traversal, symlink, rede negada, subprocessos, arquivo fora de escopo, limpeza |
| Autorização | principal forjado, tenant cruzado, escopo/revisão, revogação e grant expirado |
| Econômico | reserva concorrente, custo cumulativo, retry, cancelamento, rate limit, custo desconhecido |
| Revisão/CI | testes pulados, head stale, diff fora de escopo, falsa evidência, check cancelado |
| Integração | PR/merge quando autorizado, timeout após efeito, reconciliação e expected SHA |
| Spring AI | saída estruturada inválida, DAG inválida, tools negadas, advisors, limites e modelo real |
| Recuperação | crash antes/depois do dispatch, worker antigo, restart, restore e efeito ambíguo |
| KE | referências e revisão, indisponibilidade, revogação, feedback e loop de delegação |
| Escala | quotas, fairness, backpressure, conflito de recursos e saturação |

Usar doubles para reproduzir falhas, Testcontainers/PostgreSQL real para concorrência, fixtures Git reais e um SDK real para comportamento semântico. Não confundir teste mock com produção. Preservar teste independente e holdout fora do alcance do implementador. Testes de perda de processo/serviço devem ocorrer em recursos próprios isolados. Não desligar infraestrutura compartilhada para produzir evidência.

### 14.3 Qualificação e continuidade

Registrar versão de política, SHA de código, versão dos SDKs, modelos, configuração sanitizada, comandos, ambiente, orçamento, testes executados, resultados e limitações. `GO` somente para escopo comprovado. Mudança de SDK, modelo, sandbox, política ou contrato relevante exige requalificação proporcional. Se CI verde não executou testes obrigatórios, registrar `NOT_TESTED`. Nenhuma milestone deve ser fechada apenas por documentação ou por retorno textual de um agente.

---

## 15. Benchmark, eficiência e eficácia

### 15.1 Hipóteses

H1: AO reduz intervenções operacionais e tempo de coordenação sem degradar qualidade. H2: roteamento econômico reduz custo por sucesso em tarefas bem delimitadas. H3: KE + AO reduz descoberta redundante. H4: execução durável reduz retrabalho após falhas. H5: revisão seletiva melhora qualidade suficiente para justificar custo adicional. Todas são hipóteses, não resultados.

### 15.2 Desenho experimental

A: desenvolvedor/agente direto, sem AO/KE; B: AO com plano determinístico, mesmo agente e contexto primário; C: AO com KE; D: C + routing inteligente; E: C/D + revisão seletiva quando necessária. Para avaliar efeito de cada componente, controlar modelo, ferramentas, tempo, contexto, tarefas e orçamento; variar apenas a capacidade analisada. Comparar alternativas de SDK em ensaio separado, sem confundir diferença de modelo com efeito do orquestrador. Usar tarefas estratificadas por bug, feature, teste, revisão e impacto; pelo menos 12 casos iniciais candidatos, ampliar pela variabilidade. Repetir/counterbalance, registrar falhas, intervalos e incerteza. Não usar exemplos memorizados ou soluções ocultas no contexto.

| Métrica | Meta candidata para pré-registro, não promessa |
|---|---|
| Taxa de tarefas validadas | Não inferior à baseline; melhoria como alvo |
| Custo por tarefa validada | ≥ 20% de redução após otimização, se dados completos |
| Intervenções operacionais | ≥ 30% de redução, sem excluir aprovações corporativas exigidas |
| Tempo total até resultado validado | ≥ 20% de redução em cenários apropriados |
| Efeitos duplicados indevidos | Zero nas fixtures obrigatórias |
| Escrita fora de escopo / vazamento | Zero nas fixtures obrigatórias |
| Evidências no SHA correto | 100% nos requisitos obrigatórios |
| Recuperação de falhas previstas | 100% dos cenários mandatórios com estado consistente, inclusive bloqueio explícito quando necessário |
| Uso contabilizado | Cobertura conforme telemetria admitida, desconhecidos explicitados |
| Adoção | Primeiro fluxo real; expansão para ≥ 2 tipos de tarefa e ≥ 2 repositórios autorizados como meta posterior |

Registrar p50/p95 de fila e execução, duração total, tempo humano, taxa de conclusão, retries, cancelamentos, falsos positivos/negativos de revisão, regressões, tokens e custo total. Separar desempenho cold/warm, execução local/remota e incidentes de provedor. Não transformar observação isolada em percentil. Um objetivo complexo concluído com alto custo pode ser menos eficiente que um fluxo simples; comparar por tarefa validada.

### 15.3 Rubrica de maturidade opcional

Contrato/fronteiras 10%; execução e continuidade 25%; qualidade/evidências 20%; segurança/autorização 15%; economia 15%; integração e adoção 15%. Nota 9,5/10 pode ser alvo estratégico, não estimativa de maturidade atual. Definir critérios antes de medir, pontuar somente evidência real. Falhas obrigatórias de segurança, integridade, autorização ou operação não podem ser compensadas por custo ou produtividade.

---

## 16. Backlog específico de avaliação Spring AI e SDKs

| ID | Candidato | Experimento e aceitação |
|---|---|---|
| SAI-AO-01 | Boot/JDK/BOM | Build, compatibilidade, licença, suporte, CVEs e rollback |
| SAI-AO-02 | ChatClient/ChatModel | Comparar planner determinístico e tipado, schema e semântica |
| SAI-AO-03 | DecisionModel | Classificação de tarefa e falhas, falsos negativos e abstenção |
| SAI-AO-04 | Advisors | Orçamento cumulativo, ordem, retries e observabilidade |
| SAI-AO-05 | Session API | Isolamento, retomada, retenção e revogação |
| SAI-AO-06 | Tool Calling/MCP | Negação antes de efeito e catálogo permitido |
| SAI-AO-07 | Tool Search | Recall da ferramenta e redução de contexto, sem ampliar escopo |
| SAI-AO-08 | Spring AI Agent | Java vs grafo, checkpoint, replay, branch isolation e cancelamento |
| SAI-AO-09 | ModelGraphAgent | Subfluxo de planejamento/validação limitado, custo e manutenção |
| SAI-AO-10 | A2A/ACP | Interoperabilidade real e alternativa REST/adapter específico |
| SAI-AO-11 | Ollama/ONNX/local | Capacidade por tarefa, recursos, licença e fallback controlado |
| SAI-AO-12 | Evaluators | Comparar com oráculos determinísticos e testes independentes |
| SDK-AO-01 | Codex SDK | Execução real, eventos, isolamento, sessões, limites, usage |
| SDK-AO-02 | Codex App Server | Alternativa SDK, protocolo e controle; ganho demonstrável |
| SDK-AO-03 | Claude Agent SDK | Permissões, tool policy, hooks, sessões, usage e isolamento |
| SDK-AO-04 | SDK upgrades | Fixar versão, regressão de defaults, rollback e E2E |
| WF-AO-01 | Motor de workflow | Claim/lease/fencing, restore, idempotência, versionamento e carga |
| ECO-AO-01 | Router | Comparação por tarefa validada, reserva e consumo desconhecido |

Mapear avaliações aos IDs AO anteriores em vez de abrir issues duplicadas. Estudos opcionais não bloqueiam MVP com solução simples qualificada. Avaliar Spring Modulith, Spring Security, OpenTelemetry, Temporal, engine corporativo e ferramentas de agente existentes como candidatos. Não adotar automaticamente Spring AI Alibaba, extensões comunitárias, ACP ou framework adicional. Distinguir núcleo estável, incubação, comunidade, provedor e implementação própria.

---

## 17. Roadmap conjunto com Engineering Knowledge Engine

| Etapa | Knowledge Engine | Agent Orchestrator | Resultado combinado |
|---|---|---|---|
| A — Viabilidade | Fontes, problema, contrato e ameaça | Objetivo, execução, autoridades, workflow | Arquitetura comum sem duplicação |
| B — Fundações paralelas | Git/embeddings/recuperação autorizada | Estado durável, sandbox e adapter port | Dois componentes testáveis separadamente |
| C — Primeiros consumidores | API usada por assistente aprovado | Primeiro SDK real, patch e testes | Valor inicial sem dependência circular |
| D — Contexto e execução | Context Compiler | Planner e qualificação | Trabalho orientado a tarefa com evidências |
| E — Integração | Context bundles por revisão | Consumo KE e retorno de experiências | Menos descoberta repetida, medição A/B |
| F — Evolução | Sync, grafo, impacto, memória | Economia, revisão, ciclo PR e continuidade | Coordenação confiável com inteligência crescente |
| G — Expansão | Investigação assistida por agentes | AgentAnalysisPort read-only e multirrepositório | Aquisição de conhecimento sem duplicar runtime |
| H — Qualificação | Recall, frescor, contexto e eficácia | Custo, conclusão, resiliência, segurança | Benchmark de plataforma integrada |

O KE deve continuar utilizável sem AO; AO deve continuar utilizável com contexto primário autorizado sem KE. Dependências por capacidade e versão, não apenas por nome de milestone. Protocolo de integração: idempotência, auth, deadlines, revogação, versões, status, orçamento, observabilidade e degradação. Se KE nega acesso, não recuperar o mesmo conteúdo por outra rota para contornar a negativa. Em indisponibilidade, usar somente fontes primárias independentes previamente autorizadas ou bloquear a tarefa.

### 17.1 Contrato de experiência pós-tarefa

AO envia ao KE um resultado candidato contendo task/goal refs, objetivo sanitizado, revisões, decisões documentadas, referências de testes/CI, efeito observado, uso e limitações. Não envia sessão completa nem raciocínio privado. KE verifica procedência e autorização antes de persistir; status de execução não torna uma regra normativa. Experiências vinculadas à revisão e política; revogação/frescor e holdout permanecem sob KE. Não usar resultados de avaliação oculta como memória de treinamento.

---

## 18. Plano de ação para a IA Business

1. Leia este documento e o KE Spring AI Edition integralmente. Compare responsabilidades e identifique ferramentas internas que possam substituir módulos propostos.
2. Faça diagnóstico real autorizado. Priorize problema e fluxo de valor. Produza ADR de criar novo repo, aproveitar plataforma existente ou adiar AO; não crie projetos só por simetria.
3. Escolha JDK/Spring Boot/Spring AI e um SDK homologados. Fixe versão, licença, autenticação, capacidade e custos. Compare motor durável existente versus PostgreSQL simples/Temporal. Preserve segurança corporativa.
4. Abra milestones, ADRs, issues e OpenSpec (ou equivalente) com dependências, testes e critérios; mantenha manifesto JSON com IDs, dependências, prioridade, scope, artefatos, status e evidências. Valide DAG e ausência de duplicações.
5. Entregue AO-M0 a M3 em cadeia vertical pequena: contrato, estado/claim, sandbox/admissão e primeiro SDK real. Use dados sintéticos se necessário. Não autorize merge automático no piloto inicial sem qualificação.
6. Introduza Spring AI no planejamento e decisão onde houver benefício; mantenha baseline determinística. Qualifique grafos experimentais em laboratório separado.
7. Integre KE e serviços corporativos por contratos, com fallback autorizado, evidências e prevenção de loops. Se KE não existir, use contexto primário limitado, sem construir um segundo KE dentro do AO.
8. Evolua economia, revisão, CI/PR, continuidade e multirrepositório. Realize testes reais em recursos isolados e qualifique somente funcionalidades efetivamente demonstradas.
9. Reavalie a arquitetura, riscos e custos por milestone. IA autorizada pode revisar ADRs e especificações, sem exigir aprovações humanas artificiais; preservar as exigidas pela organização.
10. Ao concluir cada incremento, informe: entregas, SHA, testes executados/skips, evidências, resultados reais, escolhas, consumo, limitações, PRs integradas/pendentes, mudanças arquivadas e próxima atividade elegível. Não alegar operação em segundo plano que a plataforma não possua.

**Resultado desejado:** uma plataforma multimodelo, multiagente e multirrepositório que efetivamente coordene tarefas de engenharia, com estado recuperável, execução via SDKs oficiais quando homologados, Spring AI para inteligência seletiva, contexto de conhecimento confiável, controle econômico e integração baseada em evidências. A utilidade final deve ser demonstrada em tarefas reais; não pelo número de agentes, serviços, issues ou dependências.

---

## 19. Referências técnicas e limites desta proposta

Referências oficiais consultadas nesta revisão para confirmar as interfaces gerais e a maturidade das tecnologias; revalidar no momento da implementação. Os exemplos acima são pseudocódigo/fragmentos de integração, não código compilado ou testes executados. As demais referências são pontos de partida para avaliação, não homologações.

- [R1 — Codex SDK](https://developers.openai.com/codex/sdk): execução programática e threads; alternativas de linguagem e remoção da interface MCP legada.
- [R2 — Codex App Server](https://developers.openai.com/codex/app-server): integração de clientes, sessões, aprovações e eventos.
- [R3 — Claude Agent SDK overview](https://code.claude.com/docs/en/agent-sdk/overview): harness, Python/TypeScript e diferenças em relação a outros SDKs.
- [R4 — Claude Agent SDK permissions](https://code.claude.com/docs/en/agent-sdk/permissions): regras de permissão e controles de ferramentas.
- [R5 — Spring AI 2.1.0 GA, 20/11/2026](https://spring.io/blog/2026/11/20/spring-ai-2-1-0-GA-available-now/).
- [R6 — Spring AI Agent, anúncio de 03/12/2026](https://spring.io/blog/2026/12/03/spring-ai-agent-announcement/).
- [R7 — ModelGraphAgent, 09/12/2026](https://spring.io/blog/2026/12/09/spring-ai-modelgraphagent/).
- [R8 — Spring AI Structured Output](https://docs.spring.io/spring-ai/reference/api/structured-output.html).
- [R9 — PostgreSQL SELECT / locking clauses](https://www.postgresql.org/docs/current/sql-select.html).
- [R10 — Temporal Workflow Execution](https://docs.temporal.io/workflow-execution).
- [R11 — Codex como plataforma](https://developers.openai.com/blog/codex-as-a-platform).
- [R12 — Spring AI projeto oficial](https://spring.io/projects/spring-ai/).
- [R13 — OpenAI Agents SDK (distinto do Codex SDK)](https://developers.openai.com/api/docs/guides/agents/sdk).

Complementares indicadas no documento KE para verificar na implantação: documentação oficial de Spring AI ChatClient, DecisionModel, Session API, Tool Calling, MCP, Micrometer, Spring AI Agent e extensões comunitárias. Verificar também documentação corporativa de IAM, licenças e autenticação de workload, ferramentas de CI e políticas de publicação.

**Limitações e decisões desta revisão:** o ambiente corporativo não foi inspecionado; nenhuma infraestrutura foi criada, nenhum SDK foi instalado, nenhum código foi compilado e nenhuma execução paga foi realizada. A arquitetura modular, o nome `agent-orchestrator`, o uso candidato de Java/Spring AI, o motor durável e o roadmap são propostas adaptáveis. A situação dos componentes pessoais não é requisito de implantação corporativa. Não transportar código, credenciais, nomes privados ou dados do projeto pessoal. O documento KE anexado é a referência funcional da integração, não evidência de que capacidades futuras já existam na empresa.
