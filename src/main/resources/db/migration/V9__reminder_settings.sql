CREATE TABLE reminder_settings (
    user_id uuid PRIMARY KEY,
    is_reminder_enabled BOOLEAN NOT NULL,
    frequency VARCHAR(16) NOT NULL,
    weekly_day VARCHAR(16) NOT NULL,
    reminder_time TIME NOT NULL,
    quiet_from TIME NOT NULL,
    quiet_until TIME NOT NULL,
    is_nudge_enabled BOOLEAN NOT NULL,
    time_zone VARCHAR(64) NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_reminder_settings_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);

ALTER TABLE reminder_settings ENABLE ROW LEVEL SECURITY;
