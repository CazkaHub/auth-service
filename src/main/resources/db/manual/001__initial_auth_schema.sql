-- ============================================================================
-- Migration: 001__initial_auth_schema.sql
-- Service:   auth-service
-- Database:  cazka (PostgreSQL 18)
-- Purpose:   Create Auth-owned tables: users, auth_audit_logs, and
--            auth_refresh_tokens (ERD extension for server-side refresh token
--            hash storage, atomic rotation, reuse detection, and revocation).
--
-- Pre-checks (run manually before applying):
--   SELECT current_database(); -- expected: cazka
--   SELECT to_regclass('public.users'),
--          to_regclass('public.auth_audit_logs'),
--          to_regclass('public.auth_refresh_tokens');
-- ============================================================================

BEGIN;

CREATE TABLE IF NOT EXISTS users (
    id            UUID         PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL,
    full_name     VARCHAR(100),
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP WITH TIME ZONE  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMP WITH TIME ZONE  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT chk_users_role CHECK (role IN ('OWNER', 'OPERATOR'))
);

CREATE TABLE IF NOT EXISTS auth_audit_logs (
    id         UUID        PRIMARY KEY,
    user_id    UUID        NOT NULL,
    action     VARCHAR(50) NOT NULL,
    target_id  UUID,
    ip_address VARCHAR(45),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_auth_audit_logs_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE INDEX IF NOT EXISTS idx_auth_audit_logs_user_id ON auth_audit_logs (user_id);
CREATE INDEX IF NOT EXISTS idx_auth_audit_logs_created_at ON auth_audit_logs (created_at);

CREATE TABLE IF NOT EXISTS auth_refresh_tokens (
    id                   UUID        PRIMARY KEY,
    user_id              UUID        NOT NULL,
    token_family_id      UUID        NOT NULL,
    token_hash           VARCHAR(64) NOT NULL,
    expires_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at           TIMESTAMP WITH TIME ZONE,
    replaced_by_token_id UUID,
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_auth_refresh_tokens_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_auth_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_auth_refresh_tokens_replaced_by FOREIGN KEY (replaced_by_token_id) REFERENCES auth_refresh_tokens (id)
);

CREATE INDEX IF NOT EXISTS idx_auth_refresh_tokens_user_id ON auth_refresh_tokens (user_id);
CREATE INDEX IF NOT EXISTS idx_auth_refresh_tokens_family_id ON auth_refresh_tokens (token_family_id);
CREATE INDEX IF NOT EXISTS idx_auth_refresh_tokens_expires_at ON auth_refresh_tokens (expires_at);

COMMIT;

-- ============================================================================
-- Post-check validation queries:
--   SELECT table_name FROM information_schema.tables
--    WHERE table_schema = 'public'
--      AND table_name IN ('users', 'auth_audit_logs', 'auth_refresh_tokens');
--   \d users
--   \d auth_audit_logs
--   \d auth_refresh_tokens
--
-- Rollback / Recovery Note (only if no production/operational data exists):
--   BEGIN;
--   DROP TABLE IF EXISTS auth_refresh_tokens;
--   DROP TABLE IF EXISTS auth_audit_logs;
--   DROP TABLE IF EXISTS users;
--   COMMIT;
-- ============================================================================
