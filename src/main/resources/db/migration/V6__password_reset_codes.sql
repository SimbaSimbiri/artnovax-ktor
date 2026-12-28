-- At most one code per user; a new request replaces the previous code. The
-- request columns limit how many emails an account can receive.
CREATE TABLE password_reset_codes (
    user_id uuid PRIMARY KEY,
    code_hash VARCHAR(512) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    failed_attempts INT NOT NULL,
    requested_at TIMESTAMP NOT NULL,
    window_started_at TIMESTAMP NOT NULL,
    requests_in_window INT NOT NULL,
    CONSTRAINT fk_password_reset_codes_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);

ALTER TABLE password_reset_codes ENABLE ROW LEVEL SECURITY;
