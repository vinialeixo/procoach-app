-- T-112 (#254): separar metas prescritas (targetMacros) dos totais calculados (macros) na Diet.
-- Copia os valores atuais de calories/protein/carbohydrates/fat para target_* antes de aplicar NOT NULL.

ALTER TABLE diets
    ADD COLUMN target_calories      DOUBLE PRECISION,
    ADD COLUMN target_protein       DOUBLE PRECISION,
    ADD COLUMN target_carbohydrates DOUBLE PRECISION,
    ADD COLUMN target_fat           DOUBLE PRECISION;

UPDATE diets
SET target_calories      = calories,
    target_protein       = protein,
    target_carbohydrates = carbohydrates,
    target_fat           = fat;

ALTER TABLE diets
    ALTER COLUMN target_calories      SET NOT NULL,
    ALTER COLUMN target_protein       SET NOT NULL,
    ALTER COLUMN target_carbohydrates SET NOT NULL,
    ALTER COLUMN target_fat           SET NOT NULL;
