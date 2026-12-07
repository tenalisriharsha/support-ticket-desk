# Daily Report — Support Ticket Desk

## What was built

**Support Ticket Desk** is a helpdesk application: a Spring Boot 4 (Java 21) REST API
backed by H2/Flyway, and an Angular 22 single-page app built with Signal Forms and
`httpResource`. It was built across four phases.

**Phase 1 — core ticketing.** Ticket lifecycle (new/open/pending customer/resolved/
closed), priority, category, assignment to agents and teams, public and internal
comments, a full activity log, and optimistic locking on concurrent edits. Role-based
access (customer/agent/manager/admin) enforced with Spring Security (HTTP Basic,
stateless, DB-backed `UserDetailsService`). Angular login, ticket list (filters,
pagination), create and detail pages, all wired to the real backend. OpenAPI docs and a
seed-data loader for a demo dataset.

**Phase 2 — SLA engine.** Per-priority SLA policies and escalation rules, both
manager-editable. A `BusinessHoursCalendar` (Mon–Fri 09:00–17:00 UTC) computes
first-response and resolution due dates against an injectable `Clock`, so the whole
engine is testable with time-travel tests instead of real sleeping. The SLA clock pauses
while a ticket is `PENDING_CUSTOMER` and resumes on exit, shifting due dates forward by
the paused time. A scheduled job detects breaches and applies escalation rules (raise
priority, reassign to the team lead, notify the team lead) exactly once per ticket.
Angular got a live SLA countdown component, an SLA status badge, an SLA card on ticket
detail, and a manager/admin-only SLA settings page.

**Phase 3 — dashboard and attachments.** A manager dashboard aggregating open ticket
counts by status/priority, SLA compliance rate, breach count, and average
first-response/resolution business time — computed from the same SLA data a ticket's
own detail page shows, so the two can never disagree. File attachments (up to 5 MB) on
tickets, with upload/download recorded in the activity log.

**Phase 4 — accessibility.** A skip-to-content link and a global visible keyboard-focus
outline. Ticket list rows — previously a `<tr>` with a `routerLink` that only responded
to mouse clicks — are now keyboard-operable (`role="link"`, `tabindex`, `Enter`/`Space`
to open). The ticket list's search/filter controls and the SLA settings table's inputs
now carry `aria-label`s. The dashboard's stat tiles and bar charts (previously color
plus an unfocusable `title` tooltip) are now semantic, keyboard-focusable, and
`aria-label`ed.

## Test results

- Backend: 154 tests passing (`cd backend && ./mvnw test`) — unit tests for the SLA
  business-hours calendar, SLA service and scheduler, dashboard aggregation; Spring
  integration tests for the ticket/SLA/attachment/dashboard REST APIs, security, seed
  data, and the global exception handler.
- Frontend: 109 tests passing (`cd frontend && npm test`) — component tests for every
  page (login, ticket list/create/detail, dashboard, SLA settings), the shared badge/
  countdown/relative-time components, and the API services.
- Manually verified the real app end to end through a headless browser against the real
  backend: login as each role, keyboard-only navigation (skip link → ticket row →
  `Enter` opens the ticket), the dashboard and SLA settings pages, and confirmed no
  console errors.

## Known limitations

- **Seed dataset is small by design, not by choice.** `SeedDataLoaderTest` locks the
  demo dataset at 2 teams / 3 categories / 6 users / 5 tickets with exact-count
  assertions. A planned expansion (20-30 tickets, so the dashboard's bar charts and the
  ticket list's pagination would have more to show) was blocked by this test and
  recorded as a dispute rather than edited. The app works correctly either way — it
  just doesn't look as visually rich with only 5 tickets.
- **Self-filed tickets and "first response."** An agent/manager/admin who files their
  own ticket and later comments on it has that comment counted as the ticket's first
  response — the app doesn't special-case "requester is staff."
- **No end-to-end flow test** spanning backend + frontend together (each is tested
  independently); this is tester-owned, not implemented in this report's scope.
- **Business-hours calendar has no holiday calendar** — it's a fixed Mon–Fri 09:00–17:00
  UTC week with no configurable holidays or time zones.

## Future ideas

- Resolve the seed-data question (relax `SeedDataLoaderTest`'s exact counts, or
  deliberately keep the small dataset and drop the plan item) and, if expanded,
  refresh the dashboard/ticket-list screenshots with the richer data.
- A real end-to-end test that drives the Angular app against the live Spring Boot API.
- Configurable holiday calendars and per-team business hours for the SLA engine.
- WebSocket or polling-based live updates so dashboard/ticket-list numbers refresh
  without a manual reload.
