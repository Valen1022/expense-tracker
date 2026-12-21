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
| 7 | Categories page | Rename and Archive on each row | Archived rows also get a Restore button, shown when "Show archived" is on | Without it an archive would be a one-way door, since the API already allows `archived: false` |
| 8 | Duplicate category names | Same user and type, ignoring case | The database collation also ignores accents, so "Café" and "Cafe" count as the same name | Follows the MySQL default collation; the check and the unique index agree |
| 9 | Invalid JSON values | Field errors for validation failures | A wrong type or unknown value in a JSON field (for example a category `type` of "OTHER") also answers 400 with a field error | A malformed value is a client mistake, not a server error |
| 10 | Page numbers | Not specified | `page` counts from 1 (default 1) and `size` defaults to 20, at most 100. A page past the end gives an empty page, and the Transactions page then steps back to the last page that exists | 1 matches the address bar and the pager text "Page 1 of 3" |
| 11 | Transaction dates | Any valid date | From 2000-01-01 to 2099-12-31, on the server and in the form | With no limit, a year such as 10000 passed validation, the database refused it and the API answered 500 for what is only a typo. Found by trying extreme dates |
| 12 | Typing an amount | A number | Digits and a dot only, with a rupiah preview under the field. "15.000" is refused, not read as 15 | People here write 15.000 for fifteen thousand; saving 15 instead would be a silent 1000 times error |
| 13 | Result total on the list | Footer shows the result total | The page response carries `totalAmount` (the plain sum of the result), but the Transactions page does not show it yet | Income and expense added together mean nothing. It becomes useful once US-05 can filter by type |
| 14 | TC-11, totals of both months | Both months' totals update after an edit that changes the amount and the month | Tested now by summing both months straight from the database. The same check through the summary endpoint comes with US-07 | The summary endpoint does not exist yet |
