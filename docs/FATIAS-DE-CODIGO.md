# Fatias de código entregues em 01/01/2027

Atualizado depois do PR #70 com a ligação ao serviço. Nenhuma destas issues é encerrada por este registro. Provas de laboratório, sem modelo, SDK ou efeito externo.
“Regra” indica código testado que o serviço ainda não chama.

| Issue | Entregue | Ligado ao serviço | Falta |
|---|---|---|---|
| AO-20 | eventos de uso idempotentes por operação (V8); total desconhecido se faltar contador | o executor Claude grava um evento por pergunta; `export` mostra `usageEvents` | eventos de reviews e advisors, uso real do SDK |
| AO-21 | histórico de consumo e sugestão (`route`) | só sugestão | mais de um executor, comparação com modelo |
| AO-23 | validação estrita de plano proposto (`PlanProposal`) | `propose` | cliente de modelo, comparação com template |
| AO-27 | limite de correções e segregação (`ReviewPolicy`) | `review`; achados e correções são informados pelo operador | revisor real, registro das rodadas, medição de qualidade |
| AO-29 | barreira de recursão, prazo, repetição e escrita; pedidos vistos no banco (V9) | `analyze`, sem reservar orçamento nem executar análise | contrato KE, executor da análise |
| AO-30 | experiência candidata persistida e invalidação (V9) | `experience` e `invalidate` | KE para promover, invalidação automática, comparação com sessão |
| AO-32 | condições de integração no SHA esperado (`Integration`) | `integration`, sempre com autoridade negada; dados informados pelo operador | Git Authority, leitura do PR, PR real de sandbox |
| AO-33 | linha de roadmap a partir de um GO, acrescentada uma vez | `closure_gate.py --status-line` e `--roadmap` | fechamento de issue |
| AO-34 | renovação de fencing após restore | `recover` | falhas com SDK real |
| AO-35 | teto de execuções por tenant; primeiro quem está há mais tempo sem execução | `AO_MAX_RUNNING`; ordem do loop | fairness medida, carga real, ganho |
| AO-36 | agregador de execuções pareadas | `benchmark_report.py` | pré-registro e execuções |
| AO-37 | visão geral e métricas agregadas | `overview`, `/metrics` | painel visual, consumo por tarefa |
| AO-38 | SBOM CycloneDX no CI | artefato `sbom` | licenças revisadas, matriz de versões, release |

## PR em ordem (01/01/2027)

| Issue | Entregue | Ligado ao serviço | Falta |
|---|---|---|---|
| AO-11 | worker exige a identidade do CAP | sim, com `AO_CAP_*` | instância real do CAP e prova ponta a ponta |
| AO-12 | checkout descartável por SHA (`Workspace`) | não: regra | executor que o use, workspace real autorizado, política do SDK |
| AO-16 | pré-registro do benchmark | `benchmark_report.py` | SDK autenticado, cota e execuções |
| AO-19 | preflight de modelo local | não: regra | hardware, Ollama e comparação |
| AO-24 | comparação regra × modelo sobre casos rotulados | `decision_report.py` | casos reais e execuções do modelo |
| AO-31 | catálogo revogável de ferramentas | não: regra, só em memória | ferramentas reais, egress e idempotência |

Atualização do AO-12: `WorkspaceCheck` é um runner somente de leitura para o executor sob admissão, que confere um arquivo num SHA exato. O serviço ainda não o seleciona: isso exige uma ferramenta nova no grant (migração e comando) e um repositório real autorizado.

Atualização do AO-28: a recusa do KE passou a ter teste. Continuam pendentes a medição de custo, tempo e descoberta em tarefa real, a revalidação das referências contra o repositório e o grant real do KE.

Atualização do AO-31: o catálogo passou a ser persistido (V10) e operável por `tool-admit`, `tool-check` e `tool-revoke`. Faltam ferramentas reais, um executor que o consulte, egress e idempotência.
