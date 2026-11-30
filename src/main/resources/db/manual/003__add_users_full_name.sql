-- Migration: 003__add_users_full_name.sql
-- Service:   auth-service
-- Purpose:   Add nullable full_name column to users table for dashboard profile & user management.

BEGIN;

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS full_name VARCHAR(100);

COMMIT;
