# Design - AO-M9

## Dependencias
AO-M2, AO-M7. Contrato KE qualificado; não bloqueia piloto AO.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-28 #28
Consumir bundle versionado por repo/SHA/geração e evidências; usar contexto convencional independente se KE indisponível e autorizado; negar quando escopo revogado.
Aceite: Flag on/off em tarefa real, custo/tempo/descoberta, stale/denied/timeout, referências revalidadas; sem dependência circular.

### AO-29 #29
Receber investigações KE somente leitura; escopo, orçamento e deadline globais; depth/dedup para KE→AO→KE; claims candidatos verificáveis.
Aceite: Teste de recursão, permissão revogada, fonte falsa, cancelamento e sem edição Git; não promover claim automaticamente.

### AO-30 #30
Handoff e experiência baseada em artefatos, testes, decisões e fontes, nunca CoT privado. KE valida promoção; Session API opcional para semântica.
Aceite: Comparar stateless/session, isolamento, revogação e perda de fatos; sem usar sessão como journal.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
