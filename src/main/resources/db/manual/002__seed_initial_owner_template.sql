-- ============================================================================
-- Template: 002__seed_initial_owner_template.sql
-- Service:  auth-service
-- Database: cazka (PostgreSQL 18)
-- Purpose:  Bootstrap template for creating the initial OWNER account manually
--           (since no public create-user endpoint exists in prototype scope).
--
-- SECURITY WARNING:
--   NEVER commit a real password or real production Argon2id hash to Git.
--   Generate the Argon2id hash securely offline/locally, replace the
--   placeholders below during manual execution, and record in
--   MANUAL_MIGRATION_LOG.md.
-- ============================================================================

BEGIN;

INSERT INTO users (
    id,
    username,
    password_hash,
    role,
    is_active,
    created_at,
    updated_at
)
VALUES (
    gen_random_uuid(),
    '<INITIAL_OWNER_USERNAME>',
    '<ARGON2ID_ENCODED_PASSWORD_HASH>',
    'OWNER',
    TRUE,
    NOW(),
    NOW()
)
ON CONFLICT (username) DO NOTHING;

COMMIT;

-- Post-check:
--   SELECT id, username, role, is_active, created_at FROM users WHERE role = 'OWNER';
