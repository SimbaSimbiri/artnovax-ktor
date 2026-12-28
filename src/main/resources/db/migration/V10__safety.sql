-- Contacts for people in crisis. Null country_code means everywhere.
CREATE TABLE crisis_resources (
    id uuid PRIMARY KEY,
    country_code VARCHAR(2) NULL,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(500) NOT NULL,
    phone VARCHAR(30) NULL,
    text_number VARCHAR(30) NULL,
    website VARCHAR(255) NULL,
    availability VARCHAR(100) NOT NULL,
    sort_order INT NOT NULL,
    verified_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_crisis_resources_country ON crisis_resources (country_code);

CREATE TABLE content_reports (
    id uuid PRIMARY KEY,
    reporter_id uuid NOT NULL,
    therapy_session_id uuid NOT NULL,
    reason VARCHAR(32) NOT NULL,
    details TEXT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    closed_at TIMESTAMP NULL,
    CONSTRAINT fk_content_reports_reporter_id__id FOREIGN KEY (reporter_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_content_reports_therapy_session_id__id FOREIGN KEY (therapy_session_id) REFERENCES therapy_sessions(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE INDEX idx_content_reports_reporter ON content_reports (reporter_id);
CREATE INDEX idx_content_reports_status_created ON content_reports (status, created_at);

ALTER TABLE crisis_resources ENABLE ROW LEVEL SECURITY;
ALTER TABLE content_reports ENABLE ROW LEVEL SECURITY;
