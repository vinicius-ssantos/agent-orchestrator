# Operação da onda 1 (serviço interno)

Um coordenador e um worker sobre o motor de laboratório. Só executa `fixture.hash` (hash determinístico). Não há modelo, SDK, shell, Git, escrita em repositório nem rota pública.

## Configuração

| Variável | Uso |
|---|---|
| `AO_DB_URL`, `AO_DB_USER`, `AO_DB_PASSWORD` | banco próprio do AO |
| `AO_GRANT_CREDENTIAL` | worker e `delegate`; 43 a 128 caracteres base64url; vem de Secret |
| `AO_WORKER_ID` | identidade do worker |
| `AO_PORT` | `/healthz` e `/metrics` (8080) |
| `AO_STEP_DELAY_MS` | só para ensaio de retomada: pausa entre a reserva e o start |

## Comandos do operador

```
java -jar agent-orchestrator.jar migrate
java -jar agent-orchestrator.jar delegate <budget> <unidades> <horas>
java -jar agent-orchestrator.jar submit <objetivo> <budget> <minutos> a b:a
java -jar agent-orchestrator.jar report <objetivo> <budget> <minutos> < validades.txt
java -jar agent-orchestrator.jar status|export|cancel <objetivo>
java -jar agent-orchestrator.jar revoke <grant>
```

Faça backup antes de `migrate`. O `delegate` imprime o identificador do grant, usado no `revoke`.

## Limites conhecidos

- A delegação é um grant local criado pelo operador. **Não** há identidade externa qualificada: AO-11 permanece aberta.
- O orçamento conta unidades de laboratório, sem valor monetário: AO-13 permanece aberta.
- AO-12 (workspace, sandbox, egress) não foi implementada.
- Grant com validade de até 7 dias. Sem grant válido ou sem saldo, o worker não reivindica tarefas. O mesmo vale para objetivo de um orçamento diferente do do grant: ele fica parado, sem gastar tentativas, até um worker com o orçamento certo ou até o prazo.
- Operação interrompida depois do start fica `UNKNOWN`, sem retry automático, e segura o workspace até análise. Não há comando para resolvê-la.
- Os recursos são serializados por um único workspace: uma tarefa em execução por vez.

## Retomada

Se o worker morre antes do start, o lease de 30 s expira, o coordenador reconcilia e outro worker tenta de novo (até 3 tentativas). Um worker antigo que acorda depois disso recebe `DENIED`.

## Relatório de validades

Uma linha `nome;AAAA-MM-DD` por credencial (nunca o valor dela); `#` comenta. O texto é montado no comando `report`, guardado em `ao_report` e selado pelo worker sob grant e orçamento. `export` mostra o relatório e `reportSealed`. Itens a menos de 14 dias saem como `ALERTA`, os vencidos como `VENCIDO`. Não há envio de aviso: o operador lê a saída. Exige `migrate` (V4), com backup antes; voltar à imagem anterior é suficiente para o rollback.

## Abrir PR (M9 onda 2, fatia 1)

```
AO_GRANT_CREDENTIAL=... java -jar agent-orchestrator.jar delegate-pr <budget> <unidades> <horas> <dono/repo>
java -jar agent-orchestrator.jar pr <objetivo> <budget> <minutos> <dono/repo> docs/arquivo.md "Título" < texto-novo.md
```

Um worker separado, com `AO_GITHUB_TOKEN` e a credencial desse grant, publica o arquivo numa branch `ao/...` e abre o PR. Ele nunca faz merge. `export` mostra `pullRequest`. Só aceita `.md` na raiz ou em `docs/`, com pedido de até 4096 bytes. Token: fine-grained, um repositório, Contents e Pull requests; a branch principal precisa de ruleset contra push direto. Tentativa incerta mantém uma unidade reservada; delegue com folga.

Regras `pr-regras-v1`, no envio e antes de chamar o GitHub: recusa segredo aparente no título ou texto (tokens GitHub, chaves `sk-`, AKIA, Slack, chave privada, JWT) e os arquivos `AGENTS.md`, `CLAUDE.md` e `SECURITY.md`. São regras locais em lugar do AES, que está em rascunho; a detecção por padrão não pega todo segredo.

Knowledge Engine (opcional, desligado): com `AO_KE_URL`, `AO_KE_TOKEN`, `AO_KE_REPOSITORY`, `AO_KE_COMMIT` e `AO_KE_GENERATION` no worker de PR, o corpo do PR recebe até 10 referências `caminho:linhas` do contrato v1, sem conteúdo. Falha do KE não impede o PR. Testado só contra um servidor simulado; o KE ainda não roda na VPS.
