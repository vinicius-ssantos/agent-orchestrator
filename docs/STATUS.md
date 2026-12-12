# Estado de implementação
- AO-M0: concluída; PR #40 e archive #41; 3 issues encerradas. Contratos Java v1 e compatibilidade Spring AI sem provedor.
- AO-M1: implementação de motor durável de laboratório: DAG, PostgreSQL, claim, lease, fencing, CAS, journal/outbox/inbox, dead letters, pausa/cancelamento e reconciliação. 24 testes locais, 12 com PostgreSQL real, nenhum skip; processo de teste termina antes do settlement; backup/restore 11 tabelas e sequência. CI aprovado e integrada na PR #42, change arquivada. Não é prova de PR/SDK remoto.
- AO-M2: incremento local de ExecutorPort, admissão por grant, reserva transacional e executor determinístico; AO-10 qualificado em laboratório, AO-11/12/13 ainda abertos. Nenhum despacho externo admitido. V3 vincula ledger ao settlement, sem bypass legado; 35 testes locais, 23 reais PostgreSQL. Change ativa; não arquivar.
- AO-M3–M15: planejamento. Sem benchmark /goal, SDK instalado ou chamada paga. Fontes V2 preservadas.
