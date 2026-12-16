-- T-113: permitir carga (peso corporal) e valor de intensidade opcionais na prescrição de exercícios.
ALTER TABLE training_exercise_prescription
    ALTER COLUMN load DROP NOT NULL;

ALTER TABLE training_exercise_prescription
    ALTER COLUMN intensity_value DROP NOT NULL;
