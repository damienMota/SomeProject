# Ticketing App

A full-stack ticket management application: a **Spring Boot** REST API secured with **JWT**, a **React** frontend, and a **MySQL** database, all run with **Docker Compose**.

Users log in, then create tickets (name, description, due date) and view them in a sortable, paginated table.

[![CI](https://github.com/damienMota/SomeProject/actions/workflows/ci.yml/badge.svg)](https://github.com/damienMota/SomeProject/actions/workflows/ci.yml)

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | React 18, React Router 7, Material UI 6 (Data Grid, Date Pickers), axios |
| Backend | Java 17, Spring Boot 3.3, Spring Security, Spring Data JPA / Hibernate, JJWT |
| Database | MySQL 8.4 (H2 in-memory for tests) |
| Build | Gradle 8 (backend), npm / Create React App (frontend) |
| Infrastructure | Docker, Docker Compose |
| CI | GitHub Actions |
| Testing | JUnit 5, Mockito, Spring Boot Test / MockMvc, Jest, React Testing Library |

## Architecture

```mermaid
flowchart LR
    Browser["Browser<br/>React app :3000"] -- "REST + JSON<br/>Authorization: Bearer &lt;JWT&gt;" --> API["Spring Boot API :8080"]
    API -- "JPA / Hibernate" --> DB[("MySQL 8.4 :3306")]
```

**How login works**

1. The React login form posts the email and password to `POST /api/auth/login`.
2. Spring Security checks them against the BCrypt hash in the `users` table and returns a signed JWT. The token holds the user's email, role and an expiry time (1 hour by default).
3. The frontend stores the token and an axios interceptor sends it as `Authorization: Bearer <token>` on every request.
4. `JwtAuthenticationFilter` validates the signature and expiry on each request and turns the role into a Spring authority (`ROLE_ADMIN`, `ROLE_USER`). `SecurityConfig` then decides access per endpoint.
5. In the browser, `ProtectedRoute` reads the role and expiry from the token to hide pages the user can't use. If the API ever answers 401, for example because the token expired, the app clears the session and returns to the login page.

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

## API

| Method | Path | Who can call it | Description |
|---|---|---|---|
| `POST` | `/api/auth/login` | Everyone | Body `{"email", "password"}`. Returns `{"token", "role", "expiresIn", "message"}` |
| `POST` | `/api/newticket/create` | `admin`, `user` | Body `{"name", "description", "date": "YYYY-MM-DD"}`. Returns the created ticket |
| `GET` | `/api/get-tickets` | `admin` | List all tickets |
| `GET` | `/api/newticket` | `admin` | List all tickets |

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
│       ├── controller/          REST endpoints: auth, tickets
│       ├── dto/                 Request objects
│       ├── model/               JPA entities: User, Ticket
│       ├── repository/          Spring Data JPA repositories
│       └── service/             JWT creation/validation, user lookup
├── my-frontend/                 React app
│   └── src/
│       ├── Components/          Login, dashboards, ticket list, new ticket form
│       └── index.js             axios interceptor that attaches the JWT
├── docker-compose.yml           frontend + backend + MySQL
├── .env.example                 Template for local secrets
└── .github/workflows/ci.yml     CI pipeline
```

## Testing

Tests run in CI on every push and pull request to `master`. To run them locally inside the running containers:

```bash
docker exec -w /app backend ./gradlew test                           # backend: JUnit + MockMvc, H2 database
docker exec -e CI=true frontend npm test -- --watchAll=false         # frontend: Jest + React Testing Library
```

## CI

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs two parallel jobs:

- **backend**: JDK 17, `./gradlew build` (compile, unit tests, package). Uploads the test report if a test fails.
- **frontend**: Node 20, `npm ci`, tests, then a production build.

## Security notes

- Passwords are hashed with BCrypt and never stored in plain text.
- The API is stateless: every request is authorized by its JWT, with no server-side session.
- Tokens expire after 1 hour. Change this with `jwt.expiration-ms`, e.g. set `JWT_EXPIRATION_MS` in the backend environment.
- Access is role-based and enforced on the server. The frontend route guards only improve the user experience.
- Secrets come from environment variables via a git-ignored `.env`, never from source code.
- CORS allows only the frontend origin, `http://localhost:3000`.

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
- [ ] Real-time ticket updates (Server-Sent Events or a message broker).
- [ ] TypeScript on the frontend.
