# HabitLoop

Repository: https://github.com/sahilsoni432/habitloop

HabitLoop is a multi-tenant habit and community-challenge application. Its SvelteKit web app calls six Spring services through an nginx gateway. The services use separate PostgreSQL databases where applicable, and asynchronous activity/event processing uses EventBridge, SQS, a normalizer, and DynamoDB.

## What is implemented

- Sign-up, login, and a user profile.
- Scheduled activities and activity logs, including idempotent log creation, completion, and deletion.
- Public/private challenges, invitations, participation, progress, leaving, and owner-only deletion.
- Wearable connection management, one-time ingest keys, and a demo wearable.
- Analytics summaries, trends, activity timing, challenge progress, and cohorts.
- Rule-based timing/frequency recommendations with accept and dismiss actions.
- A public in-app Guide page at `/about`.

## Architecture

```mermaid
flowchart LR
    Browser --> Web["web (SvelteKit :3000)"]
    Web --> Gateway["gateway (nginx :8080)"]
    Gateway --> User["user-service :8081"]
    Gateway --> Activity["activity-service :8082"]
    Gateway --> Challenge["challenge-service :8083"]
    Gateway --> Integration["integration-service :8084"]
    Gateway --> Analytics["analytics-service :8085"]
    Gateway --> Recommendation["recommendation-service :8086"]

    User --> UserDB[("PostgreSQL: habitloop_user")]
    Activity --> ActivityDB[("PostgreSQL: habitloop_activity")]
    Challenge --> ChallengeDB[("PostgreSQL: habitloop_challenge")]
    Integration --> IntegrationDB[("PostgreSQL: habitloop_integration")]
    Recommendation --> RecommendationDB[("PostgreSQL: habitloop_recommendation")]
    Analytics --> Dynamo[("DynamoDB: habitloop-analytics")]

    Integration -->|"DeviceEventReceived"| EventBridge["EventBridge: habitloop-bus"]
    EventBridge --> NormalizerQueue["SQS: normalizer-events (LocalStack only)"]
    NormalizerQueue --> Normalizer["event-normalizer"]
    Normalizer -->|"ActivityLogRequested"| EventBridge
    EventBridge --> ActivityQueue["SQS: activity-log-requests"]
    ActivityQueue --> Activity
    Activity -->|"ActivityLogged"| EventBridge
    Challenge -->|"ChallengeJoined / ChallengeLeft"| EventBridge
    EventBridge --> AnalyticsQueue["SQS: analytics-events"]
    AnalyticsQueue --> Analytics
```

On AWS, the EventBridge rule invokes the event-normalizer Lambda directly; failed invocations go to `normalizer-dlq`. The `normalizer-events` queue is used only in LocalStack.

In Docker Compose, LocalStack supplies EventBridge, SQS, and DynamoDB. The normalizer runs through `LocalSqsRunner`; `LambdaHandler` is its AWS Lambda entry point. Analytics uses DynamoDB rather than a PostgreSQL database. The Compose PostgreSQL container initializes a separate database for each of the other five services.

## Services

| Service | Responsibility | Port | Data store | Events published / consumed |
| --- | --- | ---: | --- | --- |
| user-service | Signup, login, tenant and user profile | 8081 | PostgreSQL `habitloop_user` | None |
| activity-service | Activities, schedules, and activity logs | 8082 | PostgreSQL `habitloop_activity` | Publishes `ActivityLogged`; consumes `ActivityLogRequested` from `activity-log-requests` |
| challenge-service | Challenges, invitations, and participation | 8083 | PostgreSQL `habitloop_challenge` | Publishes `ChallengeJoined` and `ChallengeLeft`; consumes none |
| integration-service | Connections and provider-event ingestion | 8084 | PostgreSQL `habitloop_integration` | Publishes `DeviceEventReceived`; consumes none |
| analytics-service | Activity summaries, timing, trends, and challenge analytics | 8085 | DynamoDB `habitloop-analytics` | Consumes `ActivityLogged`, `ChallengeJoined`, and `ChallengeLeft` from `analytics-events`; publishes none |
| recommendation-service | Rule-based recommendation refresh and decisions | 8086 | PostgreSQL `habitloop_recommendation` | No EventBridge/SQS events; reads activity and analytics over REST |
| event-normalizer | Validates and converts device events into activity-log requests | Compose worker; no published host port; AWS Lambda | No service database | LocalStack: consumes `DeviceEventReceived` from `normalizer-events`; AWS: invoked directly by EventBridge, with failed invocations sent to `normalizer-dlq`; publishes `ActivityLogRequested` |

The Compose ports are exposed on the host. Swagger UI for each service is at `http://localhost:<port>/swagger-ui/index.html`; see [Local setup](docs/SETUP.md).

## Event and recommendation flows

### Wearable event to analytics

```mermaid
sequenceDiagram
    participant Provider as Wearable/provider
    participant Integration as integration-service
    participant DB as integration PostgreSQL
    participant EB as EventBridge habitloop-bus
    participant NQ as SQS normalizer-events (LocalStack only)
    participant Normalizer as event-normalizer
    participant AQ as SQS activity-log-requests
    participant Activity as activity-service
    participant ActivityDB as activity PostgreSQL
    participant AEvents as SQS analytics-events
    participant Analytics as analytics-service

    Provider->>Integration: POST /api/integrations/events/{connectionId} + X-Ingest-Key
    Integration->>DB: Validate and store raw event
    DB-->>Integration: Commit
    Integration->>EB: DeviceEventReceived (AFTER_COMMIT)
    Note over Integration,EB: 30-second relay retries only unpublished rows
    Integration-->>Provider: Created event (or existing duplicate)
    EB->>NQ: Route device event
    NQ->>Normalizer: Receive and validate
    Normalizer->>EB: ActivityLogRequested
    EB->>AQ: Route activity-log request
    AQ->>Activity: Consume request and create activity log
    Activity->>ActivityDB: Commit activity log
    Activity->>EB: ActivityLogged (AFTER_COMMIT)
    Note over Activity,EB: 30-second relay retries only unpublished rows
    EB->>AEvents: Route activity event
    AEvents->>Analytics: Consume event and update aggregate
    Analytics->>Analytics: Write tenant-scoped DynamoDB aggregate
```

Locally, the normalizer is a Compose worker using the SQS runner. In AWS, the EventBridge rule invokes the Lambda handler directly; failed invocations go to `normalizer-dlq`.

### Refresh and accept a recommendation

```mermaid
sequenceDiagram
    participant Browser
    participant Web as SvelteKit server
    participant Recommendation as recommendation-service
    participant Activity as activity-service
    participant Analytics as analytics-service

    Browser->>Web: GET /recommendations
    Web->>Recommendation: POST /api/recommendations/refresh (page load; Bearer JWT)
    Recommendation->>Activity: GET activities (forward JWT)
    Recommendation->>Analytics: GET summaries and activity timing (forward JWT)
    Recommendation-->>Web: Recommendations
    Web-->>Browser: Render recommendation
    Browser->>Web: Submit accept action
    Web->>Recommendation: POST /api/recommendations/{id}/accept (Bearer JWT)
    Recommendation->>Activity: PATCH /api/activities/{activityId}/schedule
    Activity-->>Recommendation: Updated activity schedule
    Recommendation-->>Web: Accepted recommendation
    Web-->>Browser: Show updated state
```

The recommendation service accesses analytics through the analytics summary and timing endpoints; the diagram abbreviates those reads.

## Recommendation service

Refresh loads the user's active activities and corresponding analytics. `RecommendationRules` derives a timing suggestion from the best two-hour completion window when there are at least three timing samples and it differs from the preferred time by at least an hour. It also suggests a lower-frequency schedule for sufficiently long, low-completion daily histories, or one extra day for qualifying weekly/custom schedules with a high completion rate and streak. The returned record includes a reason, confidence from 0 to 1, and source `RULES`.

The current `RecommendationExplainer` implementation is `RulesRecommendationExplainer`, which returns the rule result unchanged. `recommendations.llm.enabled` is false in the service configuration; there is no configured LLM explainer in this repository. Recommendations are not applied on refresh: an explicit accept calls the activity-service schedule PATCH and records the decision. Dismiss records a decision without changing the schedule.

## Multi-tenancy and security

- Service APIs validate a bearer JWT; `TenantContext` obtains tenant and user identity from its claims, including `tenant_id`. Tenant-owned reads and writes are scoped to that context.
- The web app stores the access token in the `hl_token` cookie with `httpOnly` and `SameSite=Lax`; the cookie is `Secure` when the request is served over HTTPS. The browser does not receive the token in frontend API calls; SvelteKit server code forwards it as `Authorization: Bearer`.
- APIs are stateless JWT endpoints, so Spring CSRF protection is not needed. SvelteKit checks the origin on form actions and rejects cross-site POSTs with `403`; set `ORIGIN` in production. The browser session cookie is also `httpOnly` and `SameSite=Lax`.
- Provider event ingestion uses `X-Ingest-Key` at `POST /api/integrations/events/{connectionId}`. Connection creation returns a one-time ingest key. This endpoint is exempt from bearer authentication and requires that connection's ingest key.
- Activity log requests accept `Idempotency-Key`. Device event uniqueness is tenant/source/external-event ID; activity log uniqueness is tenant/idempotency key.

## Reliability and ordering

The `DeviceEventReceived`, `ActivityLogged`, `ChallengeJoined`, and `ChallengeLeft` listeners publish immediately after the database transaction commits (`AFTER_COMMIT`). Integration raw events and activity logs use `published_at` markers, and challenge participation uses publication markers. The 30-second scheduled relays only retry rows whose publication marker is still unset. A failed immediate publication therefore remains eligible for retry. If publishing succeeds but marking the row fails, a retry can publish a duplicate.

In LocalStack, the queues are `normalizer-events`, `activity-log-requests`, and `analytics-events`; each has a corresponding `-dlq` queue with a redrive policy after five receives. In AWS, EventBridge invokes the event-normalizer Lambda directly, and failed invocations go to `normalizer-dlq`; the SQS queues are `activity-log-requests` and `analytics-events`, each with its DLQ. Duplicate raw device events return the existing event, activity log keys are unique per tenant, and analytics records processed event IDs. Event IDs are stable across retries: they come from persisted event/log IDs or deterministic name-based IDs. The analytics consumer uses conditional event markers to drop duplicates.

SQS does not guarantee message order. The analytics calculations tolerate reordering: streaks and trends are based on date sets, and a challenge join/leave only takes effect when its `occurredAt` is newer than the stored `lastChangeNanos`.

## Trade-offs

- **Tenant isolation:** tenant-scoped records and queries support multiple tenants within the services, but the model relies on correct claim validation and scoping rather than a separate database per tenant.
- **Event-driven processing:** async SQS consumers decouple ingestion from activity and analytics updates, but those views can lag and consumers must tolerate duplicate delivery. Ordering is not guaranteed.
- **Network separation:** Compose uses its default shared network; the gateway routes API paths, but service ports are also published to the host. This local topology does not provide production network segmentation.
- **Free-tier networking:** the dev VPC routes ECS app subnets through the internet gateway and assigns public IPs to avoid NAT gateway cost; production routes app subnets through a NAT gateway, as shown in the architecture diagram.
- **Service data ownership:** each relational service has its own database; analytics is stored in DynamoDB. Cross-service reads (including recommendation refresh) use REST rather than shared database access.

## Frontend

The web app uses SvelteKit 2, Svelte 5, and TypeScript. Shared state uses Svelte runes in [frontend/src/lib/state/](frontend/src/lib/state/), with `.svelte.ts` modules. The implemented page routes are `/onboarding`, `/dashboard`, `/challenges`, `/integrations`, `/recommendations`, and `/about` (the public in-app Guide). The root route redirects to `/dashboard`, and `/healthz` is the web health check.

Lit web components are `hl-activity-summary`, `hl-challenge-card`, `hl-partner-tile`, and `hl-chart-widget`. API calls are made server-side through `frontend/src/lib/server/api.ts`; the browser does not call backend services directly or receive the JWT.

## Repository layout

```text
libs/common/                 Shared JWT, tenant, event, and web support
services/                    Six Spring Boot services
lambdas/event-normalizer/     Normalizer core, AWS handler, and local SQS runner
frontend/                     SvelteKit web application
gateway/                      nginx API gateway (Docker Compose and ECS)
infra/local/                  LocalStack and PostgreSQL initialization
infra/terraform/              Terraform modules and dev environment
scripts/smoke.sh              Docker Compose end-to-end smoke test
scripts/export-openapi.sh     Export service OpenAPI specifications
scripts/push-images.sh        Build and push container images
scripts/upload-frontend.sh    Upload frontend assets
docs/                         Documentation
```

- [Local setup](docs/SETUP.md)
- [API reference and OpenAPI exports](docs/api/)
- [Screenshot walkthrough](docs/WALKTHROUGH.md)

## AWS deployment

![HabitLoop AWS network diagram](docs/architecture/network-diagram.png)

Follow the [AWS deployment guide](docs/DEPLOYMENT.md) and see the [network diagram](docs/architecture/network-diagram.drawio).

Deployed to `ap-south-1` behind CloudFront (HTTPS) on 28 Nov 2026 for the demo, then destroyed to avoid charges. See [DEPLOYMENT.md](docs/DEPLOYMENT.md) for the `ENABLE_CLOUDFRONT` fallback.

## Demo recording and deployment evidence

`HabitLoop_Demo_Recording.mp4` and the console screenshots in `docs/deployment/` are included in the submission package, not in Git. The video shows the architecture, login, dashboard, adding an activity, the wearable → EventBridge → Lambda → SQS → DynamoDB pipeline, a private challenge invite, each AWS service's configuration, and accepting a timing recommendation.
