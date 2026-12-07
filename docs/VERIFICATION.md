# Verification report

Performed in a fresh `git clone` of the repository (commit `ca67405`) into a temporary
directory outside the working copy, with a fresh `npm install` and no reuse of any
existing `node_modules`, `target/`, or Maven local-repo artifacts beyond the normal
`~/.m2` cache. Java 21 (Temurin/Homebrew OpenJDK 21.0.12.1) and Node.js 26.0.0 / npm
11.12.1 were already available, matching the README's stated requirements.

## First-use check

Followed the Quick start section word for word.

1. `cd backend && ./mvnw spring-boot:run`
   - Expected: API starts on `http://localhost:8080`.
   - Observed: Built and started cleanly. Flyway ran 3 migrations against the in-memory
     H2 database, demo data seeded, and the log printed `Started BackendApplication in
     9.591 seconds`. Tomcat listened on port 8080 as documented.
   - `curl http://localhost:8080/actuator/health` → `{"groups":["liveness","readiness"],"status":"UP"}`.

2. `cd frontend && npm install`
   - Expected: dependencies install without manual intervention.
   - Observed: `added 298 packages ... found 0 vulnerabilities`. No errors, no extra
     undocumented steps needed.

3. `npm start` (second terminal)
   - Expected: web app starts on `http://localhost:4200`.
   - Observed: `ng serve` built successfully (`Application bundle generation complete`)
     and served on `http://localhost:4200/` as documented.

4. Open `http://localhost:4200` and sign in with a seeded demo account.
   - Expected: the SPA loads and the seeded accounts authenticate.
   - Observed: `GET http://localhost:4200/` returned `200` with `<title>Support Ticket
     Desk</title>`. Authenticating against the real backend with each documented demo
     credential (`customer@supportdesk.test` / `customer123`, etc.) via
     `GET /api/me` with HTTP Basic auth returned the correct profile and role for the
     account, confirming the credentials table in the README is accurate. (Browser-based
     interactive sign-in was not exercised — no browser automation tool was available in
     this environment — but the same HTTP Basic auth path the login form uses was
     verified directly against the running backend.)

No step failed, printed anything unexpected, or required an undocumented fix.

Result: PASS

## Headline feature run

Exercised the full ticket lifecycle described in the project's description, against the
real running Spring Boot backend (H2 in-memory, no mocks) started above — no part of the
application was mocked or stubbed. This project does not call an LLM, so the "use the
claude CLI" instruction does not apply; the headline feature is the ticket desk itself.

- `POST /api/tickets` as `customer@supportdesk.test` created ticket #6 ("Printer not
  working", priority HIGH) and the response included a live SLA block
  (`firstResponseStatus: ON_TRACK`, a computed `firstResponseDueAt` /
  `resolutionDueAt`), matching the described business-hours SLA engine.
- `POST /api/tickets/6/comments` as `agent@supportdesk.test` added one internal note and
  one public reply. Re-fetching the ticket as the customer (`GET /api/tickets/6`) showed
  only the public comment — the internal note was correctly hidden — and the ticket's
  `firstResponseStatus` flipped to `MET` with `firstRespondedAt` populated, confirming
  the first-response SLA tracking fires off the first non-customer comment.
- `POST /api/tickets/6/attachments` as the customer uploaded a text file; `GET
  /api/tickets/6/attachments/{id}` as the same customer downloaded the exact original
  bytes back.
- `PUT /api/tickets/6` as the agent updated the ticket's status (version 0 → 1); a second
  `PUT` reusing the stale `version: 0` correctly returned `409 Conflict` with message
  "This ticket was modified by someone else. Reload and try again." — confirming
  optimistic locking.
- `GET /api/dashboard` as `manager@supportdesk.test` returned live open-ticket counts by
  status/priority, an SLA compliance rate, breach count, and average
  first-response/resolution minutes, computed from the same data the ticket detail
  endpoint reports.
- `GET /v3/api-docs` and `GET /swagger-ui/index.html` both returned `200`, confirming the
  documented OpenAPI/Swagger UI.

All responses matched the behavior described in the README and feature list exactly,
with real data flowing through the real backend.

Result: PASS

## Test suite with development tools

The project declares no linter or static-analysis plugin for the backend (plain
`spring-boot-starter-parent` POM, no Checkstyle/SpotBugs) and no ESLint config for the
frontend; `prettier` and `typescript` are frontend devDependencies with no wired npm
script, and the CI workflow (`.github/workflows/ci.yml`) runs only tests and a build. Ran
exactly what CI runs, plus a build (which also performs the Angular/TypeScript type
check), after installing each side's dev/test dependencies.

- `cd backend && ./mvnw -B test` (Spring Boot test deps — JPA/Flyway/Security/MockMvc
  test starters — already resolved via Maven): `Tests run: 159, Failures: 0, Errors: 0,
  Skipped: 0` — `BUILD SUCCESS`.
- `cd frontend && npm install` (installs `@angular/cli`, `vitest`, `jsdom`, `typescript`,
  `prettier` as declared devDependencies).
- `npx ng build`: production build succeeded, including the TypeScript type check
  (`Application bundle generation complete`).
- `npx ng test --watch=false` (Vitest-based Angular test runner): `Test Files 19 passed
  (19)`, `Tests 121 passed (121)`.
- As an extra check beyond what CI requires, `npx prettier --check "src/**/*.{ts,html,css}"`
  reported 22 files with formatting that doesn't match the Prettier config. This is not
  wired into any npm script or CI job and isn't documented as a required check, so it is
  reported here as information only and does not affect the result below.

Result: PASS
