# Support Ticket Desk

![CI](https://github.com/tenalisriharsha/support-ticket-desk/actions/workflows/ci.yml/badge.svg)

A helpdesk application for customers and support teams: customers raise tickets, agents
and managers triage, assign, comment and resolve them, and every change is tracked in an
activity log. The backend is a Spring Boot 4 REST API on Java 21; the frontend is an
Angular 22 single-page app built with Signal Forms and `httpResource`.

Tickets carry a status (new, open, pending customer, resolved, closed), a priority, a
category, an assignee and team, public and internal comments, and a full audit trail.
Role-based access (customer / agent / manager / admin) is enforced end to end: customers
only ever see their own tickets and can never see or write internal notes. Concurrent
edits are protected with optimistic locking.

Every ticket is tracked against an SLA: a business-hours-aware first-response and
resolution countdown (paused automatically while a ticket is waiting on the customer),
with manager-editable targets per priority and escalation rules — raise the priority,
reassign to the team's lead, or just flag it — that fire the first time either target is
breached. Customers and staff can attach files to a ticket, and a manager dashboard
summarizes open ticket counts, SLA compliance, and average response/resolution times
across the whole desk.

## Quick start

Requirements: Java 21, Node.js 20+, npm. No Docker or external database needed — the
backend runs on an in-memory H2 database and seeds itself with demo data.

**1. Start the API** (runs on `http://localhost:8080`):

```bash
cd backend
./mvnw spring-boot:run
```

**2. Start the web app** (runs on `http://localhost:4200`), in a second terminal:

```bash
cd frontend
npm install
npm start
```

**3. Open `http://localhost:4200`** and sign in with one of the seeded demo accounts:

| Role     | Email                        | Password     |
|----------|-------------------------------|--------------|
| Customer | `customer@supportdesk.test`   | `customer123`|
| Agent    | `agent@supportdesk.test`      | `agent123`   |
| Manager  | `manager@supportdesk.test`    | `manager123` |
| Admin    | `admin@supportdesk.test`      | `admin123`   |

The database resets every time the backend restarts, so feel free to experiment.

## Preview

| | |
|---|---|
| **Sign in** | **Ticket list** (filters, pagination, live SLA column) |
| ![Login](docs/screenshots/01-login.png) | ![Ticket list](docs/screenshots/02-ticket-list.png) |
| **New ticket** (Signal Forms) | **Ticket detail — agent/manager view** (SLA card, attachments) |
| ![New ticket](docs/screenshots/03-ticket-create.png) | ![Ticket detail agent view](docs/screenshots/04-ticket-detail-agent.png) |
| **Ticket detail — customer view** (internal notes hidden) | **Manager dashboard** (status/priority breakdown, SLA compliance) |
| ![Ticket detail customer view](docs/screenshots/05-ticket-detail-customer.png) | ![Dashboard](docs/screenshots/06-dashboard.png) |
| **SLA settings** (policies + escalation rules) | **API docs** (OpenAPI / Swagger UI) |
| ![SLA settings](docs/screenshots/07-sla-settings.png) | ![API docs](docs/screenshots/08-api-docs.png) |

## Features (Phase 1)

- **Ticket lifecycle** — create, list (paginated, filterable by status/priority/category
  /assignee/team, free-text search), view, and update tickets.
- **Role-based visibility** — customers see and act on only their own tickets; agents,
  managers and admins see and manage everything.
- **Comments with internal notes** — agents/managers/admins can leave notes customers
  never see; customers can only post public comments.
- **Activity log** — every create/update/comment is recorded and shown on the ticket.
- **Optimistic locking** — concurrent edits are detected via a `version` field; a stale
  update returns `409 Conflict` and the UI reloads the latest state.
- **OpenAPI docs** — full interactive API reference at `/swagger-ui/index.html`.
- **Seeded demo data** — teams, categories, one user per role, and a handful of tickets
  with comments load automatically on startup.

## Features (Phase 2 — SLA engine)

- **Business-hours SLA countdowns** — every ticket gets a first-response and a
  resolution due date, computed against a fixed Mon–Fri 09:00–17:00 UTC calendar from
  the SLA policy in effect for its priority at creation time. Later policy edits only
  affect tickets created afterwards.
- **Automatic pause/resume** — the clock pauses while a ticket is `PENDING_CUSTOMER` and
  resumes (shifting both due dates forward by the paused business time) once it leaves
  that status.
- **Live status** — each metric reports `ON_TRACK`, `WARNING` (inside the configured
  warning window before the due date), `PAUSED`, `BREACHED`, or `MET`; a breach is
  permanent once recorded, even if the ticket later moves on.
- **Escalation rules** — one rule per priority (manager/admin-editable): raise the
  ticket's priority, reassign it to the team's lead, and/or just flag it, applied once
  the first time either SLA metric breaches. A background job checks for breaches
  every minute; breaching also happens live the moment you view/update a ticket.
- **SLA settings page** — managers and admins edit policies and escalation rules per
  priority from `/sla-settings` (Signal Forms, optimistic locking).

## Features (Phase 3 — dashboard and attachments)

- **Manager dashboard** (`/dashboard`, manager/admin only) — open ticket count, ticket
  counts by status and by priority (open tickets only), SLA compliance rate, the number
  of breached SLAs, and average first-response/resolution time in business minutes.
  Figures are computed live from the same SLA data the ticket detail page shows, so the
  dashboard never drifts from what an individual ticket reports.
- **File attachments** — customers and staff can attach a file (up to 5 MB) to any
  ticket they can view, and download any attachment on it; uploads and downloads are
  recorded in the ticket's activity log.
- **Richer activity log** — every field changed on an update (status, priority, title,
  description, category, team, assignee), SLA breaches, and escalations are each
  recorded as their own activity entry, alongside ticket creation, comments, and
  attachment uploads.

## Features (Phase 4 — accessibility)

- **Keyboard navigation** — a skip-to-content link, a visible focus outline on every
  interactive element, and keyboard-operable ticket rows (`Tab` to a row, `Enter`/`Space`
  to open it) instead of a mouse-only click target.
- **Screen reader support** — the ticket list's search/filter controls and the SLA
  settings table's inputs are labeled; the dashboard's stat tiles and status/priority
  bar charts expose list/listitem roles and descriptive `aria-label`s so a screen reader
  announces the same counts a sighted user sees.

See [PROGRESS.md](PROGRESS.md) for the full phase-by-phase history and what's next.

## Architecture

```
support-ticket-desk/
├── backend/   Spring Boot 4 (Java 21) REST API — see backend/src/main/java/com/supportdesk/backend/
└── frontend/  Angular 22 web app               — see frontend/src/app/
```

**Backend**: Spring Boot 4.2, Spring Security (HTTP Basic, stateless, role-based
authorization), Spring Data JPA + Hibernate, Flyway migrations (Postgres-compatible SQL,
run against H2 for local/dev and in tests), springdoc-openapi, virtual threads enabled.

**Frontend**: Angular 22 with Signal Forms (`@angular/forms/signals`) for the login,
ticket-create, ticket-edit and SLA settings forms; `httpResource` for reactive data
loading; signals for local UI state (including live-updating relative-time and SLA
countdown labels); lazy-loaded ticket, dashboard and SLA-settings routes; a functional
auth interceptor, an authentication route guard, and a manager/admin-only route guard.

The SLA engine lives in `backend/src/main/java/com/supportdesk/backend/sla/`
(`BusinessHoursCalendar`, `SlaService`, `SlaMonitorScheduler`) alongside the
`SlaPolicy`/`EscalationRule`/`TicketSla` entities in `domain/`. See
[PROGRESS.md](PROGRESS.md) for the full package layout and design notes.

Full architecture notes, the domain model, and the phase-by-phase build plan live in
[PROGRESS.md](PROGRESS.md).

## API reference

Base URL: `http://localhost:8080`. Authentication is HTTP Basic (`Authorization: Basic
base64(email:password)`) using the seeded demo accounts above.

| Method | Path | Notes |
|---|---|---|
| `GET` | `/api/tickets` | Paginated list. Query params: `status`, `priority`, `categoryId`, `assigneeId`, `teamId`, `search`, `page`, `size`, `sort`. Customers only ever see their own tickets regardless of filters. Each ticket includes its live `sla` summary. |
| `GET` | `/api/tickets/{id}` | Ticket detail with comments, attachments, activity, and `sla` summary. `403` if a customer requests a ticket that isn't theirs. |
| `POST` | `/api/tickets` | Create a ticket: `{ title, description, priority, categoryId }`. |
| `PUT` | `/api/tickets/{id}` | Full update: `{ title, description, status, priority, categoryId, assigneeId, teamId, version }`. Requires agent/manager/admin. `409` if `version` is stale. |
| `POST` | `/api/tickets/{id}/comments` | Add a comment: `{ body, internal }`. Only agents/managers/admins may set `internal: true`. The first non-customer comment on a ticket records its first-response time. |
| `POST` | `/api/tickets/{id}/attachments` | Upload a file attachment (`multipart/form-data`, field `file`, max 5 MB). Customers may only attach to their own tickets. |
| `GET` | `/api/tickets/{id}/attachments/{attachmentId}` | Download an attachment's raw bytes with its original filename and content type. Same visibility rules as the ticket itself. |
| `GET` | `/api/categories` / `/api/teams` / `/api/agents` | Lookup lists for dropdowns. |
| `GET` | `/api/me` | The authenticated user's profile. |
| `GET` | `/api/sla-policies` | List the 4 SLA policies (one per priority). Requires agent/manager/admin. |
| `PUT` | `/api/sla-policies/{priority}` | Update a policy: `{ firstResponseMinutes, resolutionMinutes, warningThresholdPercent, version }`. Requires manager/admin. `409` if `version` is stale. |
| `GET` | `/api/escalation-rules` | List the 4 escalation rules (one per priority). Requires agent/manager/admin. |
| `PUT` | `/api/escalation-rules/{priority}` | Update a rule: `{ enabled, raisePriorityOnBreach, reassignToTeamLeadOnBreach, notifyTeamLeadOnBreach, version }`. Requires manager/admin. `409` if `version` is stale. |
| `GET` | `/api/dashboard` | Open ticket counts by status/priority, SLA compliance rate, breach count, and average first-response/resolution business minutes. Requires manager/admin. |
| `GET` | `/v3/api-docs`, `/swagger-ui/index.html` | OpenAPI document and interactive docs. |
| `GET` | `/actuator/health` | Health check (unauthenticated). |

Validation errors return `400` with a `fieldErrors` map; not-found returns `404`;
forbidden actions return `403` — all as a consistent `ApiError` JSON body.

## Tech stack

Java 21 · Spring Boot 4.2 · Spring Security · Spring Data JPA · Flyway · H2 ·
springdoc-openapi · Angular 22 · Signal Forms · RxJS · TypeScript

## Status

Phase 1 (project scaffold and core ticket/comment/activity functionality), Phase 2 (the
SLA engine: business-hours countdowns, pause/resume, escalation rules), Phase 3 (the
manager dashboard and file attachments), and Phase 4 (an accessibility pass: keyboard
navigation, focus management, and ARIA labeling) are complete. See
[PROGRESS.md](PROGRESS.md) for the full phase-by-phase history, and
[DAILY_REPORT.md](DAILY_REPORT.md) for a summary of what was built and known
limitations.

## License

MIT — see [LICENSE](LICENSE).
