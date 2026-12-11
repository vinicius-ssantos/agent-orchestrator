# Tasks - AO-M0

## Implementacao e qualificacao
- [x] AO-01 #1: Matriz de responsabilidade, teste de compatibilidade compilado, ADR e disposição por componente; snapshot/versões e gaps rastreados.
- [x] AO-02 #2: Threat model e ADRs sem duplicar AES/Gateway/KE; testes de arquitetura e policy fixtures; nenhum gate humano adicional nem permissão presumida.
- [x] AO-03 #3: Fixtures de schema, transições e versões; cancelamento, pause/resume, rejeição de estados inválidos e idempotência; nenhum efeito externo.
- [x] Validar OpenSpec strict, testes e evidencias no SHA, revisao automatizada, rollback e integracao. Arquivar somente apos qualificacao; registrar NO-GO/ADIAR para experimentos opcionais.

Evidencia: PR #40 integrada em b950ac38a3826e1a808904ac1492fc917ae03632; head qualificado f4fb16c5da80fa5b3f04c36753eada4251263912; CI 48900162169 e 48900162116 SUCCESS, testes 10/10 sem skips, revisao tecnica IA 6308497610. M0 qualifica contrato e baseline, nao persistencia nem autorizacao externa.
