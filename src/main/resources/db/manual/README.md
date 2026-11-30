# Manual Database Migrations — `auth-service`

CAZKA Auth Service does **not** use Flyway, Liquibase, or automatic Hibernate DDL (`spring.jpa.hibernate.ddl-auto: validate`). All schema changes for Auth-owned tables (`users`, `auth_audit_logs`, and `auth_refresh_tokens`) are applied manually via versioned SQL scripts in this directory.

## Scripts

| Script | Purpose |
|---|---|
| `001__initial_auth_schema.sql` | Creates the `users`, `auth_audit_logs`, and `auth_refresh_tokens` tables, constraints, and indexes in the `cazka` PostgreSQL 18 database. |
| `002__seed_initial_owner_template.sql` | Manual bootstrap template for inserting the initial `OWNER` account with an offline-generated Argon2id password hash (contains placeholders only; never commit real credentials or hashes). |

## Execution Procedure

1. Ensure the SQL migration script has passed Pull Request review and approval.
2. Execute the pre-check queries documented at the top of the script against the shared `cazka` PostgreSQL 18 database.
3. Run the migration script manually using an authorized database role.
4. Execute the post-check validation queries documented at the bottom of the script to confirm table, constraint, and index integrity.
5. Record the execution timestamp (UTC), operator, reviewer, result, and validation evidence in [`MANUAL_MIGRATION_LOG.md`](./MANUAL_MIGRATION_LOG.md).
6. Never modify a migration script after it has been executed against a shared database; create a new sequentially numbered script for any follow-up change or fix.
