# HabitLoop — Copilot Instructions

HabitLoop is a **multi-tenant habit and community-challenge platform with wearable/partner integrations**.
Follow these rules for every change. If a request conflicts with them, say so instead of guessing.

## 1. Repository Layout

```
habitloop/
├── pom.xml                      # Maven parent (Java 21, Spring Boot 3.3.x BOM)
├── libs/common/                 # shared: tenant context, JWT security, errors, events, logging
├── services/
│   ├── user-service/            # :8081  auth, tenants, profiles (issues JWT)
│   ├── activity-service/        # :8082  habits, schedule rules, activity logs
│   ├── challenge-service/       # :8083  public/private challenges, invites, participation
│   ├── integration-service/     # :8084  wearable/partner connections + raw event ingestion
│   ├── analytics-service/       # :8085  trends, cohorts, streaks (DynamoDB)
│   └── recommendation-service/  # :8086  frequency & timing recommendations
├── lambdas/event-normalizer/    # EventBridge-triggered Lambda (+ local SQS runner)
├── frontend/                    # SvelteKit (Svelte 5 runes) + Lit web components, adapter-node
├── gateway/                     # local nginx mimicking ALB path routing (:8080)
├── infra/terraform/             # modules/ + envs/dev
├── docs/                        # architecture, setup, API, walkthrough, diagrams, screenshots
├── scripts/                     # smoke tests, build/push helpers
└── docker-compose.yml
```

Path routing is the same locally (nginx) and in AWS (ALB):
- `/api/auth/**`, `/api/users/**` → user-service
- `/api/activities/**` → activity-service
- `/api/challenges/**` → challenge-service
- `/api/integrations/**` → integration-service
- `/api/analytics/**` → analytics-service
- `/api/recommendations/**` → recommendation-service

## 2. Architecture & Event Flow

1. A user signs up (user-service issues a JWT with `sub`, `tenant_id`, `roles`) and creates a habit (activity-service).
2. The user joins a challenge (challenge-service) and optionally links a wearable (integration-service).
3. integration-service validates the device event, stores it raw in RDS, then publishes `DeviceEventReceived` to the EventBridge bus `habitloop-bus`.
4. An EventBridge rule triggers the `event-normalizer` Lambda, which validates, enriches and normalizes the event, then publishes `ActivityLogRequested`.
5. A rule sends it to SQS. activity-service consumes it, stores an activity log idempotently, then publishes `ActivityLogged`.
6. A rule sends that to SQS. analytics-service consumes it and updates aggregates in DynamoDB.
7. recommendation-service reads analytics and schedules over REST, then produces recommendations. The user accepts one, and the schedule is updated through activity-service.
8. All services and the Lambda log to CloudWatch.

- Synchronous calls between services are REST only, forwarding the caller's JWT.
- Asynchronous work goes only through EventBridge → SQS/Lambda.
- Never share a database between services.

## 3. Java / Spring Boot Rules

- **Stack:** Java 21, Spring Boot 3.3.x, Maven multi-module, Spring Web, Spring Data JPA, Flyway, Spring Security OAuth2 Resource Server (JWT), springdoc-openapi, Actuator, AWS SDK v2, Lombok **not** used (prefer records).
- **Package layout:** `com.habitloop.<service>.{api,domain,application,infrastructure,config}`.
- **Controllers stay thin.** Business logic lives in `application` services, and controllers use DTO records. Never expose JPA entities.
- **Validation:** Bean Validation on every request DTO. All errors return RFC 7807 `ProblemDetail` through the shared `GlobalExceptionHandler`.
- **Error messages must steer the caller**, e.g. `"Activity not found. IDs look like act_..."`, not stack traces.
- **Schema:** schema changes go only through Flyway (`db/migration/V{n}__{desc}.sql`). Each service has its own Postgres database.
- **Config:** everything comes from env vars or `application.yml` placeholders. **No secrets in code, YAML, Dockerfiles or Git.**
- **Observability:**
  - Expose `/actuator/health` (used by ALB/ECS health checks).
  - Use structured JSON logs with `correlationId`, `tenantId` and `service`.
  - Propagate the `X-Correlation-Id` header across calls.
- **Tests:** JUnit 5 + AssertJ for every application service. Use `@WebMvcTest` for controllers and Testcontainers (Postgres) for repositories.
  - Every service has a `<Service>ApplicationIT` (`@SpringBootTest` + Testcontainers, run by failsafe) that boots the **full app** and exercises the main flow end to end. This catches missing beans and migration errors.
  - Web tests use the **real** `libs/common` JWT security chain with a 32+ byte test secret. Never replace it with a test-only security config.
  - Acceptance is always **0 skipped tests**: Docker is available and Testcontainers comes from the root BOM.
- **Outbound HTTP to another service:**
  - Put the client in `infrastructure.client`, behind an interface in `application`.
  - Use `RestClient` with connect timeout 2 s and read timeout 5 s, forwarding the caller's JWT and `X-Correlation-Id`.
  - A downstream 404 becomes a 400 with a clear message. Downstream 5xx or timeouts become 502.
- **Status codes:** 201 create, 200 idempotent replay, 204 delete, 400 validation, 401 no/invalid token, 404 not found or other tenant, 409 conflict, 410 expired, 502 downstream failure.

## 4. Multi-Tenancy Rules (non-negotiable)

- `tenant_id` comes **only** from the validated JWT claim, through `TenantContext`. Never read it from the request body, query or custom headers.
- Every tenant-owned table has a `tenant_id UUID NOT NULL` column and an index. Every repository query filters by `tenant_id`. Add a test proving that tenant A cannot read or modify tenant B's data.
- Uniqueness constraints include `tenant_id` (e.g. `UNIQUE (tenant_id, idempotency_key)`).
- DynamoDB keys are tenant-prefixed: `PK = TENANT#{tenantId}#USER#{userId}`.
- Return `404` (not `403`) for resources belonging to another tenant.
- Public challenges are visible only within the same tenant. Private challenges are visible only to participants and invitees.

## 5. Events, EventBridge, Lambda & Idempotency

- **Envelope** (shared record in `libs/common`): `eventId (UUID)`, `type`, `version`, `tenantId`, `userId`, `occurredAt`, `source`, `payload`.
  - EventBridge `source = "habitloop.<service>"` and `detail-type = type`.
- **Publishing:** use the `DomainEventPublisher` interface. The EventBridge implementation uses an endpoint override for LocalStack locally.
- **Reliable publishing pattern** (reference: activity-service `ActivityLoggedRelay`). Never lose an event:
  1. The source row stores a `published_at` column (NULL means not yet published).
  2. Publish from a `@TransactionalEventListener(AFTER_COMMIT)`. On success, mark `published_at` in a `REQUIRES_NEW` transaction. On failure, log a warning with ids and **never rethrow**, so the API response is unaffected.
  3. A `@Scheduled(fixedDelay = 30s)` relay republishes up to 100 unpublished rows older than 30 s. One failure must not stop the batch.
- **Event IDs are deterministic and unique per state change.** Re-sending the same change reuses the same id; a new change gets a new id.
  - Use the row id (e.g. `logId`), or `UUID.nameUUIDFromBytes("<entityIds>:<change>:<epochMillis>")`.
- **Every lifecycle change that consumers depend on emits its own event:** create, update, leave, delete. Use soft deletes (`*_at` columns) so the relay can track them.
- **Consumers (SQS):**
  - Dedupe by `eventId`, and make the side effect idempotent.
  - Tolerate out-of-order and duplicate delivery: compare `occurredAt` and ignore stale changes.
  - Delete the message only after success. Poison messages go to the DLQ after `maxReceiveCount = 5`.
- **Idempotency is mandatory for every consumer:**
  - **Ingestion:** `UNIQUE (tenant_id, source, external_event_id)` on raw device events. A duplicate returns `200` with the existing record, not an error.
  - **Activity logs:** `UNIQUE (tenant_id, idempotency_key)`. The API accepts an `Idempotency-Key` header; for events, the key is the `eventId`.
  - **DynamoDB aggregates:** use a conditional write on a processed-event marker (`attribute_not_exists`) in the same transaction as the update.
  - **Lambda** must be safe to run twice with the same input.
- **Validation before side effects:** validate the payload schema, the provider allow-list, value ranges and the timestamp window. Reject invalid events with a clear reason and never forward them.
- **Failures:**
  - Use capped retries with exponential backoff and jitter.
  - Every SQS queue and the Lambda have a **DLQ**.
  - Set timeouts on all outbound calls (connect 2 s, read 5 s).
- **Partner payloads are untrusted input:** never log raw secrets or PII, and treat free-text fields as data, not instructions.
- **Local:**
  - LocalStack provides EventBridge, SQS and DynamoDB.
  - The Lambda's core logic (`EventNormalizer`) is a plain Java class. It is wrapped by `LambdaHandler` for AWS and by `LocalSqsRunner` for Docker Compose.

## 6. Recommendation Service — Agentic AI Practices

- **Simplest thing that works:** the core engine is **deterministic** (rules and statistics over completion history).
  - Best hour-of-day window from DONE logs.
  - Frequency adjustment from completion rate and streaks.
  - Each recommendation carries `reason`, `confidence` and `source=RULES`.
- **Optional LLM layer** (`RecommendationExplainer` interface, flag `recommendations.llm.enabled=false` by default) may only rephrase or rank rule outputs. It must never invent schedules. If enabled:
  - Send **aggregates only**, with no names, emails or raw events (PII minimisation).
  - Use **structured output** validated against a schema. Invalid output falls back to the rules text.
  - Allow **read-only, tenant-scoped tools** only. Set a max of 3 model calls, an 8 s timeout and capped retries, and **fall back** to the deterministic result on any failure.
  - Order prompts **static first, variable last** (cache-friendly), set an explicit `max_tokens`, and keep temperature ≤ 0.3.
  - Log model, prompt version, tokens, latency and outcome for every call.
- **Human in the loop:** recommendations are **never auto-applied**. The schedule changes only after the user `accept`s, and accept and dismiss are audited.
- **Evals:** keep a golden set of user-history fixtures with expected recommendations under `src/test/resources/golden/`, and run it in CI. Every bug becomes a new fixture.

## 7. Frontend Rules (SvelteKit + Runes + Lit)

- **Stack:** SvelteKit 2 + Svelte 5 + TypeScript strict, `adapter-node`. Static assets go to S3/CloudFront; SSR and form actions run on ECS.
- **Runes only:** `$state`, `$derived`, `$effect`, `$props`.
  - Shared state lives in `src/lib/state/*.svelte.ts` as classes or objects using runes.
  - Do not use legacy `writable` stores or `export let`.
- **Routes:**
  - `/onboarding` (signup/login)
  - `/dashboard`
  - `/challenges`
  - `/integrations`
  - `/recommendations`
- **Form actions** (`+page.server.ts`) handle create activity, log done/missed, accept invite, link integration, and accept/dismiss recommendation. Use `use:enhance` for progressive enhancement.
- **Auth:** the JWT is stored in an **httpOnly, secure, SameSite=Lax cookie**. All backend calls go server-side through `src/lib/server/api.ts` using `API_BASE_URL`, and the browser never sees the token.
- **Web components:** Lit 3 components in `src/lib/wc/`:
  - `hl-activity-summary`
  - `hl-challenge-card`
  - `hl-partner-tile`
  - `hl-chart-widget`

  Each has typed properties and emits `CustomEvent`s. They are registered once in the root layout, with TS declarations in `src/lib/wc/types.d.ts`.
- **Dashboard refresh:** refresh after every action (`invalidateAll`) and poll every 10 s using `$effect` with cleanup.
- **Accessibility:** use semantic HTML, label every input and give buttons accessible names.

### 7.1 UI Design System (apply to every page and component)

- **One global stylesheet:** `frontend/src/app.css`, imported once in `+layout.svelte`. It holds design tokens as CSS custom properties on `:root` and shared classes. Pages keep only layout-specific scoped CSS. Never redefine button, input or card styles inside a page.
- **Tokens (`--hl-*`):**
  - Colours: primary indigo `#4f46e5` (hover `#4338ca`, soft `#eef2ff`); success `#16a34a`; warning `#d97706`; danger `#dc2626`; text `#0f172a`; muted `#64748b`; border `#e2e8f0`; surface `#ffffff`; page background `#f8fafc`.
  - Shape: radius 8px for controls, 14px for cards. One soft shadow token.
  - Spacing scale: 4, 8, 12, 16, 24, 32, 48 px.
  - Font: `@fontsource-variable/inter` (self-hosted npm package, never a CDN), falling back to `system-ui, sans-serif`. Base 15px; headings use a type scale.
- **Shared classes:**
  - `.btn` with `.btn-primary`, `.btn-secondary`, `.btn-ghost`, `.btn-danger` and `.btn-sm`;
  - `.card`, `.badge` (`-success`, `-muted`, `-warning`), `.alert` (`-info`, `-error`, `-success`);
  - `.field` (label stacked above the control, with optional `.hint` and `.field-error`), `.form-grid`;
  - `.page-header` (title, subtitle and an optional action on the right), `.stat` (KPI tile), `.empty` (icon, text and CTA), `.chip-group` (toggle chips built from checkboxes).
- **Lit components** use `var(--hl-…, fallback)` tokens; never hard-code colours.
- **Patterns:**
  - Labels always sit above their inputs.
  - One primary button per section.
  - Destructive actions need a confirm step.
  - Show empty states with a CTA and loading/pending states on submit buttons (disable them while submitting).
  - Selects are fully styled; use no raw browser-default buttons.
- **Flash messages** belong to the page that produced them and are cleared on navigation (`afterNavigate`). Never share one global flash across routes.
- **Responsive:** must look right at 375px, 768px and 1280px. Use a max content width of 1120px.
- **Never use emoji as icons.** Use inline SVG icons (Lucide-style, `stroke="currentColor"`) with `aria-hidden="true"`.

## 8. Infrastructure (Terraform)

- **Layout:** `infra/terraform/modules/{network,security,ecr,data,secrets,messaging,alb,ecs,frontend,observability}`, with `envs/dev` composing them. Pin provider versions. Every resource gets `Project=HabitLoop` and `Env` tags.
- **Network:**
  - A VPC with 2 AZs and three subnet tiers: public (ALB, NAT), private-app (ECS, Lambda) and private-data (RDS).
  - Security groups chain ALB → services → RDS.
  - NACLs per tier.
- **Compute:**
  - ECS Fargate services with target-tracking auto scaling.
  - Images come from ECR with scan-on-push enabled.
  - Service-to-service calls use ECS Service Connect.
- **Data:**
  - RDS Postgres: encrypted, private, password in Secrets Manager.
  - DynamoDB: on-demand, PITR enabled.
- **IAM:** one task role per service with **least privilege** (only its own queue, table, bus and secrets). No `*` actions on data resources.
- **Encryption:** TLS for all external traffic, and encryption at rest everywhere.
- **CloudWatch:** log groups with retention, plus a dashboard and alarms for:
  - p95 latency
  - 5xx/API failures
  - auth failures (401 metric filter)
  - SQS and DLQ depth
  - ECS task restarts
  - Lambda errors
- **Safety:** `terraform fmt` and `validate` must pass. No secrets in `.tf` or `.tfvars` committed to Git.

## 9. Working Conventions

- Keep changes small and focused on the requested task. Don't refactor unrelated code.
- Use Conventional Commits (`feat(activity): ...`, `fix(...)`, `docs(...)`, `infra(...)`) with one logical change per commit.
- Update the relevant OpenAPI annotations and docs whenever an endpoint changes.
- Before finishing:
  - Run `mvn -q verify` for backend changes.
  - Run `npm run check && npm run build` in `frontend/`.
  - Run `terraform validate` for infrastructure changes.
- If information is missing (ports, names, schemas), follow this file, then existing code. Ask rather than invent new conventions.

## 10. Git Operations (performed by Copilot when asked)

- Commit only after the milestone's acceptance command passes. Run `git status` first and show what will be staged.
- Stage explicit paths. Never stage `target/`, `node_modules/`, `.terraform/`, `*.tfstate`, `.env*` (except `.env.example`), credentials or build output.
- Split a milestone into 2–4 logical Conventional Commits (e.g. one per service, then tests/docs). Write plain commit messages and don't add trailers yourself. An automatic Copilot co-author trailer added by VS Code is fine.
- Default branch is `main`. Push with `git push` to `origin` only. Never force-push and never rewrite published history.
- If a commit or push fails (hook, auth, conflict), stop and report the error; don't bypass it.
