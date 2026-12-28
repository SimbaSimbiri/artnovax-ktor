-- Every decision is kept as a record of what the user agreed to and when.
-- The latest one applies.
CREATE TABLE user_consents (
    id BIGSERIAL PRIMARY KEY,
    user_id uuid NOT NULL,
    consent_type VARCHAR(40) NOT NULL,
    is_granted BOOLEAN NOT NULL,
    decided_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_user_consents_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);
CREATE INDEX idx_user_consents_user ON user_consents (user_id);

-- Content characteristics a user does not want to be shown.
CREATE TABLE user_avoided_content (
    user_id uuid,
    contraindication VARCHAR(64),
    CONSTRAINT pk_user_avoided_content PRIMARY KEY (user_id, contraindication),
    CONSTRAINT fk_user_avoided_content_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);

ALTER TABLE user_consents ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_avoided_content ENABLE ROW LEVEL SECURITY;
