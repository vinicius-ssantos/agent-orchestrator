# ADR 0005 — baseline e fronteiras da implementação
Estado: decisão para o incremento M0, condicionada à compilação/CI. Java 21 LTS, Boot 4.2.0, BOM Spring AI 2.1.0. A biblioteca spring-ai-model fica em escopo de teste; nenhum starter de fornecedor, inferência, servidor HTTP ou executor é ativado. Spring AI Agent continua laboratório futuro. Java 25 será avaliado no CI; sem exigir upgrade local.
## Inventário em revisões fixas (11/12/2026)
| Componente | Revisão | Disposição |
|---|---|---|
| AES | 5bfcd488719c142cb51a7a66da30eae6681a9f16 | Reutilizar contratos/ideias de coordinator, worker-routing e ADR 0005; sem importar fila experimental |
| WorkflowEngine | c4976d9dc5e0c25e8b6ab73c254513613a37a981 | JpaWorkerStepClaimAdapter apenas busca candidatos; StepPoller despacha separadamente; ACP-93 prova isolada, não caminho real. ADIAR integração; JDBC mínimo candidato M1 |
| Gateway | 25c10fd8961ac5eed7f8048d8ca4b52ccc84b036 | Autoridade de ferramentas futura, sem ampliar allowlist |
| Workspace | 70ba5e70794c256d810326483911632c6458b275 | Reutilizar ferramentas tipadas e isolamento após qualificação M2; não replicar shell |
| Git Authority | 24d26f732115a96e7e22b5edb2d60b9ceb4483bc | NO_GO operacional no README; integração futura, sem merge autônomo por AO |
| Code Runtime | 971d0855683712250b8f689b6ea102243ea81b63 | Composição de ferramentas, não scheduler de goals |
| KE | 0868138fde8453fa05335f02284de4a00fd102f2 | Contexto opcional, sem dependência circular |
Comparação estrutural, não benchmark de throughput. Não rodar dois motores sobre mesmos jobs. Testar JDBC em banco descartável M1, reavaliar engine quando possuir invariantes reais. Dependências diretas Boot/Spring AI Apache-2.0 conforme POM local; PostgreSQL JDBC BSD-2-Clause candidato M1. Inventário transitivo e SBOM na qualificação de release, sem redistribuir código alheio. Wrapper Maven 3.3.4/3.10.0 reaproveitado da KE-M18, configuração original e checksum preservados.
## Reversão
Sem efeito externo na M0; revert de código/documentação não altera recursos compartilhados. M1 não pode despachar SDK até M2/M3 e grant válido.
