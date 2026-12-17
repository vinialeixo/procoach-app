-- T-120 (#262): Faixa de repetições, cadência, técnicas avançadas e blocos de cardio/alongamento.

ALTER TABLE training_exercise_prescription
    ADD COLUMN reps_min INT,
    ADD COLUMN reps_max INT,
    ADD COLUMN tempo VARCHAR(20),
    ADD COLUMN technique VARCHAR(30);

CREATE TABLE training_activity_block (
    id UUID PRIMARY KEY,
    training_id UUID NOT NULL REFERENCES training_training(id),
    block_type VARCHAR(20) NOT NULL,
    description TEXT NOT NULL,
    duration_seconds INT NOT NULL CHECK (duration_seconds > 0),
    met NUMERIC(5, 2) NOT NULL CHECK (met > 0),
    order_index INT NOT NULL DEFAULT 0
);

CREATE INDEX idx_training_activity_block_training ON training_activity_block(training_id);
