# StockPilot

StockPilot is an enterprise-oriented order and inventory management API for a fictional distribution company. The project is being built as a modular monolith to demonstrate professional backend engineering practices with a focus on maintainability, clear domain boundaries, and production-minded foundations.

## Current Status

**Stage:** Catalog + Inventory + Customer + Order vertical slices

Implemented:
- Spring Boot application skeleton (Java 21, Maven)
- Modular monolith package structure by business domain
- PostgreSQL configuration via environment variables
- Flyway migrations (baseline + catalog + inventory + customer + order schema)
- Docker Compose configuration for local PostgreSQL
- Health endpoint: `GET /api/v1/health` (+ Actuator health)
- Catalog module: Product CRUD API (`/api/v1/products`) with DTO validation, pagination, and a consistent API error contract
- Inventory module: stock initialization, adjustment, and lookup by product (`/api/v1/inventory/stocks`)
- Customer module: customer CRUD API (`/api/v1/customers`) with unique email validation and pagination
- Order module: order creation, confirmation, cancellation, stock reservation/restoration, and price snapshots (`/api/v1/orders`)
- OpenAPI UI (springdoc)
- GitHub Actions CI (`mvn -B verify` on push/PR to `main`)
- Automated tests: unit, web-slice, and Testcontainers-based PostgreSQL integration

Not implemented yet (planned): authentication/authorization (Spring Security/JWT), richer stock movement history, messaging, caching, observability refinements, and distributed-system concerns.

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
- springdoc-openapi
- JUnit 5 / Mockito / Testcontainers
- Docker & Docker Compose

## Architecture Overview

StockPilot follows a **Modular Monolith** architecture. Code is organized by business domain first, with technical concerns kept local to each module as they are introduced.

```
com.stockpilot
├── StockPilotApplication.java
├── shared/            # Cross-cutting shared concerns (configuration, etc.)
├── catalog/           # Product catalog domain (implemented)
├── inventory/         # Inventory stock domain (implemented)
├── customer/          # Customer domain (implemented)
├── order/             # Order management domain (implemented)
└── infrastructure/    # Technical adapters (web, error handling, etc.)
```

Guiding principles:
- Domain modules own their controllers, services, repositories, entities, DTOs, and rules.
- No premature microservices or unnecessary abstractions.
- DTOs are used at API boundaries; JPA entities are not exposed directly.
- Database schema changes are managed exclusively through Flyway migrations.

## Prerequisites

- Java 21 (JDK)
- Maven 3.9+
- Docker and Docker Compose (for local PostgreSQL and integration tests)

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

## API Endpoints

### Health

```bash
curl http://localhost:8080/api/v1/health
curl http://localhost:8080/actuator/health
```

### OpenAPI

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

### Products (`/api/v1/products`)

Create a product:

```bash
curl -X POST http://localhost:8080/api/v1/products \
  -H "Content-Type: application/json" \
  -d '{"sku":"SKU-100","name":"Steel Bolt","description":"M8 bolt","unitPrice":1.25}'
```

List products (paged):

```bash
curl "http://localhost:8080/api/v1/products?page=0&size=20&sort=name,asc"
```

Get / update / delete:

```bash
curl http://localhost:8080/api/v1/products/{id}
curl -X PUT http://localhost:8080/api/v1/products/{id} \
  -H "Content-Type: application/json" \
  -d '{"sku":"SKU-100","name":"Steel Bolt","description":"M8 bolt","unitPrice":1.30,"status":"ACTIVE"}'
curl -X DELETE http://localhost:8080/api/v1/products/{id}
```

### Inventory Stock (`/api/v1/inventory/stocks`)

Initialize stock for an existing product:

```bash
curl -X POST http://localhost:8080/api/v1/inventory/stocks \
  -H "Content-Type: application/json" \
  -d '{"productId":"<product-uuid>","initialQuantity":100}'
```

Adjust stock (positive or negative delta):

```bash
curl -X POST http://localhost:8080/api/v1/inventory/stocks/{productId}/adjustments \
  -H "Content-Type: application/json" \
  -d '{"delta":-5,"reason":"sale"}'
```

Get stock by product:

```bash
curl http://localhost:8080/api/v1/inventory/stocks/{productId}
```

### Customers (`/api/v1/customers`)

```bash
curl -X POST http://localhost:8080/api/v1/customers \
  -H "Content-Type: application/json" \
  -d '{"name":"Acme Corp","email":"buyer@acme.com","phone":"+54 11 5555"}'

curl "http://localhost:8080/api/v1/customers?page=0&size=20&sort=name,asc"
curl http://localhost:8080/api/v1/customers/{id}
curl -X PUT http://localhost:8080/api/v1/customers/{id} \
  -H "Content-Type: application/json" \
  -d '{"name":"Acme Inc","email":"buyer@acme.com","phone":"","status":"INACTIVE"}'
curl -X DELETE http://localhost:8080/api/v1/customers/{id}
```

### Orders (`/api/v1/orders`)

An order starts as `CREATED`. Confirming it atomically checks and deducts stock for every item. Cancelling a confirmed order restores stock. Product price, SKU and name are snapshotted on the order items.

```bash
curl -X POST http://localhost:8080/api/v1/orders \
  -H "Content-Type: application/json" \
  -d '{"customerId":"<customer-uuid>","items":[{"productId":"<product-uuid>","quantity":3}]}'

curl http://localhost:8080/api/v1/orders/{id}
curl "http://localhost:8080/api/v1/orders?page=0&size=20"

curl -X POST http://localhost:8080/api/v1/orders/{id}/confirm
curl -X POST http://localhost:8080/api/v1/orders/{id}/cancel
```

Order business rules: only active customers and active products can be used, duplicate products in one order are rejected, insufficient stock returns `INSUFFICIENT_STOCK`, and invalid state transitions return `INVALID_ORDER_STATE`.

Validation and business errors return a structured error response (`code`, `message`, `details`, `path`, `timestamp`).

## Running Tests

```bash
mvn test
```

Integration tests use Testcontainers and require a working Docker environment.

## Build

```bash
mvn clean package
```

## Roadmap

- [x] Project foundation and health endpoint
- [x] Catalog module: product management (CRUD, validation, pagination)
- [x] Inventory module: stock initialization and adjustments
- [x] Customer module: customer management
- [x] Order module: order lifecycle and business rules
- [ ] Stock movement history / audit trail
- [ ] OpenAPI refinements and explicit API contracts
- [x] CI pipeline (GitHub Actions)
- [ ] Observability (metrics, structured logging)
- [ ] Security (Spring Security, JWT) — later stage
- [ ] Messaging / caching / distributed concerns — later stage

## License

This project is a portfolio/demonstration project. No license granted for production use.
