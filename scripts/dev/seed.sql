-- Deterministic sample data for the local dev database. Applied by `make seed` (and by `make up` when the database
-- has no recipes), inside one transaction. Replaces every recipe, ingredient, quantity and alias; keeps units
-- (seeded by migrations) and users. SeedDataTest applies it to a freshly migrated database, so it can't go stale.
--
-- Ingredient names overlap the import fixtures (src/main/resources/dev-fixtures/) so a stubbed import resolves some
-- lines and leaves others for the user. Unit ids are from V1__Ingredient.sql:
-- 1 g, 5 ml, 8 tsp, 9 tbsp, 15 pinch, 16 handful, 19 unit.

TRUNCATE TABLE ingredient_alias, ingredient_quantity, recipe, ingredient RESTART IDENTITY;

INSERT INTO ingredient (id, name, default_unit) VALUES
    (1,  'spaghetti',          1),
    (2,  'tinned tomatoes',    1),
    (3,  'garlic clove',       19),
    (4,  'olive oil',          9),
    (5,  'basil',              16),
    (6,  'salt',               15),
    (7,  'onion',              19),
    (8,  'carrot',             19),
    (9,  'celery stick',       19),
    (10, 'vegetable stock',    5),
    (11, 'tomato purée',       9),
    (12, 'self-raising flour', 1),
    (13, 'Greek yoghurt',      1),
    (14, 'egg',                19),
    (15, 'chilli flakes',      8);

INSERT INTO recipe (id, name, servings, source_url, method) VALUES
    (1, 'Pasta al pomodoro', 4, NULL,
'1. Warm 4 tbsp of the oil with the garlic over a low heat until it sizzles.
2. Add the tomatoes, crush them with a spoon and simmer for 35 minutes, until thick.
3. Stir in the basil and the rest of the oil; season with salt.
4. Cook the spaghetti until al dente and toss it through the sauce.'),
    (2, 'Tomato soup', 4, NULL,
'1. Soften the onion, carrot and celery in the oil over a low heat for 10 minutes.
2. Stir in the tomato purée, then the tomatoes, and cook for 10 minutes.
3. Add the stock, bring to the boil and simmer for 25 minutes.
4. Blend until smooth and season with salt.'),
    (3, 'Spaghetti aglio e olio', 2, NULL,
'1. Cook the spaghetti until al dente, keeping a mug of the cooking water.
2. Meanwhile, warm the oil with the sliced garlic and chilli flakes until the garlic is pale gold.
3. Toss the spaghetti in the pan with a splash of the cooking water until glossy. Season with salt.');

INSERT INTO ingredient_quantity (id, recipe_id, ingredient_id, quantity, unit_id) VALUES
    -- Pasta al pomodoro
    (1,  1, 1,  400, 1),
    (2,  1, 2,  800, 1),
    (3,  1, 3,  4,   19),
    (4,  1, 4,  6,   9),
    (5,  1, 5,  1,   16),
    (6,  1, 6,  1,   15),
    -- Tomato soup
    (7,  2, 7,  1,   19),
    (8,  2, 8,  1,   19),
    (9,  2, 9,  1,   19),
    (10, 2, 4,  2,   9),
    (11, 2, 11, 2,   8),
    (12, 2, 2,  800, 1),
    (13, 2, 10, 1200, 5),
    (14, 2, 6,  2,   15),
    -- Spaghetti aglio e olio
    (15, 3, 1,  200, 1),
    (16, 3, 3,  3,   19),
    (17, 3, 4,  4,   9),
    (18, 3, 15, 0.5, 8),
    (19, 3, 6,  1,   15);

-- An import of "cloves of garlic" resolves to garlic clove, unit.
INSERT INTO ingredient_alias (alias_text, ingredient_id, unit_id) VALUES
    ('cloves of garlic', 3, 19);

-- Ids the app generates start well past the seeded ones (sequences allocate in blocks of 50).
SELECT setval('ingredient_seq', 1000);
SELECT setval('recipe_seq', 1000);
SELECT setval('ingredient_quantity_seq', 1000);
