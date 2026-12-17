package com.fitness.procoach.nutrition.domain;

import com.fitness.procoach.coach.domain.CoachId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Agregado raiz do bounded context Nutrition. Representa uma única versão de uma dieta.
 *
 * <p>Regras inegociáveis aplicadas aqui:
 * <ul>
 *   <li>Nunca sobrescrever: cada alteração gera uma nova versão (v1 -> v2 -> v3) com
 *       histórico encadeado via {@code previousVersionId} (US-015).</li>
 *   <li>Versões anteriores tornam-se somente leitura (US-015).</li>
 *   <li>Macronutrientes obrigatórios; carboidratos e gorduras aceitam zero (T-087/US-014).</li>
 *   <li>Objetivo definido na criação (US-011).</li>
 *   <li>Exclusão lógica (soft-delete), nunca DELETE físico.</li>
 *   <li>Referências a outros agregados por UUID (coachId, athleteId).</li>
 *   <li>Totais de macros são <b>derivados dos itens das refeições</b> quando há refeições
 *       (T-085 / docs/nutricao-plano-alimentar.md §3.3).</li>
 *   <li>Warnings estruturados informativos — nunca bloqueiam (T-087).</li>
 * </ul>
 *
 * <p>Framework-agnostic: nenhuma anotação Spring/JPA neste pacote.
 */
public class Diet {

    private final DietId id;
    private final CoachId coachId;
    private final AthleteId athleteId;
    private DietObjective objective;
    private final Macronutrients targetMacros; // metas prescritas pelo coach (imutáveis na versão — T-112)
    private Macronutrients macros; // snapshot dos totais (derivados dos itens, ou fallback para targetMacros)
    private DietStatus status;
    private final int version;
    private final DietId previousVersionId;
    private final String changeReason;
    private final UUID createdBy;
    private UUID updatedBy;
    private final Instant createdAt;
    private Instant updatedAt;
    private boolean readOnly;
    private boolean deleted;
    private final List<Meal> meals = new ArrayList<>();
    private final List<Supplement> supplements = new ArrayList<>();
    private final List<DietWarning> warnings = new ArrayList<>();
    private final List<DietEvent> domainEvents = new ArrayList<>();

    private Diet(DietId id, CoachId coachId, AthleteId athleteId, DietObjective objective,
                 Macronutrients targetMacros, Macronutrients macros, DietStatus status, int version,
                 DietId previousVersionId, String changeReason, UUID createdBy, UUID updatedBy,
                 Instant createdAt, Instant updatedAt, boolean readOnly, boolean deleted) {
        this.id = Objects.requireNonNull(id, "id");
        this.coachId = Objects.requireNonNull(coachId, "coachId");
        this.athleteId = Objects.requireNonNull(athleteId, "athleteId");
        this.objective = Objects.requireNonNull(objective, "objective");
        this.targetMacros = Objects.requireNonNull(targetMacros, "targetMacros");
        this.macros = Objects.requireNonNull(macros, "macros");
        this.status = Objects.requireNonNull(status, "status");
        this.version = version;
        this.previousVersionId = previousVersionId;
        this.changeReason = changeReason;
        this.createdBy = Objects.requireNonNull(createdBy, "createdBy");
        this.updatedBy = updatedBy;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = updatedAt;
        this.readOnly = readOnly;
        this.deleted = deleted;
    }

    /**
     * Reconstitui o agregado a partir do estado persistido (uso exclusivo da
     * camada de infraestrutura).
     */
    public static Diet reconstitute(DietId id, CoachId coachId, AthleteId athleteId,
                                    DietObjective objective, Macronutrients targetMacros,
                                    Macronutrients macros, DietStatus status, int version,
                                    DietId previousVersionId, String changeReason, UUID createdBy,
                                    UUID updatedBy, Instant createdAt, Instant updatedAt,
                                    boolean readOnly, boolean deleted, List<Meal> meals,
                                    List<Supplement> supplements, List<DietWarning> warnings) {
        Diet diet = new Diet(id, coachId, athleteId, objective, targetMacros, macros, status, version,
                previousVersionId, changeReason, createdBy, updatedBy, createdAt, updatedAt,
                readOnly, deleted);
        if (meals != null) {
            diet.meals.addAll(meals);
        }
        if (supplements != null) {
            diet.supplements.addAll(supplements);
        }
        if (warnings != null) {
            diet.warnings.addAll(warnings);
        }
        return diet;
    }

    public static Diet reconstitute(DietId id, CoachId coachId, AthleteId athleteId,
                                    DietObjective objective, Macronutrients macros,
                                    DietStatus status, int version, DietId previousVersionId,
                                    String changeReason, UUID createdBy, UUID updatedBy,
                                    Instant createdAt, Instant updatedAt, boolean readOnly,
                                    boolean deleted, List<Meal> meals, List<Supplement> supplements,
                                    List<DietWarning> warnings) {
        return reconstitute(id, coachId, athleteId, objective, macros, macros, status, version,
                previousVersionId, changeReason, createdBy, updatedBy, createdAt, updatedAt,
                readOnly, deleted, meals, supplements, warnings);
    }

    /**
     * Cria a primeira versão (v1) de uma dieta, em estado Rascunho.
     */
    public static Diet create(CoachId coachId, AthleteId athleteId, DietObjective objective,
                              Macronutrients targetMacros, UUID createdBy) {
        Instant now = Instant.now();
        Diet diet = new Diet(DietId.random(), coachId, athleteId, objective, targetMacros, targetMacros,
                DietStatus.DRAFT, 1, null, null, createdBy, createdBy, now, now, false, false);
        diet.registerEvent(new DietCreated(diet.id, coachId, athleteId, objective, targetMacros, createdBy, now));
        return diet;
    }

    /**
     * Cria a primeira versão (v1) de uma dieta a partir de uma proposta de IA (T-088).
     * A dieta nasce com refeições, itens, suplementos e warnings já populados.
     * Emite evento {@code DietCreated}.
     */
    public static Diet createFromAiProposal(CoachId coachId, AthleteId athleteId,
                                            DietObjective objective, Macronutrients targetMacros,
                                            String changeReason, UUID createdBy,
                                            List<Meal> meals, List<Supplement> supplements,
                                            List<DietWarning> warnings) {
        Instant now = Instant.now();
        Diet diet = new Diet(DietId.random(), coachId, athleteId, objective, targetMacros, targetMacros,
                DietStatus.DRAFT, 1, null, changeReason, createdBy, createdBy, now, now, false, false);
        if (meals != null) {
            diet.meals.addAll(meals);
        }
        if (supplements != null) {
            diet.supplements.addAll(supplements);
        }
        if (warnings != null) {
            diet.warnings.addAll(warnings);
        }
        diet.recalculateMacrosFromMeals();
        diet.registerEvent(new DietCreated(diet.id, coachId, athleteId, objective, diet.targetMacros(), createdBy, now));
        return diet;
    }

    /**
     * Cria uma nova versão a partir desta, baseada em uma proposta de IA (T-088).
     * A versão atual torna-se somente leitura (readOnly=true).
     * As refeições, itens, suplementos e warnings da proposta são usados na nova versão.
     * Emite evento {@code DietVersioned}.
     */
    public Diet createNewVersionFromAiProposal(DietObjective newObjective, Macronutrients newTargetMacros,
                                               String changeReason, UUID changedBy,
                                               List<Meal> meals, List<Supplement> supplements,
                                               List<DietWarning> warnings) {
        if (readOnly) {
            throw new IllegalStateException("Cannot create a new version from a read-only version");
        }
        if (deleted) {
            throw new IllegalStateException("Cannot create a new version from a deleted diet");
        }
        if (changeReason == null || changeReason.isBlank()) {
            throw new IllegalArgumentException("changeReason is required to create a new version");
        }
        Instant now = Instant.now();
        this.readOnly = true;
        this.updatedBy = changedBy;
        this.updatedAt = now;

        Diet next = new Diet(DietId.random(), coachId, athleteId, newObjective, newTargetMacros, newTargetMacros,
                DietStatus.DRAFT, version + 1, id, changeReason, changedBy, changedBy, now, now, false, false);
        if (meals != null) {
            next.meals.addAll(meals);
        }
        if (supplements != null) {
            next.supplements.addAll(supplements);
        }
        if (warnings != null) {
            next.warnings.addAll(warnings);
        }
        next.recalculateMacrosFromMeals();

        next.registerEvent(new DietVersioned(next.id, id, version + 1, newObjective, newTargetMacros,
                changeReason, changedBy, now));
        return next;
    }

    /**
     * Marca esta versão como somente leitura (freeze) — usado ao criar nova versão.
     * Retorna this para encadeamento.
     */
    public Diet freeze(UUID frozenBy) {
        if (readOnly) {
            return this;
        }
        this.readOnly = true;
        this.updatedBy = frozenBy;
        this.updatedAt = Instant.now();
        return this;
    }

    /**
     * Cria uma nova versão a partir desta. A versão atual torna-se somente leitura.
     * O motivo da alteração é obrigatório (US-016).
     * As refeições, itens, suplementos e warnings são copiados (snapshot) para a nova versão.
     */
    public Diet createNewVersion(DietObjective newObjective, Macronutrients newMacros,
                                 String changeReason, UUID changedBy) {
        if (readOnly) {
            throw new IllegalStateException("Cannot create a new version from a read-only version");
        }
        if (deleted) {
            throw new IllegalStateException("Cannot create a new version from a deleted diet");
        }
        if (changeReason == null || changeReason.isBlank()) {
            throw new IllegalArgumentException("changeReason is required to create a new version");
        }
        Instant now = Instant.now();
        this.readOnly = true;
        this.updatedBy = changedBy;
        this.updatedAt = now;

        // Copia refeições e itens (deep copy para nova versão)
        List<Meal> copiedMeals = new ArrayList<>();
        for (Meal meal : this.meals) {
            List<MealItem> copiedItems = new ArrayList<>();
            for (MealItem item : meal.items()) {
                copiedItems.add(item.copyWithNewId());
            }
            Meal copiedMeal = Meal.reconstitute(
                    MealId.random(), meal.name(), meal.order(), meal.time(),
                    meal.notes(), meal.target(), copiedItems);
            copiedMeals.add(copiedMeal);
        }

        // Copia suplementos (snapshot)
        List<Supplement> copiedSupplements = new ArrayList<>(this.supplements);

        // Copia warnings (snapshot)
        List<DietWarning> copiedWarnings = new ArrayList<>(this.warnings);

        Diet next = new Diet(DietId.random(), coachId, athleteId, newObjective, newMacros, newMacros,
                DietStatus.DRAFT, version + 1, id, changeReason, changedBy, changedBy, now, now, false, false);
        next.meals.addAll(copiedMeals);
        next.supplements.addAll(copiedSupplements);
        next.warnings.addAll(copiedWarnings);

        // Recalcula totais da nova versão a partir dos itens copiados sem alterar targetMacros (T-112)
        next.recalculateMacrosFromMeals();

        next.registerEvent(new DietVersioned(next.id, id, version + 1, newObjective, newMacros,
                changeReason, changedBy, now));
        return next;
    }

    private void requireEditable(String action) {
        if (readOnly) {
            throw new IllegalStateException("Cannot " + action + " on a read-only version");
        }
        if (deleted) {
            throw new IllegalStateException("Cannot " + action + " on a deleted diet");
        }
        if (status != DietStatus.DRAFT) {
            throw new IllegalStateException("Cannot " + action + " when diet status is " + status);
        }
    }

    /**
     * Adiciona uma refeição à dieta (apenas em rascunho).
     */
    public void addMeal(Meal meal) {
        Objects.requireNonNull(meal, "meal");
        requireEditable("add meal");
        meals.add(meal);
        recalculateMacrosFromMeals();
        this.updatedAt = Instant.now();
    }

    /**
     * Remove uma refeição da dieta pelo id (apenas em rascunho).
     */
    public boolean removeMeal(MealId mealId) {
        requireEditable("remove meal");
        boolean removed = meals.removeIf(m -> m.id().equals(mealId));
        if (removed) {
            recalculateMacrosFromMeals();
            this.updatedAt = Instant.now();
        }
        return removed;
    }

    /**
     * Adiciona um item a uma refeição da dieta (apenas em rascunho) e recalcula os totais.
     */
    public void addMealItem(MealId mealId, MealItem item) {
        Objects.requireNonNull(mealId, "mealId");
        Objects.requireNonNull(item, "item");
        requireEditable("add meal item");
        Meal meal = meals.stream()
                .filter(m -> m.id().equals(mealId))
                .findFirst()
                .orElseThrow(() -> new MealNotFoundException(mealId.value()));
        meal.addItem(item);
        recalculateMacrosFromMeals();
        this.updatedAt = Instant.now();
    }

    /**
     * Duplica uma refeição existente e todos os seus itens (com novos IDs) na dieta em rascunho (T-122 / #264).
     * Recalcula os totais da dieta sem alterar {@code targetMacros}.
     */
    public Meal duplicateMeal(MealId sourceMealId, String newName, String newTime, Integer newOrder) {
        Objects.requireNonNull(sourceMealId, "sourceMealId");
        requireEditable("duplicate meal");
        Meal source = meals.stream()
                .filter(m -> m.id().equals(sourceMealId))
                .findFirst()
                .orElseThrow(() -> new MealNotFoundException(sourceMealId.value()));
        String resolvedName = (newName == null || newName.isBlank())
                ? source.name() + " (cópia)" : newName.trim();
        String resolvedTime = (newTime == null || newTime.isBlank()) ? source.time() : newTime.trim();
        int resolvedOrder = newOrder != null ? newOrder : meals.size() + 1;
        List<MealItem> copiedItems = source.items().stream()
                .map(MealItem::copyWithNewId)
                .toList();
        Meal duplicated = Meal.reconstitute(
                MealId.random(), resolvedName, resolvedOrder, resolvedTime,
                source.notes(), source.target(), copiedItems);
        meals.add(duplicated);
        recalculateMacrosFromMeals();
        this.updatedAt = Instant.now();
        return duplicated;
    }

    /**
     * Atualiza quantidade, medida caseira, preparo e snapshot de macros de um item existente
     * em uma refeição da dieta (T-112 / #254, apenas em rascunho não congelado) e recalcula os totais.
     */
    public MealItem updateMealItem(MealId mealId, MealItemId itemId, double quantityG,
                                   String householdMeasure, String preparation,
                                   Macronutrients macrosSnapshot) {
        return updateMealItem(mealId, itemId, quantityG, QuantityUnit.GRAM, quantityG, null,
                householdMeasure, preparation, macrosSnapshot);
    }

    /**
     * Atualiza quantidade (gramas + unidade), peso cozido estimado, medida caseira, preparo e snapshot
     * de macros de um item existente em uma refeição da dieta em rascunho (T-122 / #264).
     */
    public MealItem updateMealItem(MealId mealId, MealItemId itemId, double quantityG,
                                   QuantityUnit quantityUnit, double quantityValue,
                                   Double estimatedCookedWeightG, String householdMeasure,
                                   String preparation, Macronutrients macrosSnapshot) {
        Objects.requireNonNull(mealId, "mealId");
        Objects.requireNonNull(itemId, "itemId");
        Objects.requireNonNull(macrosSnapshot, "macrosSnapshot");
        requireEditable("update meal item");
        Meal meal = meals.stream()
                .filter(m -> m.id().equals(mealId))
                .findFirst()
                .orElseThrow(() -> new MealNotFoundException(mealId.value()));
        MealItem updated = meal.updateItem(itemId, quantityG, quantityUnit, quantityValue,
                estimatedCookedWeightG, householdMeasure, preparation, macrosSnapshot);
        if (updated == null) {
            throw new MealItemNotFoundException(itemId.value());
        }
        recalculateMacrosFromMeals();
        this.updatedAt = Instant.now();
        return updated;
    }

    /**
     * Remove um item de uma refeição da dieta (apenas em rascunho) e recalcula os totais.
     */
    public boolean removeMealItem(MealId mealId, MealItemId itemId) {
        Objects.requireNonNull(mealId, "mealId");
        Objects.requireNonNull(itemId, "itemId");
        requireEditable("remove meal item");
        Meal meal = meals.stream()
                .filter(m -> m.id().equals(mealId))
                .findFirst()
                .orElseThrow(() -> new MealNotFoundException(mealId.value()));
        boolean removed = meal.removeItem(itemId);
        if (removed) {
            recalculateMacrosFromMeals();
            this.updatedAt = Instant.now();
        }
        return removed;
    }

    /**
     * Adiciona um suplemento à dieta (T-090, apenas em rascunho).
     */
    public void addSupplement(Supplement supplement) {
        Objects.requireNonNull(supplement, "supplement");
        requireEditable("add supplement");
        supplements.add(supplement);
        this.updatedAt = Instant.now();
    }

    /**
     * Remove um suplemento da dieta pelo nome (apenas em rascunho).
     */
    public boolean removeSupplement(String name) {
        requireEditable("remove supplement");
        boolean removed = supplements.removeIf(s -> s.name().equalsIgnoreCase(name));
        if (removed) {
            this.updatedAt = Instant.now();
        }
        return removed;
    }

    /**
     * Retorna os suplementos da dieta (somente leitura).
     */
    public List<Supplement> supplements() {
        return Collections.unmodifiableList(supplements);
    }

    /**
     * Recalcula os totais armazenados ({@code macros}) a partir dos itens das refeições,
     * sem jamais alterar {@code targetMacros} (T-112 / #254).
     * Quando não há refeições ou itens, volta ao fallback de {@code targetMacros}.
     */
    public void recalculateMacrosFromMeals() {
        this.macros = calculateTotalsFromMeals();
    }

    /**
     * Retorna os totais calculados a partir das refeições (somente leitura).
     * Se não houver refeições ou itens, retorna {@code targetMacros} (modo MACRO_BUDGET — T-112).
     */
    public Macronutrients calculateTotalsFromMeals() {
        if (meals.isEmpty()) {
            return targetMacros;
        }
        double calories = 0;
        double protein = 0;
        double carbohydrates = 0;
        double fat = 0;
        boolean hasAnyItems = false;
        for (Meal meal : meals) {
            Macronutrients totals = meal.calculateTotals();
            if (totals != null) {
                calories += totals.calories();
                protein += totals.protein();
                carbohydrates += totals.carbohydrates();
                fat += totals.fat();
                hasAnyItems = true;
            }
        }
        if (hasAnyItems) {
            return Macronutrients.of(calories, protein, carbohydrates, fat);
        }
        return targetMacros;
    }

    /**
     * Gera warnings estruturados para esta dieta com base nos macros e perfil do atleta (T-087 / T-112).
     * <p>
     * Os warnings são informativos — nunca bloqueiam a criação/aprovação.
     * A decisão final sempre pertence ao coach (regra inegociável).
     */
    public List<DietWarning> generateWarnings(double weightKg, double tmbKcal, double getKcal,
                                              double balancePercent, EnergyBalance.Classification classification) {
        Macronutrients totals = calculateTotalsFromMeals();
        List<DietWarning> result = DietWarningEvaluator.evaluateWithBalance(
                totals.calories(), totals.protein(), totals.carbohydrates(), totals.fat(),
                weightKg > 0 ? weightKg : null,
                tmbKcal > 0 ? tmbKcal : null,
                getKcal > 0 ? balancePercent : null,
                classification,
                null);
        this.warnings.clear();
        this.warnings.addAll(result);
        return result;
    }

    /**
     * Avalia e atualiza os warnings desta dieta a partir dos totais efetivos e do perfil
     * energético opcional do atleta (T-112 / #254). Mesmo sem avaliação registrada,
     * regras intrínsecas de macros (zeros e consistência 4/4/9) continuam sendo geradas.
     */
    public List<DietWarning> evaluateWarnings(Double weightKg, Double tmbKcal, Double getKcal) {
        List<DietWarning> result = DietWarningEvaluator.evaluate(
                calculateTotalsFromMeals(), weightKg, tmbKcal, getKcal, null);
        this.warnings.clear();
        this.warnings.addAll(result);
        return result;
    }

    /**
     * Retorna os warnings atuais da dieta (somente leitura).
     */
    public List<DietWarning> warnings() {
        return Collections.unmodifiableList(warnings);
    }

    /**
     * Retorna os macros derivados para resposta da API (T-087).
     * Inclui: g/kg, %kcal, kcal/kg, consistência 4/4/9.
     *
     * @param weightKg peso do atleta em kg
     * @return objeto com valores derivados
     */
    public DerivedMacros derivedMacros(double weightKg) {
        Macronutrients totals = calculateTotalsFromMeals();
        return new DerivedMacros(
                totals.proteinGPerKg(weightKg),
                totals.carbohydratesGPerKg(weightKg),
                totals.fatGPerKg(weightKg),
                totals.proteinPctKcal(),
                totals.carbohydratesPctKcal(),
                totals.fatPctKcal(),
                totals.kcalPerKg(weightKg),
                totals.calculatedCalories(),
                totals.calories(),
                totals.consistencyDeltaKcal(),
                totals.consistencyDeltaPercent(),
                totals.isConsistent()
        );
    }

    /**
     * Valores derivados dos macros para exibição (T-087).
     */
    public record DerivedMacros(
            double proteinGPerKg,
            double carbohydratesGPerKg,
            double fatGPerKg,
            double proteinPctKcal,
            double carbohydratesPctKcal,
            double fatPctKcal,
            double kcalPerKg,
            double calculatedCalories,
            double declaredCalories,
            double consistencyDeltaKcal,
            double consistencyDeltaPercent,
            boolean isConsistent
    ) {
    }

    /**
     * Transiciona o estado da dieta seguindo o fluxo
     * Rascunho -> Em Revisão -> Aprovada -> Arquivada (US-017).
     * Transições inválidas são bloqueadas.
     */
    public void changeStatus(DietStatus newStatus) {
        if (deleted) {
            throw new IllegalStateException("Cannot change status of a deleted diet");
        }
        if (readOnly) {
            throw new IllegalStateException("Cannot change status of a read-only version");
        }
        if (newStatus == null) {
            throw new IllegalArgumentException("newStatus must not be null");
        }
        if (!isValidTransition(status, newStatus)) {
            throw new IllegalStateException("Invalid status transition: " + status + " -> " + newStatus);
        }
        DietStatus oldStatus = this.status;
        this.status = newStatus;
        this.updatedAt = Instant.now();
        registerEvent(new DietStatusChanged(id, oldStatus, newStatus, updatedAt));
    }

    /**
     * Arquiva uma versão aprovada anterior quando uma nova versão do mesmo atleta é aprovada.
     * Permite arquivar mesmo quando {@code readOnly == true} (congelada pelo versionamento).
     */
    public void archiveSuperseded() {
        if (deleted || status != DietStatus.APPROVED) {
            return;
        }
        DietStatus oldStatus = this.status;
        this.status = DietStatus.ARCHIVED;
        this.updatedAt = Instant.now();
        registerEvent(new DietStatusChanged(id, oldStatus, DietStatus.ARCHIVED, updatedAt));
    }

    /**
     * Exclusão lógica (soft-delete). Nunca remove fisicamente.
     */
    public void softDelete(UUID deletedBy) {
        if (deleted) {
            return;
        }
        this.deleted = true;
        this.updatedBy = deletedBy;
        this.updatedAt = Instant.now();
        registerEvent(new DietDeleted(id, deletedBy, updatedAt));
    }

    private static boolean isValidTransition(DietStatus from, DietStatus to) {
        return switch (from) {
            case DRAFT -> to == DietStatus.IN_REVIEW;
            case IN_REVIEW -> to == DietStatus.APPROVED;
            case APPROVED -> to == DietStatus.ARCHIVED;
            case ARCHIVED -> false;
        };
    }

    public List<DietEvent> domainEvents() {
        return Collections.unmodifiableList(domainEvents);
    }

    public void clearDomainEvents() {
        domainEvents.clear();
    }

    private void registerEvent(DietEvent event) {
        domainEvents.add(event);
    }

    public DietId id() {
        return id;
    }

    public CoachId coachId() {
        return coachId;
    }

    public AthleteId athleteId() {
        return athleteId;
    }

    public DietObjective objective() {
        return objective;
    }

    public Macronutrients targetMacros() {
        return targetMacros;
    }

    public Macronutrients macros() {
        return macros;
    }

    public DietStatus status() {
        return status;
    }

    public int version() {
        return version;
    }

    public DietId previousVersionId() {
        return previousVersionId;
    }

    public String changeReason() {
        return changeReason;
    }

    public UUID createdBy() {
        return createdBy;
    }

    public UUID updatedBy() {
        return updatedBy;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public boolean isDeleted() {
        return deleted;
    }

    /**
     * Retorna as refeições da dieta (somente leitura).
     */
    public List<Meal> meals() {
        return Collections.unmodifiableList(meals);
    }
}