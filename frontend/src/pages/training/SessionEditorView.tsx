import { FormEvent, KeyboardEvent, ReactNode, useEffect, useRef, useState } from "react";
import { Button } from "@/components/ui/Button";
import { Field } from "@/components/ui/Field";
import { Modal } from "@/components/ui/Modal";
import { SelectField } from "@/components/ui/SelectField";
import { StatusBadge } from "@/components/ui/StatusBadge";
import { TextareaField } from "@/components/ui/TextareaField";
import {
  AddActivityBlockPayload,
  AddExercisePayload,
  Exercise,
  ExercisePrescription,
  IntensityType,
  MUSCLE_GROUPS,
  MuscleGroup,
  NonResistanceBlockType,
  SaveExercisePayload,
  TrainingSession,
  TrainingTechnique,
  UpdateExercisePrescriptionPayload,
  formatRepsLabel,
} from "@/lib/training";
import { ExerciseFormModal } from "./ExerciseFormModal";
import {
  BLOCK_TYPE_LABELS,
  BLOCK_TYPE_OPTIONS,
  DAY_LABELS,
  EQUIPMENT_LABELS,
  INTENSITY_OPTIONS,
  MUSCLE_LABELS,
  STATUS_ACTION,
  STATUS_NEXT,
  TECHNIQUE_LABELS,
  TECHNIQUE_OPTIONS,
  errorMessage,
  movePrescription,
} from "./training-constants";

interface SessionEditorViewProps {
  selectedSession: TrainingSession;
  exercises: Exercise[];
  exercisesLoading: boolean;
  exercisesError: boolean;
  autoFocusAddExercise?: boolean;
  transitionSessionPending: boolean;
  transitionSessionError: unknown;
  reorderExercisesPending: boolean;
  reorderExercisesError: unknown;
  applyCurrentVersionPending: boolean;
  applyCurrentVersionError: unknown;
  addExercisePending: boolean;
  addExerciseError: unknown;
  updatePrescriptionPending: boolean;
  updatePrescriptionError: unknown;
  removePrescriptionPending: boolean;
  removePrescriptionError: unknown;
  onSearchExercises: (name: string, muscle: MuscleGroup | "") => void;
  onTransitionSession: (targetStatus: TrainingSession["status"]) => void;
  onReorderExercises: (prescriptionIds: string[]) => void;
  onApplyCurrentVersion: (exercise: ExercisePrescription) => void | Promise<void>;
  onAddExercise: (payload: AddExercisePayload) => Promise<void>;
  onUpdatePrescription: (prescriptionId: string, payload: UpdateExercisePrescriptionPayload) => Promise<void>;
  onRemovePrescription: (prescriptionId: string) => Promise<void>;
  onCreateExercise?: (payload: SaveExercisePayload) => Promise<Exercise>;
  onUpdateExercise?: (id: string, payload: SaveExercisePayload) => Promise<Exercise>;
  saveExercisePending?: boolean;
  saveExerciseError?: unknown;
  activityBlockPending?: boolean;
  activityBlockError?: unknown;
  onAddActivityBlock?: (payload: AddActivityBlockPayload) => Promise<void>;
  onRemoveActivityBlock?: (blockId: string) => Promise<void>;
}

function parseOptionalIntensityValue(raw: unknown): number | null {
  const trimmed = String(raw ?? "").trim();
  return trimmed === "" ? null : Number(trimmed);
}

export function SessionEditorView({
  selectedSession,
  exercises,
  exercisesLoading,
  exercisesError,
  autoFocusAddExercise,
  transitionSessionPending,
  transitionSessionError,
  reorderExercisesPending,
  reorderExercisesError,
  applyCurrentVersionPending,
  applyCurrentVersionError,
  addExercisePending,
  addExerciseError,
  updatePrescriptionPending,
  updatePrescriptionError,
  removePrescriptionPending,
  removePrescriptionError,
  onSearchExercises,
  onTransitionSession,
  onReorderExercises,
  onApplyCurrentVersion,
  onAddExercise,
  onUpdatePrescription,
  onRemovePrescription,
  onCreateExercise,
  onUpdateExercise,
  saveExercisePending = false,
  saveExerciseError = null,
  activityBlockPending = false,
  activityBlockError = null,
  onAddActivityBlock,
  onRemoveActivityBlock,
}: SessionEditorViewProps) {
  const [libraryName, setLibraryName] = useState("");
  const [libraryMuscle, setLibraryMuscle] = useState<MuscleGroup | "">("");
  const [selectedExerciseId, setSelectedExerciseId] = useState("");
  const [suggestionsOpen, setSuggestionsOpen] = useState(false);
  const [activeSuggestionIndex, setActiveSuggestionIndex] = useState(-1);
  const [editingPrescription, setEditingPrescription] = useState<ExercisePrescription | null>(null);
  const [removingPrescription, setRemovingPrescription] = useState<ExercisePrescription | null>(null);
  const [confirmFinishSession, setConfirmFinishSession] = useState(false);
  const [updatingExerciseId, setUpdatingExerciseId] = useState<string | null>(null);
  const [applySuccessFeedback, setApplySuccessFeedback] = useState<string | null>(null);
  const [exerciseModalOpen, setExerciseModalOpen] = useState(false);
  const [editingLibraryExercise, setEditingLibraryExercise] = useState<Exercise | null>(null);

  const searchInputRef = useRef<HTMLInputElement>(null);
  const hasMountedSearchRef = useRef(false);
  const onSearchExercisesRef = useRef(onSearchExercises);
  const skipNextSearchRef = useRef(false);

  useEffect(() => {
    onSearchExercisesRef.current = onSearchExercises;
  }, [onSearchExercises]);

  useEffect(() => {
    if (!hasMountedSearchRef.current) {
      hasMountedSearchRef.current = true;
      return;
    }
    if (skipNextSearchRef.current) {
      skipNextSearchRef.current = false;
      return;
    }
    const timer = window.setTimeout(() => {
      onSearchExercisesRef.current(libraryName.trim(), libraryMuscle);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [libraryName, libraryMuscle]);

  useEffect(() => {
    if (autoFocusAddExercise) {
      const el = searchInputRef.current ?? document.getElementById("library-search-input");
      if (el) {
        el.focus();
        el.scrollIntoView?.({ behavior: "smooth", block: "start" });
      }
    }
  }, [autoFocusAddExercise, selectedSession.id]);

  async function handleApplyCurrentVersion(exercise: ExercisePrescription) {
    setUpdatingExerciseId(exercise.id);
    setApplySuccessFeedback(null);
    try {
      await onApplyCurrentVersion(exercise);
      setApplySuccessFeedback(`Exercício "${exercise.exerciseName}" atualizado para a versão atual.`);
    } finally {
      setUpdatingExerciseId(null);
    }
  }

  const selectedExercise = exercises.find((exercise) => exercise.id === selectedExerciseId);
  const showSuggestions = suggestionsOpen && libraryName.trim().length > 0;

  function selectSuggestion(exercise: Exercise) {
    if (exercise.name !== libraryName) {
      skipNextSearchRef.current = true;
    }
    setSelectedExerciseId(exercise.id);
    setLibraryName(exercise.name);
    setSuggestionsOpen(false);
    setActiveSuggestionIndex(-1);
  }

  function handleSearchKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (!showSuggestions) {
      if (event.key === "ArrowDown" && libraryName.trim().length > 0 && exercises.length > 0) {
        event.preventDefault();
        setSuggestionsOpen(true);
        setActiveSuggestionIndex(0);
      }
      return;
    }

    if (event.key === "ArrowDown") {
      event.preventDefault();
      if (exercises.length > 0) {
        setActiveSuggestionIndex((prev) => (prev + 1) % exercises.length);
      }
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      if (exercises.length > 0) {
        setActiveSuggestionIndex((prev) => (prev <= 0 ? exercises.length - 1 : prev - 1));
      }
    } else if (event.key === "Enter" && activeSuggestionIndex >= 0 && exercises[activeSuggestionIndex]) {
      event.preventDefault();
      selectSuggestion(exercises[activeSuggestionIndex]);
    } else if (event.key === "Escape") {
      event.preventDefault();
      setSuggestionsOpen(false);
      setActiveSuggestionIndex(-1);
    }
  }

  function highlightMatch(text: string, query: string): ReactNode {
    const trimmed = query.trim();
    if (!trimmed) return text;
    const idx = text.toLowerCase().indexOf(trimmed.toLowerCase());
    if (idx < 0) return text;
    return (
      <>
        {text.slice(0, idx)}
        <mark className="training-page__highlight">{text.slice(idx, idx + trimmed.length)}</mark>
        {text.slice(idx + trimmed.length)}
      </>
    );
  }

  async function handleAddExercise(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedExercise) return;
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const rawRepsMin = String(form.get("repsMin") ?? "").trim();
    const rawRepsMax = String(form.get("repsMax") ?? "").trim();
    const rawTempo = String(form.get("tempo") ?? "").trim();
    const rawTechnique = String(form.get("technique") ?? "").trim();
    const repsMin = rawRepsMin !== "" ? Number(rawRepsMin) : null;
    const repsMax = rawRepsMax !== "" ? Number(rawRepsMax) : null;
    const payload: AddExercisePayload = {
      exerciseId: selectedExercise.id,
      exerciseName: selectedExercise.name,
      orderIndex:
        Math.max(-1, ...selectedSession.exercises.map((exercise) => exercise.orderIndex)) + 1,
      sets: Number(form.get("sets")),
      repetitions: Number(form.get("repetitions")),
      repsMin,
      repsMax,
      tempo: rawTempo || null,
      technique: (rawTechnique as TrainingTechnique) || null,
      load: Number(form.get("load")),
      intensityType: String(form.get("intensityType")) as IntensityType,
      intensityValue: parseOptionalIntensityValue(form.get("intensityValue")),
      restSeconds: Number(form.get("restSeconds")),
    };
    await onAddExercise(payload);
    setSelectedExerciseId("");
    formElement.reset();
  }

  async function handleUpdatePrescription(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editingPrescription) return;
    const form = new FormData(event.currentTarget);
    const rawIntensity = String(form.get("intensityValue") ?? "").trim();
    const rawRepsMin = String(form.get("repsMin") ?? "").trim();
    const rawRepsMax = String(form.get("repsMax") ?? "").trim();
    const rawTempo = String(form.get("tempo") ?? "").trim();
    const rawTechnique = String(form.get("technique") ?? "").trim();
    const payload: UpdateExercisePrescriptionPayload = {
      exerciseId: editingPrescription.exerciseId,
      exerciseName: String(form.get("exerciseName")),
      sets: Number(form.get("sets")),
      repetitions: Number(form.get("repetitions")),
      repsMin: rawRepsMin !== "" ? Number(rawRepsMin) : null,
      repsMax: rawRepsMax !== "" ? Number(rawRepsMax) : null,
      tempo: rawTempo || null,
      technique: (rawTechnique as TrainingTechnique) || null,
      load: Number(form.get("load")),
      intensityType: String(form.get("intensityType")) as IntensityType,
      intensityValue: parseOptionalIntensityValue(form.get("intensityValue")),
      restSeconds: Number(form.get("restSeconds")),
      notes: String(form.get("notes") ?? "").trim() || null,
    };
    await onUpdatePrescription(editingPrescription.id, payload);
    setEditingPrescription(null);
  }

  async function handleRemovePrescription() {
    if (!removingPrescription) return;
    await onRemovePrescription(removingPrescription.id);
    setRemovingPrescription(null);
  }

  return (
    <section className="training-page__section" aria-labelledby="session-detail-title">
      <div className="training-page__section-heading training-page__section-heading--split">
        <div>
          <p className="training-page__eyebrow">03 / Prescrição</p>
          <h2 id="session-detail-title">{selectedSession.name}</h2>
          <p className="training-page__muted">
            Semana {selectedSession.weekNumber} · {DAY_LABELS[String(selectedSession.dayOfWeek)]}
          </p>
        </div>
        <div className="training-page__plan-actions">
          <StatusBadge status={selectedSession.status} />
          {STATUS_NEXT[selectedSession.status] && (
            <Button
              variant="ghost"
              loading={transitionSessionPending}
              onClick={() => {
                const nextStatus = STATUS_NEXT[selectedSession.status]!;
                if (nextStatus === "FINISHED") {
                  setConfirmFinishSession(true);
                } else {
                  onTransitionSession(nextStatus);
                }
              }}
            >
              {STATUS_ACTION[STATUS_NEXT[selectedSession.status]!]}
            </Button>
          )}
        </div>
      </div>
      {selectedSession.description && <p className="training-page__muted">{selectedSession.description}</p>}
      {Boolean(transitionSessionError) && (
        <p className="training-page__alert" role="alert">
          {errorMessage(transitionSessionError, "Não foi possível alterar o status da sessão.")}
        </p>
      )}
      {selectedSession.status === "ACTIVE" && (
        <p className="training-page__notice" role="status">
          Esta sessão está ativa. Ao adicionar ou reordenar exercícios, o atleta receberá um aviso.
        </p>
      )}
      {selectedSession.status === "FINISHED" && (
        <p className="training-page__notice" role="status">
          Sessões finalizadas ficam somente para consulta.
        </p>
      )}

      <ol className="training-page__prescriptions">
        {selectedSession.exercises
          .slice()
          .sort((a, b) => a.orderIndex - b.orderIndex)
          .map((exercise, index, ordered) => (
            <li key={exercise.id} className="training-page__prescription">
              <span className="training-page__prescription-order">{index + 1}</span>
              <div className="training-page__prescription-main">
                <div className="training-page__prescription-heading">
                  <strong>{exercise.exerciseName}</strong>
                  {exercise.newerVersionAvailable && exercise.currentExerciseId && (
                    <span
                      className="training-page__badge-outdated pc-badge pc-badge--muted"
                      data-testid={`badge-outdated-${exercise.id}`}
                    >
                      Versão desatualizada (v{exercise.exerciseVersion})
                    </span>
                  )}
                </div>
                <span>
                  {exercise.sets} séries × {formatRepsLabel(exercise)} reps ·{" "}
                  {exercise.load == null || exercise.load === 0
                    ? "Peso corporal"
                    : `${exercise.load} kg`}{" "}
                  · {exercise.intensityType}
                  {exercise.intensityValue !== null ? ` ${exercise.intensityValue}` : ""} · descanso{" "}
                  {exercise.restSeconds}s
                  {exercise.tempo ? ` · cadência ${exercise.tempo}` : ""}
                  {exercise.technique ? ` · ${TECHNIQUE_LABELS[exercise.technique]}` : ""}
                </span>
                {exercise.notes && <small>Observações: {exercise.notes}</small>}
                {exercise.newerVersionAvailable && exercise.currentExerciseId && (
                  <div className="training-page__version-warning">
                    <span>
                      Há uma versão mais nova deste exercício na biblioteca
                      {exercise.exerciseVersion !== null ? ` (prescrita: v${exercise.exerciseVersion})` : ""}.
                    </span>
                    <Button
                      type="button"
                      variant="ghost"
                      loading={applyCurrentVersionPending && updatingExerciseId === exercise.id}
                      disabled={
                        selectedSession.status === "FINISHED" ||
                        applyCurrentVersionPending ||
                        exercise.intensityValue === null
                      }
                      onClick={() => handleApplyCurrentVersion(exercise)}
                    >
                      Trocar pela versão atual
                    </Button>
                  </div>
                )}
              </div>
              <div className="training-page__prescription-actions">
                <Button
                  type="button"
                  variant="ghost"
                  disabled={selectedSession.status === "FINISHED"}
                  onClick={() => setEditingPrescription(exercise)}
                >
                  Editar
                </Button>
                <Button
                  type="button"
                  variant="ghost"
                  disabled={selectedSession.status === "FINISHED"}
                  onClick={() => setRemovingPrescription(exercise)}
                >
                  Remover
                </Button>
                <div className="training-page__reorder" aria-label={`Reordenar ${exercise.exerciseName}`}>
                  <Button
                    type="button"
                    variant="ghost"
                    disabled={index === 0 || reorderExercisesPending || selectedSession.status === "FINISHED"}
                    aria-label={`Mover ${exercise.exerciseName} para cima`}
                    onClick={() =>
                      onReorderExercises(movePrescription(ordered.map((item) => item.id), index, -1))
                    }
                  >
                    ↑
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    disabled={
                      index === ordered.length - 1 ||
                      reorderExercisesPending ||
                      selectedSession.status === "FINISHED"
                    }
                    aria-label={`Mover ${exercise.exerciseName} para baixo`}
                    onClick={() =>
                      onReorderExercises(movePrescription(ordered.map((item) => item.id), index, 1))
                    }
                  >
                    ↓
                  </Button>
                </div>
              </div>
            </li>
          ))}
      </ol>
      {Boolean(reorderExercisesError) && (
        <p className="training-page__alert" role="alert">
          {errorMessage(reorderExercisesError, "Não foi possível reordenar os exercícios.")}
        </p>
      )}
      {Boolean(applyCurrentVersionError) && (
        <p className="training-page__alert" role="alert">
          {errorMessage(applyCurrentVersionError, "Não foi possível trocar pela versão atual do exercício.")}
        </p>
      )}
      {applySuccessFeedback && (
        <p className="training-page__notice training-page__notice--success" role="status">
          {applySuccessFeedback}
        </p>
      )}

      {selectedSession.status !== "FINISHED" && (
        <div className="training-page__add-prescription" id="session-add-prescription">
          <div className="training-page__section-header">
            <div>
              <p className="training-page__eyebrow">Adicionar exercício</p>
              <h3>Prescrição da biblioteca</h3>
            </div>
            {onCreateExercise && (
              <Button
                type="button"
                variant="ghost"
                fullWidth={false}
                onClick={() => {
                  setEditingLibraryExercise(null);
                  setExerciseModalOpen(true);
                }}
              >
                Novo exercício
              </Button>
            )}
          </div>
          <form
            className="training-page__search"
            onSubmit={(event) => {
              event.preventDefault();
              onSearchExercises(libraryName.trim(), libraryMuscle);
              setSelectedExerciseId("");
              setSuggestionsOpen(false);
            }}
          >
            <div className="training-page__combobox">
              <Field
                ref={searchInputRef}
                id="library-search-input"
                label="Buscar exercício"
                role="combobox"
                aria-autocomplete="list"
                aria-expanded={showSuggestions}
                aria-controls="library-suggestions-listbox"
                aria-activedescendant={
                  showSuggestions && activeSuggestionIndex >= 0 && exercises[activeSuggestionIndex]
                    ? `library-suggestion-${exercises[activeSuggestionIndex].id}`
                    : undefined
                }
                value={libraryName}
                onChange={(event) => {
                  setLibraryName(event.target.value);
                  setSuggestionsOpen(true);
                  setActiveSuggestionIndex(-1);
                }}
                onFocus={() => {
                  if (libraryName.trim().length > 0) setSuggestionsOpen(true);
                }}
                onKeyDown={handleSearchKeyDown}
                placeholder="Nome do exercício"
              />
              {showSuggestions && (
                <div className="training-page__suggestions" id="library-suggestions-listbox" role="listbox" aria-label="Sugestões de exercícios">
                  {exercisesLoading ? (
                    <p className="training-page__muted">Buscando sugestões…</p>
                  ) : exercisesError ? (
                    <p className="training-page__alert" role="alert">
                      Não foi possível carregar sugestões.
                    </p>
                  ) : exercises.length === 0 ? (
                    <p className="training-page__muted">Nenhum exercício encontrado.</p>
                  ) : (
                    exercises.map((exercise, index) => (
                      <button
                        key={exercise.id}
                        id={`library-suggestion-${exercise.id}`}
                        type="button"
                        role="option"
                        aria-selected={index === activeSuggestionIndex}
                        className={`training-page__suggestion-item ${
                          index === activeSuggestionIndex ? "training-page__suggestion-item--active" : ""
                        }`}
                        onClick={() => selectSuggestion(exercise)}
                      >
                        <span className="training-page__suggestion-name">
                          {highlightMatch(exercise.name, libraryName)}
                        </span>
                        <span className="training-page__suggestion-meta">
                          {exercise.muscleGroups.map((group) => MUSCLE_LABELS[group]).join(", ")} ·{" "}
                          {EQUIPMENT_LABELS[exercise.equipment] ?? exercise.equipment} · v{exercise.version}
                        </span>
                      </button>
                    ))
                  )}
                </div>
              )}
            </div>
            <SelectField
              label="Grupo muscular"
              value={libraryMuscle}
              onChange={(event) => setLibraryMuscle(event.target.value as MuscleGroup | "")}
              options={MUSCLE_GROUPS.map((group) => ({ value: group, label: MUSCLE_LABELS[group] }))}
              placeholder="Todos os grupos"
            />
            <Button type="submit">Buscar</Button>
            {(libraryName || libraryMuscle) && (
              <Button
                type="button"
                variant="ghost"
                fullWidth={false}
                onClick={() => {
                  setLibraryName("");
                  setLibraryMuscle("");
                  setSelectedExerciseId("");
                  onSearchExercises("", "");
                }}
              >
                Limpar filtros
              </Button>
            )}
          </form>

          {exercisesError && (
            <p className="training-page__alert" role="alert">
              Não foi possível carregar a biblioteca.
            </p>
          )}
          {exercisesLoading ? (
            <p className="training-page__muted">Carregando exercícios…</p>
          ) : exercises.length ? (
            <div className="training-page__exercise-list">
              {exercises.map((exercise) => (
                <article
                  key={exercise.id}
                  className={
                    exercise.id === selectedExerciseId
                      ? "training-page__exercise training-page__exercise--selected"
                      : "training-page__exercise"
                  }
                >
                  <button
                    type="button"
                    className="training-page__exercise-select"
                    onClick={() => setSelectedExerciseId(exercise.id)}
                    aria-pressed={exercise.id === selectedExerciseId}
                  >
                    <span>
                      <strong>{exercise.name}</strong>
                      <small>
                        {exercise.muscleGroups.map((group) => MUSCLE_LABELS[group]).join(", ")} ·{" "}
                        {EQUIPMENT_LABELS[exercise.equipment] ?? exercise.equipment}
                      </small>
                    </span>
                    <span className="training-page__mono">v{exercise.version}</span>
                  </button>
                  <div className="training-page__exercise-meta-actions">
                    {onUpdateExercise && !exercise.superseded && (
                      <button
                        type="button"
                        className="training-page__link-btn"
                        aria-label={`Editar ${exercise.name}`}
                        onClick={() => {
                          setEditingLibraryExercise(exercise);
                          setExerciseModalOpen(true);
                        }}
                      >
                        Editar
                      </button>
                    )}
                  </div>
                  <details className="training-page__exercise-details">
                    <summary>Detalhes técnicos e referências</summary>
                    <p>{exercise.execution}</p>
                    {!!exercise.commonErrors.length && (
                      <p>
                        <strong>Erros comuns:</strong> {exercise.commonErrors.join("; ")}
                      </p>
                    )}
                    {!!exercise.contraindications.length && (
                      <p>
                        <strong>Contraindicações:</strong> {exercise.contraindications.join("; ")}
                      </p>
                    )}
                    {!!exercise.progressions.length && (
                      <p>
                        <strong>Progressões:</strong> {exercise.progressions.join("; ")}
                      </p>
                    )}
                    {!!exercise.regressions.length && (
                      <p>
                        <strong>Regressões:</strong> {exercise.regressions.join("; ")}
                      </p>
                    )}
                    {!!exercise.references.length && (
                      <ul>
                        {exercise.references.map((reference, index) => (
                          <li key={`${reference.title}-${index}`}>
                            {reference.authors}. <cite>{reference.title}</cite>. {reference.source}
                            {reference.year ? `, ${reference.year}` : ""}.
                          </li>
                        ))}
                      </ul>
                    )}
                  </details>
                </article>
              ))}
            </div>
          ) : (
            <p className="training-page__muted">Nenhum exercício encontrado com esses filtros.</p>
          )}

          {selectedExercise && (
            <form className="training-page__form" onSubmit={handleAddExercise}>
              <div className="training-page__selected-exercise">
                <div>
                  <span className="training-page__mono">
                    {EQUIPMENT_LABELS[selectedExercise.equipment] ?? selectedExercise.equipment} · v
                    {selectedExercise.version}
                  </span>
                  <h4>{selectedExercise.name}</h4>
                </div>
                <p>{selectedExercise.execution}</p>
              </div>
              <div className="training-page__form-grid training-page__form-grid--prescription">
                <Field name="sets" label="Séries" type="number" min="1" step="1" required />
                <Field name="repetitions" label="Repetições" type="number" min="1" step="1" required />
                <Field name="repsMin" label="Reps mín. (opcional)" type="number" min="1" step="1" />
                <Field name="repsMax" label="Reps máx. (opcional)" type="number" min="1" step="1" />
                <Field name="load" label="Carga (kg)" hint="0 = peso corporal" type="number" min="0" step="0.1" required />
                <SelectField
                  name="intensityType"
                  label="Intensidade"
                  options={INTENSITY_OPTIONS}
                  placeholder="Selecione"
                  required
                />
                <Field name="intensityValue" label="Valor da intensidade" type="number" min="0" step="0.1" />
                <Field name="restSeconds" label="Descanso (segundos)" type="number" min="1" step="1" required />
                <Field name="tempo" label="Cadência (opcional)" placeholder="Ex.: 3-0-1-0" />
                <SelectField
                  name="technique"
                  label="Técnica (opcional)"
                  options={TECHNIQUE_OPTIONS}
                  placeholder="Nenhuma"
                />
              </div>
              {Boolean(addExerciseError) && (
                <p className="training-page__alert" role="alert">
                  {errorMessage(addExerciseError, "Não foi possível adicionar o exercício.")}
                </p>
              )}
              <Button type="submit" loading={addExercisePending}>
                Adicionar à sessão
              </Button>
            </form>
          )}
        </div>
      )}

      {onAddActivityBlock && (
        <div className="training-page__blocks-section">
          <h3>Blocos de alongamento e cardio</h3>
          {(selectedSession.activityBlocks ?? []).length > 0 ? (
            <ul className="training-page__blocks-list">
              {(selectedSession.activityBlocks ?? []).map((block) => (
                <li key={block.id} className="training-page__block-item">
                  <span>
                    <strong>{BLOCK_TYPE_LABELS[block.type]}</strong> · {block.description} ·{" "}
                    {Math.max(1, Math.round(block.durationSeconds / 60))} min
                    {block.met != null ? ` · ${block.met} MET` : ""}
                  </span>
                  {onRemoveActivityBlock && (
                    <Button
                      type="button"
                      variant="ghost"
                      fullWidth={false}
                      disabled={selectedSession.status === "FINISHED" || activityBlockPending}
                      onClick={() => onRemoveActivityBlock(block.id)}
                    >
                      Remover
                    </Button>
                  )}
                </li>
              ))}
            </ul>
          ) : (
            <p className="training-page__muted">
              Nenhum bloco de cardio ou alongamento cadastrado nesta sessão.
            </p>
          )}
          {selectedSession.status !== "FINISHED" && (
            <form
              className="training-page__form training-page__form--inline"
              onSubmit={async (event) => {
                event.preventDefault();
                const formEl = event.currentTarget;
                const form = new FormData(formEl);
                const rawMet = String(form.get("met") ?? "").trim();
                const payload: AddActivityBlockPayload = {
                  type: String(form.get("blockType")) as NonResistanceBlockType,
                  description: String(form.get("blockDescription") ?? "").trim(),
                  durationMinutes: Number(form.get("durationMinutes")),
                  met: rawMet !== "" ? Number(rawMet) : null,
                  orderIndex: (selectedSession.activityBlocks ?? []).length,
                };
                if (!payload.description || !payload.durationMinutes) return;
                await onAddActivityBlock(payload);
                formEl.reset();
              }}
            >
              <div className="training-page__form-grid training-page__form-grid--prescription">
                <SelectField
                  name="blockType"
                  label="Tipo de bloco"
                  options={BLOCK_TYPE_OPTIONS}
                  required
                />
                <Field
                  name="blockDescription"
                  label="Descrição do bloco"
                  placeholder="Ex.: Esteira leve / Mobilidade de quadril"
                  required
                />
                <Field
                  name="durationMinutes"
                  label="Duração (min)"
                  type="number"
                  min="1"
                  step="1"
                  required
                />
                <Field
                  name="met"
                  label="MET (opcional)"
                  type="number"
                  min="0.1"
                  step="0.1"
                />
              </div>
              {Boolean(activityBlockError) && (
                <p className="training-page__alert" role="alert">
                  {errorMessage(activityBlockError, "Não foi possível salvar o bloco da sessão.")}
                </p>
              )}
              <Button type="submit" loading={activityBlockPending}>
                Adicionar bloco
              </Button>
            </form>
          )}
        </div>
      )}

      {/* Modal de criar/editar exercício da biblioteca (#193) */}
      {(onCreateExercise || onUpdateExercise) && (
        <ExerciseFormModal
          open={exerciseModalOpen}
          exercise={editingLibraryExercise}
          pending={saveExercisePending}
          error={saveExerciseError}
          onClose={() => {
            setExerciseModalOpen(false);
            setEditingLibraryExercise(null);
          }}
          onSave={async (payload, existingId) => {
            const saved = existingId && onUpdateExercise
              ? await onUpdateExercise(existingId, payload)
              : onCreateExercise
                ? await onCreateExercise(payload)
                : null;
            if (saved) {
              setSelectedExerciseId(saved.id);
              setExerciseModalOpen(false);
              setEditingLibraryExercise(null);
            }
          }}
        />
      )}

      {/* Modal de confirmação para finalizar sessão */}
      <Modal
        open={confirmFinishSession}
        title="Finalizar sessão"
        onClose={() => setConfirmFinishSession(false)}
      >
        <div className="training-page__modal-body">
          <p>
            Finalizar <strong>{selectedSession.name}</strong>? Sessões finalizadas ficam
            somente para consulta e não permitem novas alterações.
          </p>
          <div className="training-page__modal-actions">
            <Button
              type="button"
              variant="ghost"
              fullWidth={false}
              onClick={() => setConfirmFinishSession(false)}
            >
              Cancelar
            </Button>
            <Button
              type="button"
              fullWidth={false}
              loading={transitionSessionPending}
              onClick={() => {
                setConfirmFinishSession(false);
                onTransitionSession("FINISHED");
              }}
            >
              Confirmar finalização
            </Button>
          </div>
        </div>
      </Modal>

      {/* Modal de edição de prescrição */}
      <Modal
        open={editingPrescription !== null}
        title="Editar prescrição"
        onClose={() => setEditingPrescription(null)}
      >
        {editingPrescription && (
          <form
            key={editingPrescription.id}
            className="training-page__form"
            onSubmit={handleUpdatePrescription}
          >
            <Field
              name="exerciseName"
              label="Nome do exercício"
              defaultValue={editingPrescription.exerciseName}
              required
            />
            <div className="training-page__form-grid training-page__form-grid--prescription">
              <Field
                name="sets"
                label="Séries"
                type="number"
                min="1"
                step="1"
                defaultValue={editingPrescription.sets}
                required
              />
              <Field
                name="repetitions"
                label="Repetições"
                type="number"
                min="1"
                step="1"
                defaultValue={editingPrescription.repetitions}
                required
              />
              <Field
                name="repsMin"
                label="Reps mín. (opcional)"
                type="number"
                min="1"
                step="1"
                defaultValue={editingPrescription.repsMin ?? ""}
              />
              <Field
                name="repsMax"
                label="Reps máx. (opcional)"
                type="number"
                min="1"
                step="1"
                defaultValue={editingPrescription.repsMax ?? ""}
              />
              <Field
                name="load"
                label="Carga (kg)"
                hint="0 = peso corporal"
                type="number"
                min="0"
                step="0.1"
                defaultValue={editingPrescription.load ?? 0}
                required
              />
              <SelectField
                name="intensityType"
                label="Intensidade"
                options={INTENSITY_OPTIONS}
                defaultValue={editingPrescription.intensityType}
                required
              />
              <Field
                name="intensityValue"
                label="Valor da intensidade"
                type="number"
                min="0"
                step="0.1"
                defaultValue={editingPrescription.intensityValue ?? ""}
              />
              <Field
                name="restSeconds"
                label="Descanso (segundos)"
                type="number"
                min="1"
                step="1"
                defaultValue={editingPrescription.restSeconds}
                required
              />
              <Field
                name="tempo"
                label="Cadência (opcional)"
                defaultValue={editingPrescription.tempo ?? ""}
              />
              <SelectField
                name="technique"
                label="Técnica (opcional)"
                options={TECHNIQUE_OPTIONS}
                placeholder="Nenhuma"
                defaultValue={editingPrescription.technique ?? ""}
              />
            </div>
            <TextareaField
              name="notes"
              label="Observações"
              defaultValue={editingPrescription.notes ?? ""}
            />
            {Boolean(updatePrescriptionError) && (
              <p className="training-page__alert" role="alert">
                {errorMessage(updatePrescriptionError, "Não foi possível salvar a prescrição.")}
              </p>
            )}
            <div className="training-page__plan-actions">
              <Button type="button" variant="ghost" onClick={() => setEditingPrescription(null)}>
                Cancelar
              </Button>
              <Button type="submit" loading={updatePrescriptionPending}>
                Salvar alterações
              </Button>
            </div>
          </form>
        )}
      </Modal>

      {/* Modal de remoção de prescrição */}
      <Modal
        open={removingPrescription !== null}
        title="Remover prescrição"
        onClose={() => setRemovingPrescription(null)}
      >
        {removingPrescription && (
          <div className="training-page__confirm">
            <p>
              Remover <strong>{removingPrescription.exerciseName}</strong> deste treino?
            </p>
            {selectedSession.status === "ACTIVE" && (
              <p className="training-page__muted">
                O treino está ativo: o atleta receberá um aviso da alteração.
              </p>
            )}
            {Boolean(removePrescriptionError) && (
              <p className="training-page__alert" role="alert">
                {errorMessage(removePrescriptionError, "Não foi possível remover a prescrição.")}
              </p>
            )}
            <div className="training-page__plan-actions">
              <Button type="button" variant="ghost" onClick={() => setRemovingPrescription(null)}>
                Cancelar
              </Button>
              <Button
                type="button"
                loading={removePrescriptionPending}
                onClick={handleRemovePrescription}
              >
                Remover
              </Button>
            </div>
          </div>
        )}
      </Modal>
    </section>
  );
}
