# Design - AO-M2

## Dependencias
AO-M0, AO-M1.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-10 #10
Contrato start/events/status/cancel/inspect com capacidades e resultado; fake apenas para contrato, executor determinístico sem LLM.
Aceite: Testes de eventos, cancelamento, estados desconhecidos e operação sem modelo; nenhum mock como prova SDK.

### AO-11 #11
Identidade confiável externa, grants por repo/SHA/tool/action; allowlist e revalidação no despacho e egress; credencial por workload.
Aceite: Negar token ausente/revogado/expirado e ferramenta não admitida; zero despacho não autorizado, sem bypass.

### AO-12 #12
Isolar worktrees/processos, rede e credenciais; políticas SDK e tool calling efetivas; controlar hooks, skills, conteúdo não confiável.
Aceite: Testes reais de tentativa de escrita fora do workspace, prompt injection, egress, recursos e cleanup próprio; nenhuma alteração compartilhada.

### AO-13 #13
Admissão financeira antes de qualquer execução externa; reserva atômica, deadline, limite de turnos e retries; unknown não é zero.
Aceite: Corrida por último orçamento, revogação, cancelamento e excesso; sem fallback pago implícito.

O job offline da AO-12 limita o checkout ao README regular da revisão fornecida pelo Actions. Um Git temporário separado materializa o arquivo. O processo SDK recebe o conteúdo por entrada padrão, em contêiner isolado, sem acesso ao Git ou ao daemon. Configuração local, hooks, instruções do projeto e skills recebem marcadores de teste. O ensaio falha se um desses marcadores for executado ou transmitido.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
