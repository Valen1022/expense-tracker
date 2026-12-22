# Testing

How the project is tested, which test checks which requirement, and the manual acceptance script (UAT).

## Run the tests

| What | Command | Needs |
|------|---------|-------|
| Backend: unit and integration tests, coverage report and coverage check | `cd backend && ./mvnw verify` | Docker (the integration tests start MySQL 8.4 through Testcontainers) |
| Frontend: tests | `cd frontend && npm test` | Node 22 |
| Frontend: lint and types | `cd frontend && npm run lint && npm run typecheck` | Node 22 |

GitHub Actions runs all of them on every push to `main` and every pull request, and then starts the whole stack with `docker compose` from a clean checkout and walks through the API (the smoke job).

## Levels

| Level | What it covers | Tools |
|-------|----------------|-------|
| Unit | Service rules and helpers: percentages, ownership checks, validation, sorting, token expiry | JUnit 5, Mockito |
| Integration | Every endpoint against a real MySQL, including 401, 404 and validation errors, and the database constraints on their own | Spring Boot Test, MockMvc, Testcontainers |
| Component | Pages and forms as a person uses them: filters, dialogs, charts, month picker | Vitest, React Testing Library |
| Stylesheet | Text contrast of every colour written in `index.css` (NFR-08) | Vitest |
| UAT | The scenario script at the end of this page | Manual |

## Test cases

The 25 test cases of the first release, and where each one runs. The names are the test classes under `backend/src/test` and the test files under `frontend/src`. TC-26 to TC-28 belong to the stretch stories.

| ID | Story | Scenario | Checked by |
|----|-------|----------|------------|
| TC-01 | US-01 | Register with valid data | `RegisterIntegrationTest` |
| TC-02 | US-01 | Duplicate email | `RegisterIntegrationTest` |
| TC-03 | US-01 | Short password | `RegisterIntegrationTest` |
| TC-04 | US-02 | Login succeeds | `LoginIntegrationTest` |
| TC-05 | US-02 | Wrong password and unknown email | `LoginIntegrationTest` |
| TC-06 | US-02 | Missing or expired token | `LoginIntegrationTest`, `TransactionIntegrationTest`; UAT step 8 |
| TC-07 | US-03 | Add an expense | `TransactionIntegrationTest`; UAT step 3 |
| TC-08 | US-03 | Amount boundaries | `TransactionIntegrationTest` |
| TC-09 | US-03 | Another user's category | `TransactionIntegrationTest` |
| TC-10 | US-03 | Archived category | `TransactionIntegrationTest` |
| TC-11 | US-04 | Edit a transaction | `TransactionEditDeleteIntegrationTest`, `SummaryIntegrationTest`; UAT step 5 |
| TC-12 | US-04 | Delete with cancel and confirm | `TransactionEditDeleteIntegrationTest` (API), `TransactionsPage.test.tsx` (the dialog); UAT step 11 |
| TC-13 | US-04 | Another user's transaction | `TransactionEditDeleteIntegrationTest` |
| TC-14 | US-05 | Filter and paging | `TransactionFilterIntegrationTest` |
| TC-15 | US-05 | Keyword search | `TransactionFilterIntegrationTest` |
| TC-16 | US-05 | Empty result | `TransactionsPageFilters.test.tsx`; UAT step 12 |
| TC-17 | US-06 | Duplicate category | `CategoryIntegrationTest` |
| TC-18 | US-06 | Archive a used category | `CategoryIntegrationTest`; UAT step 7 |
| TC-19 | US-07 | Month boundaries | `SummaryIntegrationTest` |
| TC-20 | US-07 | Empty month | `SummaryIntegrationTest` |
| TC-21 | US-07 | Balance | `SummaryServiceTest`, `SummaryIntegrationTest` |
| TC-22 | US-08 | Percentages | `PercentagesTest`, `SummaryIntegrationTest` |
| TC-23 | US-09 | Daily series length | `SummaryIntegrationTest` |
| TC-24 | NFR-02 | Summary speed | `SummaryIntegrationTest` (1,000 transactions, median of 20 calls under 500 ms) |
| TC-25 | NFR-01 | Password storage | `RegisterIntegrationTest` |
| TC-26 | US-10 | No previous data | `SummaryIntegrationTest`, `ExpenseChange.test.tsx` |
| TC-27 | US-11, US-12 | Budget thresholds | `BudgetStatusTest`, `BudgetIntegrationTest` |
| TC-28 | US-13 | CSV escaping | `TransactionCsvTest`, `TransactionFilterIntegrationTest` |

## Every endpoint has an integration test

| Endpoint | Integration test |
|----------|------------------|
| `POST /auth/register` | `RegisterIntegrationTest` |
| `POST /auth/login` | `LoginIntegrationTest` |
| `GET /auth/me` | `LoginIntegrationTest`, `SmokeIntegrationTest` |
| `GET /categories`, `POST /categories`, `PATCH /categories/{id}` | `CategoryIntegrationTest` |
| `GET /transactions` (list, filters, paging) | `TransactionIntegrationTest`, `TransactionFilterIntegrationTest` |
| `POST /transactions` | `TransactionIntegrationTest` |
| `GET /transactions/{id}`, `PUT /transactions/{id}`, `DELETE /transactions/{id}` | `TransactionEditDeleteIntegrationTest` |
| `GET /summary/monthly` | `SummaryIntegrationTest` |
| `GET /budgets`, `PUT` and `DELETE /budgets/{month}/{categoryId}` | `BudgetIntegrationTest` |
| `GET /transactions/export` | `TransactionFilterIntegrationTest` |
| `GET /actuator/health` | `SmokeIntegrationTest` |

Without a token every protected endpoint answers 401 (checked in `LoginIntegrationTest`, `CategoryIntegrationTest`, `TransactionIntegrationTest`, `TransactionEditDeleteIntegrationTest` and `SummaryIntegrationTest`), and the ones that take an id answer 404 for an id that belongs to another user. The summary only ever counts the signed-in user's rows.

## Coverage

JaCoCo measures the backend tests. `./mvnw verify` writes the report to `backend/target/site/jacoco/index.html`, and **the build fails when a service class has fewer than 70% of its lines covered**, which is the target in the test plan. CI shows the figure for the service layer in the job summary and keeps the report as a download.

Measured after the stretch stories, with 289 backend tests:

| Class | Lines covered |
|-------|---------------|
| `AuthService` | 28 of 28 |
| `TokenService` | 15 of 15 |
| `CategoryService` | 28 of 30 |
| `TransactionService` | 56 of 56 |
| `SummaryService` | 47 of 47 |
| `BudgetService` | 54 of 54 |
| **Service layer** | **228 of 230 (99.1%)** |

## Non-functional requirements

| ID | Requirement | How it is checked |
|----|-------------|-------------------|
| NFR-01 | BCrypt passwords, 8-hour token, a user reaches only their own data | TC-25; `TokenServiceTest`; the ownership tests TC-09 and TC-13 and the 404 checks for categories; the summary test with two users |
| NFR-02 | Summary under 500 ms with 1,000 transactions | TC-24 |
| NFR-03 | At most 3 clicks from the dashboard to add a transaction; every screen works at 360 px | UAT steps 3 and 9 |
| NFR-04 | Amount and note limits | TC-08; the validation tests of the services and controllers; `DatabaseConstraintsIntegrationTest` for the note length |
| NFR-05 | Foreign keys, NOT NULL and the CHECK on amount are enforced by the database as well as by the code | `DatabaseConstraintsIntegrationTest`: every row goes in through plain SQL and the refusal must name the constraint |
| NFR-06 | Controller, service and repository layers; schema changes only through migrations | Review: no controller touches a repository, and `spring.jpa.hibernate.ddl-auto` is `validate` |
| NFR-07 | `docker compose up` from a clean clone | The smoke job in CI starts the stack from a clean checkout |
| NFR-08 | Labelled inputs, keyboard use, contrast of at least 4.5:1 | The component tests find the form fields by their labels; `contrast.test.ts` reads `index.css` and fails when any text colour, or any pair of the palette, falls below 4.5:1 (3:1 for the chart colours); the keyboard pass is UAT step 13 |

## UAT script

Run it once on the stack from `docker compose up -d --build`, at http://localhost:8081 (this release has no public URL; see `docs/as-built.md`), with a stopwatch for steps 1 to 3 (target: under 60 seconds). Use made-up data only. Steps 1 to 10 are the dossier's script; steps 11 to 13 were added because TC-12, TC-16 and NFR-08 are marked as manual checks but the original ten steps skip them.

1. Register as a new user and log in.
2. Confirm the dashboard shows 0 for income, expense and balance.
3. Add Salary 8,500,000 (income), Food and drink 45,000, Transport 25,000 and Shopping 250,000 (expenses).
4. Confirm income 8,500,000, expense 320,000 and balance 8,180,000, and that the donut chart shows three slices.
5. Edit the Shopping entry to 300,000 and confirm the expense becomes 370,000.
6. Filter the list by Food and drink and confirm one row and a result total of 45,000.
7. Archive the Transport category and confirm it is gone from the add form but its row keeps the name.
8. Reload the page and confirm you are still signed in; remove the token in the browser and confirm you are sent to login.
9. Resize the window to 360 px and confirm every screen is usable.
10. Log out.
11. (TC-12) On the Transactions page choose Delete on a row and then Cancel: the row stays. Choose Delete again and confirm: the row goes and the totals on the dashboard drop.
12. (TC-16) On the Transactions page search for a word that no note contains: the message "No transactions match these filters" and a Clear filters button appear. Press the button: the rows come back.
13. (NFR-08) Without the mouse, use Tab and Enter to open the add form from the dashboard, fill it and save it. Every field must show where the focus is.

### UAT results

| Date | Tester | Build (commit) | Steps 1 to 3 | Result | Notes |
|------|--------|----------------|--------------|--------|-------|
| 2026-12-22 | Valen (project owner) | `9ce0a86` | 70 s (target under 60 s: missed) | All steps work; only the time target of steps 1 to 3 was missed | The 70 s is register, login, the zero check and four transactions, entered by hand; no waiting on the app was noticed. The time to the first transaction alone was not measured |
