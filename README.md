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
edits are protected with optimistic locking. An SLA engine with business-hours
countdowns and escalation rules, plus a manager dashboard, are planned for upcoming
phases — see [PROGRESS.md](PROGRESS.md) for the full roadmap.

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
| **Sign in** | **Ticket list** (filters, pagination) |
| ![Login](docs/screenshots/01-login.png) | ![Ticket list](docs/screenshots/02-ticket-list.png) |
| **New ticket** (Signal Forms) | **Ticket detail — agent view** |
| ![New ticket](docs/screenshots/03-ticket-create.png) | ![Ticket detail agent view](docs/screenshots/04-ticket-detail-agent.png) |
| **Ticket detail — customer view** (internal notes hidden) | **API docs** (OpenAPI / Swagger UI) |
| ![Ticket detail customer view](docs/screenshots/05-ticket-detail-customer.png) | ![API docs](docs/screenshots/06-api-docs.png) |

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

See [PROGRESS.md](PROGRESS.md) for the SLA engine, escalation rules, and manager
dashboard planned for later phases.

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
ticket-create and ticket-edit forms; `httpResource` for reactive data loading; signals
for local UI state; lazy-loaded ticket routes; a functional auth interceptor and route
guard.

Full architecture notes, the domain model, and the phase-by-phase build plan live in
[PROGRESS.md](PROGRESS.md).

## API reference

Base URL: `http://localhost:8080`. Authentication is HTTP Basic (`Authorization: Basic
base64(email:password)`) using the seeded demo accounts above.

| Method | Path | Notes |
|---|---|---|
| `GET` | `/api/tickets` | Paginated list. Query params: `status`, `priority`, `categoryId`, `assigneeId`, `teamId`, `search`, `page`, `size`, `sort`. Customers only ever see their own tickets regardless of filters. |
| `GET` | `/api/tickets/{id}` | Ticket detail with comments, attachments, activity. `403` if a customer requests a ticket that isn't theirs. |
| `POST` | `/api/tickets` | Create a ticket: `{ title, description, priority, categoryId }`. |
| `PUT` | `/api/tickets/{id}` | Full update: `{ title, description, status, priority, categoryId, assigneeId, teamId, version }`. Requires agent/manager/admin. `409` if `version` is stale. |
| `POST` | `/api/tickets/{id}/comments` | Add a comment: `{ body, internal }`. Only agents/managers/admins may set `internal: true`. |
| `GET` | `/api/categories` / `/api/teams` / `/api/agents` | Lookup lists for dropdowns. |
| `GET` | `/api/me` | The authenticated user's profile. |
| `GET` | `/v3/api-docs`, `/swagger-ui/index.html` | OpenAPI document and interactive docs. |
| `GET` | `/actuator/health` | Health check (unauthenticated). |

Validation errors return `400` with a `fieldErrors` map; not-found returns `404`;
forbidden actions return `403` — all as a consistent `ApiError` JSON body.

## Tech stack

Java 21 · Spring Boot 4.2 · Spring Security · Spring Data JPA · Flyway · H2 ·
springdoc-openapi · Angular 22 · Signal Forms · RxJS · TypeScript

## Status

Phase 1 (project scaffold and core ticket/comment/activity functionality) is complete.
See [PROGRESS.md](PROGRESS.md) for the full phase-by-phase history and what's next.

## License

MIT — see [LICENSE](LICENSE).
