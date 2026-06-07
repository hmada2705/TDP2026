# IssueFlow (Spring Boot) — Implementation Plan

## Context
This is the TDP 2026 home assignment: build a RESTful backend ("IssueFlow" — a ticket
tracker) on top of the provided `issueflow-java` Spring Boot 3 skeleton. The skeleton
currently contains only `IssueFlowApplication`, a placeholder `schema.sql`/`data.sql`
(a dummy `task` table that must be removed), `pom.xml` (web, data-jpa, validation,
postgres, lombok, commons-csv, h2-for-tests), `compose.yml` (Postgres), and
`application.yaml` pointing at that Postgres instance with `ddl-auto: update` and
`sql.init.mode: always`.

The grading contract is the **README.md API table** (per the requirements PDF: "Use the
API table in README.md as your implementation contract"), with the PDF
(`TDP_issueflow_requirements.pdf`) supplying the *business rules* behind each endpoint
(validation constraints, lifecycle rules, concurrency rules, audit rules, escalation
rules, auto-assignment rules, etc.). The goal of this plan is to lay out the full
architecture and feature-by-feature workflow so implementation can proceed directly
against it, plus the required submission artifacts (`run.md`, `prompts.md`, AI
instructions/skills).

Two README quirks that override the more "RESTful-sounding" PDF phrasing (README wins,
since it's the contract):
- User update is `POST /users/update/:userId` (not PATCH).
- Tickets-by-project is `GET /tickets?projectId=:projectId` (query param, not nested path).

---

## 1. High-Level Architecture
Layered, feature-sliced Spring Boot app:

`Controller (REST, validation) → Service (business rules, transactions, audit calls) → Repository (Spring Data JPA) → PostgreSQL`

Cross-cutting: a JWT authentication filter chain (Spring Security, stateless), a global
exception handler producing structured error JSON, an explicit `AuditLogService` invoked
from every state-changing service method, and a `@Scheduled` job for due-date escalation.

## 2. Package Layout (under `com.att.tdp.issueflow`)
```
config/      SecurityConfig, SchedulingConfig, JacksonConfig
security/    JwtService, JwtAuthFilter, CustomUserDetailsService, RevokedToken (+repo)
common/      GlobalExceptionHandler, ApiError, NotFoundException, ConflictException,
             BusinessRuleException, PageResponse<T>
audit/       AuditLog (+repo/service/controller), AuditAction/AuditEntityType/Actor enums
user/        User, Role, UserRepository/Service/Controller, DTOs
auth/        AuthController, LoginRequest/Response, MeResponse
project/     Project, ProjectRepository/Service/Controller, DTOs
ticket/      Ticket, Status/Priority/Type enums, TicketDependency, TicketRepository/
             Service/Controller, DTOs, EscalationScheduler, AutoAssignmentService,
             TicketCsvExportService, TicketCsvImportService
comment/     Comment, CommentMention, repos/service/controller, DTOs, MentionParser
attachment/  Attachment, AttachmentRepository/Service/Controller, FileStorageService
```
This mirrors common Spring Boot vertical-slice conventions and keeps each feature's
entity/DTO/service/controller together for easy navigation/grading.

## 3. Data Model
Replace the dummy `task` table. Recommended approach: model with **JPA entities**, keep
`ddl-auto: update` for convenience, and trim `schema.sql`/`data.sql` to either nothing
(disable `sql.init.mode`) or a small seed (e.g. one ADMIN user) for manual testing.

| Table | Key columns |
|---|---|
| `users` | id, username (unique), email (unique), full_name, role (`ADMIN`/`DEVELOPER`), password_hash, created_at *(tie-break for auto-assignment)* |
| `projects` | id, name, description, owner_id→users, deleted_at (nullable, soft delete), created_at/updated_at |
| `tickets` | id, title, description, status, priority, type, project_id→projects, assignee_id→users (nullable), due_date (nullable), is_overdue (bool, default false), **version (optimistic lock)**, deleted_at (nullable), created_at/updated_at |
| `ticket_dependencies` | id, ticket_id→tickets, blocked_by_id→tickets, unique(ticket_id, blocked_by_id) |
| `comments` | id, ticket_id→tickets, author_id→users, content, **version (optimistic lock)**, created_at/updated_at |
| `comment_mentions` | id, comment_id→comments, user_id→users, unique(comment_id, user_id) |
| `attachments` | id, ticket_id→tickets, filename, content_type, size_bytes, storage_path, created_at |
| `audit_logs` | id, action, entity_type, entity_id, performed_by (nullable→users), actor (`USER`/`SYSTEM`), details (text, nullable), timestamp — append only, no update/delete |
| `revoked_tokens` | jti (PK), expires_at — JWT logout deny-list |

**Note (assumption):** the PDF lists no `password` field for user registration, yet
`/auth/login` requires one. Plan: add an optional `password` to the create-user
request/entity (BCrypt-hashed via `spring-security-crypto`), document this explicitly as
an assumption in `prompts.md`/`run.md` since the README's example bodies omit it.

## 4. Security & Authentication
- Add `spring-boot-starter-security` and a JWT library (`io.jsonwebtoken:jjwt-api/-impl/-jackson`) to `pom.xml` (not currently present).
- Stateless `SecurityFilterChain`: permit `POST /auth/login`; require a valid Bearer JWT
  everywhere else; method/role-based access (`@PreAuthorize`/route matchers) for
  ADMIN-only endpoints (`/tickets/deleted`, `/projects/deleted`, `*/restore`).
- `JwtService`: signs/parses HS256 tokens carrying `sub`(userId), `username`, `role`,
  `jti`, `exp`.
- `JwtAuthFilter`: extracts Bearer token → validates signature/expiry → checks `jti`
  against `revoked_tokens` deny-list → populates `SecurityContext`.
- `POST /auth/login`: authenticate username/password (BCrypt compare) → issue JWT,
  return `{ accessToken, tokenType: "Bearer", expiresIn }`.
- `POST /auth/logout`: decode current token's `jti`+`exp`, persist to `revoked_tokens`
  (server-side deny-list, satisfies the PDF's either/or requirement, survives restarts).
- `GET /auth/me`: returns the authenticated principal's user profile.

## 5. Feature Designs

### 5.1 Users (`/users`)
Standard CRUD via `UserService`/`UserRepository`. Validation: `role` constrained to
`ADMIN`/`DEVELOPER` (enum + `@Pattern`/custom validator on the DTO so invalid values
produce a 400 with a clear message, per PDF §4.1). Update endpoint matches README's
`POST /users/update/:userId` updating only `fullName`/`role`. Every create/update/delete
emits an `AuditLogService.record(...)` call.

### 5.2 Projects (`/projects`)
CRUD + soft delete. `deleted_at` timestamp column; default repository queries filter
`deleted_at IS NULL` (e.g., `@Where` or explicit `findAllActive...` queries). `DELETE
/projects/:id` sets `deleted_at = now()`; `GET /projects/deleted` (ADMIN only) lists
soft-deleted; `POST /projects/:id/restore` (ADMIN only) clears `deleted_at`.

### 5.3 Tickets (`/tickets`) — core lifecycle
- **Validation**: `status`∈{TODO,IN_PROGRESS,IN_REVIEW,DONE}, `priority`∈{LOW,MEDIUM,
  HIGH,CRITICAL}, `type`∈{BUG,FEATURE,TECHNICAL}; `projectId` must reference an existing
  (non-deleted) project; `assigneeId` if present must reference an existing user.
- **Status lifecycle**: enforce forward-only transitions via an ordinal/index check
  (`TODO(0) < IN_PROGRESS(1) < IN_REVIEW(2) < DONE(3)`); reject backward moves and any
  update once `status == DONE` with a `BusinessRuleException` → 409/422.
- **Concurrency control** ("can't be updated simultaneously"): add `@Version` (JPA
  optimistic locking) to `Ticket`. A conflicting concurrent PATCH triggers
  `ObjectOptimisticLockingFailureException`, mapped by `GlobalExceptionHandler` to
  `409 Conflict` with an informative message.
- `GET /tickets?projectId=` lists active (non-deleted) tickets for a project.
- `DELETE /tickets/:id` → soft delete (`deleted_at`); `GET /tickets/deleted?projectId=`
  and `POST /tickets/:id/restore` are ADMIN-only, mirroring projects.

### 5.4 Ticket Dependencies (`/tickets/:id/dependencies`)
`TicketDependency(ticket_id, blocked_by_id)`. On add: validate both tickets exist and
share the same `projectId` (else 400/404). On `DONE` transition: query unresolved
blockers (`blocked_by.status != DONE`); if any exist, reject the transition with a clear
business-rule error. List/remove are simple repository lookups.

### 5.5 Auto-Scheduling Escalation (`EscalationScheduler`, §3.7)
A `@Scheduled(fixedRateString = "${issueflow.escalation.interval-ms}")` job (interval
configurable in `application.yaml`) that:
1. Selects tickets where `due_date < now()`, `status != DONE`, `deleted_at IS NULL`.
2. If `priority != CRITICAL`: bump one level (LOW→MEDIUM→HIGH→CRITICAL); leave
   `is_overdue = false`.
3. If `priority == CRITICAL` (still overdue): set `is_overdue = true` (idempotent — no
   further escalation).
4. Each change is recorded in the audit log (`actor=SYSTEM`, e.g. `AUTO_ESCALATE`).
- A **manual** priority change via `PATCH /tickets/:id` clears `is_overdue=false` so the
  next cycle re-evaluates from the new priority (per PDF constraint).
- Escalation never touches `status`.
- *(Read literally from the PDF: `is_overdue` only flips to `true` once the ticket is
  CRITICAL **and** still overdue — not for every overdue ticket. This will be called out
  as an explicit interpretation in `prompts.md`/`run.md` in case of ambiguity.)*

### 5.6 Auto-Assignment by Workload (`AutoAssignmentService`, §3.8)
On `POST /tickets` with no `assigneeId`:
1. Load all `DEVELOPER` users (see assumption below on "linked to project").
2. For each, count `non-DONE` tickets in the same project assigned to them.
3. Pick the minimum; ties broken by `created_at`/`id` (oldest registrant first).
4. If no developers exist, persist with `assigneeId = null` (no error).
5. Record an audit entry `actor=SYSTEM, action=AUTO_ASSIGN`.
- Triggered **only** on creation (never on update); a later explicit `assigneeId` in
  `PATCH /tickets/:id` overrides it freely.
- `GET /projects/:id/workload` reuses the same counting query, returns
  `{ userId, username, openTicketCount }[]` sorted ascending.
- *(Assumption to flag: the schema has no "project membership" concept, so "DEVELOPER
  users linked to the project" is interpreted as **all DEVELOPER users in the system**
  — i.e., any developer is a candidate, with workload computed per-project. "No
  DEVELOPER users linked" effectively means no DEVELOPER users exist at all. This will
  be documented explicitly.)*

### 5.7 CSV Export / Import (`/tickets/export`, `/tickets/import`, §3.4)
Use the already-included `commons-csv` (handles comma/quote escaping correctly,
satisfying the PDF constraint without hand-rolled parsing):
- **Export**: `TicketCsvExportService` streams active tickets for a project into a CSV
  with header `id,title,description,status,priority,type,assigneeId`, served with
  `text/csv` content-type and a `Content-Disposition` filename.
- **Import**: `TicketCsvImportService` parses an uploaded multipart CSV + `projectId`
  form field, validates each row (enum values, required fields), creates valid tickets
  (going through the same creation path — including auto-assignment when `assigneeId`
  is blank), and accumulates `{ created, failed, errors: [{row, reason}] }`.

### 5.8 Comments & @Mentions (`/tickets/:id/comments`, §2.5, §3.6)
- CRUD scoped to a ticket; `authorId` must reference an existing user.
- **Concurrency** ("two users can't edit a comment at the same time"): same `@Version`
  optimistic-locking pattern as tickets → 409 on conflict.
- **Mentions**: `MentionParser` extracts `@username` tokens via a case-insensitive regex,
  resolves to existing users, and persists rows in `comment_mentions`. On create: insert
  all matches. On update: diff old vs. new mention sets — add new, delete removed (per
  PDF §3.6). Every comment response embeds `mentionedUsers: [{id, username, fullName}]`.
- `GET /users/:userId/mentions` returns paginated comments where the user was mentioned,
  newest first (`{ data, total, page }` per README).

### 5.9 Attachments (`/tickets/:id/attachments`, §3.3)
- `AttachmentService` validates `Content-Type` against the allow-list
  (`image/png`, `image/jpeg`, `application/pdf`, `text/plain`) and size (≤10MB — already
  enforced at the Spring multipart layer via `application.yaml`, double-checked in
  service for a clean error message). Rejects with a clear 400 otherwise.
- `FileStorageService`: stores the file on local disk under a configurable directory
  (simplest, no extra infra) and persists metadata
  (`filename`, `contentType`, `sizeBytes`, `storagePath`) in `attachments`.
- Delete removes both the DB row and the stored file.

### 5.10 Audit Log (`/audit-logs`, §3.1)
- `AuditLogService.record(action, entityType, entityId, actor, performedBy, details)`
  is invoked **explicitly at the end of every state-changing service method** — both
  user-triggered (CREATE/UPDATE/DELETE/RESTORE/LOGIN/LOGOUT) and system-triggered
  (`AUTO_ASSIGN`, `AUTO_ESCALATE`). Explicit calls (vs. AOP) keep what's logged obvious
  and easy to verify/grade.
- Read-only `GET /audit-logs` supports optional filters `entityType`, `entityId`,
  `action`, `actor` — implemented with JPA `Specification`s or conditional repository
  queries (no update/delete endpoints — append-only).

## 6. Cross-Cutting Concerns
- **Validation**: Bean Validation (`@NotBlank`, `@Email`, `@Pattern`/enum validators) on
  request DTOs; invalid enum values, missing required fields, and bad references
  (non-existent `projectId`/`assigneeId`/`authorId`) all produce 400 with a clear,
  field-level message (PDF §4.1).
- **GlobalExceptionHandler** (`@RestControllerAdvice`) maps:
  - `MethodArgumentNotValidException`/`ConstraintViolationException` → 400
  - `NotFoundException` (custom) → 404
  - `BusinessRuleException` (e.g., backward status transition, editing a DONE ticket,
    unresolved blockers) → 409/422
  - `ObjectOptimisticLockingFailureException` → 409 ("resource was modified concurrently")
  - Fallback → 500 with a generic safe message
  - All produce a consistent `ApiError { timestamp, status, error, message, path }`.

## 7. Testing Strategy (PDF §4.3)
- **Unit tests** (Mockito): ticket lifecycle/transition rules, DONE-immutability,
  dependency-blocking logic, auto-assignment tie-breaking, escalation state machine,
  mention parsing/diffing, CSV import validation edge cases (quotes/commas).
- **Integration/slice tests** (`@SpringBootTest` + `MockMvc`, H2 already in `pom.xml`
  for the test scope, or Testcontainers-Postgres if preferred): controller contract
  tests against the README shapes, JWT auth flow (login → authorized request → logout
  → token rejected), role-gated ADMIN endpoints, and a concurrency test asserting two
  simultaneous ticket/comment updates yield a 409.

## 8. Required Submission Artifacts
- **`run.md`**: exact steps — install deps (`./mvnw -v`/JDK 21), `docker compose up -d`
  (start Postgres via the provided `compose.yml`), `./mvnw clean package`,
  `./mvnw spring-boot:run` / run the jar, `./mvnw test`.
- **`prompts.md`**: log of the main prompts/interactions with the AI agent, **explicitly
  naming the model used** (per PDF §4.5 — this conversation uses Claude Sonnet 4.6),
  plus a summary of what was AI-assisted vs. hand-written/reviewed.
- **Instructions/skills/plan files**: commit this plan and any Claude instruction files
  used, alongside the code, per the PDF's explicit requirement to include them.
- Update `schema.sql`/`data.sql` (remove the placeholder `task` table; either empty them
  or seed a minimal ADMIN user + sample data for manual testing) and `README.md`
  stays as the contract (no changes needed there).

## 9. Verification
- `docker compose up -d` → `./mvnw spring-boot:run` → exercise the golden paths with
  curl/Postman: register user → login → create project → create ticket (verify
  auto-assignment & validation) → comment with `@mention` → escalate via due date →
  export/import CSV → soft-delete/restore as ADMIN → check `/audit-logs` reflects every
  action.
- `./mvnw test` for the full suite (unit + integration).
