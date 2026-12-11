# E-Commerce Order Processing with Microservices

An online store's order backend, split into independent **Spring Boot microservices** that find each other through
**Eureka**, sit behind an **API Gateway**, call each other with **OpenFeign** and communicate asynchronously through **Kafka**.

Large e-commerce platforms run hundreds of services. This project keeps the idea small enough to read in an afternoon,
and focuses on the problems that only appear once a system is split up: finding services, keeping data consistent
without one shared transaction, staying up when a dependency is down, and never overselling stock.

## Architecture

```mermaid
flowchart LR
    Client -->|HTTP :8080| GW[API Gateway]
    GW --> P[product-service :8081]
    GW --> I[inventory-service :8082]
    GW --> O[order-service :8083]
    GW --> N[notification-service :8084]
    O -->|Feign: get price| P
    O -->|Feign: reserve / release stock| I
    O -->|order-events| K[(Kafka)]
    K --> N
    GW -.register / discover.-> E[Eureka :8761]
    P -.-> E
    I -.-> E
    O -.-> E
    N -.-> E
```

| Service | Port | Responsibility |
|---|---|---|
| `discovery-server` | 8761 | Eureka registry: services register by name |
| `api-gateway` | 8080 | Single entry point; routes `/api/**`; adds a correlation id and logs every request |
| `product-service` | 8081 | Product catalogue (SKU, name, price) |
| `inventory-service` | 8082 | Stock levels; atomic reserve and release |
| `order-service` | 8083 | Places and cancels orders; coordinates the others; publishes events |
| `notification-service` | 8084 | Consumes order events from Kafka and notifies the customer |

Each service has **its own database** (in-memory H2), as microservices should: no service reads another's tables.

## How placing an order works

1. The client sends `POST /api/orders` with a list of SKUs and quantities to the gateway.
2. For each item, `order-service` asks `product-service` for the current price (Feign), then asks `inventory-service` to reserve the stock.
3. If an item is unknown or out of stock, the stock already reserved for earlier items is **released** (a compensating action, as in the Saga pattern) and the order is saved as `REJECTED`.
4. Otherwise the order is saved as `CONFIRMED` with the prices at order time.
5. **After the database commit**, an event goes to the Kafka topic `order-events`.
6. `notification-service` consumes it and notifies the customer. If it is down, the event waits in Kafka and orders keep working.

## Concepts demonstrated

| Concept | Where to look |
|---|---|
| Service discovery with Eureka | `discovery-server`, `eureka.client` in each `application.yml` |
| API Gateway routing with load-balanced `lb://` URIs | `api-gateway/src/main/resources/application.yml` |
| Gateway global filter: correlation id plus request logging (reactive) | `api-gateway/.../RequestLoggingFilter.java` |
| Declarative REST clients with OpenFeign | `order-service/.../client/` |
| **Distributed consistency without a shared transaction**: compensating actions (Saga idea) | `OrderService.placeOrder`, `releaseAll` |
| Keeping remote calls out of database transactions (`TransactionTemplate`) | `OrderService.saveAndPublish` |
| **Event publishing only after commit** (`@TransactionalEventListener(AFTER_COMMIT)`) | `order-service/.../event/OrderEventPublisher.java` |
| Asynchronous messaging with Kafka (producer, consumer, JSON, message keys) | `OrderEventPublisher`, `notification-service/.../OrderEventListener.java` |
| Handling bad messages (`ErrorHandlingDeserializer`) | `notification-service` `application.yml` |
| **Preventing overselling** with an atomic conditional `UPDATE` | `inventory-service/.../StockRepository.java` |
| Thread-safe in-memory store | `NotificationStore` (`ConcurrentLinkedDeque`, `AtomicLong`) |
| Graceful failure: 503 when a dependency is down | `OrderService` (`FeignException` handling) |
| Database per service | separate H2 database in each service |
| Multi-module Maven build, Docker multi-stage build, Docker Compose | `pom.xml`, `Dockerfile`, `docker-compose.yml` |
| Tests: MockMvc, mocked Feign clients, **embedded Kafka**, a **50-thread concurrency test** | `*/src/test` |

## Tech stack

Java 17 · Spring Boot 3.3 · Spring Cloud 2023 (Gateway, Netflix Eureka, OpenFeign) · Spring Kafka · Spring Data JPA · H2 · Maven (multi-module) · Docker · JUnit 5 · Mockito · Embedded Kafka · Awaitility

## Run it

### Option 1: everything in Docker

```bash
docker compose up --build
```

Wait until all services show up on the Eureka dashboard at http://localhost:8761, then use the gateway on http://localhost:8080.

### Option 2: from your IDE or terminal

```bash
docker compose up -d kafka        # only Kafka in Docker
mvn -q install -DskipTests        # build all modules once
```

Then start each service in its own terminal, discovery server first:

```bash
mvn -pl discovery-server spring-boot:run
mvn -pl product-service spring-boot:run
mvn -pl inventory-service spring-boot:run
mvn -pl order-service spring-boot:run
mvn -pl notification-service spring-boot:run
mvn -pl api-gateway spring-boot:run
```

## Try it

```bash
# Catalogue and stock
curl localhost:8080/api/products
curl localhost:8080/api/inventory

# Place an order (MOUSE-001 has only 3 in stock)
curl -X POST localhost:8080/api/orders -H "Content-Type: application/json" -d '{
  "customerEmail": "ravi@example.com",
  "items": [ { "sku": "LAPTOP-001", "quantity": 1 }, { "sku": "BOOK-001", "quantity": 2 } ]
}'

# This one is rejected: not enough mice. The laptop reserved first is released again.
curl -X POST localhost:8080/api/orders -H "Content-Type: application/json" -d '{
  "customerEmail": "ravi@example.com",
  "items": [ { "sku": "LAPTOP-001", "quantity": 1 }, { "sku": "MOUSE-001", "quantity": 5 } ]
}'

# Cancel an order (stock goes back)
curl -X POST localhost:8080/api/orders/1/cancel

# Notifications delivered through Kafka
curl "localhost:8080/api/notifications?email=ravi@example.com"
```

## Tests

```bash
mvn test
```

| Module | Test | What it checks |
|---|---|---|
| inventory-service | `ConcurrentReservationTest` | 50 threads buy from 20 units at once: exactly 20 succeed, stock ends at 0, never negative |
| inventory-service | `InventoryApiTest` | reserve, release, 409 when short, 404 for unknown SKU, 400 for bad input |
| order-service | `OrderApiTest` | confirmed order (total, reservations, Kafka event), compensation when the 2nd item is short, unknown product, 503 when inventory is down, cancel and double cancel, validation |
| notification-service | `OrderEventListenerTest` | real embedded Kafka: event becomes a notification; a malformed message is skipped and the listener keeps working |
| product-service | `ProductControllerTest` | catalogue, lookup, 404, create, duplicate SKU, validation |
| api-gateway | `ApiGatewayApplicationTest` | all four routes exist and are load-balanced |
| discovery-server | `DiscoveryServerApplicationTest` | registry starts and serves its API |

GitHub Actions runs the whole build and all tests on every push (`.github/workflows/ci.yml`).

## What a production version would add

Kept out on purpose to stay focused: an outbox table for guaranteed event delivery, retries and circuit breakers
(Resilience4j), authentication at the gateway, a real database per service, centralised config and distributed tracing.
