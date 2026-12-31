# Tasks - AO-M2

## Implementacao e qualificacao
- [x] AO-10 #10: Testes de eventos, cancelamento, estados desconhecidos e operação sem modelo; nenhum mock como prova SDK.
- [ ] AO-11 #11: Negar token ausente/revogado/expirado e ferramenta não admitida; zero despacho não autorizado, sem bypass.
- [ ] AO-12 #12: Testes reais de tentativa de escrita fora do workspace, prompt injection, egress, recursos e cleanup próprio; nenhuma alteração compartilhada.
  - [x] Checkout destacado de um arquivo real e ensaio local isolado do SDK com API de teste. Ver `docs/EVIDENCIAS-M2-TICK-GIT.md`.
  - [x] Qualificar os testes no SHA do PR e conferir o cleanup no job do SDK. Ver a seção de qualificação em CI no mesmo documento.
- [x] AO-13 #13: Corrida por último orçamento, revogação, cancelamento e excesso; sem fallback pago implícito.
- [ ] Validar OpenSpec strict, testes e evidencias no SHA, revisao automatizada, rollback e integracao. Arquivar somente apos qualificacao; registrar NO-GO/ADIAR para experimentos opcionais.
