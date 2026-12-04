# Project Context: Las Miliuna (POS & Multi-brand E-commerce)
- **Repo Structure**: Monorepo (`/backend` in Java 21 + Spring Boot 4.1.x + Gradle Kotlin DSL, `/frontend` in React).
- **Database**: PostgreSQL 16 managed strictly via Flyway SQL migrations (`src/main/resources/db/migration`). Hibernate `ddl-auto` MUST be set to `validate` and `open-in-view` MUST be set to `false`.
- **Architecture**: Modular Monolith by package-by-feature (`common`, `auth`, `store`, `merchant`, `catalog`, `order`, `ledger`, `pos`).
- **Conventions**: Database tables/columns and Java code in English. User-facing error messages in Spanish (ProblemDetail RFC 7807). Money fields ALWAYS use `BigDecimal` (`NUMERIC(12,2)`). IDs use `UUID`. Timestamps use `TIMESTAMPTZ` mapped to `Instant`.
- **Testing**: Integration tests strictly use Testcontainers (`postgres:16-alpine`) and `spring-security-test` (no H2).
- **Base Package**: `com.miliuna.api`
