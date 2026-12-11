# Tasks - AO-M1

## Implementacao e qualificacao
- [ ] AO-04 #4: Rejeitar planos inválidos antes do scheduler; testes de concorrência e determinismo; comparar caminho crítico.
- [ ] AO-05 #5: DB real, migrations up/restore, constraints, concorrência e isolamento; não usar Session API como estado operacional.
- [ ] AO-06 #6: Dois workers reais disputando task; somente um claim; lease expirado não autoriza efeito externo ambíguo.
- [ ] AO-07 #7: DB real; worker antigo rejeitado em update e efeito protegido; se destino não aceita fence, reconciliar sem novo writer.
- [ ] AO-08 #8: Testes de replay, eventos fora de ordem, crash após commit, sem duplicar estado/uso; journal sanitizado.
- [ ] AO-09 #9: Crash após efeito externo antes do journal; reconciliação sem duplicar dispatch/PR, limites e cancelamento.
- [ ] Validar OpenSpec strict, testes e evidencias no SHA, revisao automatizada, rollback e integracao. Arquivar somente apos qualificacao; registrar NO-GO/ADIAR para experimentos opcionais.
