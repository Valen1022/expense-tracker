# Expense Tracker

[![CI](https://github.com/Valen1022/expense-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/Valen1022/expense-tracker/actions/workflows/ci.yml)

A personal finance web app. Register, record income and expenses, group them by category and see where the month's money went.

This is project P1 of a portfolio series. It is a full stack build: a REST API, a React front end, a MySQL database, tests and a CI pipeline.

## Screenshots

All data shown is fictional.

![Dashboard with balance, cash flow, charts and budgets](docs/screenshots/dashboard.png)

| Transactions | Budgets | Phone |
|---|---|---|
| ![Transaction list](docs/screenshots/transactions.png) | ![Monthly budgets](docs/screenshots/budgets.png) | ![Dashboard on a phone](docs/screenshots/mobile.png) |

A short demo recording is attached to the [v0.1.0 release](https://github.com/Valen1022/expense-tracker/releases/tag/v0.1.0). The app is not hosted anywhere: it runs on your machine with Docker, as described below.

## Features

- Register, log in and log out (JWT).
- Add, edit and delete income and expenses; filter by date, type and category, and search notes.
- Manage your own categories and archive old ones.
- Monthly dashboard: balance, cash flow, expense by category, spending per day and the change from last month.
- Monthly budgets per category, with a notice at 80% and 100%.
- Export a month as CSV.
- Works on a phone and with a keyboard.

## Stack

| Layer | Tools |
|-------|-------|
| Front end | React, TypeScript, Vite, React Router, Recharts, Vitest, Testing Library |
| Back end | Java 21, Spring Boot 3.5 (Web, Data JPA, Security with JWT, Validation, Actuator), Flyway, springdoc-openapi |
| Database | MySQL 8.4 |
| Tests | JUnit 5, Mockito, Testcontainers (real MySQL) |
| Delivery | Docker Compose, nginx, GitHub Actions |

## Run it

You need [Docker Desktop](https://www.docker.com/products/docker-desktop/) and Git.

```bash
git clone https://github.com/Valen1022/expense-tracker.git
cd expense-tracker

# 1. Create your settings file
cp .env.example .env
# 2. Open .env and replace every placeholder.
#    Make JWT_SECRET with:  openssl rand -base64 48

# 3. Start MySQL, the API and the web app
docker compose up --build
```

Then open:

- App: http://localhost:8081
- API docs (Swagger UI): http://localhost:8080/swagger-ui.html
- Health check: http://localhost:8080/actuator/health

Open the app at `localhost`, not `127.0.0.1`. The API only accepts the browser origins listed in `CORS_ALLOWED_ORIGINS`, and a browser sends the address you typed as its origin.

Stop with `Ctrl+C`. Add `-v` to `docker compose down` to also delete the database volume.

## Try the API

Import [the Postman collection](docs/postman/expense-tracker.postman_collection.json), start the stack, then run the collection from top to bottom. It registers a fictional account, saves the token and calls all 16 endpoints.

## Develop

```bash
# Back end (needs JDK 21 and Docker for the integration tests)
cd backend
./mvnw verify     # tests, coverage report in target/site/jacoco, and the 70% check for service classes

# Front end (needs Node 22)
cd frontend
npm ci
npm run dev       # http://localhost:5173, forwards /api to localhost:8080
npm test
npm run lint
npm run build
```

Which test checks which requirement, the coverage figures and the manual acceptance script are in [docs/testing.md](docs/testing.md).

To run the API from an IDE, start only the database (`docker compose up db`) and set `JWT_SECRET`, `DB_URL=jdbc:mysql://localhost:3307/expense_tracker`, `DB_USER` and `DB_PASSWORD`.

## Configuration

| Variable | Used by | Purpose |
|----------|---------|---------|
| `MYSQL_ROOT_PASSWORD` | db | Root password of the MySQL container |
| `DB_USER`, `DB_PASSWORD` | db, backend | Application database account |
| `DB_URL` | backend | JDBC URL (set by Compose) |
| `JWT_SECRET` | backend | Signs login tokens. At least 32 bytes. The app refuses to start without it |
| `CORS_ALLOWED_ORIGINS` | backend | Browser origins allowed to call the API |
| `VITE_API_BASE_URL` | frontend build | Leave empty so the browser calls the same origin |

Secrets live in `.env`, which Git ignores. Only `.env.example` is committed.

## Project layout

```
backend/    Spring Boot API, Flyway migrations in src/main/resources/db/migration
frontend/   React app and its nginx config
docs/       As-built notes, test guide, Postman collection, screenshots
.github/    CI workflow and PR template
```

## Working rules

- One branch and one pull request per story: `feature/US-01-register`.
- Commits follow Conventional Commits with the story ID: `feat(US-01): add register endpoint`.
- The database changes only through Flyway migrations.
- Money is `DECIMAL(15,2)` in MySQL and `BigDecimal` in Java.
- API paths start with `/api/v1`; JSON is camelCase; errors share one shape: `timestamp`, `status`, `error`, `message`, `path`, `fieldErrors[]`.

## Status

| Story | State |
|-------|-------|
| TS-01 Project skeleton | Done |
| US-01 Register | Done |
| US-02 Log in and out | Done |
| US-06 Manage categories | Done |
| US-03 Add a transaction | Done |
| US-04 Edit and delete a transaction | Done |
| US-05 Filter and search transactions | Done |
| US-07 Monthly summary | Done |
| US-08 Expense by category chart | Done |
| US-09 Daily spending chart | Done |
| TS-02 Test hardening and UAT | Done |
| US-10 Compare with the previous month | Done |
| US-11 Set monthly budgets | Done |
| US-12 Over-budget notice | Done |
| US-13 Export a month as CSV | Done |
| TS-03 Launch | Done (GitHub only, no public URL) |
| TS-04 README, Postman collection, demo | Done |

## License

MIT. See [LICENSE](LICENSE).
