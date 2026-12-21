# P1 Expense Tracker: as-built notes

Where the build differs from the dossier, and why. Updated with each PR.

| # | Area | Dossier | As built | Reason |
|---|------|---------|----------|--------|
| 1 | Categories table | `type` is an ENUM | `type VARCHAR(10)` with a CHECK for INCOME or EXPENSE | Same rule, and it works with Hibernate schema validation on every MySQL version |
| 2 | Registration | Password at least 8 characters | Also at most 72 bytes | BCrypt reads only 72 bytes; a longer password would be cut silently |
| 3 | Public URL | App live on a public URL | Public GitHub repo, CI badge, `docker compose up` checked from a clean checkout in CI, recorded demo | No budget for hosting. The roadmap accepts a recording |
| 4 | Frontend language | JavaScript or TypeScript | TypeScript | Types catch API shape mistakes at build time |
| 5 | Login session | Logging out discards the token on the client | The token is kept in `localStorage` so a reload keeps the user signed in; `GET /auth/me` restores the user's name. An expired or rejected token is dropped and the login page says the session ended | The dossier's manual test reloads the page and expects to stay signed in |
| 6 | Dashboard | Totals, charts and budget panel | A first version with a greeting and the current month; the totals and charts arrive with US-07 to US-09 | Login needs somewhere to land before those stories exist |
