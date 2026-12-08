# Ticketing App

A full-stack ticket management application: a **Spring Boot** REST API secured with **JWT**, a **React** frontend, a **MySQL** database and **Apache Kafka** for events, all run with **Docker Compose**.

Users log in, then create tickets (name, description, due date). Admins see them in a sortable, paginated table that updates live: each new ticket is published to Kafka and pushed to open browsers over **Server-Sent Events**.

[![CI](https://github.com/damienMota/SomeProject/actions/workflows/ci.yml/badge.svg)](https://github.com/damienMota/SomeProject/actions/workflows/ci.yml)

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | React 18, React Router 7, Material UI 6 (Data Grid, Date Pickers), axios |
| Backend | Java 17, Spring Boot 3.3, Spring Security, Spring Data JPA / Hibernate, JJWT |
| Database | MySQL 8.4 (H2 in-memory for tests) |
| Messaging | Apache Kafka 4.1 (KRaft mode, no ZooKeeper), Spring for Apache Kafka, Server-Sent Events |
| Build | Gradle 8 (backend), npm / Create React App (frontend) |
| Infrastructure | Docker, Docker Compose (development), Kubernetes with Kustomize, nginx |
| CI | GitHub Actions |
| Testing | JUnit 5, Mockito, Spring Boot Test / MockMvc, Jest, React Testing Library |

## Architecture

```mermaid
flowchart LR
    Browser["Browser<br/>React app :3000"] -- "REST + JSON<br/>Authorization: Bearer &lt;JWT&gt;" --> API["Spring Boot API :8080"]
    API -- "JPA / Hibernate<br/>tickets + outbox_events" --> DB[("MySQL 8.4 :3306")]
    API -- "OutboxRelay sends<br/>TicketCreatedEvent" --> Kafka[["Kafka topic<br/>tickets.created"]]
    Kafka -- "@KafkaListener" --> API
    API -. "Server-Sent Events<br/>GET /api/tickets/stream" .-> Browser
```

**How login works**

1. The React login form posts the email and password to `POST /api/auth/login`.
2. Spring Security checks them against the BCrypt hash in the `users` table and returns a signed JWT. The token holds the user's email, role and an expiry time (1 hour by default).
3. The frontend stores the token and an axios interceptor sends it as `Authorization: Bearer <token>` on every request.
4. `JwtAuthenticationFilter` validates the signature and expiry on each request and turns the role into a Spring authority (`ROLE_ADMIN`, `ROLE_USER`). `SecurityConfig` then decides access per endpoint.
5. In the browser, `ProtectedRoute` reads the role and expiry from the token to hide pages the user can't use. If the API ever answers 401, for example because the token expired, the app clears the session and returns to the login page.

**How live updates work**

1. `TicketService` saves the ticket **and** a `TicketCreatedEvent` row in the `outbox_events` table in one database transaction (the transactional outbox pattern). Every second, `OutboxRelay` sends unpublished rows to the Kafka topic `tickets.created` (JSON, keyed by ticket id), waits for Kafka to acknowledge each one, and marks it published.
2. `TicketEventListener` consumes the topic. Each backend instance uses its own consumer group, so every instance receives every event and can push it to the browsers connected to it.
3. `TicketStreamService` writes the event to every open `SseEmitter`, the long-lived HTTP responses behind `GET /api/tickets/stream`. A comment line every 25 seconds keeps idle connections open, and disconnected browsers are dropped.
4. The Tickets page (`ticketStream.js`) reads the stream with `fetch` rather than the browser's `EventSource`, because `EventSource` can't send the `Authorization` header and a token in the URL would leak into logs. It shows a Live / Reconnecting status and reconnects with backoff if the connection drops.

Why Kafka in between, instead of pushing to browsers straight from the controller? It decouples saving a ticket from notifying anyone, it works with several backend instances, and other consumers (notifications, an audit log, analytics) can subscribe to the same topic later without changing the ticket code.

**Why an outbox?** Saving to MySQL and sending to Kafka are two separate systems, so they can't share a transaction. Sending straight from the request would mean a Kafka outage either fails ticket creation or silently loses the event, and a send could even go out for a ticket whose save later rolled back. With the outbox:

- **Nothing is lost.** The ticket and its event commit or roll back together. While Kafka is down, ticket creation still succeeds and events wait in the table; the relay retries every second and sends them once Kafka is back.
- **Order is kept.** The relay sends oldest first and stops a batch at the first failure, so later events never overtake earlier ones.
- **Safe with several instances.** The relay claims rows with `SELECT ... FOR UPDATE SKIP LOCKED`, so two backend instances never send the same rows at the same time.
- **At-least-once delivery.** If the app crashes after Kafka acknowledged a send but before the row is marked published, that event is sent again, so consumers must tolerate duplicates. The frontend ignores a ticket id it already shows.
- **Housekeeping.** Published rows are deleted after 7 days (`app.outbox.retention`). The `attempts` and `last_error` columns show what's stuck and why.

## Getting started

**Prerequisite:** [Docker Desktop](https://www.docker.com/products/docker-desktop/). Java, Node and MySQL all run inside containers, so you don't need them installed.

### 1. Configure secrets

```bash
cp .env.example .env
```

Edit `.env` and set your own values:

- `MYSQL_ROOT_PASSWORD`: any strong password for the local database
- `JWT_SECRET`: a random string of at least 32 characters, e.g. from `openssl rand -base64 48`

`.env` is git-ignored. Docker Compose won't start without it.

### 2. Start everything

```bash
docker compose up -d --build
```

The first build downloads dependencies and takes a few minutes. Then:

| Service | URL |
|---|---|
| Frontend | http://localhost:3000 |
| Backend API | http://localhost:8080 |
| MySQL | `localhost:3306`, database `my_project_db` |
| Kafka | `kafka:9092`, inside the Docker network only |

Follow the backend logs with `docker compose logs -f backend`. It's ready when it prints `Started BackendApplication`.

### 3. Create a user

A fresh database has no users, and there is no sign-up page yet. Passwords are stored as BCrypt hashes, so first generate a hash for the password you want:

```bash
docker run --rm httpd:alpine htpasswd -nbBC 10 x "your-password" | cut -d: -f2
```

Then open a MySQL prompt (it asks for the `MYSQL_ROOT_PASSWORD` from `.env`):

```bash
docker exec -it db mysql -uroot -p my_project_db
```

and insert the user, pasting the hash from the first command:

```sql
INSERT INTO users (email, password, role) VALUES ('admin@example.com', '<paste-hash-here>', 'admin');
```

Use `admin` or `user` as the role. Now log in at http://localhost:3000.

### Stopping

```bash
docker compose down      # stop; data is kept in the mysql8_data volume
docker compose down -v   # stop AND delete all database data
```

## Running on Kubernetes

The `k8s/` folder deploys the same app to Kubernetes using production images. Docker compose remains the setup for day-to-day development, with live reload.

```mermaid
flowchart LR
    Browser["Browser"] -- "localhost:8088" --> FE["frontend Service<br/>(LoadBalancer)"]
    FE --> F1["nginx pod x2<br/>React build + /api proxy"]
    F1 -- "/api/*" --> BE["backend Service"]
    BE --> B1["backend pod x2<br/>Spring Boot"]
    B1 --> DB[("mysql-0<br/>StatefulSet + volume")]
    B1 <--> K[["kafka-0<br/>StatefulSet"]]
```

| Object | What it runs | Notes |
|---|---|---|
| `frontend` Deployment (2 pods) | nginx serving the React build | Proxies `/api` to the backend, so the browser uses one origin. Exposed on http://localhost:8088 |
| `backend` Deployment (2 pods) | Spring Boot API | Health probes on `/actuator/health/*`. Rolling updates keep 2 pods ready at all times |
| `mysql` StatefulSet | MySQL 8.4 | 1 Gi persistent volume, so data survives restarts and redeploys |
| `kafka` StatefulSet | Kafka 4.1 in KRaft mode | No volume: the outbox table is the source of truth for events |
| `ticketing-secrets` Secret | DB password, JWT key | Created from your `.env`, never committed |

**Prerequisites:** Docker Desktop with Kubernetes enabled (Settings → Kubernetes → Create cluster → **Kubeadm**). Kubeadm uses Docker's own image store, so locally built images work without a registry.

```bash
# 1. Build the production images
docker build -f backend/Dockerfile.prod -t ticketing-backend:1.0 backend
docker build -f my-frontend/Dockerfile.prod -t ticketing-frontend:1.0 my-frontend

# 2. Create the namespace and the secret from your .env
kubectl apply -f k8s/namespace.yaml
kubectl -n ticketing create secret generic ticketing-secrets --from-env-file=.env

# 3. Deploy everything and wait for it
kubectl apply -k k8s/
kubectl -n ticketing get pods --watch
```

The cluster gets its own empty database, so create a user as in [step 3](#3-create-a-user), but open the MySQL prompt with `kubectl -n ticketing exec -it mysql-0 -- mysql -uroot -p my_project_db`. Then open http://localhost:8088.

Useful commands:

```bash
kubectl -n ticketing logs -l app=backend -f            # both backend pods' logs
kubectl -n ticketing scale deployment/backend --replicas=3
kubectl -n ticketing rollout restart deployment/backend   # rolling restart, no downtime
kubectl delete namespace ticketing                     # remove everything, including the database volume
```

**What running two backend pods shows**

- **Broadcast:** each pod has its own Kafka consumer group, so both receive every ticket event and push it to the browsers connected to them.
- **No double sends:** both pods run the outbox relay, but `SKIP LOCKED` means each event is claimed and sent by exactly one of them.
- **Losing a pod:** when a pod shuts down, it closes its SSE streams at once, so browsers reconnect through the Service to a healthy pod. After a reconnect, the Tickets page reloads the list, so nothing created during the switch is missed. Tested by deleting the pod a browser was connected to while creating tickets.

**Hardening in the manifests:** containers run as non-root users with numeric UIDs, all Linux capabilities are dropped, privilege escalation is blocked, root filesystems are read-only (only `/tmp` is writable), and seccomp uses the runtime default profile. Every container has CPU and memory requests and memory limits.

**Things a real cluster would add:** an Ingress controller with TLS instead of a LoadBalancer on a high port; images pushed to a registry with immutable tags; a managed or replicated database and a multi-broker Kafka; secrets from a vault (e.g. External Secrets) instead of `kubectl create secret`; NetworkPolicies; and a Helm chart or overlays per environment.

## API

| Method | Path | Who can call it | Description |
|---|---|---|---|
| `POST` | `/api/auth/login` | Everyone | Body `{"email", "password"}`. Returns `{"token", "role", "expiresIn", "message"}` |
| `POST` | `/api/newticket/create` | `admin`, `user` | Body `{"name", "description", "date": "YYYY-MM-DD"}`. Returns the created ticket |
| `GET` | `/api/get-tickets` | `admin` | List all tickets |
| `GET` | `/api/newticket` | `admin` | List all tickets |
| `GET` | `/api/tickets/stream` | `admin` | Server-Sent Events stream: a `connected` event, then a `ticket-created` event for each new ticket |

Responses for protected endpoints:

- **401 Unauthorized**: no token, or the token is invalid or expired. Log in again.
- **403 Forbidden**: the token is valid but the role isn't allowed.

Example:

```bash
TOKEN=$(curl -s -H "Content-Type: application/json" \
  -d '{"email":"admin@example.com","password":"your-password"}' \
  http://localhost:8080/api/auth/login | sed -E 's/.*"token":"([^"]+)".*/\1/')

curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/get-tickets
```

## Project structure

```
.
├── backend/                     Spring Boot API
│   └── src/main/java/com/example/backend/
│       ├── config/              Security (filter chain, CORS) and web config
│       ├── controller/          REST endpoints: auth, tickets, live stream
│       ├── dto/                 Request objects
│       ├── event/               Kafka event and listener
│       ├── model/               JPA entities: User, Ticket
│       ├── repository/          Spring Data JPA repositories
│       ├── outbox/              Outbox table and the relay that sends it to Kafka
│       ├── service/             Ticket creation, JWT creation/validation, user lookup
│       └── sse/                 Connected SSE clients and broadcasting
├── my-frontend/                 React app
│   └── src/
│       ├── Components/          Login, dashboards, ticket list, new ticket form
│       ├── ticketStream.js      SSE stream reader with reconnect
│       ├── api.js               API address (localhost:8080 in dev, same origin in production)
│       └── index.js             axios interceptor that attaches the JWT
├── k8s/                         Kubernetes manifests (kubectl apply -k k8s/)
├── docker-compose.yml           frontend + backend + MySQL + Kafka (development)
├── .env.example                 Template for local secrets
└── .github/workflows/ci.yml     CI pipeline
```

## Testing

Tests run in CI on every push and pull request to `master`. To run them locally inside the running containers:

```bash
docker exec -w /app backend ./gradlew test                           # backend: JUnit + MockMvc, H2 + embedded Kafka
docker exec -e CI=true frontend npm test -- --watchAll=false         # frontend: Jest + React Testing Library
```

## CI

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs two parallel jobs:

- **backend**: JDK 17, `./gradlew build` (compile, unit tests, package). Uploads the test report if a test fails.
- **frontend**: Node 20, `npm ci`, tests, then a production build.
- **images-and-manifests**: builds both production images (`Dockerfile.prod`) and validates the Kubernetes manifests against the API schema with kubeconform.

## Security notes

- Passwords are hashed with BCrypt and never stored in plain text.
- The API is stateless: every request is authorized by its JWT, with no server-side session.
- Tokens expire after 1 hour. Change this with `jwt.expiration-ms`, e.g. set `JWT_EXPIRATION_MS` in the backend environment.
- Access is role-based and enforced on the server. The frontend route guards only improve the user experience.
- Secrets come from environment variables via a git-ignored `.env`, never from source code.
- CORS allows only the frontend origin, `http://localhost:3000`. On Kubernetes, nginx serves the app and the API from one origin, and calls from any other origin are still rejected.
- Only the health endpoint of Spring Boot Actuator is exposed; other actuator endpoints return 404.

## Roadmap

Known limitations and planned improvements:

- [x] Token expiry (1 hour), with automatic logout when a token expires.
- [x] Route guards in the frontend, so pages require a login and the right role.
- [x] Role-based authorization on the API (admin vs user).
- [ ] Refresh tokens, so active users aren't logged out after an hour.
- [ ] Ticket ownership, so users can see their own tickets.
- [ ] Sign-up flow and automatic seeding of a first admin user.
- [ ] Merge the duplicate `Ticket`/`NewTicket` and `User`/`Admin` entities, which map the same tables.
- [ ] Database migrations with Flyway instead of Hibernate `ddl-auto=update`.
- [x] Real-time ticket updates: Kafka events pushed to the browser over Server-Sent Events.
- [x] Transactional outbox, so no ticket event is lost when Kafka is unavailable.
- [x] Kubernetes deployment with health probes, rolling updates and hardened containers.
- [ ] Helm chart, Ingress with TLS, and a container registry for a real cluster.
- [ ] TypeScript on the frontend.
