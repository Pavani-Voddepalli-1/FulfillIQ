# FulfillIQ

**Multi-Warehouse Order Fulfilment and Inventory Optimization System**

FulfillIQ is a deployment-ready Java 21 / Spring Boot REST backend that solves a real-world e-commerce problem: given customer orders and stock spread across multiple warehouses, which warehouse should fulfil each order to balance **delivery distance** and **fulfilment cost** — without overselling stock under concurrent traffic?

---

## Problem Statement

When a business operates multiple warehouses, fulfilling every order from a fixed location leads to:

- Unnecessary shipping distance and slower deliveries.
- Higher handling/fulfilment costs when a cheaper warehouse also has stock.
- **Overselling** when two customers order the last unit at the exact same moment.
- **Duplicate stock restoration** if a cancellation request is accidentally sent twice.
- Opaque "black-box" routing where operators cannot tell why a warehouse was selected.

## Solution & Architecture

FulfillIQ is built as a clean **modular monolith** — a single deployable Spring Boot application organized into well-separated layers:

```text
com.fulfilliq
├── config/       # Allocation weights configuration & sample data seeder
├── controller/   # REST API endpoints & validation entry points
├── dto/          # Immutable Java record request/response contracts
├── entity/       # JPA database entities & enums
├── exception/    # Custom domain exceptions & global error handler
├── repository/   # Spring Data JPA repositories & row-locking queries
└── service/      # Business logic, allocation scoring & transactions
```

### Order Allocation Flow

```mermaid
flowchart TD
    A["POST /api/orders"] --> B["Consolidate items & sort by productId"]
    B --> C["Filter active warehouses with full stock"]
    C -->|"None eligible"| D["Return 409 Conflict with shortage breakdown"]
    C -->|"1+ eligible"| E["Normalize distance & fulfilment cost (0.0 to 1.0)"]
    E --> F["Weighted score = w_d * normDist + w_c * normCost"]
    F --> G["Pick lowest score (with deterministic tie-breakers)"]
    G --> H["Lock inventory rows (PESSIMISTIC_WRITE)"]
    H -->|"Stock taken concurrently"| C
    H -->|"Stock confirmed"| I["Reserve stock, save order & return reasoning"]
```

### Explainable Warehouse Selection Algorithm

1. **Eligibility Check:** Only active warehouses with sufficient `quantityAvailable` for **every** item in the order are eligible. Ineligible warehouses are recorded with exact shortages.
2. **Min-Max Normalization:** Across eligible warehouses, both `distanceKm` and `fulfilmentCost` are scaled to `0.0` (best/lowest) through `1.0` (worst/highest). If all eligible warehouses share the same value, it normalizes to `0.0`.
3. **Weighted Score (lower wins):**
   ```text
   score = (distanceWeight * normalizedDistance + costWeight * normalizedCost)
           / (distanceWeight + costWeight)
   ```
   Default weights: `distanceWeight = 0.40`, `costWeight = 0.60` (configurable via environment variables).
4. **Deterministic Tie-Breakers:** Lower fulfilment cost → shorter distance → warehouse code.
5. **Reasoning Output:** Every allocation returns the selected warehouse, score, full candidate comparison, and a plain-English explanation.

### Example with Seeded Sample Warehouses

| Warehouse | City | Distance (km) | Fulfilment Cost | Norm. Distance | Norm. Cost | Score (0.40 / 0.60) |
|---|---|---:|---:|---:|---:|---:|
| `WH-MUM` | Mumbai | 18.50 | 65.00 | 0.0000 | 1.0000 | 0.6000 |
| **`WH-PNQ`** | **Pune** | **145.00** | **40.00** | **0.1316** | **0.3243** | **0.2472 (Winner)** |
| `WH-BLR` | Bengaluru | 980.00 | 28.00 | 1.0000 | 0.0000 | 0.4000 |

When `WH-PNQ` does not have enough stock (for example, ordering 5 monitors where `WH-PNQ` only has 2), FulfillIQ automatically excludes `WH-PNQ`, selects `WH-BLR`, and explains why in `allocationReasoning`.

---

## Technology Stack

- **Language:** Java 21
- **Framework:** Spring Boot 3.4.5 (Spring Web, Spring Data JPA, Bean Validation, Actuator)
- **Database:** PostgreSQL (Neon compatible) in production; PostgreSQL-mode H2 for zero-setup local dev & tests
- **Build Tool:** Maven
- **Testing:** JUnit 5, Mockito, Spring MockMvc, multithreaded concurrency tests
- **Deployment:** Multi-stage Docker image (Render compatible)

---

## Database Design

```mermaid
erDiagram
    WAREHOUSES ||--o{ INVENTORY : stocks
    PRODUCTS ||--o{ INVENTORY : stocked_as
    WAREHOUSES ||--o{ CUSTOMER_ORDERS : fulfils
    CUSTOMER_ORDERS ||--|{ ORDER_ITEMS : contains
    PRODUCTS ||--o{ ORDER_ITEMS : referenced_by

    WAREHOUSES {
        bigint id PK
        varchar code UK
        varchar name
        varchar city
        varchar state
        varchar country
        decimal distance_km
        decimal fulfilment_cost
        boolean active
        timestamp created_at
        timestamp updated_at
    }

    PRODUCTS {
        bigint id PK
        varchar sku UK
        varchar name
        varchar description
        decimal unit_price
        boolean active
        timestamp created_at
        timestamp updated_at
    }

    INVENTORY {
        bigint id PK
        bigint warehouse_id FK
        bigint product_id FK
        int quantity_available
        int quantity_reserved
        bigint version
        timestamp updated_at
    }

    CUSTOMER_ORDERS {
        bigint id PK
        varchar order_number UK
        varchar customer_name
        varchar customer_email
        varchar shipping_address
        bigint warehouse_id FK
        varchar status
        decimal items_total
        decimal fulfilment_cost
        decimal total_amount
        decimal allocation_score
        text allocation_reasoning
        varchar cancellation_reason
        timestamp created_at
        timestamp updated_at
        timestamp cancelled_at
    }

    ORDER_ITEMS {
        bigint id PK
        bigint order_id FK
        bigint product_id FK
        varchar sku
        varchar product_name
        int quantity
        decimal unit_price
        decimal line_total
    }
```

**Why `customer_orders`?** `order` is a reserved keyword in SQL/PostgreSQL, so naming the table `customer_orders` avoids quoting issues.

**Unique Constraints & Locking:**
- `inventory` enforces `UNIQUE (warehouse_id, product_id)` and uses a `@Version` optimistic lock column alongside `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) during reservations and cancellations.
- `order_items` snapshots `sku`, `product_name`, and `unit_price` at purchase time so later catalog edits never rewrite historical orders.

---

## Key Implementation Decisions (Beginner-Friendly)

1. **Database Transactions (`@Transactional`):** Placing an order does multiple writes (lock stock, decrement stock, save order, save order items). Wrapping them in one transaction guarantees *all-or-nothing* behavior — if anything fails, nothing is partially updated.
2. **Preventing Overselling (`PESSIMISTIC_WRITE`):** When two requests try to buy the last unit simultaneously, PostgreSQL's row lock forces the second request to wait until the first finishes. The second request then re-checks the real stock count and either falls back to another warehouse or fails cleanly with `409 Conflict`.
3. **Preventing Deadlocks:** Multi-item orders always sort product IDs in ascending order before locking inventory rows. Because every transaction locks rows in the exact same order, circular waits cannot happen.
4. **Avoiding Stale Cache Reads:** During warehouse scoring, FulfillIQ queries a lightweight stock projection instead of loading full `Inventory` entities. When it later acquires a row lock, Hibernate fetches the latest committed row straight from the database.
5. **Preventing Duplicate Cancellation:** `cancelOrder` locks the order row first (`findByIdForUpdate`). If two cancel calls arrive simultaneously, only the first sees status `ALLOCATED` and restores inventory; the second sees `CANCELLED` and receives `409 Conflict`.
6. **No Hardcoded Secrets:** All production database credentials come from environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`). `.env` is ignored by Git.

---

## API Documentation

### Health
| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/health` | Application & database health check (`200 UP` / `503 DOWN`) |
| `GET` | `/actuator/health` | Spring Boot Actuator health endpoint |

### Warehouses
| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/warehouses` | Add a new warehouse |
| `GET` | `/api/warehouses` | List all warehouses |
| `GET` | `/api/warehouses/{id}` | Retrieve a warehouse by ID |
| `PUT` | `/api/warehouses/{id}` | Update warehouse details, distance, cost, or status |

### Products
| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/products` | Create a product |
| `GET` | `/api/products` | List all products |
| `GET` | `/api/products/{id}` | Retrieve a product by ID |
| `PUT` | `/api/products/{id}` | Update product details |

### Inventory
| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/inventory` | Set available stock for a warehouse + product pair |
| `PUT` | `/api/inventory` | Update available stock for a warehouse + product pair |
| `GET` | `/api/inventory` | List inventory (optional `?warehouseId=...&productId=...`) |
| `GET` | `/api/inventory/warehouse/{warehouseId}` | List all stock in a warehouse |
| `GET` | `/api/inventory/product/{productId}` | List stock for a product across all warehouses |

### Allocation Preview
| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/allocation/preview` | Dry-run allocation to inspect scoring & reasoning without reserving stock |

### Orders
| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/orders` | Place order, auto-allocate warehouse & reserve inventory |
| `GET` | `/api/orders` | Order history (optional `?customerEmail=...&status=ALLOCATED`) |
| `GET` | `/api/orders/{id}` | Retrieve order details by ID |
| `GET` | `/api/orders/number/{orderNumber}` | Retrieve order details by order number |
| `POST` | `/api/orders/{id}/cancel` | Cancel an eligible (`ALLOCATED`) order and restore stock |

### Example Request: Place Order

```bash
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerName": "Priya Nair",
    "customerEmail": "priya@example.com",
    "shippingAddress": "44 Bandra West, Mumbai",
    "items": [
      { "productId": 1, "quantity": 2 }
    ]
  }'
```

### Example Request: Cancel Order

```bash
curl -X POST http://localhost:8080/api/orders/1/cancel \
  -H "Content-Type: application/json" \
  -d '{
    "reason": "Customer requested cancellation"
  }'
```

---

## Local Setup

### Prerequisites
- Java 21+
- Maven 3.9+ (or use Docker)

### Run Locally (In-Memory H2 — zero DB setup)

```bash
mvn spring-boot:run
```

The API starts at `http://localhost:8080` with 3 sample warehouses (`WH-MUM`, `WH-PNQ`, `WH-BLR`), 5 products, and 15 inventory records pre-seeded.

- Health check: `http://localhost:8080/api/health`
- H2 console (dev only): `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:fulfilliq`, user: `sa`, blank password)

### Run Against PostgreSQL (or Neon)

Set environment variables (see `.env.example`):

```bash
export SPRING_PROFILES_ACTIVE=prod
export DB_URL="jdbc:postgresql://<your-neon-host>/<dbname>?sslmode=require"
export DB_USERNAME="<your-username>"
export DB_PASSWORD="<your-password>"
mvn spring-boot:run
```

### Run Automated Tests

```bash
mvn test
```

### Verification Status
- **Automated Test Suite (18 tests):** Verified via `mvn clean package` — 0 failures, 0 errors, covering allocation scoring & fallback, order placement, order cancellation, duplicate cancellation prevention, insufficient stock handling, request validation, and multithreaded concurrency tests (8 concurrent orders competing for 3 units; 4 concurrent cancellations of the same order).
- **Live HTTP Smoke Test:** Verified against the packaged JAR (`target/fulfilliq-1.0.0.jar`) using the `dev` H2 profile (sample data seeding, `/api/health`, `/api/allocation/preview`, `/api/orders` fallback to `WH-BLR`, and `/api/orders/{id}/cancel`).
- **Not verified in local dev environment:** Docker image build (`docker` CLI not installed on the build machine) and live Neon PostgreSQL / Render deployment.

---

## Deployment (Neon PostgreSQL + Render)

### 1. Create a Neon PostgreSQL Database
1. Sign in to [Neon](https://neon.tech) and create a new project/database.
2. Copy the JDBC connection details and construct:
   ```text
   jdbc:postgresql://<your-neon-host>/<your-db-name>?sslmode=require
   ```

### 2. Deploy to Render using Docker
1. Push this repository to GitHub (confirm `.env` is not committed).
2. In [Render](https://render.com), click **New + → Web Service** and connect your GitHub repository.
3. Choose **Docker** as the Runtime (Render automatically detects the root `Dockerfile`).
4. Set the **Health Check Path** to `/api/health`.
5. Add these **Environment Variables**:
   - `SPRING_PROFILES_ACTIVE` = `prod`
   - `DB_URL` = `jdbc:postgresql://<your-neon-host>/<your-db-name>?sslmode=require`
   - `DB_USERNAME` = `<your-neon-username>`
   - `DB_PASSWORD` = `<your-neon-password>`
   - `DDL_AUTO` = `update`
   - `SEED_DATA_ENABLED` = `true` (seeds sample warehouses once on an empty DB)
   - `ALLOCATION_DISTANCE_WEIGHT` = `0.40`
   - `ALLOCATION_COST_WEIGHT` = `0.60`
6. Click **Create Web Service**. Once live, verify `https://<your-service>.onrender.com/api/health`.

### Build & Run Docker Locally

```bash
docker build -t fulfilliq:latest .
docker run -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e DB_URL="jdbc:postgresql://..." \
  -e DB_USERNAME="..." \
  -e DB_PASSWORD="..." \
  fulfilliq:latest
```
