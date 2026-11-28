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
├── gateway/                     # nginx API gateway (:8080 locally; ECS service on AWS)
├── infra/terraform/             # modules/ + envs/dev
├── docs/                        # architecture, setup, API, walkthrough, diagrams, screenshots
├── scripts/                     # smoke tests, build/push helpers
└── docker-compose.yml
```

The nginx gateway does the API path routing in both environments. In AWS, the ALB forwards `/api/integrations/events/*` straight to integration-service and everything else to the web app, which calls the gateway through Service Connect:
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
- **Personality: playful Gen Z hobby app.** Bright, pastel, colourful and friendly, but still clean and readable, never cluttered. Think sticker-like cards, candy-coloured accents and bouncy micro-interactions.
- **Tokens (`--hl-*`):**
  - **Brand colours:**
    - **Sunset coral base** (no violet as the base colour):
      - primary `#ff7a59`, with a brand gradient `linear-gradient(135deg, #ff9a5a, #ff5f8f)` (coral → pink);
      - primary-strong `#c2362b`, for text, icons, active nav and links on light backgrounds;
      - primary-soft `#ffe9e1`; focus glow `rgb(255 122 89 / 30%)`.
    - **Gradient buttons and selected pills use ink text (`#2a1a1f`), never white.** White on coral fails contrast.
    - ink text `#2a1a1f` (warm near-black); muted `#7a6066`; border `#ffd9cc`; default surface `#fff4ee` (warm peach-cream, never pure white).
    - Header and tab-bar glass are peach-tinted. The page mesh uses peach → pink → lemon → mint (a sunny feel).
  - **Pastel set:** each colour has a soft tint for backgrounds and a strong tone for its icons and text.
    - lilac `#efe9ff` / `#6d4aff`
    - pink `#ffe3f1` / `#d63384`
    - mint `#d9f9ec` / `#0f9f6e`
    - peach `#ffe8da` / `#e0662a`
    - sky `#dff1ff` / `#1f7fd1`
    - lemon `#fff6c7` / `#a07800`
  - **Status colours:** success = mint, warning = lemon, danger `#e5484d` with a soft background of `#ffe5e6`.
  - **Page background:** `#fff7f2`, with two or three large, blurred, fixed pastel blobs (peach, pink, mint) behind the content.
  - **Shape:**
    - Controls use a 14px radius; buttons are pills (999px); cards use 22px.
    - Cards get a soft coloured shadow, `0 8px 24px rgb(255 122 89 / 14%)` (warm coral).
    - Primary buttons use the coral→pink gradient with ink bold text and a lift-on-hover.
  - **Spacing scale:** 4, 8, 12, 16, 24, 32, 48 px.
  - **Fonts** (self-hosted npm packages, never a CDN):
    - Headings: `@fontsource-variable/bricolage-grotesque`, bold and tight.
    - Body: `@fontsource-variable/inter`.
    - Base 15px. Page titles are large (2.25rem+), with a highlighted gradient word where it fits.
- **Colour rotation:** activities, challenges and providers each get a pastel from the set, deterministically by ID hash. Use it for the card's accent strip or icon bubble and its chips, so every item feels distinct.
- **Playful details:**
  - Friendly microcopy ("Nice! Streak +1", "Let's build your first habit").
  - Streak flame chips and progress rings or bars instead of plain numbers.
  - A small CSS confetti/pop when logging DONE.
  - Hover lift and a press squish on buttons and cards.
  - Every animation respects `prefers-reduced-motion`.
- **Contrast stays WCAG AA:** text on a pastel uses the matching strong tone or ink, never white.
- **No white surfaces anywhere.** Pure `#fff` is not used, not even for button text.
  - **Page:** a pastel gradient mesh (peach → pink → lemon → mint) with vivid blurred blobs.
  - **Header and bottom tab bar:** translucent peach glass (`backdrop-filter: blur`).
  - **Section cards:** each section is a pastel tint card (`.card.pastel-*`) with a 2px border in a slightly deeper shade of the same pastel. Neighbouring sections use different pastels.
  - **Lilac is never a card or section background**, because it clashes with the coral base. Use it only for small accents such as day bubbles and chips. The `pastelFor()` rotation for cards excludes lilac.
  - **Form/composer sections** (create habit, create challenge, sign-up) use **peach** cards with warm cream inputs (`#fff8f3`) and peach borders.
  - **Inputs on a card:** a lighter tint of the card's pastel (for example `#f7f3ff` on lilac) with a 2px pastel border. On focus the border switches to the strong tone and a soft glow appears. Placeholders are playful ("e.g. Morning run").
- **Form layout:**
  - All single-line controls (text, select, time, segmented) are 48px tall.
  - A textarea always sits on its own full-width row, never beside inputs.
  - Use one column below 640px. Never mix control heights in a row.
- **Playful controls** (reusable Svelte components in `src/lib/components/`):
  - `DayPicker`: 7 round 44px bubbles (M T W T F S S), with the full day name in `aria-label`. When selected, a bubble fills with its own pastel and strong tone, shows a check, and does a bounce pop. Add preset pills: Every day, Weekdays, Weekends.
  - `SegmentedControl`: pill toggle for 2–4 options with a sliding highlight. Use it instead of a `<select>` for short choices such as frequency, visibility, and log-in/sign-up.
  - Both are built on real radio/checkbox inputs (keyboard and screen-reader friendly), so form posts are unchanged.
  - Never show a raw browser checkbox, radio or default select arrow.
- **Timezone is never typed or prominent.**
  - Auto-detect it with `Intl.DateTimeFormat().resolvedOptions().timeZone` at sign-up, falling back to the profile timezone or `UTC`. Send it in a hidden input.
  - Show a small friendly line instead: "🌍 India · Kolkata (GMT+5:30) · Change". "Change" reveals a searchable picker labelled "City — Country (GMT±x)".
  - Activity forms default to the profile timezone and use the same collapsed "Change" pattern.
  - The backend contract (IANA zone ID) is unchanged.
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
- **Icons:** functional icons are inline SVG (Lucide-style, `stroke="currentColor"`, `aria-hidden="true"`). Emoji are allowed only as decorative flair in copy and chips (🔥 streaks, 🎉 success), wrapped in `<span aria-hidden="true">`.

### 7.2 Page Specs (final UI pass)

**Shared rules for every page**

- **Lit components render content only**, with no border or background of their own. The outer `.card.pastel-*` provides the surface, so a card never contains a second box.
- **Lit boolean attributes:** never pass `false` as an attribute. Server-side rendering outputs the string `"false"`, which Lit reads as true. Use `attr={value || undefined}` or set it as a property. Fix this for `hl-partner-tile` `connected` and `hl-challenge-card` `action-disabled`.
- **New shared components** in `src/lib/components/`:
  - `ConfirmButton.svelte`: the first click turns it into "Sure? Yes / Cancel". Used for every delete, revoke and leave.
  - `CopyButton.svelte`: copies with `navigator.clipboard` and shows "Copied ✓".
  - `$lib/confetti.ts`: a tiny dependency-free DOM burst that respects reduced motion.
- **Page header on every page:** a big Bricolage title with one gradient word, a friendly subtitle, and the primary CTA on the right.
- **Empty states:** a cute CSS blob or illustration, friendly copy and a CTA.

**Dashboard**

- **Greeting:** "Hey {first name} 👋" with the subtitle "Let's keep the streak alive". "Last refreshed" appears as a small muted pill.
- **KPI sticker row:** 4 `.stat` tiles, each a different pastel with an icon:
  - Active habits;
  - Done today (x/y);
  - Best current streak 🔥;
  - 14-day completion % as a mini ring.

  Compute these in `$lib/dashboard.ts`, with tests.
- **Composer ("Start a new habit ✨"):** collapsed behind a "＋ New habit" CTA in the page header when the user already has activities, and open when they have none.
- **Habit card** (pastel via `pastelFor(id)`):
  - Header: a round initial bubble, the name, and a schedule chip ("Daily · 06:30"). Then the muted description.
  - Stats: a progress ring with completion %, a "🔥 2-day streak · best 3" chip, and small done/missed counts.
  - Actions: a big gradient "✓ Done" button, a secondary "Missed" button, and a "⋯" menu holding "Mark complete" and "Delete" (`ConfirmButton`).
  - Logging DONE fires confetti and the flash "Nice! Streak +1 🎉".
- **Completed habits:** a compact muted list with a "Completed ✓" badge.
- **Chart (`hl-chart-widget`):**
  - Look: a sky card, rounded coral→pink gradient bars, faint gridlines and a baseline. Value labels appear only for values above 0. Today's bar is highlighted with a "Today" tag.
  - Labels: weekday initial plus date, at least 11px.
  - Mobile: shows the last 7 days.
  - Empty state: "Your first ✓ will show up here".

**Challenges**

- **Layout:** a "＋ New challenge" CTA toggles the peach create form, collapsed when challenges exist. "Join with an invite" is a compact mint strip.
- **Challenge card** (pastel per ID):
  - Title, description, and a Public/Private badge.
  - Chips: a date range ("27 Nov → 26 Dec") and "N days left".
  - A participant count with an avatar-dots stack, and "🔥 N completion days".
  - Join/Joined button.
- **Members see:**
  - "Invite friends", which shows an invite **ticket** (big monospace code, `CopyButton`, expiry) inside that card;
  - "Leave" (`ConfirmButton`).

**Integrations**

- **Provider tiles:** pastel, with an icon bubble, name and a status badge (Connected = mint, Not connected = muted). Buttons: "Connect" selects the provider and scrolls to the link form; "Add another" if already connected.
- **One-time ingest key:** a lemon "secret ticket" card with the monospace key, a `CopyButton` and "Shown only once".
- **Connection card:** provider bubble, activity chip and status badge. Buttons: "⚡ Send demo event" (primary) and "Revoke" (`ConfirmButton`).

**Recommendations**

- **Pending card** (pastel per activity):
  - Title: "⏰ Better time for **{activity name}**" (TIMING) or "📅 Adjust frequency for **{activity name}**" (FREQUENCY).
  - Body: the reason text and a confidence meter bar.
  - **Before → after** chips ("06:30 → 18:00", or the frequency change).
  - Buttons: Accept (gradient) and Dismiss (ghost).
- **History:** accepted and dismissed items in a collapsible compact list with badges.
- **Note:** a small "How we pick these: simple rules from your logs" line.
- **Empty state:** "No new ideas right now — keep logging and we'll spot patterns ✨".

### 7.3 Interaction Polish

**Popovers and pickers**

- **Shared popover behaviour** (`$lib/components/Popover.svelte` or an action):
  - Closes on an outside click, on `Escape`, and on selection. Focus returns to the trigger.
  - Renders above everything (`z-index` 1000). A card's hover lift is disabled while it contains an open popover (`:has([data-open])`), so neighbouring cards never cover it.
  - Applies to: the timezone picker, the ⋯ menus, the confirm prompts, `Select`, `DatePicker` and `TimePicker`.
- **`Select.svelte`:** a custom pastel listbox popover, keyboard-accessible (arrow keys, Enter, type-ahead) and searchable when there are more than 8 options. It posts through a hidden input with the same `name`. It replaces **every** native `<select>`.
- **`DatePicker.svelte`:** a pastel calendar popover with month navigation, a highlighted "Today" and a `min` constraint (the end date can't be before the start date). It shows a friendly label ("Fri, 27 Nov") and posts `YYYY-MM-DD` through a hidden input. It replaces every `type="date"`.
- **`TimePicker.svelte`:**
  - A popover with quick chips: 🌅 Morning 07:00, ☀️ Midday 12:00, 🌇 Evening 18:00, 🌙 Night 21:00.
  - Below them, a 24-hour chip grid and minute chips for 00, 15, 30 and 45.
  - It posts `HH:mm` and replaces every `type="time"`.
- **Menus:** "Cancel" in a confirm prompt closes the whole ⋯ menu.

**Messages**

- **Toasts, not top banners.** Success and info messages appear as floating toasts: bottom-right on desktop, bottom-centre above the tab bar on mobile. They stack, auto-hide after 4 s and can be dismissed.
- **Errors appear inline** in the form or card that caused them (under the submit button, and on the field when it's field-specific), plus an error toast. Never make the user scroll to see feedback.

**Habits**

- **Frequency** is just two options: **"Every day"** (`DAILY`) and **"Specific days"** (`CUSTOM`, with the `DayPicker`). Existing `WEEKLY` habits display as "Specific days". The backend enum is unchanged.
- **Today state:**
  - The dashboard loads each active habit's logs (`GET /api/activities/{id}/logs`) and finds today's entry in the habit's timezone.
  - **Done today:** show a "✓ Done today" chip and hide Done/Missed.
  - **Missed today:** show a "Missed today" chip and an "Actually did it ✓" button.
  - The "Done today" KPI uses this same source.
- **Log messages:**
  - Done: "Logged! Nice work 🎉" (with confetti).
  - Missed: "Logged as missed — tomorrow's a fresh start 💪".
  - Never claim "Streak +1".

**Integrations**

- **Revoked connections** move into a collapsed "Revoked (n)" section with the note "Kept as a security record — the key no longer works". Only active connections are listed by default.

**Challenges**

- **Membership comes from challenge-service**, which is the source of truth. Use `GET /api/challenges/{id}/participants` for `isMember`, the participant count and **my linked activity**. Analytics is only for done days, because it is eventually consistent.
- **Challenge card:**
  - A status pill: Upcoming (starts in N days), Active (N days left) or Finished 🏁.
  - "Counts: {my habit}", plus my progress bar "x / N days done".
  - A **"✓ Log today"** button that logs DONE for my linked habit. It is disabled once that habit is done today.
  - The group total.
  - Hide the participant dot-stack when the count is 0.
- **Owner's challenge:** a ⋯ menu with **Delete challenge** (`ConfirmButton`), which calls `DELETE /api/challenges/{id}`.
- **Explanation line on the card:** "Progress fills automatically each day you complete {habit} — no extra step needed."

## 8. Infrastructure (Terraform)

- **Layout:** `infra/terraform/modules/{network,security,ecr,data,secrets,messaging,alb,ecs,frontend,observability}`, with `envs/dev` composing them. Pin provider versions. Every resource gets `Project=HabitLoop` and `Env` tags.
- **Network:**
  - A VPC with 2 AZs and three subnet tiers: public (ALB), private-app (ECS) and private-data (RDS).
  - **Free-tier convention (mentor-approved): no NAT gateway is deployed.**
    - The private-app route table sends `0.0.0.0/0` to the Internet Gateway, and ECS tasks get `assign_public_ip = true`. The app security group still allows inbound **only** from the ALB security group.
    - The private-data tier has **no** internet route.
    - The normalizer Lambda runs **outside the VPC**: it only calls the SQS and EventBridge APIs, and Lambda ENIs can't use an IGW route.
    - The architecture diagram **still depicts a NAT gateway** in the public subnet as the production design. The docs state that production would route app subnets through it.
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
