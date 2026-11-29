# Manual Database Migrations — `auth-service`

Auth Service tidak menggunakan Flyway, Liquibase, atau auto-DDL (`spring.jpa.hibernate.ddl-auto: validate`).

## Prosedur Eksekusi
1. Pastikan perubahan SQL sudah melalui Pull Request dan review.
2. Jalankan pre-check pada database tunggal `cazka` (PostgreSQL 18).
3. Eksekusi script secara manual menggunakan role database yang berwenang.
4. Jalankan post-check validation queries yang tercantum di akhir script.
5. Catat eksekusi di `MANUAL_MIGRATION_LOG.md`.
6. Jangan pernah mengedit script yang sudah dieksekusi di database bersama; buat script bernomor baru untuk koreksi.
