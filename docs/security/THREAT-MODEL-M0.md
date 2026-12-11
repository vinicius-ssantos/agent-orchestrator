# Modelo de ameaças — AO-M0
Cinco planos: controle (domínio puro), inteligência (propostas, sem autoridade), execução (futura porta), conhecimento (KE opcional), autoridade (IAM/Gateway/AES/Git). Nenhuma API pública, nenhum SDK, nenhum provedor habilitado.
| Ameaça | Controle M0 | Qualificação posterior |
|---|---|---|
| Identidade ou grant forjado pelo modelo | Contrato de intenção não concede autoridade | M2 IAM real |
| Versão antiga ou replay conflitante | CAS e eventId; rejeitar conflito | M1 DB real |
| Falsa conclusão | Estado exige verificação confiável; Evidence é candidato | M8 evidência real |
| Cancelamento prematuro | CANCELLING distinto de CANCELLED; prova de ausência de tentativa | M1/M2 reconciliação |
| Conteúdo malicioso/egress | Domínio sem I/O ou execução | M2 sandbox e testes negativos |
| Duplo escritor | Nenhum efeito habilitado | M1 claim/fence e reconciliação |
| Escalada financeira | Sem cliente de modelo ou credenciais | M2/M6 ledger e admissão |
Testes de arquitetura são barreira de regressão simples, não sandbox. Verificação no domínio é sinal interno a ser produzido por autoridade confiável, não token de segurança ou parâmetro de API. Sem gate humano obrigatório adicional; negativas técnicas permanecem fail-closed.
