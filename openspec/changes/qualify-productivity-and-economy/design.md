# Design - AO-M14

## Dependencias
AO-M11, AO-M12. M9/M13/M5 conforme variantes avaliadas; M4 opcional.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-36 #36
Pré-registrar A /goal, B AO Codex, C +KE, D multimodelo, E paralelização/review; ablações adicionais de planner. Comparar mesmo modelo/base/limites e qualidade; métricas custo/tempo/tokens/descoberta/intervenção e recovery.
Aceite: Holdout independente, falhas incluídas, incerteza, zero violações obrigatórias; metas candidatas −30% tempo/tokens, −40% descoberta, −50% intervenção, −25% custo/sucesso; qualidade não inferior. NO-GO/ADIAR se não demonstrado.

### AO-38 #38
Matriz de versões e regressões de autenticação, sandbox, sessões e eventos; compatibilidade Spring AI/BOM/JDK; decisão por capability, feature flags e rollback.
Aceite: CI, fixtures e E2E autorizados no SHA, SBOM/licenças, rollback, sem snapshot obrigatório; release só após evidência.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
