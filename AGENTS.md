# AGENTS.md — StockPilot Engineering Rules

This document defines the engineering standards for the StockPilot project. All contributors (human or automated) must follow these rules.

## 1. General Principles

- Prefer clarity, correctness, and maintainability over cleverness.
- Keep the design simple; avoid overengineering and premature abstractions.
- Make deliberate trade-offs and keep them consistent across the codebase.
- Do not introduce frameworks or libraries without a clear technical reason.
- Do not leave TODOs for required functionality. Either implement it or do not claim it is done.

## 2. Java and Code Quality

- Target **Java 21**. Use modern language features where they improve clarity (records, sealed types, pattern matching, switch expressions) but do not force them.
- Follow clean code principles: meaningful names, small focused methods, low cognitive complexity.
- Apply SOLID principles where they add value; do not apply patterns mechanically.
- Prefer immutability for value objects and DTOs.
- Use constructor injection for Spring components. Do not use field injection.
- Keep classes cohesive and responsibilities clearly separated.
- Avoid static utility sprawl; prefer explicit collaborators.

## 3. Architecture and Package Structure

- The project is a **Modular Monolith** organized by business domain (`catalog`, `inventory`, `customer`, `order`, `shared`, `infrastructure`).
- Each business module owns its controllers, services, repositories, entities, DTOs, and business rules.
- Dependencies between modules must be explicit and minimal. Avoid cyclic dependencies.
- Do not create empty placeholder classes just to populate directories.

## 4. REST API Conventions

- Version APIs under `/api/v1/...`.
- Use nouns for resources and standard HTTP methods/semantics.
- Return appropriate HTTP status codes.
- Use structured, consistent JSON responses.
- Expose DTOs at the API boundary. **Never expose JPA entities directly.**
- Validate input at the boundary using Jakarta Bean Validation.
- Keep controllers thin: delegate business logic to services.

## 5. Persistence and Database

- PostgreSQL is the primary database.
- Schema changes are managed exclusively through **Flyway** migrations. Never rely on Hibernate auto-DDL in non-test environments.
- Migrations are immutable once applied; create a new migration to change schema.
- Use meaningful, versioned migration names (e.g., `V2__create_product_table.sql`).
- Keep entities focused on persistence concerns; business rules belong in the domain/service layer.

## 6. Error Handling

- Handle errors explicitly and consistently.
- Provide a clear API error contract (status, message, details where appropriate).
- Do not leak internal implementation details or stack traces to clients.
- Log errors with enough context to diagnose issues.

## 7. Testing

- Use **JUnit 5** and **Mockito**.
- Write unit tests for business logic and web-slice tests for controllers where appropriate.
- Integration tests should verify real interactions (e.g., database, migrations) when feasible.
- Do not claim a test passed unless it was actually executed and the result was verified.
- Keep tests deterministic and independent.

## 8. Configuration and Security Hygiene

- Externalize configuration via environment variables. Provide safe local defaults only where appropriate.
- **Never commit secrets, credentials, or `.env` files.**
- Do not hardcode production credentials.
- Keep dependencies minimal and up to date; prefer well-supported libraries.

## 9. Documentation and Repository Hygiene

- Keep `README.md` accurate and up to date with the current implementation status and run instructions.
- Do not commit IDE-specific files, build artifacts, logs, or local environment files.
- Use a clear, conventional commit structure when commits are requested.
- Do not add code or proprietary information from any employer.

## 10. Definition of Done (for a change)

A change is done when:
- It compiles successfully.
- Relevant automated tests pass (and were actually executed).
- Configuration and migrations are consistent.
- Documentation is updated if behavior or setup changed.
- No secrets or unnecessary files are introduced.
