# ADR 0012 — Identidade do worker pelo CAP, autorização no AO

Estado: proposta. Nada implementado, qualificado ou implantado. AO-11 permanece aberta.

## Contexto

AO-11 pede identidade confiável externa, grants por repositório, SHA, ferramenta e ação, revalidação no despacho e no egress e credencial por workload. Os grants atuais (ADR 0007) são autoridade local de laboratório: o token é provisionado pelo próprio AO e não prova quem é o worker.

O [Credential Authority Platform (CAP)](https://github.com/vinicius-ssantos/credential-authority-platform), lido no commit `2e02c81` sem executar o laboratório, autentica workloads por mTLS e asserção EdDSA vinculada ao certificado e ao corpo da requisição, e autoriza tarefas com negação por padrão, expiração, revogação e orçamento. O CAP declara não estar qualificado. Seu catálogo não tem escrita no GitHub, grant por SHA nem as ferramentas do AO.

## Decisão proposta

O CAP responde quem é o worker. O AO continua sendo a autoridade sobre o que ele pode fazer: repositório, SHA, workspace, ferramenta, orçamento, lease e fencing permanecem nos grants do AO. Uma resposta positiva do CAP nunca amplia um grant.

- Cada worker tem chave e certificado próprios. Não reutilizar credencial de sessão, de operador ou de outro serviço.
- O grant do AO passa a ficar vinculado à identidade verificada. Sem identidade verificada, expirada, desabilitada ou indisponível: nenhuma reserva nem despacho.
- A verificação é repetida antes do despacho e do egress. Falha do CAP não aciona caminho alternativo.

## Em aberto

- `github.pr` e `claude.ask` seguem com as credenciais atuais.
- Vínculo entre a tarefa do CAP e o grant do AO, e reconciliação após restore.

## Primeira fatia e aceite

Somente com o laboratório sintético do CAP, sem credencial real nem chamada paga: worker inscrito, desconhecido, desabilitado, com asserção expirada e com certificado de outro worker; CAP indisponível. Nos casos negativos, zero reserva e zero despacho, conferidos no banco.

Isso não fecha AO-11. Faltam autoridade real, prova de ponta a ponta no SHA e a admissão do uso do CAP nesse escopo pelas regras dele.

## O que ainda impede qualificar o AO-11

- **Autoridade real:** só existe o laboratório sintético. O worker configura `CapIdentity` pelas variáveis `AO_CAP_*` desde 01/01/2027, sem prova contra uma instância real; não há inscrição, rotação nem guarda de chave de um worker real.
- **Prova de identidade:** `identity.verify` comprova o worker no momento da chamada; não autoriza a escrita que vem depois. A operação está na `main` do CAP; não houve revisão independente registrada aqui.
- **Custo no CAP:** o log de auditoria é lido inteiro a cada requisição e não é rotacionado; verificações frequentes deixam o broker mais lento. Não medido.
- **Alcance:** com a configuração presente, o worker exige a verificação nas três ferramentas (`fixture.hash`, `github.pr`, `claude.ask`), todas pelo mesmo `ExecutorPort`. Comandos do operador não são verificados.
- **Leitura e cancelamento:** consultar, inspecionar e listar eventos passaram a exigir identidade verificada, uma requisição ao CAP por chamada. Cancelar trabalho não concluído continua só com a credencial do grant, de propósito: reduz o efeito e precisa funcionar com o CAP fora do ar.
- **Vínculo:** a tarefa do CAP é fixa na configuração, sem relação com cada grant, e não há reconciliação após restore.
- **Motivo da recusa:** o chamador recebe a mesma negação para qualquer falha. O log do processo distingue recusa do CAP (com o status HTTP) de indisponibilidade; não há registro durável no journal.

## Alternativas

Manter somente os grants locais: não atende à identidade externa. Delegar toda a autorização ao CAP: exigiria SHA e ferramentas que o catálogo não tem e duplicaria a autoridade do AO.

## Rollback

Desligar a verificação mantém o AO no modo de laboratório atual, com AO-11 aberta. Não habilitar efeitos externos por essa via.

## Primeira fatia (31/12/2026)

Implementada no laboratório sintético, no commit `73c0ceb`:

- `WorkerIdentity` restringe reserva, início e conclusão ao principal do grant; o construtor sem identidade mantém o modo de laboratório, e nenhum processo do serviço configura o CAP;
- `CapIdentity` usa uma leitura de metadados admitida como prova, porque o CAP não tem operação só de verificação;
- três testes no PostgreSQL cobrem principal diferente, identidade indisponível e perda entre reserva, despacho e resultado;
- `scripts/cap_identity_lab.py` passou contra o broker do CAP em `2e02c81`: identidade admitida; recusa de identidade não registrada, certificado de outro worker, chave errada, asserção expirada, tarefa expirada e principal diferente do grant; agente desabilitado; broker indisponível. As recusas conferem orçamento sem reserva nem uso, não o motivo devolvido pelo CAP.

O workflow `cap.yml` passou a executar o roteiro no CI, com o CAP fixado em `2e02c81`; vale como evidência somente o resultado no SHA avaliado.

Limites: a imagem do laboratório depende dos pacotes publicados pelo Alpine no momento da construção, e cada verificação consome orçamento da tarefa. Nada aqui qualifica identidade de produção nem fecha o AO-11.

## Operação de verificação (01/01/2027)

`CapIdentity` passou a usar `identity.verify` (credential-authority-platform#145), implementada no commit `7061375` do CAP. A operação exige uma tarefa que a liste, consome a asserção e não consome orçamento. Com isso, a seção anterior sobre a leitura de metadados é histórica.

O dono integrou a operação pelo credential-authority-platform#146; o `cap.yml` fixa o commit `6b79c74` da `main` do CAP.

## Adiado: identidade numa instância persistente (01/01/2027)

Acordado com a sessão do CAP: não criar agora o comando que concede `identity.verify` na instância persistente. O laboratório sintético já exercita o adaptador (inscrito, desabilitado, recusado e indisponível). O que ele não prova é um worker do AO contra uma instância persistente.

Antes disso, o CAP precisa de uma regra, integrada pelo dono, que diga quem pode portar uma identidade, para qual workload e como é revogada. Hoje `docs/security/local-real-secrets.md` do CAP impede exportar a identidade remota na instância com segredos reais. O comando deve ser desenhado junto com essa regra.

Quando for retomado: `cap.py remote export` gera um único JSON (`ca`, `cert`, `tls_key`, `signing_key`, sem emissor, sujeito, audiência ou tarefa), e o AO lê arquivos PEM separados. O AO-11 continua aberto.
