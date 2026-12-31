-- How a breathing step is animated, for example "SQUARE 4-4-4-4". Without one,
-- apps use their usual rhythm.
ALTER TABLE therapy_modules ADD COLUMN breathing_guide VARCHAR(32) NULL;
