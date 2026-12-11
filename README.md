# Wiremit Transfers

First version of Wiremit's transfers service: customers send USD to their saved recipients.
Spring Boot 3 (Java 17) API + PostgreSQL 16 + a plain HTML/JavaScript web page, all started with one
Docker Compose command and tested in GitHub Actions.

## Where I focused and why

I focused mostly on **DevOps (Docker + CI)**, with solid backend validation and tests to back it up.

My API first worked only in IntelliJ on my laptop: it needed my Postgres, my setup and my env vars. Anyone else
trying to run it would probably hit problems. So I spent most of my time making it easy and reliable for anyone to run:

- `docker compose up --build` starts Postgres and the API together, and loads the schema and sample data automatically.
  The API waits until Postgres is actually healthy (`pg_isready` healthcheck) before starting.
- All database settings come from environment variables (`.env`, which is git-ignored). `.env.example` shows what's needed.
  Compose refuses to start if no password is set, instead of silently using a default.
- The Docker image is a multi-stage build (Maven build stage → small JRE runtime), caches dependencies, and runs as a non-root user.
- CI runs on every push with two jobs:
  1. **Tests**: all unit and API tests (`./mvnw verify`).
  2. **Smoke test**: builds and starts the real stack with Docker Compose, calls every endpoint
     (`scripts/smoke-test.sh`), and runs `queries.sql` against the seeded Postgres. This proves the thing we ship
     actually starts and works, not just that the tests pass. It also checks that the web page and its `/api` proxy work.

I made the backend reliable first, because a nice UI doesn't help if the service won't start. Once that was solid I
added a simple web page (plain HTML + JavaScript, no framework or build step) to create, view and cancel transfers.

## How to start the service

Requires Docker (with Compose v2).

```bash
cp .env.example .env          # then change POSTGRES_PASSWORD
docker compose up --build
```

- **Web page: http://localhost:3000** (create, look up, list, filter and cancel transfers)
- API: http://localhost:8080 (check http://localhost:8080/health → `{"status":"ok"}`)
- **Swagger UI: http://localhost:8080/swagger-ui.html** (try every endpoint from the browser).
  OpenAPI JSON: http://localhost:8080/v3/api-docs
- Stop: `Ctrl + C`, then `docker compose down`
- Reset the database to the sample data: `docker compose down -v && docker compose up --build`
  (the schema and seed files only run when the database volume is empty)
- If port 5432, 8080 or 3000 is already in use on your machine, change `DB_PORT` / `API_PORT` / `WEB_PORT` in `.env`.

### Try it

```bash
# Create a transfer (201)
curl -i -X POST localhost:8080/transfers -H 'Content-Type: application/json' \
  -d '{"customerId":1,"recipientId":1,"amount":100}'

# Invalid amount (400 with a clear message)
curl -i -X POST localhost:8080/transfers -H 'Content-Type: application/json' \
  -d '{"customerId":1,"recipientId":1,"amount":5}'

# Recipient that belongs to another customer (400)
curl -i -X POST localhost:8080/transfers -H 'Content-Type: application/json' \
  -d '{"customerId":1,"recipientId":3,"amount":50}'

curl -i localhost:8080/transfers/1                       # get one (404 if missing)
curl -i -X PATCH localhost:8080/transfers/2/cancel       # cancel a PENDING transfer (200)
curl -i -X PATCH localhost:8080/transfers/2/cancel       # again → 409
curl -i 'localhost:8080/customers/1/transfers?status=PENDING'
```

Or run every check in one go against the running stack: `./scripts/smoke-test.sh`

### Run the SQL queries

```bash
docker compose exec db psql -U postgres -d transfers -f /db/queries.sql
```

## How to run the tests

Requires JDK 17+ (no database or Docker needed: tests use an in-memory H2 database in PostgreSQL mode).

```bash
cd backend
./mvnw test
```

52 tests:
- `FeeCalculatorTest`: the five cases from the brief, plus rounding, minimum-fee and invalid-input cases.
- `TransferControllerTest`: every endpoint over HTTP (MockMvc → service → JPA → DB): valid create, boundary amounts,
  out-of-range / too many decimals / missing fields / bad JSON, unknown customer or recipient, someone else's recipient,
  404s, cancel → 200 then 409, 409 for PAID/FAILED/CANCELLED, list newest-first, status filter, invalid status,
  and that the OpenAPI docs list every endpoint.

## API

Interactive docs: **Swagger UI** at `/swagger-ui.html` (generated with springdoc-openapi).

| Endpoint | Success | Errors |
|---|---|---|
| `GET /health` | 200 `{"status":"ok"}` | 503 if the database can't be reached |
| `POST /transfers` body `{customerId, recipientId, amount}` | 201 + transfer + `Location` header | 400 invalid input / unknown customer or recipient / recipient not the customer's |
| `GET /transfers/{id}` | 200 | 404 |
| `PATCH /transfers/{id}/cancel` | 200 (status `CANCELLED`) | 404, 409 if not PENDING |
| `GET /customers/{id}/transfers[?status=]` | 200, newest first | 404 unknown customer, 400 invalid status |
| `GET /customers` *(extra, for the web page)* | 200 | |
| `GET /customers/{id}/recipients` *(extra, for the web page)* | 200 | 404 unknown customer |

Every error has the same JSON shape:

```json
{"status":400,"error":"Bad Request","message":"Invalid transfer request",
 "details":["amount must be at least USD 10.00"],"path":"/transfers","timestamp":"..."}
```

## Project structure

```
backend/            Spring Boot API (Maven, Dockerfile)
  src/main/java/com/wiremit/transfers/
    config/         Swagger / OpenAPI setup
    controller/     HTTP endpoints
    service/        business rules (TransferService, FeeCalculator)
    repositories/   Spring Data JPA
    dto/            request/response/error shapes
    exception/      ApiException + GlobalExceptionHandler
db/
  schema.sql        tables, keys, constraints, indexes   (Task 1)
  data.sql          sample data                          (Task 1)
  queries.sql       the three queries                    (Task 1)
scripts/smoke-test.sh   end-to-end check against a running stack
.github/workflows/ci.yml
docker-compose.yml, .env.example
frontend/           web page: index.html, app.js, styles.css, served by nginx (Dockerfile, nginx.conf)
```

## Web page (frontend/)

Plain HTML, CSS and JavaScript (no framework, no build step), served by nginx at http://localhost:3000.
Three tabs, one view at a time (the URL hash picks the view, so links like `#find/12` work):

- **Send** (`#send`): pick the customer and one of their saved recipients, type an amount or tap a quick amount.
  The amount, fee and total are previewed as you type; the server still calculates the real fee. Invalid amounts
  are sent to the API on purpose, so you see the API's own 400 message. On success a receipt is shown.
- **Transfers** (`#transfers`): the customer's transfers, newest first, with summary tiles (count, amount sent,
  fees, pending), a status filter and a **Cancel** button on PENDING transfers.
- **Find** (`#find`, `#find/{id}`): look up any transfer by ID and cancel it if it's still PENDING;
  unknown IDs show the API's 404 message.
- The top bar shows whether the API is online (polls `GET /health`) and links to Swagger UI.

nginx forwards `/api/*` to the API container, so the page and API share one origin and the browser needs no CORS.
If you serve `frontend/` some other way (e.g. VS Code Live Server), set `window.API_BASE = 'http://localhost:8080'`
in `frontend/config.js`; the API allows `localhost` origins via CORS.

To fill its dropdowns the page uses two small read-only endpoints I added: `GET /customers` and
`GET /customers/{id}/recipients`.

All API data is written into the page with `textContent` (only fixed icon SVGs use `innerHTML`), so a name like
`<script>` can't run as code.

## Design decisions

- **Money is `BigDecimal` / `NUMERIC(12,2)`**, never `double`. Floating point can't represent cents exactly.
- **Fee bug fixes (Task 2).** The original `calculate_fee` had five problems: the rate was `0.3` (30%) not `0.03`;
  `fee == 2` compares instead of assigning, so the minimum never applied; `round(fee)` rounds to whole dollars
  instead of cents; it used floats; and it didn't validate input. The fix: `max(round_half_up(amount × 0.03, 2), 2.00)`.
- **The database enforces the rules too**, not just the API: amount `BETWEEN 10 AND 1000`, `fee >= 2`,
  `total = amount + fee`, status `IN (...)`, and a composite foreign key `(recipient_id, customer_id) → recipients(id, customer_id)`
  so a transfer can never point at another customer's recipient, even if someone writes SQL by hand.
- **Transfers are never cascade-deleted.** Deleting a customer who has transfers is blocked: financial records must stay.
- **Cancel is race-safe.** It's a single `UPDATE ... SET status='CANCELLED' WHERE id=? AND status='PENDING'`.
  If two cancel requests arrive at once, only one updates the row; the other gets 409.
- **The API returns DTOs, not JPA entities**, so the JSON shape is stable and customer details aren't leaked by accident.
- **Hibernate doesn't touch the schema** (`ddl-auto=none`): `db/schema.sql` is the single source of truth.
- **Timestamps are `TIMESTAMPTZ`** (stored in UTC), so "older than 1 hour" and "this month" are correct whatever the server's time zone is.
- **Sample data dates are relative to `NOW()`**, so all three queries return meaningful rows whenever the database is created.

## Assumptions

- All amounts are in USD, so there is no currency column (the response includes `"currency":"USD"` for clarity).
- The amount range 10–1,000 is inclusive, and amounts can have at most 2 decimal places (`10.005` is rejected, not rounded).
- Fees round half-up to the cent (e.g. 85.50 × 3% = 2.565 → 2.57).
- An unknown customer or recipient in the `POST /transfers` body is invalid input → **400** (not 404), as the brief groups it with validation.
  An unknown customer in the URL (`/customers/{id}/transfers`) → **404**.
- `?status=` is case-insensitive; an unknown status value → 400.
- Query (b) counts transfers of every status in the current calendar month (UTC). Excluding FAILED/CANCELLED would be a one-line `WHERE` change.
- No authentication: out of scope for this first version.

## What I'd do next

- Authentication, so a customer can only see and create their own transfers.
- An `Idempotency-Key` header on `POST /transfers`, so a retried request can't create a duplicate payment.
- Schema migrations with Flyway instead of init scripts, and run the integration tests against real Postgres (Testcontainers).
- Pagination on `GET /customers/{id}/transfers`.
- Structured logging and metrics (Spring Boot Actuator).
