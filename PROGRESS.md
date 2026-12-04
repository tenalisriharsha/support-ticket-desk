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
│       ├── domain/        JPA entities + enums (Ticket, AppUser, Team, Category, ...)
│       ├── repository/    Spring Data repositories + Specification-based filtering
│       ├── service/       Transactional business logic (TicketService, CommentService, ...)
│       ├── web/           REST controllers, DTOs, mapper
│       ├── security/      Spring Security config, UserDetailsService, current-user helper
│       ├── config/        Clock bean, OpenAPI config, demo seed data loader
│       └── exception/     Global exception handling -> structured ApiError responses
│   └── src/main/resources/db/migration/   Flyway migrations (Postgres-compatible SQL, runs on H2)
└── frontend/  Angular 22 web app
    └── src/app/
        ├── core/          AuthService (signals), interceptor, guard, API services, models
        ├── features/
        │   ├── auth/      Login (Signal Forms)
        │   └── tickets/   List / create / detail (Signal Forms, httpResource, signals)
        └── shared/        Status/priority badges, live-updating relative-time component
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

### Phase 2 — SLA engine (next session)
- [ ] `SlaPolicy` entity (per priority: first-response target, resolution target).
- [ ] Business-hours calendar + pause rules (e.g. while `PENDING_CUSTOMER`).
- [ ] Scheduled job computing live countdowns, warning thresholds, breach recording.
- [ ] Escalation rules (reassign / raise priority / notify team lead), editable by managers.
- [ ] JUnit 5 + Spring test slices for the SLA engine, including time-travel tests against
      the injectable `Clock`.
- [ ] Angular: live SLA countdown timers on ticket list/detail, escalation rule editor
      (Signal Forms).

### Phase 3 — Manager dashboard & deeper auditing (future session)
- [ ] Dashboard: open tickets by status/priority, SLA compliance, breach counts, average
      first-response/resolution times.
- [ ] Richer audit trail coverage (assignment history, SLA events) surfaced in the UI.
- [ ] Attachment upload flow (metadata already modeled in Phase 1).

### Phase 4 — Polish & demo readiness (future session)
- [ ] End-to-end flow test across backend + frontend.
- [ ] Seed-data generator refinement for a larger, more realistic demo dataset.
- [ ] Accessibility/UI polish, final README preview screenshots refresh.

## Where to resume

Start Phase 2: add the `SlaPolicy` domain/migration, the business-hours calendar
abstraction, and the scheduled countdown job in `backend/src/main/java/com/supportdesk/backend/`
(a new `sla` package alongside `domain`/`service`). Reuse the existing `Clock` bean
(`config/ClockConfig`) for all time math so the time-travel tests the tester will write
can inject a fixed/controllable clock. Extend `TicketDetailDto` with an SLA summary once
the entity exists, and add the live countdown component in
`frontend/src/app/shared/` next to `relative-time.component.ts`, which already
establishes the signal + interval pattern it will reuse.

STATUS: IN_PROGRESS
