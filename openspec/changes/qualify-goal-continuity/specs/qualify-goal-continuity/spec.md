## ADDED Requirements

### Requirement: AO-34 Restore, crash, revogação, cancelamento e handoff
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Recuperação durável e reconciliação de efeitos; troca de fornecedor só se autorizado; pause/resume/cancel e backup restore.

#### Scenario: Qualificacao de AO-34
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Injeção de falhas próprias com DB/SDK real, journal e reservas coerentes, sem efeito duplicado; custo de retomada vs reinício.
