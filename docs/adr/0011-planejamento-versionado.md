# ADR 0011 — Revisões de plano no motor JDBC

**Escopo** — AO-22, WF-AO-01, A-Q01 e A-Q19. Decisão de implementação para o laboratório da onda 1. A qualificação da change AO-M7 também depende de AO-23 a AO-25.

## Decisão

O operador escolhe um template de leitura ou fornece o DAG inicial pelo comando `submit`. O template SIMPLE produz somente `verify`. OPENSPEC encadeia proposta e especificação. ADR encadeia contexto e decisão. OPENSPEC_ADR reúne os dois ramos antes de validar e verificar. São etapas determinísticas de planejamento. O worker da onda 1 continua produzindo recibos de `fixture.hash`, sem interpretar arquivos como comandos, editar ADRs, executar código de repositório ou fazer inferência.

O vínculo com um objetivo pai é imutável. Na criação do filho, a transação confere tenant, modo de execução, pai planejado ou ativo, fontes com SHA, capacidades, prazo, política e orçamento. A hierarquia expressa escopo. A conclusão e o cancelamento continuam por objetivo, sem cascata implícita ou transferência de grant.

O comando de revisão recebe um evento identificado, a tarefa afetada, a revisão e a sequência observadas. O operador interno é a origem confiável de mudanças de contrato e de rejeições de evidência. A origem não pode especificar uma nova ferramenta, um comando ou um preço. A rejeição de evidência exige tarefa concluída. A ausência de progresso exige que a tarefa esteja pronta para nova tentativa depois de duas reconciliações sem conclusão desde o último avanço ou revisão. Esperar, consultar status e renovar lease não disparam replanejamento.

A revisão preserva cada tarefa obrigatória e as arestas originais. Para uma tarefa pendente, cria uma verificação que respeita seus predecessores e antecede a próxima tentativa. Para uma tarefa concluída, cria uma nova verificação do mesmo recurso e SHA e propaga a exigência pelos consumidores já concluídos até a primeira fronteira pendente. Recibos da revisão anterior continuam no histórico. O objetivo só termina quando as novas verificações forem concluídas. Mudar o SHA autorizado exige uma nova admissão. Trabalho afetado já admitido ou em execução exige reconciliação. Ramos independentes conservam seus leases.

A política permite três revisões adicionais, 256 tarefas no total, 32 predecessores ou sucessores por tarefa e 64 tarefas no caminho crítico das propostas do planejador. A verificação acrescentada herda o limite de tentativas da tarefa revalidada. O saldo deve cobrir ao menos uma execução de cada etapa nova e pendente da onda 1. A reserva transacional, a revalidação do grant e o fence do worker continuam obrigatórios no despacho. O caminho legado só produz recibos locais. Pedidos de Claude, relatórios e PRs não admitem esse comando.

## Consistência e operação

A V7 copia a revisão 1 de cada objetivo e associa as tentativas antigas à mesma revisão. As novas tentativas registram a revisão no claim. O lock do objetivo serializa a troca de plano com claim, cancelamento e reconciliação. A alteração de revisão, o novo DAG, o CAS das tarefas pendentes, o journal e a outbox são gravados na mesma transação. Repetir o mesmo UUID e os mesmos campos devolve a revisão original. Reutilizar o UUID com outros campos ou usar uma observação obsoleta falha. A fila existente usa prioridade, disponibilidade, identificador, dependências e exclusão de recurso. Nenhum serviço de polling adicional foi criado.

A alternativa de substituir as linhas já executadas quebraria a associação entre evidência, tentativa e versão. Um segundo scheduler disputaria o mesmo trabalho sem a autoridade transacional do motor.

## Migração e reversão

Drenar os workers e fazer backup antes de `migrate`. A V7 valida as chaves de histórico contra o journal e pressupõe o evento inicial na sequência 1. Não misturar binários V6 com escritores V7. Para interromper a funcionalidade, suspender novos comandos de plano e preservar as revisões, leases e reservas no banco. Se necessário, corrigir para frente. Uma restauração da cópia V6 em ambiente isolado só pode voltar a despachar após reconciliar efeitos posteriores ao backup e renovar a autoridade de fencing. O binário anterior recusa uma migração futura.
