# ADR 0013: adiar o laboratório de grafos do Spring AI Agent (AO-25)

**Situação** — ADIAR (01/01/2027).

**Escopo** — AO-25, SAI-AO-08, SAI-AO-09, AO-E09, A-Q15.

## Contexto

A issue pede comparar o Java atual com `Agent`, `GraphAgent` e `ModelGraphAgent` em subfluxos de planejamento ou revisão, incluindo replay após queda, eventos concorrentes e efeitos externos. O AO não depende do Spring AI Agent. A especificação o descreve como projeto incubado, com 0.8.0 apenas como referência candidata. Publicação e compatibilidade dessa versão não foram conferidas.

## Decisão

Adiar o laboratório. Nenhuma dependência é adicionada. O motor atual continua dono de estado, fila, lease, fencing e journal.

- É item P2 de laboratório, e o grafo só serviria a subfluxos que hoje não chamam modelo.
- O `GraphAgent` permitiria parte da comparação sem modelo, mas exige a dependência incubada. O `ModelGraphAgent` exige chamadas a modelo, que não foram admitidas.

## Para retomar

1. Autorização e orçamento para chamar modelos.
2. Um subfluxo real de planejamento ou revisão que valha comparar.
3. Versão publicada do Spring AI Agent, compatível com o Spring Boot e o Spring AI em uso, só no escopo de teste.

Qualquer experimento mantém a regra: checkpoint de grafo não substitui fencing nem journal. O AO-25 e a change `deliver-adaptive-task-planner` continuam abertos.
