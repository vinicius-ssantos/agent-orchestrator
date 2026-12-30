# AO-20 — Leitura do consumo

O campo `ledger` de `export` lê tentativas, admissões, grants e o resultado
Claude em uma consulta PostgreSQL. A ordem segue o fence, inclusive para
retries. Cada operação tem no máximo uma admissão. Tentativas sem admissão
aparecem como UNADMITTED, sem débito. Reservas pendentes, iniciadas e
desconhecidas continuam em reservedUnits. Só COMPLETED soma uma unidade em
spentUnits. CANCELLED antes do início libera a unidade.

Os totais são do objetivo, não o saldo de todos os objetivos do orçamento.
Para decidir admissão continua valendo a atualização condicional de ao_budget.
Os campos de assinatura não representam preço de API. Cada contador ausente
permanece nulo. O SDK entrega o uso terminal por pergunta. Como ao_claude
tem uma linha por objetivo, a atribuição exige uma única operação Claude
possivelmente executada. Em caso de ambiguidade nenhum token é atribuído.
Uma sessão retomada pertence a outro objetivo, com sua própria tentativa.

O teste offline AdvisorUsageTest usa o acumulador do Spring AI 2.1.0 por
operação. Seu total já soma as rodadas. Não somar novamente os snapshots.
A dependência continua restrita aos testes. Antes de habilitar outro executor
será necessário admitir cada chamada, persistir eventos tardios idempotentes
e atribuir o uso de reviews e advisors à operação correspondente. Nenhum
limite financeiro é inferido desta projeção.

Para rollback, reverta o commit da projeção. Não há nova migração nem
alteração na liquidação das reservas.
