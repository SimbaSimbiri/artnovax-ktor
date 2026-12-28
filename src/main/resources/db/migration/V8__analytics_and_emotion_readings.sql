-- Events refer to a random id instead of the user. Deleting the identity
-- deletes the events, which happens when a user withdraws consent.
CREATE TABLE analytics_identities (
    analytics_id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    CONSTRAINT fk_analytics_identities_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);
CREATE UNIQUE INDEX uq_analytics_identities_user ON analytics_identities (user_id);

CREATE TABLE analytics_events (
    id uuid PRIMARY KEY,
    analytics_id uuid NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    occurred_at TIMESTAMP NOT NULL,
    therapy_session_id uuid NOT NULL,
    interruption_reason VARCHAR(32) NULL,
    is_completed BOOLEAN NULL,
    recommender_version VARCHAR(32) NULL,
    list_position INT NULL,
    CONSTRAINT fk_analytics_events_analytics_id__analytics_id FOREIGN KEY (analytics_id) REFERENCES analytics_identities(analytics_id) ON DELETE CASCADE ON UPDATE RESTRICT
);
CREATE INDEX idx_analytics_events_identity ON analytics_events (analytics_id);
CREATE INDEX idx_analytics_events_occurred ON analytics_events (occurred_at);

-- Results of on-device models only. Images and sound never leave the device.
CREATE TABLE emotion_readings (
    id uuid PRIMARY KEY,
    run_id uuid NOT NULL,
    source VARCHAR(16) NOT NULL,
    phase VARCHAR(16) NOT NULL,
    valence DOUBLE PRECISION NOT NULL,
    arousal DOUBLE PRECISION NOT NULL,
    confidence DOUBLE PRECISION NOT NULL,
    captured_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_emotion_readings_run_id__id FOREIGN KEY (run_id) REFERENCES therapy_session_runs(id) ON DELETE CASCADE ON UPDATE RESTRICT
);
CREATE INDEX idx_emotion_readings_run ON emotion_readings (run_id);

ALTER TABLE analytics_identities ENABLE ROW LEVEL SECURITY;
ALTER TABLE analytics_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE emotion_readings ENABLE ROW LEVEL SECURITY;
