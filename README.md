# Restaurant Management System

Restaurant ordering, kitchen preparation, cashier payment, and printed-receipt flows from the supplied UML/use-case, sequence, activity, and DFD diagrams. The application uses Spring Boot 3 / Java 17, React/Vite, and MySQL. There is no authentication or external card processor; the role switcher is navigation only and card details are masked before storage.

## Run locally

### Backend

Requirements: Java 17+, Maven, and a running MySQL server. The application creates the configured database with MySQL Connector/J's `createDatabaseIfNotExist=true`, creates/updates tables using Hibernate, and seeds initial records on the first run. The configured MySQL account must have permission to create the database and tables.

```sh
cd backend
DB_HOST=localhost DB_PORT=3306 DB_NAME=restaurant_db \
DB_USER=restaurant DB_PASSWORD=your-local-password \
mvn spring-boot:run
```

Default profile is suitable for local MySQL. Activate `dev` to enable SQL logging:

```sh
SPRING_PROFILES_ACTIVE=dev DB_USER=restaurant DB_PASSWORD=your-local-password mvn spring-boot:run
```

The database URL, port, user, and password are configured by `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, and `DB_PASSWORD`. The checked-in defaults use local host/root with an empty password for a typical developer MySQL install; no real credentials are included. Set a user/password with database-creation permissions before running against a secured MySQL server.

### Frontend

In another terminal:

```sh
cd frontend
cp .env.example .env
npm install
npm run dev
```

Open `http://localhost:5173`. Set `VITE_API_URL` in `frontend/.env` to the backend API base URL (default in the example: `http://localhost:8080/api`). The server-side Spring CORS origin defaults to `http://localhost:5173`, configurable as `FRONTEND_ORIGIN`.

## Docker deployment

Docker and Docker Compose are required. The database, backend, and frontend run as three services; MySQL storage persists in the named `mysql_data` volume.

```sh
cp .env.example .env
# Set DB_PASSWORD and MYSQL_ROOT_PASSWORD to strong, different values.
docker compose up -d --build
docker compose ps
docker compose logs -f backend
```

Open `http://localhost` (or the configured `FRONTEND_PORT`). The frontend nginx container serves the Vite build and proxies `/api/` to the backend. Compose waits for the MySQL health check before starting the backend. The backend uses the `prod` profile (`ddl-auto=update`; SQL logging off). For manual, non-Docker artifacts, use `cd backend && mvn package` and `cd frontend && npm install && npm run build`.

The application opens on the Admin sign-in screen. When `/api/auth/login` is not implemented, use the demo-only credentials `admin` / `admin1234`; the session is kept in `sessionStorage` and cleared on logout. The demo sign-in is only a frontend convenience, not API authorization. The current backend order endpoints do not enforce authentication, so do not expose them publicly until real backend authentication and authorization have been configured.

For a public domain, point DNS to the server and configure the host reverse proxy/TLS to forward requests to the frontend's HTTP port. Preserve `/api/` when proxying so nginx can route API calls to the backend. `VITE_API_URL=/api` is a same-origin URL and is the recommended deployment setting. Set `FRONTEND_ORIGIN` to the public frontend origin if a separate origin calls the backend directly.

Back up the named MySQL volume regularly. A straightforward logical backup is:

```sh
docker compose exec -T mysql sh -c 'exec mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' > restaurant-backup.sql
```

Restore into a running database with:

```sh
docker compose exec -T mysql sh -c 'exec mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < restaurant-backup.sql
```

## Data structures

The menu service maintains a `HashMap<Long, MenuItem>` keyed by item ID for fast order-item lookup and refreshes it from the JPA repository when the menu is displayed or the cache is stale. Each order holds its selected menu items in a Java `List` (the persisted relationship is an order/menu-item join table). Kitchen tickets use an in-memory FIFO `Queue<Long>`; it is rebuilt from persisted NEW/PREPARING orders ordered by creation time on startup, and new tickets append to the tail. The database remains the source of truth. Menu display sorts names, and restaurant order listings sort by creation time.

## API

All routes are relative to `/api`.

| Method | Path | Purpose |
|---|---|---|
| GET | `/menu` | Display menu items |
| GET | `/customers` | List seeded customers for order selection |
| POST | `/orders` | Place DINE_IN (`tableNumber`) or TAKEAWAY (`pickupTime`) order |
| GET | `/orders` | List orders, newest first |
| GET | `/orders/{id}` | View an order/status |
| PUT | `/orders/{id}/status` | Admin status update (`NEW`, `PREPARING`, `READY`, `CANCELLED`; payment alone sets `PAID`) |
| DELETE | `/orders/{id}` | Delete an order and its payment record |
| GET | `/chef/orders` | View FIFO kitchen queue |
| PUT | `/chef/orders/{id}/prepare` | NEW → PREPARING |
| PUT | `/chef/orders/{id}/ready` | PREPARING → READY |
| GET | `/payments/pending` | List READY orders awaiting payment |
| POST | `/payments/request` | Customer requests payment for a READY order |
| POST | `/payments` | Pay by CASH or CARD; marks order PAID |
| GET | `/payments/{orderId}/receipt` | Retrieve the receipt |
| POST | `/auth/login` | Optional admin login endpoint; expected request `{ "username": "...", "password": "..." }` |

Example order:

```json
{
  "customerId": 1,
  "orderType": "DINE_IN",
  "items": [1, 2],
  "tableNumber": 8
}
```

Cash payment body: `{"orderId":1,"method":"CASH","cashReceived":30.00}`. Card payment body: `{"orderId":1,"method":"CARD","cardNumber":"4111111111111111"}`. A card number is validated and persisted only as a masked value with its last four digits. Payment is a demonstration workflow and does not authorize or charge a real card.

## Diagram-to-implementation map

| Diagram element / flow | Backend mapping | Frontend mapping |
|---|---|---|
| Customer, view menu / menu request-list | `Customer`, `Menu`, `MenuItem`, `GET /menu`, `GET /customers` | Customer page menu and customer selector |
| Select items, calculate total, place DineInOrder / TakeawayOrder | `Order`, `DineInOrder`, `TakeawayOrder`, `POST /orders`; total is computed from persisted menu prices | Menu cart, order type, table number / pickup time, confirmation |
| Customer order ownership; chef's orders | `Customer.orders`, `Order.chef`, FIFO `KitchenQueueService`; `GET /orders`, `GET /orders/{id}`, `GET /chef/orders` | Customer confirmation polling; chef queue |
| Prepare order and mark ready | `OrderStatus`, `PUT /chef/orders/{id}/prepare`, `PUT /chef/orders/{id}/ready` | Chef actions “Prepare order” and “Mark as ready” |
| Cashier processes cash/card, payment and receipt | `Cashier`, `Payment`, `CashPayment`, `CardPayment`; `GET /payments/pending`, `POST /payments/request`, `POST /payments`, `GET /payments/{orderId}/receipt` | Cashier payment form and printable receipt |
| DFD process 1.0: Display Menu; D1 Menu & Items | Menu service/repositories and `GET /menu` | Customer menu |
| DFD process 2.0: Place Order & Calculate Total; D2 Orders | Order service/repository and `POST/GET /orders` | Customer ordering and confirmation |
| DFD process 3.0: Manage Kitchen Preparation; kitchen ticket/order-ready status | Persisted order statuses and startup-rebuilt kitchen queue; chef endpoints | Auto-refreshing chef queue |
| DFD process 4.0: Process Payment & Print Receipt; D3 Payments | Payment service/repository and payment/receipt endpoints | Cashier desk and receipt print view |

## Persistence and tests

JPA inheritance uses `SINGLE_TABLE` for both order types and both payment types. Hibernate `update` is configured for default, `dev`, and `prod` profiles; no schema mode drops data. The startup seeder independently checks repository counts before adding the menu, ten menu items, chef, cashier, and two customers. Connection acquisition retries up to five times and logs the attempted host, port, and username.

Run backend tests with `cd backend && mvn test`; run a production frontend build with `cd frontend && npm run build`. Tests use H2 only in test scope; application runtime uses MySQL only.
