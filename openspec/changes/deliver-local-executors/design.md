# Design - AO-M5

## Dependencias
AO-M2.

## Solucao candidata e alternativas
Consultar docs/especificacoes/AO-especificacao-Spring-AI-v2.md e ADRs; privilegiar o menor mecanismo qualificado. Nao duplicar autoridades nem scheduler. Decisao por ablatacao e evidencia.

### AO-19 #19
Scripts, Git e OpenRewrite primeiro; Spring AI/Ollama e ONNX candidatos para tarefas simples; preflight RAM/VRAM, modelo/digest e qualidade.
Aceite: Comparação determinístico/local/remoto admitido; medir custo e recursos, fallback explícito, operação sem LLM.

## Seguranca e rollback
Fail-closed em ausencia de autorizacao ou evidencia; preservar efeitos externos e reconciliar antes de retry. Feature flags para candidatos; rollback nao pode reabrir acesso revogado. CI e revisao automatizada no SHA exato; nenhuma chamada paga sem admissao.
