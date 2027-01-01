# Fatias de código entregues em 01/01/2027

Nenhuma destas issues é encerrada por este registro. Provas de laboratório, sem modelo, SDK ou efeito externo.
“Regra” indica código testado que o serviço ainda não chama.

| Issue | Entregue | Ligado ao serviço | Falta |
|---|---|---|---|
| AO-20 | eventos de uso idempotentes por operação (V8); total desconhecido se faltar contador | não: nenhum executor grava eventos | uso real do SDK, reviews reais |
| AO-21 | histórico de consumo e sugestão (`route`) | só sugestão | mais de um executor, comparação com modelo |
| AO-23 | validação estrita de plano proposto (`PlanProposal`) | não: regra | cliente de modelo, comparação com template |
| AO-27 | limite de correções e segregação (`ReviewPolicy`) | não: regra | revisor real, medição de qualidade |
| AO-29 | barreira de recursão, prazo, repetição e escrita (`AnalysisAdmission`) | não: regra; repetição só na memória do processo | contrato KE, persistência |
| AO-30 | experiência candidata e invalidação (`Experience`) | não: regra | KE para promover, comparação com sessão |
| AO-32 | condições de integração no SHA esperado (`Integration`) | não: regra, não faz merge | Git Authority, PR real de sandbox |
| AO-33 | linha de roadmap a partir de um GO, acrescentada uma vez | `closure_gate.py --status-line` e `--roadmap` | fechamento de issue |
| AO-34 | renovação de fencing após restore | `recover` | falhas com SDK real |
| AO-35 | teto de execuções por tenant; primeiro quem está há mais tempo sem execução | `AO_MAX_RUNNING`; ordem do loop | fairness medida, carga real, ganho |
| AO-36 | agregador de execuções pareadas | `benchmark_report.py` | pré-registro e execuções |
| AO-37 | visão geral e métricas agregadas | `overview`, `/metrics` | painel visual, consumo por tarefa |
| AO-38 | SBOM CycloneDX no CI | artefato `sbom` | licenças revisadas, matriz de versões, release |
