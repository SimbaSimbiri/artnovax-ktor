-- Schema as it existed before migrations were introduced.
--
-- Every statement is conditional because this also runs on databases whose
-- tables were created by earlier versions of the application. Later
-- migrations do not need IF NOT EXISTS. Never edit a migration that has
-- already been applied; add a new one instead.

CREATE TABLE IF NOT EXISTS users (
    id uuid PRIMARY KEY,
    account_name VARCHAR(50) NOT NULL,
    email_address VARCHAR(255) NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    about TEXT NULL,
    tagline VARCHAR(255) NULL,
    profile_url VARCHAR(512) NULL,
    background_url VARCHAR(512) NULL,
    birth_date DATE NOT NULL,
    user_type INT NOT NULL,
    email_opt_in BOOLEAN DEFAULT FALSE NOT NULL,
    is_private BOOLEAN DEFAULT TRUE NOT NULL,
    is_anonymous BOOLEAN DEFAULT FALSE NOT NULL,
    is_active BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS users_account_name_unique ON users (account_name);
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_email_address_normalized ON users (LOWER(email_address));

CREATE TABLE IF NOT EXISTS authentication_credentials (
    user_id uuid PRIMARY KEY,
    password_hash VARCHAR(512) NOT NULL,
    password_algorithm VARCHAR(32) NOT NULL,
    password_updated_at TIMESTAMP NOT NULL,
    failed_login_attempts INT DEFAULT 0 NOT NULL,
    locked_until TIMESTAMP NULL,
    session_version BIGINT DEFAULT 1 NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_authentication_credentials_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);

CREATE TABLE IF NOT EXISTS refresh_sessions (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    family_id uuid NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    session_version BIGINT NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    revoked_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_refresh_sessions_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE ON UPDATE RESTRICT
);
CREATE INDEX IF NOT EXISTS idx_refresh_sessions_user_id ON refresh_sessions (user_id);
CREATE INDEX IF NOT EXISTS idx_refresh_sessions_family_id ON refresh_sessions (family_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_refresh_sessions_token_hash ON refresh_sessions (token_hash);
CREATE INDEX IF NOT EXISTS idx_refresh_sessions_expires_at ON refresh_sessions (expires_at);

CREATE TABLE IF NOT EXISTS social_platforms (
    id SERIAL PRIMARY KEY,
    "name" VARCHAR(50) NOT NULL,
    base_url VARCHAR(255) NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS social_platforms_name_unique ON social_platforms ("name");

CREATE TABLE IF NOT EXISTS social_links (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    platform_id INT NOT NULL,
    username VARCHAR(255) NOT NULL,
    complete_url VARCHAR(512) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_social_links_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_social_links_platform_id__id FOREIGN KEY (platform_id) REFERENCES social_platforms(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS social_links_user_id_platform_id_username_unique ON social_links (user_id, platform_id, username);

CREATE TABLE IF NOT EXISTS communities (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL,
    "name" VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    profile_url VARCHAR(512) NULL,
    member_count INT DEFAULT 0 NOT NULL,
    join_permission INT DEFAULT 0 NOT NULL,
    chat_background_url VARCHAR(512) NULL,
    tagline VARCHAR(255) NOT NULL,
    private_events BOOLEAN DEFAULT TRUE NOT NULL,
    private_posts BOOLEAN DEFAULT TRUE NOT NULL,
    category VARCHAR(100) NULL,
    approved BOOLEAN DEFAULT FALSE NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_communities_owner_id__id FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);

CREATE TABLE IF NOT EXISTS community_members (
    user_id uuid,
    community_id uuid,
    joined_at TIMESTAMP NOT NULL,
    left_at TIMESTAMP NULL,
    user_type_at_join INT NULL,
    comm_participant_role VARCHAR(16) NOT NULL,
    CONSTRAINT pk_community_members PRIMARY KEY (user_id, community_id),
    CONSTRAINT fk_community_members_user_id__id FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_community_members_community_id__id FOREIGN KEY (community_id) REFERENCES communities(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);

CREATE TABLE IF NOT EXISTS community_social_links (
    id uuid PRIMARY KEY,
    community_id uuid NOT NULL,
    platform_id INT NOT NULL,
    username VARCHAR(80) NOT NULL,
    complete_url VARCHAR(512) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_community_social_links_community_id__id FOREIGN KEY (community_id) REFERENCES communities(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_community_social_links_platform_id__id FOREIGN KEY (platform_id) REFERENCES social_platforms(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS community_social_links_community_id_platform_id_username_unique ON community_social_links (community_id, platform_id, username);

CREATE TABLE IF NOT EXISTS therapy_sessions (
    id uuid PRIMARY KEY,
    series_id uuid NOT NULL,
    author_id uuid NOT NULL,
    title VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    tagline VARCHAR(255) NULL,
    status VARCHAR(32) NOT NULL,
    "version" INT NOT NULL,
    therapeutic_priority VARCHAR(32) NOT NULL,
    intensity VARCHAR(32) NOT NULL,
    locale VARCHAR(35) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    published_at TIMESTAMP NULL,
    archived_at TIMESTAMP NULL,
    CONSTRAINT fk_therapy_sessions_author_id__id FOREIGN KEY (author_id) REFERENCES users(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE INDEX IF NOT EXISTS therapy_sessions_series_id ON therapy_sessions (series_id);
CREATE INDEX IF NOT EXISTS therapy_sessions_author_id ON therapy_sessions (author_id);
CREATE INDEX IF NOT EXISTS therapy_sessions_status ON therapy_sessions (status);
CREATE INDEX IF NOT EXISTS therapy_sessions_intensity ON therapy_sessions (intensity);
CREATE INDEX IF NOT EXISTS therapy_sessions_locale ON therapy_sessions (locale);
CREATE UNIQUE INDEX IF NOT EXISTS uq_therapy_sessions_series_version ON therapy_sessions (series_id, "version");

CREATE TABLE IF NOT EXISTS therapy_modules (
    id uuid PRIMARY KEY,
    therapy_session_id uuid NOT NULL,
    order_index INT NOT NULL,
    title VARCHAR(150) NOT NULL,
    goal VARCHAR(500) NOT NULL,
    instructions TEXT NOT NULL,
    why_this_helps TEXT NOT NULL,
    modality VARCHAR(32) NOT NULL,
    estimated_duration_seconds INT NOT NULL,
    is_skippable BOOLEAN DEFAULT FALSE NOT NULL,
    is_repeatable BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_therapy_modules_therapy_session_id__id FOREIGN KEY (therapy_session_id) REFERENCES therapy_sessions(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE INDEX IF NOT EXISTS therapy_modules_therapy_session_id ON therapy_modules (therapy_session_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_therapy_modules_session_order ON therapy_modules (therapy_session_id, order_index);

CREATE TABLE IF NOT EXISTS therapy_assets (
    id uuid PRIMARY KEY,
    therapy_session_id uuid NOT NULL,
    therapy_module_id uuid NULL,
    "role" VARCHAR(32) NOT NULL,
    media_type VARCHAR(16) NOT NULL,
    storage_key VARCHAR(1024) NOT NULL,
    mime_type VARCHAR(255) NOT NULL,
    size_bytes BIGINT NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    locale VARCHAR(35) NULL,
    alt_text TEXT NULL,
    transcript TEXT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_therapy_assets_therapy_session_id__id FOREIGN KEY (therapy_session_id) REFERENCES therapy_sessions(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_therapy_assets_therapy_module_id__id FOREIGN KEY (therapy_module_id) REFERENCES therapy_modules(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE INDEX IF NOT EXISTS therapy_assets_therapy_session_id ON therapy_assets (therapy_session_id);
CREATE INDEX IF NOT EXISTS therapy_assets_therapy_module_id ON therapy_assets (therapy_module_id);

CREATE TABLE IF NOT EXISTS therapy_session_goals (
    therapy_session_id uuid,
    goal VARCHAR(64),
    CONSTRAINT pk_therapy_session_goals PRIMARY KEY (therapy_session_id, goal),
    CONSTRAINT fk_therapy_session_goals_therapy_session_id__id FOREIGN KEY (therapy_session_id) REFERENCES therapy_sessions(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);

CREATE TABLE IF NOT EXISTS therapy_session_contraindications (
    therapy_session_id uuid,
    contraindication VARCHAR(64),
    CONSTRAINT pk_therapy_session_contraindications PRIMARY KEY (therapy_session_id, contraindication),
    CONSTRAINT fk_therapy_session_contraindications_therapy_session_id__id FOREIGN KEY (therapy_session_id) REFERENCES therapy_sessions(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);

CREATE TABLE IF NOT EXISTS therapy_session_culture_tags (
    therapy_session_id uuid,
    tag VARCHAR(80) NOT NULL,
    normalized_tag VARCHAR(80),
    CONSTRAINT pk_therapy_session_culture_tags PRIMARY KEY (therapy_session_id, normalized_tag),
    CONSTRAINT fk_therapy_session_culture_tags_therapy_session_id__id FOREIGN KEY (therapy_session_id) REFERENCES therapy_sessions(id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
