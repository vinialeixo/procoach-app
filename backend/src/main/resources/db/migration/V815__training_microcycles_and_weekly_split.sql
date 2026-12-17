-- T-119: Microciclos, WeeklySplit por periodizacao e sessoes-template com geracao de semanas.

CREATE TABLE IF NOT EXISTS training_microcycle (
    id               UUID PRIMARY KEY,
    periodization_id UUID NOT NULL REFERENCES training_periodization (id),
    week_number      INT NOT NULL,
    microcycle_type  VARCHAR(30) NOT NULL,
    notes            TEXT,
    CONSTRAINT uk_training_microcycle_periodization_week UNIQUE (periodization_id, week_number)
);

CREATE INDEX idx_training_microcycle_periodization ON training_microcycle (periodization_id);

CREATE TABLE IF NOT EXISTS training_weekly_split (
    id               UUID PRIMARY KEY,
    periodization_id UUID NOT NULL REFERENCES training_periodization (id),
    day_of_week      INT NOT NULL,
    label            VARCHAR(120),
    muscle_groups    TEXT NOT NULL DEFAULT '',
    rest_day         BOOLEAN NOT NULL DEFAULT false,
    CONSTRAINT uk_training_weekly_split_periodization_day UNIQUE (periodization_id, day_of_week)
);

CREATE INDEX idx_training_weekly_split_periodization ON training_weekly_split (periodization_id);

ALTER TABLE training_training
    ADD COLUMN is_template BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE training_training
    ADD COLUMN template_training_id UUID REFERENCES training_training (id);

CREATE INDEX idx_training_plan_template ON training_training (plan_id, is_template, deleted);
