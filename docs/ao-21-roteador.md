# AO-21 — Regras determinísticas de roteamento

`EconomicRouter` propõe um executor. Ele não concede grant, não reserva
orçamento nem despacha, e nenhum processo do serviço o usa ainda.

Um candidato é recusado quando a ferramenta não está no grant, está
indisponível, já falhou na tarefa, não tem qualificação suficiente, é premium
sem permissão explícita ou seu pior caso não cabe no saldo. Entre os restantes
vale o nível mais barato; no mesmo nível, o menor consumo por sucesso. Sem
sucesso medido, ou com qualquer consumo ausente, usa-se o pior caso declarado.
Atingido o limite de tentativas, ninguém é escolhido.

Falta para o aceite: alimentar o histórico a partir do ledger (AO-20), ligar a
escolha à admissão, replanejamento seletivo e a comparação com um modelo de
decisão, incluindo falsos negativos críticos, custo total e ablação. Não há
medida de qualidade ou economia. A issue permanece aberta.
