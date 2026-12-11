# Design - AO-M12

## Dependencias
AO-M1, AO-M6, AO-M11.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-34 #34
Recuperação durável e reconciliação de efeitos; troca de fornecedor só se autorizado; pause/resume/cancel e backup restore.
Aceite: Injeção de falhas próprias com DB/SDK real, journal e reservas coerentes, sem efeito duplicado; custo de retomada vs reinício.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
