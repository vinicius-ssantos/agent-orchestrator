# Executor Claude pela assinatura

`claude.ask`: o orquestrador manda uma pergunta ao Claude Agent SDK e guarda a resposta. O consumo sai da franquia da assinatura; não há chave de API nem crédito pago.

## O que as fontes oficiais dizem (consultadas em 24/12/2026)
- Com login do plano, o Agent SDK e o `claude -p` consomem os limites da assinatura; o crédito mensal separado anunciado antes está pausado, e o crédito de API de outubro/2026 vale para Max, Ultra e Team, não para Pro. https://support.claude.com/en/articles/15036540
- `claude setup-token` gera um token OAuth de um ano para scripts e CI, só para inferência (`CLAUDE_CODE_OAUTH_TOKEN`). `--bare` o ignora. https://code.claude.com/docs/en/authentication
- Limites de 5 horas e semanal, compartilhados entre claude.ai e Claude Code. https://support.claude.com/en/articles/11145838

## Limitações contratuais e técnicas
- **Uso pessoal apenas.** Terceiros não podem oferecer login do claude.ai em produtos sem aprovação, e a documentação do Agent SDK indica chave de API para quem constrói produtos ou serviços (https://code.claude.com/docs/en/legal-and-compliance). Nenhuma página autoriza expressamente nem proíbe automação pessoal em servidor; é a leitura em que este executor se apoia. Não exponha a outras pessoas.
- **Cobrança extra:** com "usage credits" ligado, o consumo continua pago depois da franquia. Desligue em https://claude.ai/settings/usage. O executor interrompe ao ver `isUsingOverage`, mas isso só aparece depois de uma resposta.
- **Docker/Kubernetes:** não há navegador; usa-se o token do `setup-token` em um Secret. Não se copia a pasta `~/.claude` da sua máquina.
- **Local:** funciona com o mesmo token; o executor não reaproveita o login interativo, para o comportamento ser igual em todo ambiente.
- A franquia é a mesma do seu uso no dia a dia.

## Arquitetura
Sidecar Python (`runner/claude`) no pod do worker, em `127.0.0.1`; o token existe só nele. O worker Java (`AO_CLAUDE_URL`) usa o mesmo DAG, grant, orçamento e journal das outras ferramentas. Outro provedor (Codex, Ollama) seria outro executor com o mesmo contrato `/ready` e `/run`; nenhum foi implementado.

| Requisito | Como |
|---|---|
| Autenticação e modalidade | recusa subir com chave de API, gateway, Bedrock, Vertex ou Foundry; aborta se `apiKeySource` não for `none` |
| Sessões | `ask ... <objetivo-anterior>` exige o mesmo grant ativo que concluiu o objetivo anterior. A sessão vive no disco do pod e se perde quando ele é recriado |
| Concorrência | `AO_CLAUDE_CONCURRENCY` (padrão 1); o worker Java processa uma tarefa por vez |
| Streaming | o executor emite NDJSON (`start`, `text`, `quota`, `result`/`error`); o worker valida o lote de até 4 MiB em até 115 segundos e guarda só o resultado final |
| MCP | `AO_CLAUDE_MCP` aponta um JSON `{"servers":{},"allowedTools":[]}`; sem ele, nenhuma ferramenta |
| Franquia esgotada | pausa até a hora de reinício; `/ready` responde 503 e nada novo é reivindicado |
| Falha ou interrupção | uma tentativa, unidade retida e nenhum reenvio automático. Prazo padrão do SDK de 100 s |
| Observabilidade | `/metrics` por desfecho, uma linha de log sem pergunta nem resposta; `export` mostra desfecho, sessão e uso |

## Política MCP (AO-12)

O operador controla o arquivo local indicado por `AO_CLAUDE_MCP`. O arquivo contém apenas `servers` e `allowedTools`. Cada servidor precisa de pelo menos uma ferramenta explicitamente permitida, por exemplo `mcp__ke__get_task_context` para o servidor `ke`. Ambos os nomes começam por letra ou dígito e admitem até 128 caracteres ASCII, incluindo hífen e sublinhado simples. A configuração vazia `{"servers":{},"allowedTools":[]}` desliga o MCP.

Duplicatas, curingas e ferramentas locais como `Write` impedem a inicialização. Para desligar a integração, retire a variável e reinicie o executor ocioso. O transporte e o destino de cada servidor continuam sob controle do operador e da política de rede. A lista de ferramentas não isola o processo do servidor.

O POST em `/run` aceita apenas `prompt` e, opcionalmente, `session_id` de até 64 letras, dígitos, hífens ou sublinhados ASCII. O pedido não define servidores, permissões nem diretórios.

## Uso
```
delegate-claude <budget> <unidades> <horas>        (credencial em AO_GRANT_CREDENTIAL)
ask <objetivo> <budget> <minutos> [objetivo-anterior]   < pergunta.txt
export <objetivo>
```

## Evidências e pendências
- A implantação e a pergunta real de 24/12 estão registradas no [relato da VPS](https://github.com/vinicius-ssantos/personal-platform-infra/blob/main/openspec/changes/vps-m9-onda2-acao-real/proposal.md). Os testes de CI usam API simulada.
- Falta validar a retomada com a assinatura real após estas mudanças.
- Permanecem sem validação MCP com servidor real, expiração do token e comportamento real no fim da franquia.

## Isolamento de sessões (AO-11)

O worker consulta a admissão anterior antes de reivindicar uma retomada e novamente antes de enviar a pergunta. Só usa uma sessão com identificador preenchido, resposta bem-sucedida, admissão e objetivo concluídos no mesmo tenant e grant. Compartilhar o orçamento não concede acesso. Se a verificação inicial falhar, o objetivo aguarda até o prazo sem consumir tentativas. Para iniciar uma conversa nova, omita o objetivo anterior.

O catálogo local associa cada ferramenta à ação exigida. A verificação antes da reivindicação confere também fonte, workspace, política e saldo. A reserva e o despacho mantêm suas próprias verificações transacionais. A identidade externa por workload permanece pendente em AO-11.

## Fronteira HTTP do executor (AO-15)

O cliente aplica o prazo até o fim do corpo, inclusive após os cabeçalhos. A consulta de disponibilidade tem limite de 1 KiB e três segundos. Cada evento da execução termina com LF. O cliente exige um único evento terminal na última linha. Um erro não pode se declarar sucesso pelo campo `kind`. Só aceita texto de até 256 KiB, sessão válida e contagens inteiras não negativas ou desconhecidas em `usage`. O limite de bytes inclui os eventos de progresso.

A interrupção da leitura não confirma o encerramento do SDK. A operação permanece sujeita à reconciliação do motor. Não há nova chamada automática do cliente.


## Cancelamento e queda do processo (AO-15)

Ao vencer o lease ou receber cancelamento após o início, o motor conserva o recurso em `RECONCILING` se não há término confirmado. Isso inclui timeout, desconexão, falha genérica e resposta salva antes de confirmar a operação. Uma recusa terminal explícita por autenticação, cobrança ou franquia encerra a tentativa única. O custo incerto continua reservado.

Use `status` e `export` para conferir objetivo, tentativa e desfecho. Não repita uma pergunta incerta. A reserva pode bloquear outras perguntas do mesmo recurso por tempo indeterminado. Ainda não há liberação automática baseada em inspeção remota do provedor. Se precisar reverter, suspenda o worker antes e preserve as reservas. A versão anterior podia liberar uma tentativa ainda em dúvida.

O teste Python interrompe o processo filho real do SDK depois de a API simulada receber a pergunta. PostgreSQL real cobre o cancelamento depois de START_ACK, três ciclos de reconciliação com novas instâncias do store e a disputa por um segundo escritor. O teste não envia credenciais do operador ao provedor.
