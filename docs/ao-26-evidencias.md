# AO-26 — Conferência de um PR aberto

Execute a partir de uma cópia confiável do verificador com Git, Python 3 e
gh autenticado para leitura de PRs e Actions. Busque os objetos do head sem
executar código do PR. Fora da branch candidata, prepare um JSON com os campos
`pr` (inteiro), `head` e `base` (SHAs completos do PR e da main revisada)
e `files` (mapa de caminho relativo para SHA-256 hexadecimal dos bytes de cada
blob aprovado, sem conversão de fim de linha). Obtenha os hashes do material
revisado de forma independente. Gerar a política automaticamente do próprio
diff eliminaria a verificação de escopo.

Execute `python3 scripts/evidence_gate.py /caminho/politica.json`. Só aceite
saída JSON com código zero. Guarde os IDs e tentativas dos quatro workflows e
cinco jobs junto da revisão. O verificador recusa vínculos ausentes (inclusive
se o GitHub já descartou a associação após merge), renomes, remoções, links,
mais de 100 arquivos ou CI incompleto. Rode `python3 -B -O scripts/test_evidence_gate.py`
para exercitar recusas offline.

As duas matrizes Java exigem verify e conferência dos XMLs Surefire. O digest
impresso identifica os relatórios daquela execução. A consulta remota usa o
resultado das etapas, sem baixar XMLs. Revise também os modos de arquivo e o
conteúdo dos workflows e verificadores. O head é o do PR, o checkout padrão
do Actions pode ser um merge de teste cuja base antecede a main atual.
A saída não atesta teste da integração final nem concede autoridade de merge.
Revalide antes da integração e use expected head SHA. Para rollback, reverta
a alteração e mantenha a integração bloqueada até nova verificação.
