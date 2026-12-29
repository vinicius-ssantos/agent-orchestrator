# ADR 0010 — Segundo executor e interfaces de agentes

Decisão para AO-17 e AO-18 em 29/12/2026. **ADIAR a operação de um segundo executor.** Manter o Claude como único executor de modelo já integrado. O próximo candidato para o ensaio de objetivos é o App Server local. A decisão vale para as versões comparadas e não qualifica AO-M3 nem o benchmark.

## Evidência e paridade

Os testes usam o SDK TypeScript oficial com um processo de teste no lugar de `codex exec`. O CLI oficial só gera esquemas localmente. As colunas distinguem observação do teste, declaração da interface e pontos ainda sem validação. A evidência do Claude vem da [qualificação offline](../QUALIFICACAO-SDK-CLAUDE.md) e da [execução registrada na VPS](https://github.com/vinicius-ssantos/personal-platform-infra/blob/main/openspec/changes/vps-m9-onda2-acao-real/proposal.md). A execução na VPS cobriu uma pergunta, sem cancelamento real.

| Capacidade | [Codex SDK TypeScript](https://developers.openai.com/codex/sdk) 0.180.0 | [Codex App Server](https://developers.openai.com/codex/app-server) CLI 0.180.0, v2 | [Claude Agent SDK Python](https://platform.claude.com/docs/en/agent-sdk/overview) 0.2.205, CLI 2.1.358 |
|---|---|---|---|
| Identidade | Opção apiKey. Processo de teste confirmou ambiente sem chaves. Assinatura não verificada | Esquema account/login/start. Autorização e modalidade de cobrança pendentes | Token da assinatura só no executor. O teste verifica recusa de chave de API |
| Sessão e objetivo | startThread e resumeThread repassam ID. Não foi encontrada operação de objetivo no tipo Thread | thread/start e resume. thread/goal/set, get e clear presentes, com objective e tokenBudget no set | Retomada com ID estável no teste. Sem opção equivalente a goal em ClaudeAgentOptions |
| Eventos e inspeção | Fluxo de thread, turno e item testado. EOF sem turn.completed devolveu texto e usage nulo | Eventos turn/completed, thread/goal/updated e thread/tokenUsage/updated. Inspeção de objetivo declarada | Eventos de progresso e ResultMessage. O AO guarda o desfecho, sem provar parada remota |
| Ferramentas e sandbox | Teste confirma passagem de read-only, rede do workspace desativada, busca desligada e aprovação never. Efeito no SO não medido | Esquema de sandboxPolicy, approvalPolicy e pedidos de aprovação de comando e arquivo. Isolamento não exercitado | Write negado no teste offline. Sandbox de SO ainda sem qualificação |
| Uso e custo | Contagens sintéticas 7 de entrada e 2 de saída. Ausência de uso é desconhecida | Notificação de uso. Sem valor financeiro verificado | Estimativa acumulada em retomada. Teto observado depois do gasto. Não converter assinatura em tarifa de API |
| Cancelamento | AbortSignal rejeitou a execução do processo de teste após início. Não comprova reversão de efeitos | turn/interrupt exige threadId e turnId. Aceitação não prova encerramento | Timeout sem resultado no teste com API simulada. Não garante cancelamento do provedor |

Os dois protocolos abaixo foram avaliados pela interface publicada dos pacotes. Nenhum peer foi executado.

| Candidato | Benefício possível | Limite e decisão |
|---|---|---|
| [ACP SDK 2.16.1](https://www.npmjs.com/package/@agentclientprotocol/sdk/v/2.16.1), tipos v2 | Negociar identidade, retomar sessões, receber atualizações e pedidos de permissão, cancelar ferramentas quando anunciado | Sem harness selecionado que demonstre política de rede, uso e interrupção equivalentes. ADIAR |
| [A2A JS 1.3.0](https://www.npmjs.com/package/@a2a-js/sdk/v/1.3.0) | Interoperar com agente remoto por tarefas, artefatos, eventos, autenticação e cancelTask | Ausência de agente parceiro autorizado e de medição de custo ou isolamento. Não introduzir outro dono de tarefas. ADIAR |

## Como reproduzir

Em Linux com Node 22 ou 24, executar na raiz do projeto.

```sh
cd scripts/sdk-contract
npm ci --ignore-scripts --no-audit --no-fund
node --test contract.test.mjs
```

A instalação usa o registro npm e o lockfile com integridade. Os cinco testes não fazem inferência. O CLI pode avisar que não cria aliases no diretório temporário. A comparação falha se mudar o contrato de eventos, retomada, argumentos de restrição, erro, interrupção ou esquema. O teste de EOF caracteriza o comportamento desta versão para impedir que o AO aceite texto como prova. Para o Claude, executar o workflow SDK Claude (offline), incluindo a prova de permissão negada.

## Consequência operacional e condição de revisão

O App Server distingue objetivo, turno e thread. Isso justifica um ensaio controlado de AO-16, mas os esquemas não demonstram equivalência ao comando nativo /goal. Não há medição de ganho sobre o primeiro executor, identidade admitida para o segundo nem prova de interrupção com efeito incerto. Por isso não instalar um serviço adicional, não injetar credenciais e não criar fallback automático. Os pacotes ficam restritos ao laboratório de CI.

Reabrir a decisão quando houver autorização, orçamento e sandbox para executar a mesma tarefa em ambos os candidatos. Exigir ganho reproduzível de qualidade, custo ou duração, cancelamento confirmado ou reconciliado, retomada após falha sem segundo escritor e inspeção no SHA esperado. Preservar latência, custo desconhecido e falhas no relatório. Sem essas evidências, manter a decisão atual.

O AO continua dono do agendamento, lease, fence e ledger. Uma transferência futura deve referenciar versão do contrato, objetivo, plano e sua versão, tarefa, tentativa, SHA base, digest do patch, resultados de testes, contexto KE, pendências e limites restantes. O receptor revalida grant, escopo, sandbox e revisão. Nunca enviar token, sessão privada ou raciocínio interno. Em caso de resultado incerto, reconciliar antes de liberar outro escritor. Reverter o laboratório remove apenas o passo de CI e os arquivos de contrato, sem alteração de produção.
