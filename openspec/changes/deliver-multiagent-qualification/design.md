# Design - AO-M8

## Dependencias
AO-M3, AO-M6, AO-M7.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-26 #26
Evidence Gate determinístico com refs, hash, head SHA, testes e CI; sem PASS por opinião de modelo.
Aceite: CI verde em SHA antigo não qualifica novo; fixtures de referência falsa, testes ignorados e relatório incompleto.

### AO-27 #27
Revisão especializada proporcional ao risco, independência quando exigida, limites de correção e evidência de achados; evaluators auxiliares.
Aceite: Comparar testes/static vs review seletivo, regressões, falso achado e custo; não fundir implementação e aprovação indevida.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
