# Conferência do aceite — AO-22 e AO-26 (01/01/2027)

Provas de laboratório na `main`. Vale o CI no SHA do PR que integrar este registro.

## AO-22 — Planejador determinístico e replanejamento versionado

| Aceite | Prova |
|---|---|
| DAG válido e acíclico | `DagTest`, `invalidDagAndUnknownTargetsFailBeforeScheduling` |
| Histórico preservado | `recheckUsesNewRevisionAndKeepsReceiptsAndSubmissionAfterRestart`, `migratingV6PreservesThePlanAndExistingAttempt` |
| Limite de replanejamento | `limitPersistsAndNoActionIsAllowedOnPause`, `noProgressRequiresEvidenceAndLimitCannotBeResetByChangingIds` |
| Hierarquia e caminho rápido | `hierarchyCannotBroadenAuthorityOrDeadline`, `fixedTemplatesHaveObservableDependenciesAndSingleTaskFastPath` |
| Agendador sem consulta a modelo | por construção: o planejador e a fila não têm cliente de modelo |

## AO-26 — Evidências Git, testes e CI no SHA exato

| Aceite | Prova |
|---|---|
| CI de SHA antigo não qualifica | `test_stale_and_forged`, `test_ci_must_refer_to_reviewed_base`, `test_head_changed_during_check` |
| Referência falsa | `test_untrusted_references` |
| Teste ignorado e relatório incompleto | `test_xml_requires_actual_complete_passing_cases`, `test_truncation` |
| Sem PASS por opinião de modelo | o verificador só lê Git e a API do GitHub |

O encerramento dessas issues não arquiva as changes dos marcos nem qualifica os
demais itens do AO-M7 e do AO-M8.
