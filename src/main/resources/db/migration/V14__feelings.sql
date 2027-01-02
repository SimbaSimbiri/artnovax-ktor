-- Words that the user chose for how they feel, separated by commas, and how
-- tense their body feels from 1 (very relaxed) to 5.
ALTER TABLE therapy_session_runs ADD COLUMN feelings_before VARCHAR(100) NULL;
ALTER TABLE therapy_session_runs ADD COLUMN feelings_after VARCHAR(100) NULL;
ALTER TABLE therapy_session_runs ADD COLUMN tension_before INT NULL;
ALTER TABLE therapy_session_runs ADD COLUMN tension_after INT NULL;
