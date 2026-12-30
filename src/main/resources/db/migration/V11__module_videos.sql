-- A YouTube video that belongs to a step, such as a guided exercise.
ALTER TABLE therapy_modules ADD COLUMN video_url VARCHAR(100) NULL;
