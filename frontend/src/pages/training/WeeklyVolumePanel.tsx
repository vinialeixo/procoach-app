import { useState } from "react";
import { Exercise, TrainingSession, VolumeZone, computeWeeklyMuscleVolume } from "@/lib/training";
import { MUSCLE_LABELS } from "./training-constants";

interface WeeklyVolumePanelProps {
  sessions: TrainingSession[];
  exercises: Exercise[];
}

const ZONE_LABEL: Record<VolumeZone, string> = {
  LOW: "Abaixo (<10)",
  TARGET: "Alvo (10–20)",
  HIGH: "Alto (>20)",
};

export function WeeklyVolumePanel({ sessions, exercises }: WeeklyVolumePanelProps) {
  const weeks = Array.from(new Set(sessions.map((s) => s.weekNumber))).sort((a, b) => a - b);
  const [selectedWeekOverride, setSelectedWeekOverride] = useState<number | null>(null);
  const selectedWeek =
    selectedWeekOverride && weeks.includes(selectedWeekOverride)
      ? selectedWeekOverride
      : (weeks[0] ?? 1);

  if (weeks.length === 0) return null;

  const volumeItems = computeWeeklyMuscleVolume(sessions, exercises, selectedWeek);

  return (
    <section className="training-page__volume-panel" aria-labelledby="weekly-volume-title">
      <div className="training-page__section-heading training-page__section-heading--split">
        <div>
          <p className="training-page__eyebrow">Volume semanal</p>
          <h3 id="weekly-volume-title">Séries efetivas por grupo muscular</h3>
        </div>
        <label className="training-page__volume-week">
          <span>Semana</span>
          <select
            className="pc-field__input"
            aria-label="Semana para volume muscular"
            value={selectedWeek}
            onChange={(event) => setSelectedWeekOverride(Number(event.target.value))}
          >
            {weeks.map((week) => (
              <option key={week} value={week}>
                Semana {week}
              </option>
            ))}
          </select>
        </label>
      </div>

      {volumeItems.length === 0 ? (
        <p className="training-page__muted">
          Adicione exercícios da biblioteca nas sessões da Semana {selectedWeek} para acompanhar o
          volume por grupo muscular.
        </p>
      ) : (
        <ul className="training-page__volume-list">
          {volumeItems.map((item) => (
            <li
              key={item.muscleGroup}
              className={`training-page__volume-item training-page__volume-item--${item.zone.toLowerCase()}`}
            >
              <span>{MUSCLE_LABELS[item.muscleGroup]}</span>
              <span className="training-page__mono">
                {item.effectiveSets} séries · {ZONE_LABEL[item.zone]}
              </span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
