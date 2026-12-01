CREATE TABLE user_accounts (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), email VARCHAR(150) NOT NULL, full_name VARCHAR(150) NOT NULL,
 password_hash VARCHAR(255) NOT NULL, active BOOLEAN NOT NULL DEFAULT TRUE,
 must_change_password BOOLEAN NOT NULL DEFAULT TRUE, failed_login_attempts INTEGER NOT NULL DEFAULT 0,
 locked_until TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CONSTRAINT user_accounts_failed_logins_check CHECK (failed_login_attempts >= 0)
);
CREATE TABLE roles (id BIGSERIAL PRIMARY KEY, name VARCHAR(30) NOT NULL UNIQUE);
INSERT INTO roles(name) VALUES ('VIEWER'), ('MANAGER'), ('ADMIN');
CREATE TABLE user_roles (user_id UUID NOT NULL REFERENCES user_accounts(id) ON DELETE CASCADE,
 role_id BIGINT NOT NULL REFERENCES roles(id) ON DELETE RESTRICT, PRIMARY KEY(user_id, role_id));
CREATE TABLE refresh_sessions (id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
 user_id UUID NOT NULL REFERENCES user_accounts(id) ON DELETE CASCADE, token_hash VARCHAR(255) NOT NULL UNIQUE,
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP, expires_at TIMESTAMPTZ NOT NULL, revoked_at TIMESTAMPTZ,
 CONSTRAINT refresh_sessions_expiry_check CHECK(expires_at > created_at));
