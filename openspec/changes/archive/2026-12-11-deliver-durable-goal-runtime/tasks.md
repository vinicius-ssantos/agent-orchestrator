# Tasks - AO-M1

## Implementacao e qualificacao
- [x] AO-04 #4: Rejeitar planos inválidos antes do scheduler; testes de concorrência e determinismo; comparar caminho crítico.
- [x] AO-05 #5: DB real, migrations up/restore, constraints, concorrência e isolamento; não usar Session API como estado operacional.
- [x] AO-06 #6: Dois workers reais disputando task; somente um claim; lease expirado não autoriza efeito externo ambíguo.
- [x] AO-07 #7: DB real; worker antigo rejeitado em update e efeito protegido; se destino não aceita fence, reconciliar sem novo writer.
- [x] AO-08 #8: Testes de replay, eventos fora de ordem, crash após commit, sem duplicar estado/uso; journal sanitizado.
- [x] AO-09 #9: Crash após efeito externo antes do journal; reconciliação sem duplicar dispatch/PR, limites e cancelamento.
- [x] Validar OpenSpec strict, testes e evidencias no SHA, revisao automatizada, rollback e integracao. Arquivar somente apos qualificacao; registrar NO-GO/ADIAR para experimentos opcionais.

Evidencia: PR #42 integrada em 070f68919607f5ad7ceac899a2428e57a3a82479; head d28118d40770270b9112217d9ff1e887b9dd81be; CI 48902143827/48902143549 SUCCESS; 24 testes, 12 DB real, zero skips; restore 11 tabelas e seq; crash do processo filho exit 72 e recibo reconciliado. Escopo de laboratorio, efeitos Git/SDK externos ainda nao qualificados. docs/EVIDENCIAS-M1.md.
