# StockPilot

StockPilot is an enterprise-oriented order and inventory management API for a fictional distribution company. The project is being built as a modular monolith to demonstrate professional backend engineering practices with a focus on maintainability, clear domain boundaries, and production-minded foundations.

## Current Status

**Stage:** Catalog + Inventory + Customer + Order vertical slices (Stage 2 catalog rules, Stage 3 movement history, Stage 4 stock reservations, and Stage 5 OpenAPI/observability implemented)

Implemented:
- Spring Boot application skeleton (Java 21, Maven)
- Modular monolith package structure by business domain
- PostgreSQL configuration via environment variables
- Flyway migrations (baseline + catalog + inventory + customer + order schema + catalog constraints, movement history, and stock reservations)
- Docker Compose configuration for local PostgreSQL
- Health endpoint: `GET /api/v1/health` (+ Actuator health)
- Catalog module: Product CRUD API (`/api/v1/products`) with DTO validation, status lifecycle, optional filters, pagination, and a consistent API error contract
- Inventory module: balance + append-only movement history (`/api/v1/inventory/products/{productId}`), receipts, adjustments, stock reservations, pessimistic locking, and legacy `/api/v1/inventory/stocks` compatibility
- Customer module: customer CRUD API (`/api/v1/customers`) with unique email validation and pagination
- Order module: order creation with stock holds, confirmation, cancellation, idempotency key, and price snapshots (`/api/v1/orders`)
- OpenAPI contract (springdoc with explicit tags, schemas, examples, error responses, and `Idempotency-Key` documentation)
- Observability: `X-Request-Id` correlation in structured logs, HTTP request access log, and Actuator health/info/metrics
- GitHub Actions CI (`mvn -B verify` on push/PR to `main`)
- Automated tests: unit, web-slice, and Testcontainers-based PostgreSQL integration (including concurrent stock updates)

Not implemented yet (planned): authentication/authorization (Spring Security/JWT), returns/restock flow for confirmed orders, messaging, caching, and distributed-system concerns.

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
|-- StockPilotApplication.java
|-- shared/            # Cross-cutting shared concerns (configuration, etc.)
|-- catalog/           # Product catalog domain (implemented)
|-- inventory/         # Inventory balance and movement history domain (implemented)
|-- customer/          # Customer domain (implemented)
|-- order/             # Order management domain (implemented)
`-- infrastructure/    # Technical adapters (web, error handling, etc.)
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

### Health and Observability

```bash
curl http://localhost:8080/api/v1/health
curl http://localhost:8080/actuator/health
curl http://localhost:8080/actuator/info
curl http://localhost:8080/actuator/metrics/http.server.requests
```

Every HTTP response includes an `X-Request-Id` header. Clients may send their own `X-Request-Id` (1–64 chars from `[A-Za-z0-9._-]`); otherwise a UUID is generated. The value is attached to the logging MDC (`requestId`) for all logs in that request, and each request emits a structured completion line (`http_request method=... uri=... status=... durationMs=...`) using the Logback pattern in `src/main/resources/logback-spring.xml`.

### OpenAPI

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

The generated contract documents all endpoints with tags (`Catalog`, `Inventory`, `Inventory (Legacy)`, `Customers`, `Orders`, `System`), request/response schemas with examples, shared `ApiErrorResponse` error codes, and the optional `Idempotency-Key` header on order creation.

### Products (`/api/v1/products`)

Business rules:
- `sku` is required, normalized (trim + uppercase), unique, and immutable after creation.
- `name` is required (max 200). `description` is optional (max 1000).
- `unitPrice` must be greater than zero (decimal, scale 2). Never a floating-point type.
- New products start as `ACTIVE`. Status changes go through the dedicated status endpoint.
- Products are not physically deleted; deactivate with `INACTIVE`.

Create a product (201 + Location):

```bash
curl -X POST http://localhost:8080/api/v1/products \
  -H "Content-Type: application/json" \
  -d '{"sku":"SKU-100","name":"Steel Bolt","description":"M8 bolt","unitPrice":1.25}'
```

List products (paged/sorted, optional filters: `sku`, `name`, `status`):

```bash
curl "http://localhost:8080/api/v1/products?page=0&size=20&sort=name,asc"
curl "http://localhost:8080/api/v1/products?name=bolt&status=ACTIVE"
curl "http://localhost:8080/api/v1/products?sku=SKU-100"
```

Get / update (name, description, unitPrice only) / change status:

```bash
curl http://localhost:8080/api/v1/products/{id}
curl -X PUT http://localhost:8080/api/v1/products/{id} \
  -H "Content-Type: application/json" \
  -d '{"name":"Steel Bolt","description":"M8 bolt","unitPrice":1.30}'
curl -X PATCH http://localhost:8080/api/v1/products/{id}/status \
  -H "Content-Type: application/json" \
  -d '{"status":"INACTIVE"}'
```

### Inventory (`/api/v1/inventory`)

The Inventory module tracks the current balance per product and an append-only movement history. **Every stock modification creates a movement in the same database transaction** (no balance change without trace).

Domain:
- `InventoryBalance`: one row per product (`productId` unique), physical `quantity` (BIGINT, never negative), `reservedQuantity` (holds for `CREATED` orders, never greater than `quantity`), `availableQuantity = quantity - reservedQuantity`, timestamps, `version`.
- `InventoryMovement` (immutable history): `movementType` (`INITIALIZATION`, `RECEIPT`, `ADJUSTMENT_INCREASE`, `ADJUSTMENT_DECREASE`, `RESERVATION`, `RESERVATION_CONSUME`, `RESERVATION_RELEASE`), positive `quantity`, `previousBalance`/`newBalance` (physical), `previousReserved`/`newReserved`, optional `reason/reference`, `createdAt`.

Initialize inventory (once per product, 201):

```bash
curl -X POST http://localhost:8080/api/v1/inventory/products/{productId}/initialize \
  -H "Content-Type: application/json" \
  -d '{"initialQuantity":100,"reason":"Initial warehouse inventory"}'
```

Receive stock (201):

```bash
curl -X POST http://localhost:8080/api/v1/inventory/products/{productId}/receipts \
  -H "Content-Type: application/json" \
  -d '{"quantity":50,"reference":"PURCHASE-2026-001","reason":"Supplier delivery"}'
```

Adjust stock (201, `type`: `INCREASE` or `DECREASE`, reason mandatory):

```bash
curl -X POST http://localhost:8080/api/v1/inventory/products/{productId}/adjustments \
  -H "Content-Type: application/json" \
  -d '{"type":"DECREASE","quantity":5,"reason":"Damaged products discovered during stock count"}'
```

Get balance / movement history (paged, newest first by default):

```bash
curl http://localhost:8080/api/v1/inventory/products/{productId}
curl "http://localhost:8080/api/v1/inventory/products/{productId}/movements?page=0&size=20&sort=createdAt,desc"
```

Business rules: product must exist; inventory initialized once; quantities > 0; manual decrease cannot consume reserved stock; movements are append-only (no update/delete) and written in the same transaction as the balance change. Concurrent updates (including order reservations) are serialized with `SELECT ... FOR UPDATE` on the balance row, with DB unique/check constraints (`reserved_quantity <= quantity`) as final authority. Errors use the existing contract (`PRODUCT_NOT_FOUND`, `INVENTORY_NOT_INITIALIZED`, `INVENTORY_ALREADY_INITIALIZED`, `INSUFFICIENT_STOCK`, `INVALID_RESERVATION_STATE`, `VALIDATION_ERROR`).

Legacy compatibility endpoints remain available and delegate to the same balance/movement service: `POST /api/v1/inventory/stocks`, `GET /api/v1/inventory/stocks/{productId}`, `POST /api/v1/inventory/stocks/{productId}/adjustments`. They keep their original error codes (`INVENTORY_STOCK_NOT_FOUND`, `INVENTORY_STOCK_ALREADY_EXISTS`).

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

An order starts as `CREATED` and **reserves** (`RESERVATION` movement) the requested stock atomically at creation: physical `quantity` stays the same while `reservedQuantity` increases and `availableQuantity` decreases. Confirming it converts the hold into a physical deduction (`RESERVATION_CONSUME`). Cancelling a `CREATED` order releases the hold (`RESERVATION_RELEASE`); cancelling a `CONFIRMED` order does not restore stock (returns/restock are a separate flow). Product price, SKU and name are snapshotted on the order items.

```bash
curl -X POST http://localhost:8080/api/v1/orders \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-2026-0001" \
  -d '{"customerId":"<customer-uuid>","items":[{"productId":"<product-uuid>","quantity":3}]}'

curl http://localhost:8080/api/v1/orders/{id}
curl "http://localhost:8080/api/v1/orders?page=0&size=20"

curl -X POST http://localhost:8080/api/v1/orders/{id}/confirm
curl -X POST http://localhost:8080/api/v1/orders/{id}/cancel
```

Order business rules: only active customers and active products can be used, duplicate products in one order are rejected, insufficient available stock returns `INSUFFICIENT_STOCK` (no reservation is made), and invalid state transitions return `INVALID_ORDER_STATE`. The optional `Idempotency-Key` header (max 100 chars) makes retries of order creation return the original order without double-reserving; a simultaneous race on the same key returns `IDEMPOTENCY_KEY_CONFLICT` and can be retried.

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
- [x] Stock movement history / audit trail
- [x] Stock reservations (holds) and order creation idempotency
- [x] OpenAPI refinements and explicit API contracts
- [x] CI pipeline (GitHub Actions)
- [x] Observability (metrics, structured logging, request correlation)
- [ ] Security (Spring Security, JWT) -> later stage
- [ ] Messaging / caching / distributed concerns -> later stage

## License

This project is a portfolio/demonstration project. No license granted for production use.
