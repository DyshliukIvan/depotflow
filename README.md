# DepotFlow

**Warehouse inventory and order fulfillment, from receipt to shipment.**

DepotFlow gives warehouse teams a shared view of physical stock, reservations, and available quantities. Receive goods, reserve them for an order, then pick and ship the order or cancel it to release the stock. The movement history records how each stock position changed.

**[Quick start](#quick-start)** · **[API examples](docs/api.md)** · **[Android client](android/README.md)** · **[Deployment](docs/deployment.md)**

## What DepotFlow does

| Area | Capabilities |
| --- | --- |
| Inventory | Create products and warehouses, track a product's stock separately in each warehouse, and receive new quantities. |
| Orders | Reserve a quantity from one stock position, mark the order as picked, then ship or cancel it. |
| History | View receipts, reservations, releases, and shipments with quantities and timestamps. Filter and page through the movement history and order list. |
| Access | Give administrators, managers, and warehouse workers different permissions. |
| Interfaces | Use the React dashboard for inventory and orders, the Kotlin Android app for stock lookup and receiving, or the REST API for integrations. |
| Reporting | Optionally build a summary of movement quantities in the background using Kafka and Redis. |

## An order from receipt to shipment

Suppose a shipment of five keyboards arrives at a warehouse. A customer then orders two. The stock position changes like this:

| Step | On hand | Reserved | Available | Movement recorded |
| --- | ---: | ---: | ---: | --- |
| Receive 5 | 5 | 0 | 5 | `RECEIVE 5` |
| Reserve 2 | 5 | 2 | 3 | `RESERVE 2` |
| Pick the order | 5 | 2 | 3 | — |
| Ship the order | 3 | 0 | 3 | `SHIP 2` |

Picking changes the order status, not the quantity. Cancelling before shipment instead releases the reserve and leaves all five keyboards on hand.

## Architecture

```mermaid
flowchart LR
    Web["React dashboard"] --> API["Spring Boot REST API"]
    Mobile["Kotlin Android app"] --> API
    API --> DB[("PostgreSQL: stock, orders, movements")]
    DB --> Outbox["Transactional outbox"]
    Outbox --> Kafka["Kafka"]
    Kafka --> Report["Movement totals consumer"]
    Report --> DB
    API -. "Optional report cache" .-> Redis[("Redis")]
```

The core application runs with **Java 21, Spring Boot, and PostgreSQL**. Flyway manages schema changes; the dashboard is built into the application image. Kafka and Redis are optional: the warehouse can receive, reserve, and ship stock without them.

- **No overselling:** a transaction locks the stock row before checking availability and updating the reserve. Two simultaneous orders cannot both claim the same final unit.
- **Safe retries:** repeating a receipt with the same `Idempotency-Key` or an order with the same reference and payload does not change stock twice. Repeating shipment does not deduct stock again.
- **Consistent history:** a stock change and its movement commit together. When reporting is enabled, events are published from the outbox and the consumer deduplicates repeated deliveries. The report can lag; live stock balances are read from PostgreSQL.
- **Role-based access:** the API uses short-lived JWT access tokens and rotating refresh tokens. Passwords are hashed with BCrypt.

## Quick start

With Docker running and PowerShell 7 available, clone the repository and run:

```powershell
git clone https://github.com/DyshliukIvan/depotflow.git
cd depotflow
./scripts/start-local.ps1
```

1. Choose an administrator password on the first run (at least 12 characters and at most 72 UTF-8 bytes). Later launches do not reset it.
2. Open the [local dashboard](http://127.0.0.1:18080/dashboard/) and sign in as `admin`.
3. Create a product and warehouse, then create a stock position using their IDs. Use the position ID to receive stock and place an order.

Start with `./scripts/start-local.ps1 -Reporting` to enable movement totals. Stop the stack with `docker compose stop` to keep its database volume. When using the reporting stack, include both Compose files: `docker compose -f compose.yaml -f compose.reporting.yaml stop`.

## REST API

The API accepts JSON and uses bearer tokens on protected routes. For example, to record receipt of five units for stock position 1:

```http
POST /api/stock-items/1/receive
Authorization: Bearer <access-token>
Content-Type: application/json
Idempotency-Key: receipt-001

{"quantity":5}
```

Use the actual position ID returned by the API. See the [API reference](docs/api.md) for authentication, order operations, status codes, and Postman examples.

## Tests and operations

- **Java tests:** `./gradlew test` (Windows: `.\gradlew.bat test`). The PostgreSQL integration test uses Testcontainers and needs Docker.
- **End-to-end verification:** `./scripts/verify-compose.ps1 -Reporting` checks authentication, role permissions, stock history, retries, order transitions, and concurrent reservations in an isolated Docker stack.
- **Operations:** Docker Compose provides a local stack. The [Kubernetes manifests and deployment notes](docs/deployment.md) cover the application service, configuration, health probes, and Prometheus metrics.
