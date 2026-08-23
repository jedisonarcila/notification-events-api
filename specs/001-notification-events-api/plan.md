# Implementation Plan: Notification Events Self-Service API

**Branch**: `001-notification-events-api` | **Date**: 2026-08-22 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/001-notification-events-api/spec.md`, technical
direction from `api-spec-tecnico.md` (repo root).

## Summary

Build the self-service HTTP API for Cobre's notification system: 8 endpoints letting an
authenticated client (tenant) list/inspect their delivered notifications, replay a definitively
failed one, and manage (CRUD) their webhook subscriptions. Reuses the hexagonal domain style of
the sibling `notification-events-delivery` worker, reading/writing the same DynamoDB tables and
publishing (never consuming) to the same `deliveries` SQS queue for replay. Technical approach:
Spring Boot 3.3.4 on Java 21, Spring Web (MVC) as the HTTP entry adapter, Spring Security as an
OAuth2 resource server validating Cognito JWTs, Spring Cloud AWS for DynamoDB Enhanced Client and
SQS publish, with the domain kept as pure Java behind `UseCase` (in) and repository/publisher
(out) ports.

## Technical Context

**Language/Version**: Java 21 (virtual threads enabled, `spring.threads.virtual.enabled=true`)

**Primary Dependencies**: Spring Boot 3.3.4 (Spring Web/MVC for REST controllers,
`spring-boot-starter-oauth2-resource-server` for JWT validation), Spring Cloud AWS
(`DynamoDbTemplate`/Enhanced Client, SQS client), Micrometer (CloudWatch registry)

**Storage**: Amazon DynamoDB — two existing tables shared with `notification-events-delivery`:
`notification_events` (PK `client_id`, SK `delivery_date#notification_event_id`, GSI
`gsi-status` PK `client_id#delivery_status`) and `subscriptions` (PK `client_id`, SK
`event_type#subscription_id`). This feature does not create tables; it only reads/writes them.

**Testing**: JUnit 5 for the domain core (use cases, `WebhookUrl` validation, isolation rules) with
mocked ports — no containers. Testcontainers + LocalStack for adapter integration tests (DynamoDB
query/GSI/pagination, SQS publish). MockMvc with a mocked/stubbed JWT for controller tests
(401 without token, 404 cross-tenant, 400 SSRF, 409 replay-of-completed).

**Target Platform**: AWS ECS Fargate (existing service `notification-events-api`, currently
`desired_count = 0`), reached through an existing API Gateway HTTP API (JWT authorizer + VPC Link).
Linux container, no local OS assumptions.

**Project Type**: Single backend web-service project (Maven, no frontend) — hexagonal layout with
one HTTP entry adapter.

**Performance Goals**: No explicit numeric SLA was specified by either the functional or technical
source documents; default to standard low-latency read-API expectations (comfortably sub-second
responses for single-page list/detail queries) and, per SC-002, response time must not degrade as
total notification volume grows — enforced structurally by never issuing a DynamoDB `Scan`.

**Constraints**: Every notification/subscription query MUST use `client_id` as partition key (no
cross-tenant `Scan` ever); pagination MUST use an opaque cursor derived from DynamoDB's
`LastEvaluatedKey`, default page size 50 / max 100; no `Thread.sleep` anywhere; no intermediate
notification states written or exposed; `client_id` is derived exclusively from the validated JWT,
never accepted from path or body.

**Scale/Scope**: 8 REST endpoints across 2 resource families (notifications, subscriptions);
multi-tenant with tenant count/volume not specified — isolation must hold regardless of scale.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

Evaluated against `.specify/memory/constitution.md` v2.0.0 (amended this session to correctly
scope this repo as the HTTP-facing API, sibling to the headless `delivery` worker):

| Principle | Check | Result |
|---|---|---|
| I. Arquitectura Hexagonal Estricta | `core` package (`domain`, `ports/in`, `ports/out`, `usecase`) has zero Spring/AWS imports; all infra enters via `infrastructure/adapter/in/rest` and `infrastructure/adapter/out/{dynamo,sqs}` | PASS |
| II. TDD (NON-NEGOTIABLE) | Domain use cases and `WebhookUrl` validation will be written test-first with JUnit 5 against mocked ports, before adapter implementation | PASS (process gate — enforced during `/speckit-tasks` ordering and implementation) |
| III. Idempotencia | Replay re-injects the existing deterministic `notification_event_id`; no new identifier is minted by this API | PASS |
| IV. Escritura Única de Desenlace | API never writes or exposes a status other than `COMPLETED`/`FAILED`; no intermediate states introduced | PASS |
| V. Sin Espera Bloqueante para Reintentos | Replay is a single publish-and-respond (202 Accepted); no blocking wait, no `Thread.sleep`, no retry loop lives in this repo | PASS |
| VI. Aislamiento Multi-cliente (A01) | Every `UseCase` port takes `clientId` as its first parameter; every repository query is scoped by `client_id` PK; cross-tenant access returns 404, never 403 | PASS |

**Result**: No violations. Complexity Tracking table is omitted (nothing to justify).

**Post-Design Re-check** (after Phase 1 — `data-model.md`, `contracts/openapi.yaml`,
`quickstart.md`): the finalized package layout, entity shapes, and endpoint contracts introduce no
new dependency, adapter, or data-access pattern beyond what was evaluated above (no `Scan`, no
cross-tenant lookup without an ownership check, no intermediate status value, no blocking wait, no
retry/delivery logic in this repo). Gate still PASSES with no violations.

## Project Structure

### Documentation (this feature)

```text
specs/001-notification-events-api/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/           # Phase 1 output (/speckit-plan command) — OpenAPI for the 8 endpoints
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
src/main/java/com/cobre/notifications/api/
├── NotificationEventsApiApplication.java  # @SpringBootApplication entry point
├── application/
│   └── config/                    # AppAwsProperties, DynamoDbConfig, MetricsConfig, SecurityConfig,
│                                   # SqsConfig, UseCaseConfig (all Spring/AWS wiring lives here)
├── core/                          # Pure Java — zero Spring/AWS imports anywhere under core/
│   ├── domain/                    # NotificationEvent, Subscription, DeliveryStatus, Page<T>,
│   │   │                          # WebhookUrl, NotificationFilter, DeliveryTask
│   │   └── exception/             # NotFoundException, ConflictException, InvalidRequestException
│   ├── ports/
│   │   ├── in/                    # NotificationUseCase (list/get/replay),
│   │   │                          # SubscriptionUseCase (create/list/get/update/deactivate) —
│   │   │                          # one port interface per flow, not per operation
│   │   └── out/                   # NotificationRepository, SubscriptionRepository, DeliveryTaskPublisher
│   └── usecase/                   # NotificationUseCaseImpl, SubscriptionUseCaseImpl — one impl per flow
└── infrastructure/
    └── adapter/
        ├── in/
        │   └── rest/               # NotificationController, SubscriptionController,
        │                           # GlobalExceptionHandler, request/response DTOs,
        │                           # ClientIdResolver (extracts client_id from the JWT Authentication)
        └── out/
            ├── dynamo/
            │   ├── entity/         # NotificationEventItem, SubscriptionItem
            │   │                   # (@DynamoDbBean, snake_case @DynamoDbAttribute)
            │   ├── DynamoNotificationRepository.java
            │   ├── DynamoSubscriptionRepository.java
            │   └── PaginationCursor.java
            └── sqs/                # SqsDeliveryTaskPublisher, DeliveryTaskMessage

src/test/java/com/cobre/notifications/api/
├── core/
│   ├── domain/                    # WebhookUrlTest
│   └── usecase/                   # JUnit 5 unit tests for every use case (mocked ports, no infra)
└── infrastructure/
    └── adapter/
        ├── in/rest/                # MockMvc controller tests (mocked JWT)
        └── out/                    # LocalStackTestBase + Testcontainers integration tests
            ├── dynamo/             # (DynamoDB query/GSI/pagination, entity round-trips)
            └── sqs/                # (SQS publish)
```

**Structure Decision**: Single Maven project, layered package structure under
`com.cobre.notifications.api`, mirroring the sibling delivery worker's
`com.cobre.notifications.delivery` layout exactly: `application/config` for all Spring/AWS wiring,
`core` for the framework-free domain (models, ports, use cases), and `infrastructure/adapter` for
the HTTP and DynamoDB/SQS adapters. No frontend/mobile component exists for this feature, so
Option 1 (single project) applies. `core` is enforced to have zero `org.springframework.*` or
`software.amazon.awssdk.*`/`io.awspring.*` imports; DynamoDB entities live only under
`infrastructure/adapter/out/dynamo/entity`, never in `core`, with the repository classes mapping
between the two.
