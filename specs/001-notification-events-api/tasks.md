---

description: "Task list template for feature implementation"
---

# Tasks: Notification Events Self-Service API

**Input**: Design documents from `/specs/001-notification-events-api/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/openapi.yaml, quickstart.md

**Tests**: Included. The project constitution (`.specify/memory/constitution.md` v2.0.0,
Principle II, NON-NEGOTIABLE) mandates test-first development for the domain core, and
plan.md/research.md explicitly define a three-layer testing strategy (JUnit 5 domain unit tests,
Testcontainers+LocalStack adapter integration tests, MockMvc controller tests).

**Organization**: Tasks are grouped by user story (from spec.md) to enable independent
implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (US1–US6)
- Every task includes its exact file path

## Path Conventions

Single Maven project (per plan.md Structure Decision):
- Main sources: `src/main/java/com/cobre/notifications/api/{application/config,core,infrastructure/adapter}/...`
- Tests: `src/test/java/com/cobre/notifications/api/{core,infrastructure/adapter}/...`
- Resources: `src/main/resources/application.yml`, `src/test/resources/application-test.yml`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Project initialization and basic structure

- [X] T001 Create the Maven project skeleton (`pom.xml` groupId `com.cobre.notifications`,
      artifactId `notification-events-api`, Java 21) with the package directories
      `src/main/java/com/cobre/notifications/api/{application/config,core/domain,core/ports/in,core/ports/out,core/usecase,infrastructure/adapter/in/rest,infrastructure/adapter/out/dynamo,infrastructure/adapter/out/dynamo/entity,infrastructure/adapter/out/sqs}`
      mirrored under `src/test/java/com/cobre/notifications/api/...`
- [X] T002 Add Spring Boot 3.3.4 dependencies to `pom.xml`: `spring-boot-starter-web`,
      `spring-boot-starter-oauth2-resource-server`, Spring Cloud AWS starters for DynamoDB
      (Enhanced Client) and SQS, `micrometer-registry-cloudwatch2`, `spring-boot-starter-test`,
      Testcontainers (`localstack`, `junit-jupiter`); enable virtual threads
      (`spring.threads.virtual.enabled=true`)
- [X] T003 [P] Create `src/main/resources/application.yml` with environment-driven configuration:
      `${TABLE_EVENTS:notification_events}`, `${TABLE_SUBS:subscriptions}`,
      `${QUEUE_DELIVERIES_URL:deliveries}`, Cognito
      `spring.security.oauth2.resourceserver.jwt.issuer-uri`, AWS region
- [X] T004 [P] Create `src/test/resources/application-test.yml` plus a test JWKS/signing-key
      fixture so MockMvc tests can mint a JWT carrying a `client_id` claim without a real Cognito
      call

**Checkpoint**: Project builds; no business logic yet.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core domain model, ports, security, and infrastructure shared by every user story

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [X] T005 [P] Create `DeliveryStatus` enum (`COMPLETED`, `FAILED` only — no intermediate value,
      per constitution Principle IV) in
      `src/main/java/com/cobre/notifications/api/core/domain/DeliveryStatus.java`
- [X] T006 [P] Create the generic `Page<T>` pagination envelope (`items`, `nextCursor`) in
      `src/main/java/com/cobre/notifications/api/core/domain/Page.java`
- [X] T007 [P] Write `WebhookUrl` validation unit tests FIRST (must fail): accepts a normal
      `https://` URL; rejects `http://...`, `https://localhost/...`,
      `https://127.0.0.1/...`, `https://169.254.169.254/...` (metadata endpoint),
      `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, and `::1`/private IPv6, in
      `src/test/java/com/cobre/notifications/api/core/domain/WebhookUrlTest.java`
- [X] T008 Implement the `WebhookUrl` value object so it cannot be constructed from an invalid
      value (satisfies T007) in
      `src/main/java/com/cobre/notifications/api/core/domain/WebhookUrl.java`
- [X] T009 [P] Create the `NotificationEvent` domain model (per data-model.md) in
      `src/main/java/com/cobre/notifications/api/core/domain/NotificationEvent.java`
- [X] T010 [P] Create the `Subscription` domain model (per data-model.md) in
      `src/main/java/com/cobre/notifications/api/core/domain/Subscription.java`
- [X] T011 [P] Create the `DeliveryTask` model used to re-publish a replay (carries
      `notificationEventId`, `webhookUrl`) in
      `src/main/java/com/cobre/notifications/api/core/domain/DeliveryTask.java`
- [X] T012 [P] Create domain exception types `NotFoundException`, `ConflictException`,
      `InvalidRequestException` (plain Java, no framework) in
      `src/main/java/com/cobre/notifications/api/core/domain/exception/`
- [X] T013 Define the `NotificationRepository` output port —
      `Page<NotificationEvent> query(clientId, filter, cursor)`,
      `Optional<NotificationEvent> findById(clientId, notificationId)` — in
      `src/main/java/com/cobre/notifications/api/core/ports/out/NotificationRepository.java`
      (depends on T009, T006)
- [X] T014 Define the `SubscriptionRepository` output port — create/list/get/update/deactivate,
      all scoped by `clientId` — in
      `src/main/java/com/cobre/notifications/api/core/ports/out/SubscriptionRepository.java`
      (depends on T010)
- [X] T015 Define the `DeliveryTaskPublisher` output port — `void publish(DeliveryTask)` — in
      `src/main/java/com/cobre/notifications/api/core/ports/out/DeliveryTaskPublisher.java`
      (depends on T011)
- [X] T016 [P] Implement `ClientIdResolver`, extracting the `client_id` claim from the Spring
      Security `Authentication`/JWT and exposing it to controllers (never reading it from
      path/body) in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/ClientIdResolver.java`
- [X] T017 [P] Configure Spring Security as an OAuth2 resource server (JWKS cached, Cognito
      issuer-uri) so requests without a valid, unexpired token get 401 in
      `src/main/java/com/cobre/notifications/api/application/config/SecurityConfig.java`
- [X] T018 [P] Implement `GlobalExceptionHandler` (`@RestControllerAdvice`) mapping
      `NotFoundException`→404, `ConflictException`→409, `InvalidRequestException`→400, with a
      consistent JSON error body (per contracts/openapi.yaml `Error` schema) in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/GlobalExceptionHandler.java`
      (depends on T012)
- [X] T019 [P] Configure the `DynamoDbEnhancedClient`/`DynamoDbTemplate` bean(s) with configurable
      table names from T003 in
      `src/main/java/com/cobre/notifications/api/application/config/DynamoDbConfig.java`
- [X] T020 [P] Configure the SQS client bean with the configurable `deliveries` queue URL from T003
      in `src/main/java/com/cobre/notifications/api/application/config/SqsConfig.java`
- [X] T021 [P] Create a Testcontainers + LocalStack base test class that provisions the
      `notification_events` table (with `gsi-status` GSI), the `subscriptions` table, and the
      `deliveries` queue for adapter integration tests in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/out/LocalStackTestBase.java`

**Checkpoint**: Foundation ready — user story implementation can now begin.

---

## Phase 3: User Story 1 - List my delivered notifications with filters (Priority: P1) 🎯 MVP

**Goal**: An authenticated client can list their own delivered notifications, filtered by date
range and/or status, correctly paginated and ordered.

**Independent Test**: Authenticate as a client with known notifications, call the listing
endpoint with various filters, and verify only that client's matching notifications come back,
correctly paginated and ordered.

### Tests for User Story 1

- [X] T022 [P] [US1] Unit test `ListNotificationsUseCase` — no-filter listing, status filter,
      date-range filter, empty result, ordering (most recent first) — against a mocked
      `NotificationRepository`, in
      `src/test/java/com/cobre/notifications/api/core/usecase/ListNotificationsUseCaseTest.java`
- [X] T023 [P] [US1] Integration test `DynamoNotificationRepository.query()` (written; could not execute in this sandbox — see note) against LocalStack:
      base-table date-range query without status, `gsi-status` query with status, cursor-based
      pagination round-trip, and an explicit assertion that no `Scan` operation is ever issued, in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoNotificationRepositoryQueryIT.java`
- [X] T024 [P] [US1] MockMvc test for `GET /notification-events`: 401 without a token; empty list
      when nothing matches; status/date filters narrow results; a second page via `nextCursor`
      has no repeats/omissions; 400 on inverted date range or malformed cursor, in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/NotificationControllerListIT.java`

### Implementation for User Story 1

- [X] T025 [US1] Define the `ListNotificationsUseCase` input port and a `NotificationFilter` value
      type (`from`, `to`, `status`) in
      `src/main/java/com/cobre/notifications/api/core/ports/in/ListNotificationsUseCase.java`
- [X] T026 [US1] Implement `ListNotificationsUseCaseImpl` (validates the filter, delegates to
      `NotificationRepository`) in
      `src/main/java/com/cobre/notifications/api/core/usecase/ListNotificationsUseCaseImpl.java`
      (depends on T025, T013)
- [X] T027 [US1] Implement `DynamoNotificationRepository.query()` (status→GSI branch,
      no-status→base-table branch, opaque cursor encode/decode of `LastEvaluatedKey`) in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoNotificationRepository.java`
      (depends on T013, T019)
- [X] T028 [US1] Implement `NotificationController#list` for `GET /notification-events` (parses
      query params, resolves `client_id` via `ClientIdResolver`, maps to/from DTOs) in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/NotificationController.java`
      (depends on T026, T016)

**Checkpoint**: User Story 1 is fully functional and independently testable.

---

## Phase 4: User Story 2 - View the detail of a single notification (Priority: P1)

**Goal**: An authenticated client can fetch one notification's full detail, scoped to their own
`client_id`, with cross-tenant and missing lookups both returning 404.

**Independent Test**: Request detail for a notification the client owns (expect full detail);
request one owned by another client and one that doesn't exist at all (expect 404 in both cases).

### Tests for User Story 2

- [X] T029 [P] [US2] Unit test `GetNotificationUseCase` — own notification returns detail; another
      client's `client_id` on the stored item yields not-found; missing id yields not-found —
      against a mocked repository, in
      `src/test/java/com/cobre/notifications/api/core/usecase/GetNotificationUseCaseTest.java`
- [X] T030 [P] [US2] Integration test `DynamoNotificationRepository.findById()` (written; could not execute in this sandbox — see note) against LocalStack,
      confirming the cross-tenant ownership check (an item belonging to another `client_id` is
      never returned) in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoNotificationRepositoryFindByIdIT.java`
- [X] T031 [P] [US2] MockMvc test for `GET /notification-events/{id}`: 200 with full detail for an
      owned notification; 404 for another client's notification; 404 for a nonexistent id; 401
      without a token, in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/NotificationControllerDetailIT.java`

### Implementation for User Story 2

- [X] T032 [US2] Define the `GetNotificationUseCase` input port in
      `src/main/java/com/cobre/notifications/api/core/ports/in/GetNotificationUseCase.java`
- [X] T033 [US2] Implement `GetNotificationUseCaseImpl` in
      `src/main/java/com/cobre/notifications/api/core/usecase/GetNotificationUseCaseImpl.java`
      (depends on T032, T013)
- [X] T034 [US2] Implement `DynamoNotificationRepository.findById()` (id-index lookup, then
      verifies the item's `client_id` matches before returning) in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoNotificationRepository.java`
      (extends the file from T027)
- [X] T035 [US2] Implement `NotificationController#detail` for `GET /notification-events/{id}` in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/NotificationController.java`
      (extends the file from T028)

**Checkpoint**: User Stories 1 and 2 both work independently.

---

## Phase 5: User Story 3 - Replay a failed notification (Priority: P1)

**Goal**: An authenticated client can replay a `FAILED` notification they own; a `COMPLETED` one
is rejected; the replay reuses the existing deterministic id and only publishes a task (no
delivery logic in this repo).

**Independent Test**: Replay a `FAILED` fixture and confirm exactly one message is published to
the `deliveries` queue reusing its `notification_event_id`; replay a `COMPLETED` fixture and
confirm rejection with nothing published; replay a missing/other-client id and confirm not-found.

### Tests for User Story 3

- [X] T036 [P] [US3] Unit test `ReplayNotificationUseCase` — `FAILED` → publishes a `DeliveryTask`
      reusing the same `notificationEventId`/`webhookUrl` and returns accepted;
      `COMPLETED` → rejected, nothing published; missing/other-client → not-found — against mocked
      repository and publisher, in
      `src/test/java/com/cobre/notifications/api/core/usecase/ReplayNotificationUseCaseTest.java`
- [X] T037 [P] [US3] Integration test `SqsDeliveryTaskPublisher.publish()` (written; could not execute in this sandbox — see note) against LocalStack,
      confirming the message lands on the `deliveries` queue with the expected payload, in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/out/sqs/SqsDeliveryTaskPublisherIT.java`
- [X] T038 [P] [US3] MockMvc test for `POST /notification-events/{id}/replay`: 202 for a `FAILED`
      notification; 409 for a `COMPLETED` one; 404 for missing/other-client; 401 without a token,
      in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/NotificationControllerReplayIT.java`

### Implementation for User Story 3

- [X] T039 [US3] Define the `ReplayNotificationUseCase` input port in
      `src/main/java/com/cobre/notifications/api/core/ports/in/ReplayNotificationUseCase.java`
- [X] T040 [US3] Implement `ReplayNotificationUseCaseImpl` (load + ownership check, status guard,
      build and publish `DeliveryTask` reusing the existing id — no `Thread.sleep`, no retry loop)
      in
      `src/main/java/com/cobre/notifications/api/core/usecase/ReplayNotificationUseCaseImpl.java`
      (depends on T039, T013, T015)
- [X] T041 [US3] Implement `SqsDeliveryTaskPublisher` in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/out/sqs/SqsDeliveryTaskPublisher.java`
      (depends on T015, T020)
- [X] T042 [US3] Implement `NotificationController#replay` for
      `POST /notification-events/{id}/replay` in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/NotificationController.java`
      (extends the file from T028/T035)

**Checkpoint**: All P1 stories (US1–US3) are complete — this is the MVP.

---

## Phase 6: User Story 4 - Create a subscription (Priority: P2)

**Goal**: An authenticated client can create a subscription linking an event type to a webhook
URL, always owned by their own `client_id`, with SSRF-unsafe URLs and exact duplicates rejected.

**Independent Test**: Create a subscription with a valid HTTPS URL and confirm it is active and
owned by the caller; submit an SSRF-unsafe URL and confirm rejection; create an exact duplicate
(same event_type + URL) and confirm a conflict, while a different URL for the same event_type
succeeds.

### Tests for User Story 4

- [X] T043 [P] [US4] Unit test `CreateSubscriptionUseCase` — creates an active subscription under
      the caller's `client_id` (ignoring any body-supplied client id); an exact duplicate
      (`event_type` + `webhook_url`) is rejected as a conflict; a different `webhook_url` for the
      same `event_type` is allowed; an invalid `WebhookUrl` is rejected — against a mocked
      repository, in
      `src/test/java/com/cobre/notifications/api/core/usecase/CreateSubscriptionUseCaseTest.java`
- [X] T044 [P] [US4] Integration test `DynamoSubscriptionRepository` create (written; could not execute in this sandbox — see note) + duplicate-detection
      query against LocalStack in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoSubscriptionRepositoryCreateIT.java`
- [X] T045 [P] [US4] MockMvc test for `POST /subscriptions`: 201 on success; 400 on an SSRF-unsafe
      URL; 409 on an exact duplicate; 401 without a token, in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/SubscriptionControllerCreateIT.java`

### Implementation for User Story 4

- [X] T046 [US4] Define the `CreateSubscriptionUseCase` input port in
      `src/main/java/com/cobre/notifications/api/core/ports/in/CreateSubscriptionUseCase.java`
- [X] T047 [US4] Implement `CreateSubscriptionUseCaseImpl` in
      `src/main/java/com/cobre/notifications/api/core/usecase/CreateSubscriptionUseCaseImpl.java`
      (depends on T046, T014)
- [X] T048 [US4] Implement `DynamoSubscriptionRepository.create()` plus an
      exists-by-event-type-and-url check used for the duplicate guard in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoSubscriptionRepository.java`
      (depends on T014, T019)
- [X] T049 [US4] Implement `SubscriptionController#create` for `POST /subscriptions` in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/SubscriptionController.java`
      (depends on T047, T016)

**Checkpoint**: US1–US4 all independently functional.

---

## Phase 7: User Story 5 - List and view my subscriptions (Priority: P2)

**Goal**: An authenticated client can list all of their own subscriptions and fetch one by id,
with cross-tenant/missing lookups returning 404.

**Independent Test**: List subscriptions for a client and confirm only their own appear; fetch one
by id, including one owned by another client, and confirm correct visibility (404 for the other
client's).

### Tests for User Story 5

- [X] T050 [P] [US5] Unit tests for `ListSubscriptionsUseCase` and `GetSubscriptionUseCase` —
      ownership scoping, not-found for another client's id — against a mocked repository, in
      `src/test/java/com/cobre/notifications/api/core/usecase/ListSubscriptionsUseCaseTest.java`
      and
      `src/test/java/com/cobre/notifications/api/core/usecase/GetSubscriptionUseCaseTest.java`
- [X] T051 [P] [US5] Integration test `DynamoSubscriptionRepository.listByClient()` (written; could not execute in this sandbox — see note) and
      `findById()` against LocalStack in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoSubscriptionRepositoryReadIT.java`
- [X] T052 [P] [US5] MockMvc tests for `GET /subscriptions` and `GET /subscriptions/{subscriptionId}`:
      200 with only the caller's own subscriptions/detail; 404 for another client's or a missing
      id; 401 without a token, in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/SubscriptionControllerReadIT.java`

### Implementation for User Story 5

- [X] T053 [US5] Define the `ListSubscriptionsUseCase` and `GetSubscriptionUseCase` input ports in
      `src/main/java/com/cobre/notifications/api/core/ports/in/ListSubscriptionsUseCase.java` and
      `src/main/java/com/cobre/notifications/api/core/ports/in/GetSubscriptionUseCase.java`
- [X] T054 [US5] Implement `ListSubscriptionsUseCaseImpl` and `GetSubscriptionUseCaseImpl` in
      `src/main/java/com/cobre/notifications/api/core/usecase/ListSubscriptionsUseCaseImpl.java`
      and
      `src/main/java/com/cobre/notifications/api/core/usecase/GetSubscriptionUseCaseImpl.java`
      (depends on T053, T014)
- [X] T055 [US5] Implement `DynamoSubscriptionRepository.listByClient()` and `findById()` in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoSubscriptionRepository.java`
      (extends the file from T048)
- [X] T056 [US5] Implement `SubscriptionController#list` and `SubscriptionController#get` for
      `GET /subscriptions` and `GET /subscriptions/{subscriptionId}` in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/SubscriptionController.java`
      (extends the file from T049)

**Checkpoint**: US1–US5 all independently functional.

---

## Phase 8: User Story 6 - Update or deactivate a subscription (Priority: P2)

**Goal**: An authenticated client can change a subscription's webhook URL (revalidated) or
deactivate it (soft-disable, record preserved), scoped to their own `client_id`.

**Independent Test**: Update an owned subscription's URL to a new valid one and confirm it's
revalidated and applied; deactivate an owned subscription and confirm it's marked inactive but
still queryable; attempt either on another client's or a missing subscription and confirm 404.

### Tests for User Story 6

- [X] T057 [P] [US6] Unit tests for `UpdateSubscriptionUseCase` (revalidates the new URL, ownership
      check) and `DeactivateSubscriptionUseCase` (soft-disable, ownership check) against a mocked
      repository, in
      `src/test/java/com/cobre/notifications/api/core/usecase/UpdateSubscriptionUseCaseTest.java`
      and
      `src/test/java/com/cobre/notifications/api/core/usecase/DeactivateSubscriptionUseCaseTest.java`
- [X] T058 [P] [US6] Integration test `DynamoSubscriptionRepository.update()` (written; could not execute in this sandbox — see note) and `deactivate()`
      against LocalStack, confirming a deactivated row has `active=false` and is not deleted, in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoSubscriptionRepositoryWriteIT.java`
- [X] T059 [P] [US6] MockMvc tests for `PUT /subscriptions/{subscriptionId}` and
      `DELETE /subscriptions/{subscriptionId}`: 200/204 on success; 400 on an SSRF-unsafe update
      URL; 404 for another client's or a missing subscription, in
      `src/test/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/SubscriptionControllerWriteIT.java`

### Implementation for User Story 6

- [X] T060 [US6] Define the `UpdateSubscriptionUseCase` and `DeactivateSubscriptionUseCase` input
      ports in
      `src/main/java/com/cobre/notifications/api/core/ports/in/UpdateSubscriptionUseCase.java` and
      `src/main/java/com/cobre/notifications/api/core/ports/in/DeactivateSubscriptionUseCase.java`
- [X] T061 [US6] Implement `UpdateSubscriptionUseCaseImpl` and `DeactivateSubscriptionUseCaseImpl`
      in
      `src/main/java/com/cobre/notifications/api/core/usecase/UpdateSubscriptionUseCaseImpl.java`
      and
      `src/main/java/com/cobre/notifications/api/core/usecase/DeactivateSubscriptionUseCaseImpl.java`
      (depends on T060, T014)
- [X] T062 [US6] Implement `DynamoSubscriptionRepository.update()` and `deactivate()`
      (soft-disable: `active=false`, row preserved) in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/out/dynamo/DynamoSubscriptionRepository.java`
      (extends the file from T055)
- [X] T063 [US6] Implement `SubscriptionController#update` and `SubscriptionController#deactivate`
      for `PUT /subscriptions/{subscriptionId}` and `DELETE /subscriptions/{subscriptionId}` in
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/SubscriptionController.java`
      (extends the file from T056)

**Checkpoint**: All 6 user stories independently functional — full feature scope complete.

---

## Phase 9: Polish & Cross-Cutting Concerns

**Purpose**: Improvements that affect multiple user stories

- [X] T064 [P] Add Micrometer metrics around use-case executions, tagged only with `client_id` and
      `event_type` (constitution: no additional metric dimensions) in
      `src/main/java/com/cobre/notifications/api/application/config/MetricsConfig.java`
- [X] T065 [P] Add structured logging for cross-tenant access denials (404s) and replay outcomes,
      without logging sensitive payload data, across
      `src/main/java/com/cobre/notifications/api/infrastructure/adapter/in/rest/`
- [X] T066 Ran `mvn verify`: 40/40 unit tests (Surefire) and 26/26 MockMvc controller tests
      (Failsafe) pass. The 18 Testcontainers+LocalStack tests could not run in this sandbox — see
      the environment note in the completion report — so the manual smoke-test checklist and the
      "no Scan observed" check are unverified here and should be run in a normal Docker-capable
      environment before this feature is considered fully validated end-to-end

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — start immediately.
- **Foundational (Phase 2)**: Depends on Setup — BLOCKS all user stories.
- **User Stories (Phases 3–8)**: All depend on Foundational completion.
  - US1, US2, US3 (P1) form the MVP; do these first, in order, since US2 and US3 both extend the
    same `NotificationController`/`DynamoNotificationRepository` files US1 creates.
  - US4, US5, US6 (P2) similarly extend the same `SubscriptionController`/
    `DynamoSubscriptionRepository` files in sequence.
  - Each story is still independently testable at its checkpoint even though later same-family
    stories append to shared controller/repository files.
- **Polish (Phase 9)**: Depends on all desired user stories being complete.

### Within Each User Story

- Tests are written first and must fail before implementation.
- Input port (interface) before its use-case implementation.
- Use-case implementation and repository/publisher method before the controller wiring that calls
  them.

### Parallel Opportunities

- Setup: T003, T004 in parallel.
- Foundational: T005, T006, T007, T009, T010, T011, T012 in parallel (distinct files); then T013,
  T014, T015 (ports, need the models above); then T016–T021 in parallel (distinct files).
- Within each user story's test sub-phase, all listed tests run in parallel (distinct files).
- Different user story **families** are not safely parallel across developers because US2/US3
  extend US1's controller/repository files, and US5/US6 extend US4's — but the two families
  (notifications vs. subscriptions) are independent of each other and can be staffed in parallel.

---

## Parallel Example: User Story 1

```bash
# Launch all tests for User Story 1 together:
Task: "Unit test ListNotificationsUseCase in src/test/java/.../core/usecase/ListNotificationsUseCaseTest.java"
Task: "Integration test DynamoNotificationRepository.query() in src/test/java/.../infrastructure/adapter/out/dynamo/DynamoNotificationRepositoryQueryIT.java"
Task: "MockMvc test GET /notification-events in src/test/java/.../infrastructure/adapter/in/rest/NotificationControllerListIT.java"
```

---

## Implementation Strategy

### MVP First (User Stories 1–3 only)

1. Complete Phase 1: Setup
2. Complete Phase 2: Foundational (CRITICAL — blocks all stories)
3. Complete Phase 3: User Story 1 (list) → **STOP and VALIDATE** independently
4. Complete Phase 4: User Story 2 (detail) → validate
5. Complete Phase 5: User Story 3 (replay) → validate
6. This is the MVP: the 3 endpoints explicitly required by the challenge are done and deployable

### Incremental Delivery

1. Setup + Foundational → foundation ready
2. US1 → US2 → US3 → MVP demoable (notification monitoring + recovery)
3. US4 → US5 → US6 → subscription self-service complete
4. Polish → metrics, logging, full quickstart validation

### Parallel Team Strategy

With two developers after Foundational is done:
- Developer A: notifications family (US1 → US2 → US3)
- Developer B: subscriptions family (US4 → US5 → US6)

Both families only share Foundational-phase code (ports, security, exception handling, DynamoDB/
SQS config), so they can proceed concurrently without file conflicts.

---

## Notes

- [P] tasks = different files, no dependencies.
- [Story] label maps each task to its user story for traceability.
- Tests are included per the constitution's non-negotiable TDD principle — verify they fail before
  implementing.
- Commit after each task or logical group.
- Stop at any checkpoint to validate a story independently.
- `DynamoNotificationRepository.java` and `NotificationController.java` are each touched by
  multiple tasks across US1/US2/US3 (same for the Subscription equivalents across US4/US5/US6) —
  this is intentional (one class, one method added per story) and is called out per task above so
  it isn't mistaken for a [P] opportunity.
