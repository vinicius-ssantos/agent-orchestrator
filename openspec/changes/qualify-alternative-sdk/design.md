# Design - AO-M4

## Dependencias
AO-M3. Opcional; decisão NO-GO/ADIAR legítima.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-17 #17
Comparar interfaces oficiais, autenticação, ferramentas, sessão, streaming, observabilidade, sandbox, custos e cancelamento; ACP/A2A se pertinentes.
Aceite: Matriz de paridade por capacidade e versão, testes de contrato; NO-GO se não suportado, sem segundo scheduler.

### AO-18 #18
Implementar alternativa somente por benefício e autorização; handoff por artefatos versionados, não sessão privada.
Aceite: Tarefa e cancelamento reais autorizados, retomada sem duplicação; ou NO-GO/ADIAR documentado; não bloqueia MVP.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
