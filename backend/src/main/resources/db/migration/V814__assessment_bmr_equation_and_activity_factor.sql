-- T-116 (#258): Equação de TMB (padrão Harris-Benedict, decisão #250) e fator de atividade (NEAT)
ALTER TABLE assessments
    ADD COLUMN bmr_equation VARCHAR(32) NOT NULL DEFAULT 'HARRIS_BENEDICT',
    ADD COLUMN activity_factor NUMERIC(4, 2) NOT NULL DEFAULT 1.20;
