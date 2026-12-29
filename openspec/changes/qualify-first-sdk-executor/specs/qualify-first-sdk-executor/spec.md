## ADDED Requirements

### Requirement: AO-14 Laboratório do primeiro SDK homologado
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Qualificar primeiro Codex SDK (ou alternativa homologada), fixar versão, auth oficial, sandbox, sessão, capacidade e uso; verificar suporte programático a goal nativo sem pressupor API.

#### Scenario: Qualificacao de AO-14
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Matriz de capacidade e fixtures offline; real somente com autorização/recursos válidos; BLOCKED se ausentes.

### Requirement: AO-15 Adapter real, eventos, resultado, sessão e inspeção
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Implementar adapter externo em TypeScript/Python/CLI oficial conforme versão qualificada; normalizar eventos e cancelamento, output/usage, sessão e inspeção.

#### Scenario: Qualificacao de AO-15
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Testes de streaming, timeout, crash e cancelamento ambíguo; RECONCILING sem novo escritor; sem transferência de credenciais.

#### Scenario: Resposta interrompida ou ambígua do executor Claude
- **WHEN** o fluxo NDJSON excede o prazo ou o limite de bytes, contém erro ou não encerra com um único resultado válido
- **THEN** o cliente não entrega resposta ou sessão como sucesso e não repete a solicitação

### Requirement: AO-16 E2E do primeiro SDK e benchmark inicial contra /goal
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Executar tarefa sandbox real com mudança, diff, testes e qualificação; benchmark inicial A /goal nativo versus B AO com mesmo Codex/modelo/base/limites, quando interface suportada.

#### Scenario: Qualificacao de AO-16
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Pré-registro antes de holdout; medir tempo/custo/qualidade e intervenção, guardar falhas; não declarar superioridade nem exigir merge automático por smoke.
