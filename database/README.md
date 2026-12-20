# Database Setup (`placement_management`)

## Prerequisites
- MySQL `8.x` running locally on port `3306`
- Existing schema named `placement_management`

## Configuration
Credentials are supplied via environment variables (or a gitignored `.env` file) rather than committed in source files:
- `DB_URL` (default: `jdbc:mysql://localhost:3306/placement_management`)
- `DB_USERNAME` (default: `root`)
- `DB_PASSWORD` (your MySQL password)

## Hibernate & Schema Alignment
- During initial development, Spring Boot runs with `spring.jpa.hibernate.ddl-auto=update`.
- [`schema.sql`](./schema.sql) serves as the idempotent reference DDL (`CREATE TABLE IF NOT EXISTS`) covering all 14 core domain tables plus `refresh_tokens` without dropping existing tables or data.
