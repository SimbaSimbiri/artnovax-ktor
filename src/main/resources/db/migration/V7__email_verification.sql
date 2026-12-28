-- Null until the user proves they can read email sent to the address.
ALTER TABLE users ADD COLUMN email_verified_at TIMESTAMP NULL;

-- Works like password_reset_codes.
CREATE TABLE email_verification_codes (
    user_id uuid PRIMARY KEY,
    code_hash VARCHAR(512) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    failed_attempts INT NOT NULL,
    requested_at TIMESTAMP NOT NULL,
    window_started_at TIMESTAMP NOT NULL,
    requests_in_window INT NOT NULL,
    CONSTRAINT fk_email_verification_codes_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);

ALTER TABLE email_verification_codes ENABLE ROW LEVEL SECURITY;
