# Governanca de engenharia
- Toda decisao, edicao, implementacao, revisao e teste pode ser executado por IA autorizada. Nenhuma aprovacao humana obrigatoria adicional, CODEOWNERS humano ou espera manual como regra interna.
- Autoridades externas, politicas corporativas, autorizacao, orcamento, isolamento, revogacao, Git Authority e protecao vigente prevalecem. Nao contornar negacao; registrar BLOCKED e avancar trabalho independente.
- Documentacao em portugues; OpenSpec e ADRs; manter IDs AO-01..38. Antes de executar, conferir HEAD, dependencias, politica e escopo; sem chamadas pagas ou instalacoes compartilhadas sem admissao.
- Estado, fila, lease, fencing, ledger, cancelamento e evidencias deterministas. IA propoe planos, nao concede autoridade. Mocks nao qualificam SDK real; nenhum GO por narrativa, teste ignorado ou evidencia antiga.
- Merge somente com CI/revisao no SHA, testes aplicaveis e expected HEAD; arquivar change apos entrega qualificada. Sem auto-merge forcado nem alteracao de protecoes para aprovar.
