# Roadmap AO-M0 a AO-M15

Plano inicial, nenhum milestone qualificado. IDs preservados da proposta. Caminho de valor: M0, M1, M2, M3 (piloto e comparacao inicial /goal), M6/M7/M10, M8, M11, M12, M14. M4/M5/M9/M13 condicionais; painel minimo M15 pode iniciar apos M1. Sem dependencias circulares com KE.

| Marco | Change | Issues | Dependencias | Condicao |
|---|---|---|---|---|
| [AO-M0](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/1) | [define-orchestrator-contract](../openspec/changes/archive/2026-12-11-define-orchestrator-contract/proposal.md) | #1 (AO-01), #2 (AO-02), #3 (AO-03) |  |  |
| [AO-M1](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/2) | [deliver-durable-goal-runtime](../openspec/changes/archive/2026-12-11-deliver-durable-goal-runtime/proposal.md) | #4 (AO-04), #5 (AO-05), #6 (AO-06), #7 (AO-07), #8 (AO-08), #9 (AO-09) | AO-M0 |  |
| [AO-M2](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/3) | [define-executor-admission](../openspec/changes/define-executor-admission/proposal.md) | #10 (AO-10), #11 (AO-11), #12 (AO-12), #13 (AO-13) | AO-M0, AO-M1 |  |
| [AO-M3](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/4) | [qualify-first-sdk-executor](../openspec/changes/qualify-first-sdk-executor/proposal.md) | #14 (AO-14), #15 (AO-15), #16 (AO-16) | AO-M2 |  |
| [AO-M4](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/5) | [qualify-alternative-sdk](../openspec/changes/qualify-alternative-sdk/proposal.md) | #17 (AO-17), #18 (AO-18) | AO-M3 | Opcional; decisão NO-GO/ADIAR legítima. |
| [AO-M5](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/6) | [deliver-local-executors](../openspec/changes/deliver-local-executors/proposal.md) | #19 (AO-19) | AO-M2 |  |
| [AO-M6](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/7) | [deliver-economic-router](../openspec/changes/deliver-economic-router/proposal.md) | #20 (AO-20), #21 (AO-21) | AO-M2, AO-M3 |  |
| [AO-M7](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/8) | [deliver-adaptive-task-planner](../openspec/changes/deliver-adaptive-task-planner/proposal.md) | #22 (AO-22), #23 (AO-23), #24 (AO-24), #25 (AO-25) | AO-M1, AO-M2 |  |
| [AO-M8](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/9) | [deliver-multiagent-qualification](../openspec/changes/deliver-multiagent-qualification/proposal.md) | #26 (AO-26), #27 (AO-27) | AO-M3, AO-M6, AO-M7 |  |
| [AO-M9](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/10) | [integrate-knowledge-engine](../openspec/changes/integrate-knowledge-engine/proposal.md) | #28 (AO-28), #29 (AO-29), #30 (AO-30) | AO-M2, AO-M7 | Contrato KE qualificado; não bloqueia piloto AO. |
| [AO-M10](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/11) | [integrate-engineering-tools](../openspec/changes/integrate-engineering-tools/proposal.md) | #31 (AO-31) | AO-M2, AO-M3 |  |
| [AO-M11](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/12) | [deliver-qualified-pr-lifecycle](../openspec/changes/deliver-qualified-pr-lifecycle/proposal.md) | #32 (AO-32), #33 (AO-33) | AO-M8, AO-M10 |  |
| [AO-M12](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/13) | [qualify-goal-continuity](../openspec/changes/qualify-goal-continuity/proposal.md) | #34 (AO-34) | AO-M1, AO-M6, AO-M11 |  |
| [AO-M13](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/14) | [deliver-multi-repository-coordination](../openspec/changes/deliver-multi-repository-coordination/proposal.md) | #35 (AO-35) | AO-M11, AO-M12 |  |
| [AO-M14](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/15) | [qualify-productivity-and-economy](../openspec/changes/qualify-productivity-and-economy/proposal.md) | #36 (AO-36), #38 (AO-38) | AO-M11, AO-M12 | M9/M13/M5 conforme variantes avaliadas; M4 opcional. |
| [AO-M15](https://github.com/vinicius-ssantos/agent-orchestrator/milestone/16) | [deliver-operational-dashboard](../openspec/changes/deliver-operational-dashboard/proposal.md) | #37 (AO-37) | AO-M14 | Painel mínimo pode iniciar após M1. |

AO-M0: contrato qualificado e integrado na PR #40. Arquivamento: openspec/changes/archive/2026-12-11-define-orchestrator-contract. Proxima entrega AO-M1.

AO-M1: motor de laboratorio qualificado e integrado na PR #42. Arquivamento: openspec/changes/archive/2026-12-11-deliver-durable-goal-runtime. Proxima entrega AO-M2; nao habilitar efeitos externos por esta qualificacao.
