# Restaurant Management System

Restaurant ordering, kitchen preparation, cashier payment, printed receipts, menu management, and order administration in a shared application. The stack is Spring Boot 3 / Java 17, React/Vite, and MySQL. Staff sign-in is available at `/staff/login`; public customers do not see staff navigation.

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

The assistant tries Gemini first when `GEMINI_API_KEY` is set (or `GOOGLE_API_KEY` as an alias), then Anthropic when `ANTHROPIC_API_KEY` is set, and finally uses the local conversational fallback. Gemini defaults to `gemini-2.5-flash`; override it with `GEMINI_MODEL`. To start the backend with Gemini enabled and the default local MySQL connection:

```sh
cd backend
GEMINI_API_KEY="your-gemini-api-key" mvn spring-boot:run
```

For a MySQL account other than the local default, provide the usual `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, and `DB_PASSWORD` variables on that command as well. Docker deployments can set `GEMINI_API_KEY` or `GOOGLE_API_KEY` in `.env`.

## Menu images and backfill

The startup backfill adds categories, descriptions, and branded placeholder assets for the ten original seeded dishes. It only sets an item image when `imageUrl` is empty, so a later manager upload is preserved. Real `.jpg`, `.png`, or `.webp` replacements can be placed in `backend/src/main/resources/static/seed-images/` using the exact item slugs listed in `IMAGE_CREDITS.md` if that file is present. The current SVG files are neutral placeholders, not claimed photographs.

Manager image uploads are sent as `multipart/form-data` to `POST /api/menu/upload-image` with a `file` field. The backend validates JPEG, PNG, GIF, and BMP files (up to 10 MB and 12 megapixels), stores them in `UPLOAD_DIR` (default `./uploads`), and returns a public `/uploads/...` URL. The directory is exposed through Spring MVC and should be backed up; Docker Compose persists it in the `uploads_data` volume. Public `/seed-images/**` and `/uploads/**` requests are explicitly permitted by Spring Security before protected route matchers.

### Frontend

In another terminal:

```sh
cd frontend
cp .env.example .env
npm install
npm run dev
```

Open `http://localhost:5173` for the customer site. Staff sign-in is at `/staff/login`; customer navigation does not expose staff pages. Set `VITE_API_URL` in `frontend/.env` to the backend API base URL (default in the example: `http://localhost:8080/api`). CORS allows loopback and private-LAN HTTP origins for local development; set `FRONTEND_ORIGIN` to the explicit frontend origin for a public deployment or direct cross-origin API calls.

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

Visit `/staff/login` to sign in. Initial staff accounts are `admin`, `manager`, `chef`, and `cashier`. Set `ADMIN_PASSWORD`, `MANAGER_PASSWORD`, `CHEF_PASSWORD`, and `CASHIER_PASSWORD` before startup for production. If a password is omitted, the backend generates a strong one once and prints it in the startup log. Use `JWT_SECRET` in every deployment. The JWT is returned by `POST /api/auth/login` and should be sent as `Authorization: Bearer <token>`.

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

The menu service maintains a `HashMap<Long, MenuItem>` keyed by item ID for fast order-item lookup and refreshes it from the JPA repository when the menu is displayed or changed. Orders hold line items in a Java `List`; each persisted `OrderItem` records quantity, item-name snapshot, and unit-price snapshot. Kitchen tickets use an in-memory FIFO `Queue<Long>` rebuilt from persisted NEW/PREPARING orders in creation order at startup; the database remains the source of truth. Menu and order listings use sorting for stable display.

## API

All routes are relative to `/api`.

| Method | Path | Purpose |
|---|---|---|
| GET | `/menu` | Display menu items |
| GET | `/customers` | List seeded customers for order selection |
| POST | `/orders` | Place DINE_IN (`tableNumber`) or TAKEAWAY (`pickupAt`) order with item quantities |
| GET | `/orders` | List orders, newest first |
| GET | `/orders/{id}` | View an order/status |
| POST | `/orders/{id}/items` | Add/increase an item quantity while status is NEW |
| POST | `/orders/{id}/cancel` | Customer cancels their own NEW, unpaid order |
| PUT | `/orders/{id}/status` | Admin may cancel a NEW order; other transitions use chef/payment workflows |
| DELETE | `/orders/{id}` | Archive as CANCELLED only when NEW and unpaid; retains order history |
| GET | `/chef/orders` | View FIFO kitchen queue |
| GET | `/chefs` | List available chef identities for the demo workspace |
| PUT | `/chef/orders/{id}/prepare` | NEW → PREPARING with `{ "chefId": 1 }` |
| PUT | `/chef/orders/{id}/ready` | PREPARING → READY |
| GET | `/managers`, `/menus` | List manager/menu records |
| GET | `/menu/items` | List active and inactive items for managers |
| POST | `/menu/items` | Create an item with manager/menu ownership, description, and optional `imageUrl` |
| PUT | `/menu/items/{id}` | Update an item name, required description, price, availability, and optional `imageUrl` |
| POST | `/menu/upload-image` | Upload a validated image with multipart field `file`; returns `{ "url": "/uploads/..." }` |
| PATCH | `/menu/items/{id}/availability` | Change customer availability |
| DELETE | `/menu/items/{id}?managerId=1` | Logically deactivate an item; does not delete history |
| DELETE | `/menu/{id}?managerId=1` | Delete if never ordered; otherwise archive and return the reason |
| POST | `/ai/chat` | Bilingual assistant with up to 8 history turns and current menu/cart/order context; tries Gemini, then Anthropic, then the context-driven local fallback |
| GET | `/payments/pending` | List READY orders awaiting payment |
| POST | `/payments/request` | Customer requests payment for a READY order |
| POST | `/payments` | Pay by CASH or CARD; recalculates snapshot total and marks order PAID |
| GET | `/payments/{orderId}/receipt` | Retrieve the receipt |

Example order:

```json
{
  "customerId": 1,
  "orderType": "DINE_IN",
  "items": [{ "itemId": 1, "quantity": 2 }, { "itemId": 2, "quantity": 1 }],
  "tableNumber": 8
}
```

Takeaway orders use an ISO local date-time `pickupAt`, for example `2026-03-19T18:30:00`. Cash payment body: `{"orderId":1,"method":"CASH","cashReceived":30.00}`. Card payment body: `{"orderId":1,"method":"CARD","cardLast4":"1234"}`. The API never accepts or stores a full card number, CVV, PIN, or raw token. The dev/demo gateway returns a demonstration approval reference and does not charge a real card; the prod profile rejects card payments until a real gateway adapter is configured. Gateway void/reconciliation safeguards prevent receipts from being returned for failed local commits.

## Diagram-to-implementation map

| Diagram element / flow | Backend mapping | Frontend mapping |
|---|---|---|
| Customer, view menu / menu request-list | `Customer`, `Menu`, `MenuItem`, `GET /menu` | Public menu and guest checkout |
| Select items, calculate total, place DineInOrder / TakeawayOrder | `Order`, `DineInOrder`, `TakeawayOrder`, `POST /orders`; total is computed from persisted menu prices | Menu cart, order type, table number / pickup time, confirmation |
| Customer order ownership; chef's orders | `Customer.orders`, `Order.chef`, FIFO `KitchenQueueService`; `GET /orders`, `GET /orders/{id}`, `GET /chef/orders` | Customer confirmation polling; chef queue |
| Prepare order and mark ready | `OrderStatus`, `PUT /chef/orders/{id}/prepare`, `PUT /chef/orders/{id}/ready` | Chef actions “Prepare order” and “Mark as ready” |
| Cashier processes cash/card, payment and receipt | `Cashier`, `Payment`, `CashPayment`, `CardPayment`; transactionally recalculated totals and unique order payment; payment/receipt endpoints | Ready-order lookup, cash/card form, receipt only after commit |
| Manager maintains menu | `Manager`, `MenuItem`, manager/menu CRUD and availability endpoints; logical deactivation preserves referenced rows | Manager workspace at `/workspace/manager` |
| Admin searches, inspects, cancels and archives orders | Order list/status/archive endpoints; DELETE archives NEW/unpaid orders only | Admin dashboard at `/admin`, with navigation back to staff/customer workspaces |
| DFD process 1.0: Display Menu; D1 Menu & Items | Menu service/repositories and `GET /menu` | Customer menu |
| DFD process 2.0: Place Order & Calculate Total; D2 Orders | Order service/repository and `POST/GET /orders` | Customer ordering and confirmation |
| DFD process 3.0: Manage Kitchen Preparation; kitchen ticket/order-ready status | Persisted order statuses and startup-rebuilt kitchen queue; chef endpoints | Auto-refreshing chef queue |
| DFD process 4.0: Process Payment & Print Receipt; D3 Payments | Payment service/repository and payment/receipt endpoints | Cashier desk and receipt print view |

## Persistence and tests

JPA inheritance uses `SINGLE_TABLE` for both order types and both payment types. Hibernate `update` is configured for default, `dev`, and `prod` profiles; no schema mode drops data. The startup seeder independently checks repository counts before adding the menu, ten menu items, chef, cashier, manager, and two customers, backfills legacy item owners, enforces `created_by_manager_id NOT NULL`, and relaxes a legacy `chef_id NOT NULL` constraint so new orders can be created before a chef is assigned. If the legacy `order_menu_items` table exists, startup migrates its rows to snapshot-based `order_items` records without deleting the old data; repeated starts are idempotent. Connection acquisition retries up to five times and logs the attempted host, port, and username.

Run backend tests with `cd backend && mvn test`; run a production frontend build with `cd frontend && npm run build`. Tests use H2 only in test scope; application runtime uses MySQL only.
