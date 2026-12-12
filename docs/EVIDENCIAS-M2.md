# Evidências AO-M2 — incremento local (11/12/2026)

Base qualificada: AO-M1, 176003833eeab71d54f99459d6c033456576b37e. Escopo exclusivamente de laboratório, sem provedor e sem alteração de workspace externo.

- Maven verify local: 31 testes, 0 falhas, 0 erros, 0 skips; 19 testes PostgreSQL real (12 motor e 7 admissão). PostgreSQL 17.12. Repetido após ampliação da verificação de restore.
- `scripts/ao-m1-fixture.ps1`: AO_RESTORE_PASS 15 tabelas e sequence; counts(goal:task:journal:result:evidence:migration)=24:28:159:8:5:2. Migração V1 preservada e V2 append-only.
- `scripts/ao-m2-sandbox-probe.ps1`: AO_SANDBOX_PASS network=none readonly nonroot capdrop memory/pids/cpu data-not-command no-host-mount. Imagem local alpine SHA256 f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf. Probe separado, não homologação de checkout ou SDK.
- OpenSpec strict: 16/16. Especificação V2 blob fd1388df4076e0a21e0e9fb2ce0124c1f00a8a3e preservada.

AO-10: contrato e executor SHA-256 real, reserva, start, status, inspect, events, cancel, uso desconhecido e negativa de replay. Sem mock como prova de SDK. Qualificação exclusivamente determinística local.

AO-11: grant local de alta entropia, escopo exato, revogação/expiração, revalidação de lease e egress. Falta autoridade externa real e qualificação ponta a ponta; manter aberta.

AO-12: probe Docker de isolamento básico aprovado; falta workspace Git real com revisão, regras de ferramenta, integração ao executor e negativas reais. Manter aberta.

AO-13: corrida real pela última unidade sintética, reserva/settlement, cancelamento antes do start, revogação durante execução, UNKNOWN conservador sem retry. Falta fonte financeira autorizada e reconciliação de uso/efeito externo desconhecido. Manter aberta. Não equiparar unidade a moeda.

Sem chamadas pagas, SDK instalado, permissões ampliadas ou mudanças em serviços compartilhados. Nenhuma aprovação humana obrigatória adicional. Resultado de executor não é evidência de conclusão de tarefa. Rollback por desabilitação/reversão de código, preservando dados de migração e reservas incertas. M2 permanece ativa; M3 não autorizada por esta evidência.
