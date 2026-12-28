-- Pending requests to join communities that require approval.
CREATE TABLE community_join_requests (
    community_id uuid,
    user_id uuid,
    requested_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_community_join_requests PRIMARY KEY (community_id, user_id),
    CONSTRAINT fk_community_join_requests_community_id__id FOREIGN KEY (community_id) REFERENCES communities(id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_community_join_requests_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);

-- Supabase exposes the public schema through its API. Without policies, this
-- blocks the API roles; the application connects as the table owner.
ALTER TABLE community_join_requests ENABLE ROW LEVEL SECURITY;
