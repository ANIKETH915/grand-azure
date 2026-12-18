# Grand Azure — Hybrid Hotel Property Management System (PMS)

Grand Azure is an internal **Hybrid Hotel Property Management System** for authorized hotel administrators and employees. Public pages provide system information and staff access only; guest records, room inventory, reservations, check-in/checkout, folio billing, payments, refunds, immutable invoices, smart pricing and allocation, housekeeping/maintenance tasks, analytics, daily closing, and audit logging belong exclusively to authenticated `ADMIN` and `STAFF` accounts.

---

## Architecture & Stack

```text
React Frontend (Vercel / Vite)  ──HTTPS + CORS──┐
                                                ├──▶ Spring Boot API (Render) ──TLS (verify-full)──▶ Neon PostgreSQL
Java Swing Desktop (--connected) ─HTTPS only────┘
```

| Module | Stack | Purpose |
|---|---|---|
| `backend/` | Java 17+, Spring Boot `4.1.3`, Embedded Tomcat `11.0.30`, Spring Security (HS256 JWT), Spring JDBC, Flyway `12.4.0`, PostgreSQL `42.7.14` | Authoritative REST API (`/api/v1`), staff RBAC (`ADMIN`, `STAFF`), exclusion-constrained reservations, transactional billing & `V7` payment `request_id` idempotency, PDF invoice generation, reporting, and optional isolated 2-hour demo workspaces (`/api/v1/demo`) |
| `desktop/` | Java 17+, Swing, FlatLaf `3.6.2`, Gson `2.13.2`, SQLite JDBC `3.42.0.0` | Connected staff desktop (`--connected`, loopback HTTP dev or mandatory remote HTTPS) with optional one-click Demo Admin/Staff mode, plus preserved local standalone SQLite mode (default launch) |
| `web/` | React 19, Vite 7, React Router 7, Motion, Lucide Icons, Modular CSS | Public landing (`/`), separate Admin/Staff portals (`/admin/login`, `/staff/login`, `/login`) with optional Demo Admin/Staff launch, and role-scoped web operations workspace (`/staff/*`) |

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
│       │   └── service/               # AuthService + operations/* + reservation/*
│       ├── main/resources/
│       │   ├── application.properties # Native .env import, graceful shutdown, proxy settings
│       │   ├── application-postgres.properties
│       │   └── db/migration/          # Flyway V1–V11 PostgreSQL migrations (core + V8–V11 demo isolation)
├── desktop/
│   ├── pom.xml
│   └── src/
├── web/
│   ├── .env.example                   # Optional VITE_API_BASE_URL for production builds
│   ├── vercel.json                    # Vercel SPA rewrite & security headers
│   ├── package.json
│   ├── vite.config.js
│   └── src/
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

## Local Setup & MERN-Style Startup

### 1. Configure Root `.env`

Create or edit `.env` in the repository root (`D:\GrandAzure-Hybrid\.env`) from `.env.example`:

- Write `KEY=value` without surrounding quotes (Spring Boot parses `.env` using `.properties` syntax).
- Avoid literal backslashes `\` inside values (mid-value characters such as `=`, `+`, `/`, `?`, `&`, `#`, `!`, `$` work verbatim).
- OS environment variables (such as Render settings) automatically override `.env`.
- Never commit `.env` or share private database credentials or JWT secrets.

Required backend variables:

| Variable | Description |
|---|---|
| `SPRING_PROFILES_ACTIVE` | Set to `postgres` to enable database + staff auth API |
| `SERVER_ADDRESS` | `127.0.0.1` locally; `0.0.0.0` on Render |
| `SERVER_PORT` | `8080` locally (Render supplies `PORT` automatically) |
| `SERVER_FORWARD_HEADERS_STRATEGY` | `none` locally; `native` behind Render's TLS reverse proxy |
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
npm install
npm run dev
```

Vite runs at `http://127.0.0.1:5173` and proxies `/api/v1` requests to `http://127.0.0.1:8080`.

### 4. Start Java Swing Desktop Client

Local development backend (`http://127.0.0.1:8080/api/v1/`):

```bash
java -jar desktop/target/grand-azure-desktop.jar --connected
```

Connected to deployed HTTPS backend (requires `https://` for non-loopback hosts):

```bash
java -Dgrandazure.api.url=https://<your-render-service>.onrender.com/api/v1/ -jar desktop/target/grand-azure-desktop.jar --connected
```

Legacy standalone local SQLite mode (isolated offline database):

```bash
java -jar desktop/target/grand-azure-desktop.jar
```

---

## Production Deployment Architecture

### Neon PostgreSQL (`grand-azure` · `neondb` · `production` · AWS Singapore)

- **TLS & Hostname Verification:** `DatabaseConfiguration` requires `?sslmode=verify-full` (optionally `&channelBinding=require`) and uses `org.postgresql.ssl.DefaultJavaSSLFactory` against the JVM trust store.
- **Direct vs Pooled Connection:**
  - Use Neon's **direct** endpoint for initial Flyway migrations (`V1`–`V11`) if advisory locking requires session-level connections.
  - Use Neon's **pooler** endpoint (`-pooler...aws.neon.tech`) for runtime traffic with `GRANDAZURE_DB_MAX_POOL_SIZE=5` and `minimumIdle=0`.
- **JDBC URL Format:**
  `jdbc:postgresql://<neon-host>:5432/neondb?sslmode=verify-full`

### Render Backend (`Dockerfile`)

- **Runtime:** Docker (uses root [Dockerfile](Dockerfile) + [.dockerignore](.dockerignore); excludes `.env`, `.git`, `web/`, and local databases).
- **Port & Address:** Set `SERVER_ADDRESS=0.0.0.0` (Render injects `PORT` dynamically, bound via `${PORT:${SERVER_PORT:8080}}`).
- **Health Check Path:** `/actuator/health` (or `/api/v1/status`).
- **Required Render Environment Variables:**
  - `SPRING_PROFILES_ACTIVE=postgres`
  - `SERVER_ADDRESS=0.0.0.0`
  - `SERVER_FORWARD_HEADERS_STRATEGY=native`
  - `GRANDAZURE_DB_URL`, `GRANDAZURE_DB_USER`, `GRANDAZURE_DB_PASSWORD`, `GRANDAZURE_DB_MIGRATE=true`, `GRANDAZURE_DB_MAX_POOL_SIZE=5`
  - `GRANDAZURE_JWT_SECRET` (48 random bytes Base64)
  - `GRANDAZURE_ALLOWED_ORIGINS=https://<your-vercel-domain>.vercel.app`
  - First run only (if `staff_accounts` is empty): `GRANDAZURE_BOOTSTRAP_ADMIN=true` + admin bootstrap credentials, then immediately set `GRANDAZURE_BOOTSTRAP_ADMIN=false` and clear bootstrap credentials after first admin login.

### Vercel Frontend (`web/`)

- **Root Directory:** `web`
- **Framework Preset:** `Vite`
- **Build Command:** `npm run build`
- **Output Directory:** `dist`
- **SPA Routing & Headers:** Configured via `web/vercel.json`.
- **Public Environment Variable:** Set `VITE_API_BASE_URL=https://<your-render-service>.onrender.com` (never place database URLs, passwords, or JWT secrets in `VITE_*` variables).

- **Desktop JAR Distribution:** Build the shaded standalone/connected desktop client with `mvn -B -ntp -pl desktop -am package` to generate `desktop/target/grand-azure-desktop.jar` (target Java 17+, runs connected via `--connected` or offline against local SQLite by default).

---

## Security Highlights

- **Staff-Only Authentication & RBAC:** Customer self-registration/login routes are disabled; every API request validates active `ADMIN`/`STAFF` account state, `session_version`, and password-change compliance in PostgreSQL. Private JWTs are stored strictly in React memory (`web/`) or JVM memory (`HotelApi`).
- **Interactive Demo Mode Isolation (`V8`–`V11`):** Disabled by default (`GRANDAZURE_DEMO_ENABLED=false`). When enabled, one-click `Try Admin Demo` / `Try Staff Demo` sessions provision isolated PostgreSQL schemas (`ga_dw_<uuid>`) with minimal tagged starter records (`grandazure_demo.sample_records`), transaction-local `search_path` scoping, server-enforced 2-hour expiration (`clock_timestamp()` + automatic scheduled cleanup), disjoint `grand-azure-demo` JWT audience (denied on private APIs), and global (`20`) / per-client (`2` active, `3/min`) capacity limits.
- **Database Integrity (`V1`–`V11`):** PostgreSQL `btree_gist` exclusion constraints prevent overlapping reservations; `payments.request_id` (`V7`) and advisory locks prevent duplicate/conflicting payment retries; finalized `ga_invoices` snapshots remain immutable even if guest, room, service, or tax records are updated later.
- **Reverse-Proxy Safe Rate Limiting:** Login attempts throttle by `(remoteIp)` and `(remoteIp, username)`. Direct HTTP headers like `X-Forwarded-For` are ignored unless `SERVER_FORWARD_HEADERS_STRATEGY=native` is enabled behind Render's edge proxy.
- **Offline Desktop Security:** Legacy local remember-me tokens are encrypted with AES-256-GCM behind owner-only file permissions, PBKDF2 uses 210,000 iterations (`v2$`) with transparent legacy verification, and unattended reset is blocked on legacy default recovery answers.
