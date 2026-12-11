# Design - AO-M6

## Dependencias
AO-M2, AO-M3.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-20 #20
Ledger durável, reservas e reconciliação de consumo por goal/task/attempt, UsageAccumulator/Advisors e SDK usage; tentativas, reviews e retries incluídos.
Aceite: DB real com reserva concorrente, desconhecido conservador, sem dupla cobrança, sem tratar assinatura como API nem uso ausente como zero.

### AO-21 #21
Regras determinísticas e histórico de custo por sucesso antes de DecisionModel; capacidade, qualidade, disponibilidade, grants e orçamento; replan seletivo.
Aceite: Comparar regras vs modelo, zero dispatch negado, falso negativo crítico, custo total e ablação; não acionar modelo premium por padrão.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
