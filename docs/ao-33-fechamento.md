# AO-33 — Conferência antes de arquivar uma change

```bash
python3 -B scripts/closure_gate.py <change> --pr <número> [--pr <número>]
```

Precisa de Git, Python 3 e `gh` autenticado para leitura, com a `main` atual já
buscada. O verificador responde `GO` somente quando, na `main` atual: todas as
tarefas da change estão marcadas; cada `AO-xx #n` aponta para a issue de mesmo
identificador; os PRs informados foram integrados e estão contidos na `main`; e
os workflows exigidos pelo `evidence_gate.py` passaram no push desse SHA.
Qualquer outra situação é `BLOCKED`, e a issue permanece aberta.

Ele não arquiva, não fecha issue nem altera o roadmap. Também não julga o
conteúdo: uma tarefa marcada sem prova passa por esta conferência, e a lista de
PRs que entregaram a change é informada por quem executa. `NO-GO` e `ADIAR` de
experimentos continuam sendo registro da própria change.
