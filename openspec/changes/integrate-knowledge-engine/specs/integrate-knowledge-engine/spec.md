## ADDED Requirements

### Requirement: AO-28 KE Context Compiler e degradação segura
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Consumir bundle versionado por repo/SHA/geração e evidências; usar contexto convencional independente se KE indisponível e autorizado; negar quando escopo revogado.

#### Scenario: Qualificacao de AO-28
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Flag on/off em tarefa real, custo/tempo/descoberta, stale/denied/timeout, referências revalidadas; sem dependência circular.

### Requirement: AO-29 AgentAnalysisPort read-only e prevenção de recursão
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Receber investigações KE somente leitura; escopo, orçamento e deadline globais; depth/dedup para KE→AO→KE; claims candidatos verificáveis.

#### Scenario: Qualificacao de AO-29
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Teste de recursão, permissão revogada, fonte falsa, cancelamento e sem edição Git; não promover claim automaticamente.

### Requirement: AO-30 Experiência candidata pós-tarefa e invalidação
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Handoff e experiência baseada em artefatos, testes, decisões e fontes, nunca CoT privado. KE valida promoção; Session API opcional para semântica.

#### Scenario: Qualificacao de AO-30
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Comparar stateless/session, isolamento, revogação e perda de fatos; sem usar sessão como journal.
