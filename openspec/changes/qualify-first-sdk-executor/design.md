# Design - AO-M3

## Dependencias
AO-M2.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-14 #14
Qualificar primeiro Codex SDK (ou alternativa homologada), fixar versão, auth oficial, sandbox, sessão, capacidade e uso; verificar suporte programático a goal nativo sem pressupor API.
Aceite: Matriz de capacidade e fixtures offline; real somente com autorização/recursos válidos; BLOCKED se ausentes.

### AO-15 #15
Implementar adapter externo em TypeScript/Python/CLI oficial conforme versão qualificada; normalizar eventos e cancelamento, output/usage, sessão e inspeção.
Aceite: Testes de streaming, timeout, crash e cancelamento ambíguo; RECONCILING sem novo escritor; sem transferência de credenciais.

### AO-16 #16
Executar tarefa sandbox real com mudança, diff, testes e qualificação; benchmark inicial A /goal nativo versus B AO com mesmo Codex/modelo/base/limites, quando interface suportada.
Aceite: Pré-registro antes de holdout; medir tempo/custo/qualidade e intervenção, guardar falhas; não declarar superioridade nem exigir merge automático por smoke.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
