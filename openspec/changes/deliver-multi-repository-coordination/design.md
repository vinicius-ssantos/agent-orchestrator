# Design - AO-M13

## Dependencias
AO-M11, AO-M12.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-35 #35
DAG cross-repo, leases por recurso, workspaces independentes, fairness e limites; replanejar se contrato/base muda.
Aceite: Carga real com workers concorrentes, isolamento, conflito e invalidação; medir speedup, overhead e qualidade.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
