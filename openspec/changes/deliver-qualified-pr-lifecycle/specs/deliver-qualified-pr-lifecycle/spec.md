## ADDED Requirements

### Requirement: AO-32 Ciclo PR, expected SHA e autoridade de integração
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Coordenação de branch, PR, CI, review e merge via Git Authority ou política existente; integração expected head SHA, sem alterar proteções.

#### Scenario: Qualificacao de AO-32
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** PR real sandbox, head drift e deny; merge/deploy separado de autorização de execução; rollback e reconciliação.

### Requirement: AO-33 Arquivamento OpenSpec e fechamento por evidências
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Arquivar somente changes qualificadas, fechar issues e atualizar roadmap com verificador de evidências, GO/NO-GO/ADIAR.

#### Scenario: Qualificacao de AO-33
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Teste de mudança incompleta, CI stale, merge ausente e referência inválida; manter issue aberta se requisito não satisfeito.
