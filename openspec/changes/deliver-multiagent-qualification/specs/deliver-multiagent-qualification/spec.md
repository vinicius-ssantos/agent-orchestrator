## ADDED Requirements

### Requirement: AO-26 Evidências Git, testes e CI no SHA exato
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Evidence Gate determinístico com refs, hash, head SHA, testes e CI; sem PASS por opinião de modelo.

#### Scenario: Qualificacao de AO-26
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** CI verde em SHA antigo não qualifica novo; fixtures de referência falsa, testes ignorados e relatório incompleto.

#### Scenario: Vínculo do diff com a execução
- **WHEN** faltar o vínculo do PR ao job, mudar a tentativa durante a leitura ou divergir o hash de um arquivo autorizado
- **THEN** a verificação SHALL bloquear sem emitir qualificação nem alterar o PR.

#### Scenario: Mudança do PR ou da base revisada
- **WHEN** o PR fechar, entrar em rascunho ou a base dos jobs divergir da revisão ou da referência atual de main
- **THEN** o gate SHALL recusar a evidência mesmo se os cinco jobs anteriores forem bem-sucedidos.

### Requirement: AO-27 Review, correção limitada e segregação
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Revisão especializada proporcional ao risco, independência quando exigida, limites de correção e evidência de achados; evaluators auxiliares.

#### Scenario: Qualificacao de AO-27
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Comparar testes/static vs review seletivo, regressões, falso achado e custo; não fundir implementação e aprovação indevida.
