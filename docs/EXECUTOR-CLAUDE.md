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
| Sessões | `ask ... <objetivo-anterior>` retoma; a sessão vive no disco do pod e se perde quando ele é recriado |
| Concorrência | `AO_CLAUDE_CONCURRENCY` (padrão 1); o worker Java processa uma tarefa por vez |
| Streaming | o executor emite NDJSON (`start`, `text`, `quota`, `result`/`error`); o worker guarda só o resultado |
| MCP | `AO_CLAUDE_MCP` aponta um JSON `{"servers":{},"allowedTools":[]}`; sem ele, nenhuma ferramenta |
| Franquia esgotada | pausa até a hora de reinício; `/ready` responde 503 e nada novo é reivindicado |
| Falha ou interrupção | uma tentativa; a tarefa falha, a unidade fica retida, nada é repetido sozinho; prazo de 100 s |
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

## Não verificado
- Nenhuma chamada com a assinatura real; os testes usam o SDK real contra uma API simulada.
- Implantação na VPS (falta imagem publicada, egresso para `api.anthropic.com` e o Secret).
- MCP com servidor real, expiração do token e comportamento real no fim da franquia.
