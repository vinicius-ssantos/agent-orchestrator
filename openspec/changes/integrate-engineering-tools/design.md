# Design - AO-M10

## Dependencias
AO-M2, AO-M3.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-31 #31
MCP/tool callbacks, ToolContext não autoridade, Tool Search seletivo e revalidação; Spring Tools/OpenRewrite candidatos; integração existente primeiro.
Aceite: Fixture real de ferramentas autorizadas, catálogo revogado, egress, idempotência, comparação tokens e recall; sem permissões ampliadas.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
