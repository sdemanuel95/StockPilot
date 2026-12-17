# StockPilot

StockPilot is an enterprise-oriented order and inventory management API for a fictional distribution company. The project is being built as a modular monolith to demonstrate professional backend engineering practices with a focus on maintainability, clear domain boundaries, and production-minded foundations.

## Current Status

**Stage:** Initial foundation (bootstrap)

Implemented in this stage:
- Spring Boot application skeleton (Java 21, Maven)
- Modular monolith package structure by business domain
- PostgreSQL configuration via environment variables
- Flyway baseline migration setup
- Docker Compose configuration for local PostgreSQL
- Health endpoint: `GET /api/v1/health`
- Actuator health endpoint exposure
- Basic web-layer test for the health endpoint

Not implemented yet (planned for later stages): catalog, inventory, customer, and order business logic; security (Spring Security/JWT); messaging; caching; and distributed-system concerns.

## Technology Stack

- Java 21
- Spring Boot 3.3.x
- Maven
- Spring Web
- Spring Data JPA / Hibernate
- Jakarta Bean Validation
- PostgreSQL
- Flyway
- Spring Boot Actuator
- JUnit 5 / Mockito
- Docker & Docker Compose

## Architecture Overview

StockPilot follows a **Modular Monolith** architecture. Code is organized by business domain first, with technical concerns kept local to each module as they are introduced.

```
com.stockpilot
├── StockPilotApplication.java
├── shared/            # Cross-cutting shared concerns (configuration, etc.)
├── catalog/           # Product catalog domain (planned)
├── inventory/         # Inventory management domain (planned)
├── customer/          # Customer domain (planned)
├── order/             # Order management domain (planned)
└── infrastructure/    # Technical adapters (web, persistence wiring, etc.)
```

Guiding principles:
- Domain modules own their controllers, services, repositories, entities, DTOs, and rules as they are added.
- No premature microservices or unnecessary abstractions.
- DTOs are used at API boundaries; JPA entities are not exposed directly.
- Database schema changes are managed exclusively through Flyway migrations.

## Prerequisites

- Java 21 (JDK)
- Maven 3.9+
- Docker and Docker Compose (for local PostgreSQL)

## Configuration

The application reads configuration from environment variables with sensible local defaults. See `.env.example` for the full list.

| Variable | Description | Default |
|---|---|---|
| `DB_URL` | JDBC URL for PostgreSQL | `jdbc:postgresql://localhost:5432/stockpilot` |
| `DB_USERNAME` | Database username | `stockpilot` |
| `DB_PASSWORD` | Database password | `stockpilot` |
| `SERVER_PORT` | HTTP server port | `8080` |
| `SPRING_PROFILES_ACTIVE` | Active Spring profile | *(none)* |
| `POSTGRES_DB` | Docker Compose database name | `stockpilot` |
| `POSTGRES_USER` | Docker Compose database user | `stockpilot` |
| `POSTGRES_PASSWORD` | Docker Compose database password | `stockpilot` |
| `POSTGRES_PORT` | Host port mapped to PostgreSQL | `5432` |

> Do not commit real credentials. Copy `.env.example` to `.env` for local use; `.env` is git-ignored.

## How to Start PostgreSQL

```bash
docker compose up -d
```

This starts a PostgreSQL 16 container with a persistent volume and a health check. Verify it is ready:

```bash
docker compose ps
```

To stop it:

```bash
docker compose down
```

## How to Run the Application

1. Start PostgreSQL (see above).
2. Export or set the required environment variables (or rely on the local defaults).
3. Run the application:

```bash
mvn spring-boot:run
```

To run with the local profile:

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

The API will be available at `http://localhost:8080` by default.

## Health Endpoint

Request:

```bash
curl http://localhost:8080/api/v1/health
```

Example response (`200 OK`):

```json
{
  "status": "UP",
  "application": "StockPilot is running",
  "timestamp": "2026-12-14T10:15:30.123456Z"
}
```

Spring Boot Actuator health is also exposed at:

```bash
curl http://localhost:8080/actuator/health
```

## Running Tests

```bash
mvn test
```

## Build

```bash
mvn clean package
```

## Roadmap

- [ ] Catalog module: product management (CRUD, validation, pagination)
- [ ] Inventory module: stock tracking and adjustments
- [ ] Customer module: customer management
- [ ] Order module: order lifecycle and business rules
- [ ] Global error handling and API error contract
- [ ] Integration tests with Testcontainers
- [ ] API documentation (OpenAPI)
- [ ] Observability (metrics, structured logging)
- [ ] Security (Spring Security, JWT) — later stage
- [ ] Messaging / caching / distributed concerns — later stage

## License

This project is a portfolio/demonstration project. No license granted for production use.
