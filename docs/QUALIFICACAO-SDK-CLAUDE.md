# AO-14: Claude Agent SDK (24/12/2026)

Escolha do operador: Claude primeiro, no lugar do Codex. Versão fixada: `claude-agent-sdk==0.2.205` (Python, traz o Claude Code 2.1.358).

Autenticação: **assinatura Claude Pro**, por decisão do operador. Ver [EXECUTOR-CLAUDE.md](EXECUTOR-CLAUDE.md). (A primeira versão deste documento indicava chave de API, com base só nas páginas do Agent SDK.)

## Matriz de capacidade
Obtida com `scripts/sdk_claude_probe.py`: SDK real contra uma API **simulada** local, sem chave e sem custo.

| Capacidade | Resultado offline | O que o adaptador (AO-15) precisa fazer |
|---|---|---|
| Resultado e custo | `ResultMessage` com custo estimado pelo cliente | tratar como estimativa, não como cobrança |
| Sessão | retomada mantém o `session_id`; o custo vem **acumulado** | registrar a diferença, não somar (AO-20) |
| Ferramentas | escrita fora da allowlist negada e listada em `permission_denials` | usar `permission_mode=dontAsk` e `setting_sources=[]` |
| Teto de custo | `error_max_budget_usd` só **depois** de gastar | reservar com folga; o teto real é o limite da conta |
| 429 | resultado com erro e `api_error_status` | classificar como transitório |
| 401 | não encerra sozinho no prazo do teste | prazo externo obrigatório |
| Cancelamento por prazo | sem resultado; nenhum processo restante | estado `RECONCILING`, sem novo escritor |
| Ferramentas extras | o cliente envia também `DeferredToolPlaceholder` | não presumir a lista exata |

## Não verificado
- Qualquer chamada real: **BLOCKED** até existir o token da assinatura.
- Sandbox de sistema operacional (opção `sandbox` existe, não testada).
- Objetivo nativo (`/goal`) por API: não há opção com esse nome em `ClaudeAgentOptions`; não se presume suporte.
- Crash do processo do SDK no meio de uma tarefa (fica para o AO-15).
