-- Lets staff register with their role, at any age from 18. A row disappears
-- when the invitation is used, withdrawn, or replaced by a newer one.
CREATE TABLE staff_invitations (
    id uuid PRIMARY KEY,
    email_address VARCHAR(255) NOT NULL,
    user_type INT NOT NULL,
    code_hash VARCHAR(512) NOT NULL,
    attempts INT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL
);
ALTER TABLE staff_invitations ADD CONSTRAINT staff_invitations_email_address_unique UNIQUE (email_address);

ALTER TABLE staff_invitations ENABLE ROW LEVEL SECURITY;
