## ADDED Requirements

### Requirement: AO-10 ExecutorPort e adaptador determinístico de teste
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Contrato start/events/status/cancel/inspect com capacidades e resultado; fake apenas para contrato, executor determinístico sem LLM.

#### Scenario: Qualificacao de AO-10
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Testes de eventos, cancelamento, estados desconhecidos e operação sem modelo; nenhum mock como prova SDK.

### Requirement: AO-11 IAM, delegação, catálogo e política fail-closed
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Identidade confiável externa, grants por repo/SHA/tool/action; allowlist e revalidação no despacho e egress; credencial por workload.

#### Scenario: Qualificacao de AO-11
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Negar token ausente/revogado/expirado e ferramenta não admitida; zero despacho não autorizado, sem bypass.

#### Scenario: Retomada de sessão isolada pelo grant
- **WHEN** o worker recebe uma retomada sem sessão concluída pelo mesmo grant ativo no tenant
- **THEN** a verificação inicial impede reivindicação, reserva e despacho, inclusive entre grants que compartilham orçamento
- **AND** o worker revalida o acesso antes do envio e nunca converte a retomada negada em conversa nova

### Requirement: AO-12 Workspace, sandbox, recursos e egress
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Isolar worktrees/processos, rede e credenciais; políticas SDK e tool calling efetivas; controlar hooks, skills, conteúdo não confiável.

#### Scenario: Qualificacao de AO-12
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Testes reais de tentativa de escrita fora do workspace, prompt injection, egress, recursos e cleanup próprio; nenhuma alteração compartilhada.

#### Scenario: Política de ferramentas do executor Claude
- **WHEN** a configuração declara ferramenta local, curinga, servidor sem ferramenta, referência desconhecida ou duplicidade
- **THEN** o executor recusa a inicialização sem abrir sessão
- **AND** uma requisição não pode alterar a política de ferramentas ou fornecer um caminho de sessão

#### Scenario: Checkout real e execução offline no escopo autorizado
- **WHEN** o workflow do próprio repositório qualifica o README regular do SHA do evento
- **THEN** um worktree destacado temporário confere os bytes do objeto, sem hooks, filtros, credenciais ou escrita na origem
- **AND** o executor recebe apenas o conteúdo conferido e bloqueia instruções locais, ferramentas, escrita fora do workspace e saída de rede
- **AND** a prova exige limpeza do diretório e do contêiner da execução, mesmo diante de recusa

### Requirement: AO-13 Reserva mínima, cancelamento e deadline global
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Admissão financeira antes de qualquer execução externa; reserva atômica, deadline, limite de turnos e retries; unknown não é zero.

#### Scenario: Qualificacao de AO-13
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Corrida por último orçamento, revogação, cancelamento e excesso; sem fallback pago implícito.
