-- Private progress records. They are removed together with their user.
-- Clients create the ids, so offline runs can be sent more than once.
CREATE TABLE therapy_session_runs (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    therapy_session_id uuid NOT NULL,
    status VARCHAR(16) NOT NULL,
    started_at TIMESTAMP NOT NULL,
    start_utc_offset_minutes INT NOT NULL,
    ended_at TIMESTAMP NULL,
    active_seconds INT NOT NULL,
    mood_before INT NULL,
    mood_after INT NULL,
    rating INT NULL,
    reflection_note TEXT NULL,
    client_updated_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_therapy_session_runs_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_therapy_session_runs_therapy_session_id__id FOREIGN KEY (therapy_session_id) REFERENCES therapy_sessions(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE INDEX idx_therapy_session_runs_user_started ON therapy_session_runs (user_id, started_at);

CREATE TABLE therapy_module_progress (
    run_id uuid,
    therapy_module_id uuid,
    status VARCHAR(16) NOT NULL,
    active_seconds INT NOT NULL,
    client_updated_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_therapy_module_progress PRIMARY KEY (run_id, therapy_module_id),
    CONSTRAINT fk_therapy_module_progress_run_id__id FOREIGN KEY (run_id) REFERENCES therapy_session_runs(id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_therapy_module_progress_therapy_module_id__id FOREIGN KEY (therapy_module_id) REFERENCES therapy_modules(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);

-- PHQ-2 answers, each from 0 to 3.
CREATE TABLE wellbeing_checks (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    little_interest INT NOT NULL,
    feeling_down INT NOT NULL,
    taken_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_wellbeing_checks_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);
CREATE INDEX idx_wellbeing_checks_user_taken ON wellbeing_checks (user_id, taken_at);

ALTER TABLE therapy_session_runs ENABLE ROW LEVEL SECURITY;
ALTER TABLE therapy_module_progress ENABLE ROW LEVEL SECURITY;
ALTER TABLE wellbeing_checks ENABLE ROW LEVEL SECURITY;
