# ADR-0005: Imutabilidade de Sessões ACTIVE e Separação entre SUPERSEDED e FINISHED

- **Status:** Aceito
- **Data:** 2026-12-21
- **Relacionado:** [ADR-0001](0001-immutable-versioning.md), Issue #143

## Contexto

O ADR-0001 e o `AGENTS.md` estabelecem que `TrainingPlan` e demais prescrições críticas seguem versionamento imutável: uma versão publicada não deve ser alterada retroativamente. Entretanto, existiam duas inconsistências no módulo `training`:

1. **`Training` permitia edição in-place em status `ACTIVE`**: enquanto `TrainingPlan.ensureEditable()` restringia alterações a `DRAFT` e `IN_REVIEW`, `Training.ensureEditable()` aceitava `ACTIVE`, permitindo mutar sessões já publicadas ao atleta sem gerar nova versão do plano. Além disso, `CreateTrainingUseCase` e `GenerateWeeklyTrainingsUseCase` só bloqueavam planos `FINISHED`, permitindo adicionar sessões a planos `ACTIVE`.
2. **Sobrecarga semântica do status `FINISHED`**: quando uma nova versão do `TrainingPlan` era ativada (`TransitionTrainingPlanStatusUseCase.publish`), a versão anterior e suas sessões ativas eram transicionadas para `FINISHED` — o mesmo status usado quando o atleta conclui efetivamente a periodização. Na interface (`AthleteTrainingPage`), versões substituídas apareciam indistintamente como "finalizadas".

## Decisão

1. **Política consistente de imutabilidade em `Training` e `TrainingPlan`:**
   - Sessões (`Training`) só podem ser editadas (detalhes, exercícios, prescrições, reordenação e blocos de atividade) nos status `DRAFT` e `IN_REVIEW`.
   - Planos (`TrainingPlan`) só podem receber novas sessões ou geração de semanas nos status `DRAFT` e `IN_REVIEW`.
   - Para alterar qualquer treino de um plano `ACTIVE`, o coach deve criar uma nova versão encadeada do plano (`CreateTrainingPlanVersionUseCase`), editar o rascunho (`DRAFT`/`IN_REVIEW`) e publicá-la (`ACTIVE`), preservando intacta a versão anterior.

2. **Separação explícita entre `SUPERSEDED` e `FINISHED` em `TrainingStatus`:**
   - **`SUPERSEDED`** (terminal): indica que o plano ou sessão foi substituído pela publicação de uma nova versão (`ACTIVE -> SUPERSEDED`, `cause = new_version_published`).
   - **`FINISHED`** (terminal): reservado à conclusão real pelo término da periodização (`ACTIVE -> FINISHED`).
   - Ambos os estados (`SUPERSEDED` e `FINISHED`) permanecem visíveis ao atleta no histórico de versões (`TrainingQueryService.ATHLETE_VISIBLE`), mas com rótulos distintos na UI (`Substituída` vs `Finalizada` / `substituído` vs `concluído`).

3. **Validação de faixas de `weekNumber` e `dayOfWeek`:**
   - `CreateTrainingRequest` valida via Bean Validation `weekNumber >= 1` (`@Min(1)`) e `dayOfWeek` entre `1` e `7` (`@Min(1)`, `@Max(7)`), espelhado nas invariantes de domínio em `Training`.

## Consequências

### Positivas
- Alinhamento total com o ADR-0001 e com a regra de versionamento imutável do `AGENTS.md`.
- Histórico clínico/esportivo fiel: o que o atleta viu em uma versão publicada nunca é mutado retroativamente.
- Clareza semântica para coach, atleta e auditoria entre planos/sessões concluídos (`FINISHED`) e substituídos por nova versão (`SUPERSEDED`).

### Negativas / Trade-offs
- Qualquer ajuste em um treino já publicado exige criar e publicar uma nova versão do `TrainingPlan` (fluxo já suportado pela API e UI via cópia de sessões).
