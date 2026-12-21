# Database Setup (`placement_management`)

## Prerequisites
- MySQL `8.x` running locally on port `3306`
- Existing schema named `placement_management`

## Configuration
Credentials are supplied via environment variables (or a gitignored `.env` file) rather than committed in source files:
- `DB_URL` (default: `jdbc:mysql://localhost:3306/placement_management`)
- `DB_USERNAME` (default: `root`)
- `DB_PASSWORD` (your MySQL password)

## Hibernate & Versioned SQL Migrations
- Spring Boot defaults to `spring.jpa.hibernate.ddl-auto=${JPA_DDL_AUTO:validate}` so production startups validate JPA mappings against the schema without modifying tables automatically.
- All schema, foreign-key, enum, and index changes must be applied manually through reviewed, versioned SQL scripts under [`migrations/`](./migrations) after taking a `mysqldump` backup—never rely on Hibernate `ddl-auto=update`.
- [`schema.sql`](./schema.sql) serves as the idempotent reference DDL (`CREATE TABLE IF NOT EXISTS`) covering the implemented domain tables and indexes aligned with PT-002 restrictive deletion, PT-014 indexing, and PT-021 query optimization.
- The `test` profile (`application-test.properties`) retains `spring.jpa.hibernate.ddl-auto=create-drop` strictly for isolated in-memory H2 tests.
