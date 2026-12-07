# Support Ticket Desk — Progress

## Vision

A helpdesk application with a Spring Boot 4 REST API (Java 21, virtual threads) and an
Angular 22 web app. Customers and agents manage tickets with a lifecycle (new, open,
pending customer, resolved, closed), priorities, categories, assignment to agents and
teams, comments with internal notes, attachments metadata, and a full activity history.

SLA policies per priority will define first-response and resolution targets with
business-hours calendars and pause rules (e.g. while waiting on the customer); a
scheduled job will compute countdowns, raise warnings at configurable thresholds, record
breaches, and apply escalation rules (reassign, raise priority, notify the team lead)
that managers can edit in the UI.

Roles (customer, agent, manager, admin) are enforced with Spring Security, and every
change is audited. The Angular app uses Signal Forms for ticket and rule editing,
`httpResource` for data loading, signals for state, lazy-loaded routes, and live
countdown timers; a manager dashboard will show open tickets by status and priority,
SLA compliance, breaches, and average response and resolution times.

Persistence uses JPA with Flyway migrations (H2 for tests and local runs,
PostgreSQL-compatible SQL), pagination, search and filters, optimistic locking for
concurrent edits, and OpenAPI documentation. The SLA engine will be tested with JUnit 5
and Spring test slices including time-travel tests against an injectable `Clock`,
alongside Angular component tests and an end-to-end flow test. A seed-data generator
provides a realistic demo. No Docker is required.

## Architecture

```
support-ticket-desk/
├── backend/   Spring Boot 4 (Java 21) REST API
│   └── src/main/java/com/supportdesk/backend/
│       ├── domain/        JPA entities + enums (Ticket, AppUser, Team, Category, SlaPolicy,
│       │                  EscalationRule, TicketSla, ...)
│       ├── repository/    Spring Data repositories + Specification-based filtering
│       ├── service/       Transactional business logic (TicketService, CommentService,
│       │                  AttachmentService, DashboardService, SlaPolicyService,
│       │                  EscalationRuleService, ...)
│       ├── sla/           SLA business logic: BusinessHoursCalendar, SlaService (lifecycle:
│       │                  create/pause/resume/record-response/build-summary), SlaMonitorScheduler
│       │                  (periodic breach detection + escalation), SlaStatus enum
│       ├── web/           REST controllers, DTOs, mapper
│       ├── security/      Spring Security config, UserDetailsService, current-user helper
│       ├── config/        Clock bean, OpenAPI config, demo seed data loader
│       └── exception/     Global exception handling -> structured ApiError responses
│   └── src/main/resources/db/migration/   Flyway migrations (Postgres-compatible SQL, runs on H2)
└── frontend/  Angular 22 web app
    └── src/app/
        ├── core/          AuthService (signals), interceptor, guard(s), API services, models
        ├── features/
        │   ├── auth/      Login (Signal Forms)
        │   ├── tickets/   List / create / detail (Signal Forms, httpResource, signals,
        │   │              attachment upload/download)
        │   ├── sla/       SLA settings page (policies + escalation rules, Signal Forms,
        │   │              manager/admin-only route)
        │   └── dashboard/ Manager dashboard: stat tiles + status/priority bar charts
        │                  (manager/admin-only route)
        └── shared/        Status/priority/SLA-status badges, live-updating relative-time and
                           SLA-countdown components
```

**Backend stack**: Spring Boot 4.2, Spring Security (HTTP Basic, stateless, role-based
authorization), Spring Data JPA + Hibernate, Flyway, H2 (file-free in-memory, Postgres
compatibility mode) for local/dev and for the default test slice, springdoc-openapi for
OpenAPI/Swagger UI, virtual threads enabled (`spring.threads.virtual.enabled=true`).

**Frontend stack**: Angular 22, Signal Forms (`@angular/forms/signals`) for the login,
ticket-create and ticket-edit forms, `httpResource` for reactive GET requests (ticket
list and ticket detail), plain signals for local UI state, lazy-loaded ticket routes,
a functional auth interceptor + guard built on signals.

**Why an injectable `Clock` from day one**: the SLA engine (Phase 2) needs to run
time-travel tests (fast-forwarding past a due date without real sleeping). Rather than
retrofitting this later, every entity/service that stamps a timestamp already goes
through a single `Clock` bean (`ClockConfig`) instead of calling `Instant.now()`
directly.

**Role model implemented in Phase 1**:
- `CUSTOMER` — can create tickets, see and comment on only their own tickets (comments
  cannot be marked internal).
- `AGENT` / `MANAGER` / `ADMIN` — can see and update any ticket (status, priority,
  category, team, assignee), and can post internal (customer-hidden) notes.
- Optimistic locking: ticket updates carry a `version`; stale updates return 409 and the
  UI prompts a reload.

## Phased build plan

### Phase 1 — Project scaffold + core foundation ✅ done (this session)
- [x] Backend scaffold: Spring Boot 4.2.0, Java 21, Maven, dependencies (web, data-jpa,
      security, flyway, h2, postgresql, validation, actuator, springdoc-openapi).
- [x] Core domain model: `AppUser`, `Team`, `Category`, `Ticket`, `TicketComment`,
      `TicketAttachment`, `ActivityLog` + Flyway `V1__core_schema.sql`.
- [x] Ticket REST API: list (pagination, filter by status/priority/category/assignee/team,
      free-text search), get-by-id, create, update (optimistic locking via `version`).
- [x] Comments API with internal/customer-visible notes, role-gated.
- [x] Lookup endpoints: categories, teams, agents, `/api/me`.
- [x] Spring Security: HTTP Basic, stateless sessions, DB-backed `UserDetailsService`,
      role-based method/endpoint authorization, BCrypt password hashing, CORS for the
      Angular dev server.
- [x] Global exception handling → structured `ApiError` JSON (404 / 400 + field errors /
      409 conflict / 403 forbidden).
- [x] OpenAPI docs at `/v3/api-docs`, Swagger UI at `/swagger-ui/index.html`.
- [x] Seed data loader (teams, categories, one user per role, demo tickets with comments)
      guarded by `app.seed.enabled`.
- [x] Angular scaffold: Angular 22, lazy-loaded `tickets` feature routes, signal-based
      `AuthService` + functional interceptor/guard.
- [x] Login page (Signal Forms), ticket list (`httpResource`, filters, pagination),
      ticket create (Signal Forms), ticket detail (manage panel for agents/managers,
      comments incl. internal notes, activity log) — all wired to the real backend.
- [x] Shared UI: status/priority badge components, live-updating relative-time component
      (precursor pattern for the later SLA countdown timers).
- [x] Manually exercised the full golden path through a headless browser (login as each
      role, create/edit/comment on tickets, confirm role-based visibility and optimistic
      locking) — see `docs/screenshots/`.

### Phase 2 — SLA engine ✅ done (this session)
- [x] `SlaPolicy` (one row per priority, manager-editable, `@Version`-locked) and
      `EscalationRule` (one row per priority, manager-editable) entities + seed rows in
      `V2__sla_engine.sql`. `Team.teamLead` added (nullable FK to `AppUser`) as the
      escalation target.
- [x] `TicketSla` entity (one row per ticket, shared PK via `@MapsId`): snapshots the
      target minutes from the policy in effect at creation (later policy edits don't
      retroactively change open tickets), tracks `firstResponseDueAt`/`resolutionDueAt`,
      `firstRespondedAt`/`resolvedAt`, `pausedAt`, breach flags, and `escalated`.
- [x] `BusinessHoursCalendar` (Mon–Fri 09:00–17:00 UTC, no holidays): pure
      `businessMinutesBetween`/`addBusinessMinutes` functions, so it and everything built
      on it works with any fixed/injectable `Clock` the tester wants to time-travel.
- [x] `SlaService`: creates the SLA row on ticket creation, pauses/resumes the clock
      around `PENDING_CUSTOMER` (shifting due dates forward by the paused business time),
      records first response and resolution (resolution clears if a ticket is reopened),
      and computes the live `SlaStatus` per metric (`ON_TRACK`/`WARNING`/`PAUSED`/
      `BREACHED`/`MET` — precedence: a recorded breach always wins, even over a later
      pause or completion).
- [x] `SlaMonitorScheduler`: `@Scheduled` job (default every 60s, `app.sla.scheduler.*`
      properties) that flags breaches on open tickets and applies the ticket priority's
      `EscalationRule` exactly once per ticket (raise priority / reassign to team lead /
      notify team lead — reassign and notify are no-ops if the team has no lead).
- [x] REST API: `GET/PUT /api/sla-policies[/​{priority}]`,
      `GET/PUT /api/escalation-rules[/​{priority}]` (GET: agent+, PUT: manager/admin,
      optimistic-locked). `TicketSummaryDto`/`TicketDetailDto` carry an `sla` summary.
- [x] Angular: `SlaStatusBadgeComponent` + `SlaCountdownComponent` (same signal+interval
      pattern as `RelativeTimeComponent`), SLA column on the ticket list, an SLA card on
      ticket detail, and a manager/admin-only `/sla-settings` page (Signal Forms) to edit
      policies and escalation rules — gated by a new `managerGuard`.
- [x] Manually verified against the real backend (not just builds): policy/rule CRUD incl.
      403s and 409s, pause/resume on status change, resolve/reopen, and the full UI flow
      through a headless browser (ticket list SLA column, ticket detail SLA card, SLA
      settings page edit-and-persist, nav link hidden from non-managers).
- Known limitation: an agent/manager/admin who files their own ticket and later comments
  on it will have that comment count as "first response" (the app doesn't track
  requester-is-staff as a special case — out of scope for this phase).

### Phase 3 — Manager dashboard & deeper auditing ✅ done (this session)
- [x] `GET /api/dashboard` (`DashboardController`/`DashboardService`, manager/admin-only):
      open ticket count, ticket counts by status (all 5) and by priority (open tickets
      only), SLA compliance rate and breached count (reusing `SlaService.buildSummary`
      per tracked ticket so the dashboard can never disagree with a ticket's own SLA
      card), and average first-response/resolution time in business minutes (reusing
      `BusinessHoursCalendar.businessMinutesBetween` against each `TicketSla`'s actual
      response/resolution timestamps, not its target).
- [x] Angular `features/dashboard/` page (`/dashboard`, manager/admin-only via
      `managerGuard`): stat tiles (open tickets, SLA compliance %, breached count, avg
      first response, avg resolution) and two horizontal bar lists (tickets by status,
      open tickets by priority), colored consistently with the existing status/priority
      badges. Linked from the nav alongside "SLA settings".
- [x] File attachments: `TicketAttachment` now stores the uploaded bytes (`content`
      `BYTEA` column, `V3__attachment_content.sql`). `POST /api/tickets/{id}/attachments`
      (multipart, field `file`, 5 MB cap enforced by both Spring's multipart limits and
      an explicit empty-file check) and `GET /api/tickets/{id}/attachments/{attachmentId}`
      (raw bytes, correct content-type/filename) share the same visibility rule as the
      ticket itself (a customer may only touch attachments on their own tickets).
      Angular: an "Attachments" section on ticket detail (upload form + list with a
      download link that fetches the blob through the authenticated `HttpClient` — a
      plain `<a href>` would miss the Basic-auth interceptor — then triggers a browser
      download via an object URL).
- [x] Richer audit trail: no new work needed here — `TicketService.update` already
      records every changed field (status/title/description/priority/category/team/
      assignee) as its own activity entry, and `SlaMonitorScheduler` already records
      `SLA_BREACHED`/`ESCALATED` entries; attachment upload now adds an
      `ATTACHMENT_ADDED` entry alongside them.
- [x] Manually verified against the real backend: dashboard aggregates match a hand
      computation off the seed data (checked via `curl`), role checks (`403` for
      customer on `/api/dashboard`, `403` for a customer touching another customer's
      attachment, `200` for the owner), the 5 MB/empty-file upload rejections, and the
      full UI flow through a headless browser (dashboard page, ticket-detail upload →
      activity log entry → download round-trips the exact bytes).
- Refreshed every screenshot in `docs/screenshots/` (the old set predated the SLA
  column/card and the nav links entirely) and added dashboard + SLA-settings shots that
  didn't exist before, ahead of the Phase 4 "screenshot refresh" item since the ticket
  detail page changed enough this session to make the old ones misleading.

### Phase 4 — Polish & demo readiness ✅ done (this session)
- [x] Accessibility/UI polish pass: a skip-to-content link and a global
      `:focus-visible` outline (`styles.scss`) so keyboard focus is always visible;
      ticket list rows are keyboard-operable (`role="link"`, `tabindex="0"`,
      `Enter`/`Space` open the ticket via `Router.navigate` — previously the `[routerLink]`
      was on the `<tr>` itself, which only responds to mouse clicks) instead of
      mouse-only; the ticket list's search box and status/priority `<select>`s and the
      SLA settings table's number/checkbox inputs now carry `aria-label`s (they had no
      programmatic label before, only table-header proximity); the dashboard's stat
      tiles are a semantic `<dl>`/`role="list"` with an `aria-label` per tile, and both
      bar charts are `role="list"`/`role="listitem"` with a keyboard-focusable,
      `aria-label`ed row per bar (previously color + an unfocusable `title` tooltip
      only). Verified with a scripted Playwright pass against the real backend: skip
      link is the first tab stop, ticket rows open via `Enter` from the keyboard, and
      every new `aria-label`/role is present in the live DOM.
- [ ] End-to-end flow test across backend + frontend (owned by the tester agent; not
      this session's job).
- Known limitation (blocked, not attempted): the seed-data generator was not expanded
  to a larger dataset. `SeedDataLoaderTest` (a locked test file this session may not
  edit) asserts exact counts — `teamRepository.count()==2`,
  `categoryRepository.count()==3`, `appUserRepository.count()==6`,
  `ticketRepository.count()==5` — so growing the ticket count the way this file
  previously suggested ("20-30 instead of 5") would fail that test. Filed as a dispute
  (`disputes.md` in the pipeline's state directory) rather than editing the test.
  Resolving this needs either relaxing those assertions to range checks or a deliberate
  decision to keep the small, hand-verifiable dataset; the dashboard/pagination both
  work correctly with 5 tickets, they just don't visually show much variety.

## Where to resume

All four phases are complete and the full test suite (154 backend / 109 frontend) is
green. The only open item is the seed-data dataset size — see the known limitation
above and `disputes.md` — which needs a decision on the locked `SeedDataLoaderTest`
assertions before it can move. A future session could also add the end-to-end
backend+frontend flow test (tester-owned) and, if the seed data question is resolved,
revisit the dashboard/pagination screenshots with a richer dataset.

STATUS: COMPLETE
