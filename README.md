# Grand Azure

A hotel management system for the people who run the hotel: reservations, arrivals and departures, guests, rooms, housekeeping, repairs, billing, invoices and reports. Staff can use it in a browser or in a Java desktop app. Both work on the same server and the same PostgreSQL database, so a change made in one shows in the other.

Anyone can open a hotel of their own by creating an administrator account. Each hotel's records are kept apart from every other hotel's. Only an administrator can add staff.

It is for hotel staff only. Guests cannot sign in or book online, and payments are recorded, not processed.

![Today's operations, administrator view](docs/images/admin-today.webp)

## What it does

| Area | Features |
|---|---|
| Front desk | Bookings, walk-ins, two-week calendar, check-in (also after the booked day), check-out (also before it), date changes, cancellations |
| Guests | Guest registry, contact details, stay history |
| Rooms | Room map by floor, cleaning tasks, guest requests, repairs, supplies and stock history |
| Billing | Charges, part payments, discounts and refunds (administrators), fixed invoices, A4 PDF to download or print |
| Administration | Money reports with CSV export, daily closing, price suggestions and season rules, hotel details, staff accounts, activity log |

### Rules worth knowing

- **Leaving early.** The booked dates are kept and the real departure is recorded. The bill keeps the full booked price: there is no automatic refund, fee or reduction. An administrator can give a discount before the invoice is issued.
- **Arriving late.** A guest can be checked in on any day before the booked departure date. The dates and price stay the same and the real arrival time is recorded.
- **Closed days.** After a day is closed, nothing can be added to it. A payment taken later belongs to the next open day.
- **Invoices never change** once issued, and sending the same payment twice records it once.

## Ways to sign in

| | Where | Who it is for |
|---|---|---|
| Create admin account | `/signup`, or the Administrator side of the desktop app | A new hotel. It starts empty and gets its own hotel ID |
| Administrator sign in | `/admin/login` | Email and password. Administrators of the first hotel can also use their username |
| Staff sign in | `/staff/login` | Hotel ID, staff ID and password, all given by the hotel's administrator |
| Demo as admin | Both sign-in pages | A sample hotel with every administrator page. No account needed |
| Demo as staff | Both sign-in pages | The same sample hotel with staff permissions |

Staff cannot register themselves. An administrator creates the account and passes on a temporary password, which is shown once. The person must choose their own password at the first sign-in. Switching an account off or resetting its password signs that person out everywhere.

The first hotel, the one that existed before others could register, has the hotel ID `GRANDAZURE`. Its staff can also leave the hotel ID empty.

## Screenshots

All pictures show the running app with made-up guests.

### Public pages

| | |
|---|---|
| ![Home page](docs/images/landing.webp) Home | ![Home page, dark](docs/images/landing-dark.webp) Home, dark |
| ![Create admin account](docs/images/sign-up.webp) Create admin account | ![Administrator sign-in](docs/images/admin-sign-in.webp) Administrator sign-in, with both demos |
| ![Staff sign-in](docs/images/staff-sign-in.webp) Staff sign-in, with both demos | |

### Demo hotel

| | |
|---|---|
| ![Demo as admin](docs/images/demo-admin.webp) Demo as admin | ![Demo as staff](docs/images/demo-staff.webp) Demo as staff |

### Staff workspace

| | |
|---|---|
| ![Today](docs/images/staff-today.webp) Today | ![Today, dark](docs/images/staff-today-dark.webp) Today, dark |
| ![Front desk](docs/images/front-desk.webp) Front desk | ![Calendar](docs/images/reservation-calendar.webp) Reservation calendar |
| ![Guest registry](docs/images/guest-registry.webp) Guest registry | ![Guest profile](docs/images/guest-profile.webp) Guest profile |
| ![Rooms](docs/images/rooms.webp) Rooms | ![Housekeeping](docs/images/housekeeping.webp) Housekeeping |
| ![Repairs and supplies](docs/images/repairs-and-supplies.webp) Repairs and supplies | ![Settling a bill](docs/images/billing-settlement.webp) Settling a bill |
| ![Invoice](docs/images/invoice.webp) Invoice | |

### Administration

| | |
|---|---|
| ![Reports](docs/images/admin-reports.webp) Reports | ![Reports, dark](docs/images/admin-reports-dark.webp) Reports, dark |
| ![Daily closing](docs/images/admin-daily-closing.webp) Daily closing | ![Room prices](docs/images/admin-room-prices.webp) Room prices |
| ![Staff accounts](docs/images/admin-staff-accounts.webp) Staff accounts | ![Adding staff](docs/images/admin-create-staff.webp) Adding staff |
| ![A new hotel](docs/images/hotel-setup.webp) A new hotel, ready to set up | ![Hotel details](docs/images/admin-hotel-details.webp) Hotel details |

### Desktop app

| | |
|---|---|
| ![Desktop sign-in](docs/images/desktop-sign-in.webp) Sign-in | ![Desktop dashboard](docs/images/desktop-dashboard.webp) Dashboard |
| ![Desktop registration](docs/images/desktop-create-admin.webp) Create admin account | ![Desktop staff accounts](docs/images/desktop-staff-accounts.webp) Staff accounts |
| ![Desktop front desk](docs/images/desktop-front-desk.webp) Front desk | ![Desktop billing](docs/images/desktop-billing.webp) Billing |

---

## Architecture & Stack

```text
React Frontend (Vercel / Vite)  ──HTTPS + CORS──┐
                                                ├──▶ Spring Boot API (Render) ──TLS (verify-full)──▶ Neon PostgreSQL
Java Swing Desktop ───────────────HTTPS only────┘
```

| Module | Stack | Purpose |
|---|---|---|
| `backend/` | Java 17+, Spring Boot `4.1.3`, Embedded Tomcat `11.0.30`, Spring Security (HS256 JWT), Spring JDBC, Flyway `12.4.0`, PostgreSQL `42.7.14` | Authoritative REST API (`/api/v1`), one PostgreSQL schema per hotel, staff RBAC (`ADMIN`, `STAFF`), exclusion-constrained reservations, transactional billing & `V7` payment `request_id` idempotency, PDF invoice generation, reporting, and optional isolated 2-hour demo workspaces (`/api/v1/demo`) |
| `desktop/` | Java 17+, Swing, FlatLaf `3.6.2`, Gson `2.13.2` | Staff and administrator desktop app (same REST API and data as the web app; loopback HTTP for development, HTTPS required for remote servers) with optional one-click Demo Admin/Staff mode. It keeps no records of its own |
| `web/` | React 19, Vite 7, React Router 7, Motion, Lucide Icons, Modular CSS | Public home page (`/`), sign-in (`/staff/login`, `/admin/login`), administrator registration (`/signup`) and the staff and administrator workspace (`/staff/*`) |

---

## Repository Structure

```text
GrandAzure-Hybrid/
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/grandazure/backend/
│       │   ├── config/                # Guarded HikariCP & Neon/local DataSource config
│       │   ├── controller/            # Auth, PlatformStatus, Staff, Reservation, Operations controllers
│       │   ├── dto/                   # Platform & reservation DTOs
│       │   ├── security/              # Strict CORS, stateless JWT RBAC, admin bootstrap
│       │   └── service/               # AuthService, HotelRegistration, HotelWorkspaces + operations/* + reservation/*
│       ├── main/resources/
│       │   ├── application.properties # Native .env import, graceful shutdown, proxy settings
│       │   ├── application-postgres.properties
│       │   └── db/migration/          # Flyway V1–V13 PostgreSQL migrations
│   ├── train.sh                       # Prepares the fast-start archive while the image is built
│   └── src/test/                      # Tests against a throwaway PostgreSQL container
├── desktop/
│   ├── pom.xml
│   └── src/
├── web/
│   ├── .env.example                   # Optional VITE_API_BASE_URL for production builds
│   ├── vercel.json                    # Vercel SPA rewrite & security headers
│   ├── package.json
│   ├── vite.config.js
│   └── src/
├── docs/images/                       # Screenshots used in this file
├── .dockerignore
├── .env.example                       # Root backend .env template (safe placeholders only)
├── .gitignore
├── Dockerfile                         # Render multi-stage production container (non-root JRE 21)
├── pom.xml
└── README.md
```

---

## Prerequisites

- **JDK 17+** (verified with JDK 23 compilation targeting release `17`) and **Apache Maven**
- **Node.js 20.19+ / 22+** and **npm**
- **PostgreSQL 16** (local Docker container for development/testing, or **Neon PostgreSQL** for production)

---

## Local Setup & Startup

### 1. Configure Root `.env`

Create or edit `.env` in the repository root from `.env.example`:

- Write `KEY=value` without surrounding quotes (Spring Boot parses `.env` using `.properties` syntax).
- Avoid literal backslashes `\` inside values (mid-value characters such as `=`, `+`, `/`, `?`, `&`, `#`, `!`, `$` work verbatim).
- OS environment variables (such as Render settings) automatically override `.env`.
- Never commit `.env` or share private database credentials or JWT secrets.
- A server that starts with a `.env` pointing at the live database works on live data and applies any missing migrations to it. For trying things out, use a local database.

Required backend variables:

| Variable | Description |
|---|---|
| `SPRING_PROFILES_ACTIVE` | Set to `postgres` to enable database + staff auth API |
| `SERVER_ADDRESS` | `127.0.0.1` locally; `0.0.0.0` on Render |
| `SERVER_PORT` | `8080` locally (Render supplies `PORT` automatically) |
| `SERVER_FORWARD_HEADERS_STRATEGY` | `none` locally; `native` behind Render's TLS reverse proxy |
| `SERVER_TOMCAT_REMOTEIP_REMOTE_IP_HEADER` | Leave out locally; `CF-Connecting-IP` on Render |
| `GRANDAZURE_DB_URL` | `jdbc:postgresql://127.0.0.1:<port>/<db>?sslmode=disable` (local) or `?sslmode=verify-full` (Neon) |
| `GRANDAZURE_DB_USER` | PostgreSQL role name |
| `GRANDAZURE_DB_PASSWORD` | PostgreSQL password |
| `GRANDAZURE_DB_MIGRATE` | Must be `true` to permit Flyway startup migrations |
| `GRANDAZURE_JWT_SECRET` | Base64-encoded 32–64 random bytes (HS256 signing key) |
| `GRANDAZURE_ALLOWED_ORIGINS` | Comma-separated exact frontend origins (e.g. `http://127.0.0.1:5173,http://localhost:5173`) |

Optional variables:

| Variable | Description |
|---|---|
| `GRANDAZURE_DB_MAX_POOL_SIZE` | HikariCP max pool size (`1`–`20`, default `5`) |
| `GRANDAZURE_DEMO_ENABLED` | Disabled (`false`) by default; set `true` only to expose temporary 2-hour isolated Demo Workspaces |
| `GRANDAZURE_REGISTRATION_ENABLED` | `true` by default. Set `false` to stop new hotels from registering; existing ones keep working |
| `GRANDAZURE_MAX_HOTELS` | Most hotels that may register (default `200`; an empty hotel takes about 0.5 MB) |
| `GRANDAZURE_BOOTSTRAP_ADMIN` | Set `true` only once on an empty database, then revert to `false` |
| `GRANDAZURE_ADMIN_USERNAME` | Initial administrator username when bootstrapping |
| `GRANDAZURE_ADMIN_NAME` | Initial administrator full name when bootstrapping |
| `GRANDAZURE_ADMIN_PASSWORD` | Initial administrator password (12–72 characters) when bootstrapping |

### 2. Start Backend (Auto-Loads Root `.env`)

Using Maven directly from the repository root:

```bash
mvn -pl backend spring-boot:run
```

Or using the packaged executable JAR (`mvn -B -ntp -pl desktop,backend -am package`):

```bash
java -jar backend/target/grand-azure-backend.jar
```

### 3. Start Frontend

```bash
cd web
npm ci
npm run dev
```

Vite runs at `http://127.0.0.1:5173` and proxies `/api/v1` requests to `http://127.0.0.1:8080`.

### 4. Start Java Swing Desktop Client

Local development backend (`http://127.0.0.1:8080/api/v1/`):

```bash
java -Dgrandazure.api.url=http://127.0.0.1:8080/api/v1/ -jar desktop/target/grand-azure-desktop.jar
```

Without a setting the desktop connects to the deployed production API (`HotelApi.PRODUCTION_API_URL`). Another server can be chosen with `-Dgrandazure.api.url=...` or the `GRANDAZURE_API_URL` environment variable; `https://` is required for every non-loopback host:

```bash
java -jar desktop/target/grand-azure-desktop.jar
```

The desktop app always works on the shared server and stores nothing on the computer. When the server cannot be reached it says so and reconnects by itself.

---

## Tests

```bash
mvn -pl backend,desktop test     # server and desktop
cd web && npm test               # web
```

The server tests start their own PostgreSQL 16 container, so Docker must be running. Without Docker they are skipped, not passed. They never read the root `.env` or touch your own database. They cover registration, keeping hotels apart, staff accounts, sign-in and roles, demo isolation, early and late stays, payments, refunds, closed days, invoices, repeated and simultaneous requests, a lost database connection, and upgrading an existing database.

To build everything:

```bash
mvn -pl backend,desktop -am clean package
cd web && npm ci && npm run build
```

## Docker

The image holds only the server. It runs as a normal user and contains no `.env` file or passwords. Settings are passed when it starts:

```bash
docker build -t grand-azure .
docker run --rm -p 8080:8080 --env-file server.env grand-azure
```

`server.env` holds the variables listed above; keep it out of Git. The database must use `sslmode=verify-full`, unless the server reaches it on its own `127.0.0.1`.

While the image is built, the server is started once against a throwaway database inside the build, and what Java learns about its classes is saved in the image. That makes later starts several times faster. Nothing from that database is kept.

| Address | Meaning |
|---|---|
| `/actuator/health/liveness` | The server is running. Does not touch the database |
| `/actuator/health/readiness` | The server is running and can reach the database. The web and desktop apps wait for this one |

## Demo hotels

With `GRANDAZURE_DEMO_ENABLED=true`, the sign-in pages offer a demo as staff or administrator. Each demo is a separate hotel with a few sample records. It is deleted after two hours, cannot see real records, and its administrator can add staff accounts inside the demo only. One visitor can have two demos open at a time.

---

## Production Deployment Architecture

### Neon PostgreSQL (`grand-azure` · `neondb` · `production` · AWS Singapore)

- **TLS & Hostname Verification:** `DatabaseConfiguration` requires `?sslmode=verify-full` (optionally `&channelBinding=require`) and uses `org.postgresql.ssl.DefaultJavaSSLFactory` against the JVM trust store.
- **Direct vs Pooled Connection:**
  - Use Neon's **direct** endpoint for initial Flyway migrations (`V1`–`V13`) if advisory locking requires session-level connections.
  - Use Neon's **pooler** endpoint (`-pooler...aws.neon.tech`) for runtime traffic with `GRANDAZURE_DB_MAX_POOL_SIZE=5` and `minimumIdle=0`.
- **JDBC URL Format:**
  `jdbc:postgresql://<neon-host>:5432/neondb?sslmode=verify-full`

### Render Backend (`Dockerfile`)

- **Runtime:** Docker (uses root [Dockerfile](Dockerfile) + [.dockerignore](.dockerignore); excludes `.env`, `.git`, `web/`, and local databases).
- **Port & Address:** Set `SERVER_ADDRESS=0.0.0.0` (Render injects `PORT` dynamically, bound via `${PORT:${SERVER_PORT:8080}}`).
- **Health Check Path:** `/actuator/health/liveness`. It does not use the database, so Neon can still go to sleep when nobody is working.
- **Two settings give each visitor their own limits:** `SERVER_FORWARD_HEADERS_STRATEGY=native` and `SERVER_TOMCAT_REMOTEIP_REMOTE_IP_HEADER=CF-Connecting-IP`. Render's traffic comes through Cloudflare, whose own address is the last one in `X-Forwarded-For`. Without both settings, visitors share the limits on sign-in, registration and demos.
- **Order of a release:** server first, then the web app and the desktop JAR. The new web and desktop apps need addresses that an older server does not have.
- **Free plan:** Render puts a free service to sleep after 15 quiet minutes, and the next visitor has to wait for it to start. The apps say so and continue by themselves. Only a paid plan keeps it awake.
- **Required Render Environment Variables:**
  - `SPRING_PROFILES_ACTIVE=postgres`
  - `SERVER_ADDRESS=0.0.0.0`
  - `SERVER_FORWARD_HEADERS_STRATEGY=native`
  - `SERVER_TOMCAT_REMOTEIP_REMOTE_IP_HEADER=CF-Connecting-IP`
  - `GRANDAZURE_DB_URL`, `GRANDAZURE_DB_USER`, `GRANDAZURE_DB_PASSWORD`, `GRANDAZURE_DB_MIGRATE=true`, `GRANDAZURE_DB_MAX_POOL_SIZE=5`
  - `GRANDAZURE_JWT_SECRET` (48 random bytes Base64)
  - `GRANDAZURE_ALLOWED_ORIGINS=https://<your-vercel-domain>.vercel.app`
  - First run only (if `staff_accounts` is empty): `GRANDAZURE_BOOTSTRAP_ADMIN=true` + admin bootstrap credentials, then immediately set `GRANDAZURE_BOOTSTRAP_ADMIN=false` and clear bootstrap credentials after first admin login.

### Moving an existing database to `V13`

1. Back the database up with `pg_dump` over Neon's direct endpoint.
2. Restore the backup into a throwaway local PostgreSQL of the same version, start the new server on it and sign in with an existing account.
3. Deploy the server with `GRANDAZURE_DB_MIGRATE=true` and Neon's direct endpoint. Flyway applies the missing migrations. `V13` only adds to the database: existing records stay in `public` and existing passwords keep working.
4. Check `/actuator/health/readiness`, then sign in as an existing administrator. If a migration fails, the new server does not start and Render keeps the old one running. Pick a quiet time: while both run, the old one may refuse a few requests.

**Going back:** redeploy the previous server version and leave the database as it is. The first hotel keeps working. Hotels registered since then cannot sign in until the new version is back, but their records stay. Restore the Neon backup only if the data itself is wrong, because that loses everything entered since.

### Vercel Frontend (`web/`)

- **Root Directory:** `web`
- **Framework Preset:** `Vite`
- **Build Command:** `npm run build`
- **Output Directory:** `dist`
- **SPA Routing & Headers:** Configured via `web/vercel.json`.
- **Public Environment Variable:** Set `VITE_API_BASE_URL=https://<your-render-service>.onrender.com` (never place database URLs, passwords, or JWT secrets in `VITE_*` variables).

- **Desktop JAR Distribution:** Build the single-file desktop client with `mvn -B -ntp -pl desktop -am package` to generate `desktop/target/grand-azure-desktop.jar` (target Java 17+, always connected to the shared API).

---

## Security Highlights

- **Hotels kept apart (`V13`):** Every registered hotel has its own PostgreSQL schema (`ga_h_<uuid>`). The signed token names the hotel, and the server sets the schema for each transaction from that, never from anything the browser sends. A record number from another hotel is simply not found.
- **Registration limits:** 3 new hotels an hour from one address and 30 an hour in all. Email addresses are unique but are not verified, because no mail service is connected.
- **Staff-Only Authentication & RBAC:** Guests and staff cannot register themselves; every API request validates active `ADMIN`/`STAFF` account state, `session_version`, and password-change compliance in PostgreSQL. Private JWTs are stored strictly in React memory (`web/`) or JVM memory (`HotelApi`).
- **Interactive Demo Mode Isolation (`V8`–`V11`):** Disabled by default (`GRANDAZURE_DEMO_ENABLED=false`). When enabled, one-click `Demo as admin` / `Demo as staff` sessions provision isolated PostgreSQL schemas (`ga_dw_<uuid>`) with minimal tagged starter records (`grandazure_demo.sample_records`), transaction-local `search_path` scoping, server-enforced 2-hour expiration (`clock_timestamp()` + automatic scheduled cleanup), disjoint `grand-azure-demo` JWT audience (denied on private APIs), and global (`20`) / per-client (`2` active, `3/min`) capacity limits.
- **Database Integrity (`V1`–`V13`):** PostgreSQL `btree_gist` exclusion constraints prevent overlapping reservations; `payments.request_id` (`V7`) and advisory locks prevent duplicate/conflicting payment retries; finalized `ga_invoices` snapshots remain immutable even if guest, room, service, or tax records are updated later.
- **Reverse-Proxy Safe Rate Limiting:** Login attempts throttle by `(remoteIp)` and `(remoteIp, username)`. Forwarded addresses are ignored unless `SERVER_FORWARD_HEADERS_STRATEGY=native` is set and the request comes from a private proxy address. On Render the address is read from `CF-Connecting-IP`, so an `X-Forwarded-For` that a visitor makes up has no effect.
