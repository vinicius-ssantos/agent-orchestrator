# Design - AO-M11

## Dependencias
AO-M8, AO-M10.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-32 #32
Coordenação de branch, PR, CI, review e merge via Git Authority ou política existente; integração expected head SHA, sem alterar proteções.
Aceite: PR real sandbox, head drift e deny; merge/deploy separado de autorização de execução; rollback e reconciliação.

### AO-33 #33
Arquivar somente changes qualificadas, fechar issues e atualizar roadmap com verificador de evidências, GO/NO-GO/ADIAR.
Aceite: Teste de mudança incompleta, CI stale, merge ausente e referência inválida; manter issue aberta se requisito não satisfeito.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
