## ADDED Requirements

### Requirement: AO-20 Ledger, reservas concorrentes e telemetria cumulativa
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Ledger durável, reservas e reconciliação de consumo por goal/task/attempt, UsageAccumulator/Advisors e SDK usage; tentativas, reviews e retries incluídos.

#### Scenario: Qualificacao de AO-20
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** DB real com reserva concorrente, desconhecido conservador, sem dupla cobrança, sem tratar assinatura como API nem uso ausente como zero.

#### Scenario: Leitura idempotente do consumo
- **WHEN** o operador consultar novamente uma tentativa com uso parcial do SDK
- **THEN** o ledger SHALL preservar o débito único, manter ausências como desconhecidas e distinguir a assinatura de cobrança por API.

### Requirement: AO-21 Router econômico e escalonamento limitado
O AO SHALL avaliar ou entregar a capacidade delimitada e registrar a decisao por evidencias. Regras determinísticas e histórico de custo por sucesso antes de DecisionModel; capacidade, qualidade, disponibilidade, grants e orçamento; replan seletivo.

#### Scenario: Qualificacao de AO-21
- **WHEN** a capacidade for implementada ou avaliada no escopo autorizado
- **THEN** Comparar regras vs modelo, zero dispatch negado, falso negativo crítico, custo total e ablação; não acionar modelo premium por padrão.
