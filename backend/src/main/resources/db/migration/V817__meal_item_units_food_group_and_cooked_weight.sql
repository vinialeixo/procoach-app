-- T-122 (#264): MealItem com quantityUnit/quantityValue, snapshot de foodGroup e peso cozido estimado (decisão #252 Opção 2: mantém RAW no domínio)
ALTER TABLE meal_items
    ADD COLUMN quantity_unit VARCHAR(32) NOT NULL DEFAULT 'GRAM',
    ADD COLUMN quantity_value DOUBLE PRECISION,
    ADD COLUMN food_group VARCHAR(120),
    ADD COLUMN estimated_cooked_weight_g DOUBLE PRECISION;

UPDATE meal_items
SET quantity_value = quantity_g
WHERE quantity_value IS NULL;

ALTER TABLE meal_items
    ALTER COLUMN quantity_value SET NOT NULL;
