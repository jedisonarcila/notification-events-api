# Phase 0 Research: Notification Events Self-Service API

All items in the Technical Context were resolved directly from `api-spec-tecnico.md` and the
project constitution — no `NEEDS CLARIFICATION` markers remain. This document records the
rationale and alternatives considered for the notable technical decisions, so future readers don't
have to reverse-engineer *why* from the code alone.

## 1. HTTP entry adapter: Spring Web (MVC) vs. WebFlux

- **Decision**: Spring Web (MVC) with `@RestController`.
- **Rationale**: Java 21 virtual threads give MVC's blocking model the throughput benefits usually
  reserved for reactive stacks, without the added complexity of a reactive programming model.
  Matches the sibling delivery service's stack choice for consistency across the two repos.
- **Alternatives considered**: Spring WebFlux — rejected; no back-pressure/streaming requirement
  exists in this API (all responses are small, page-bounded JSON), so reactive complexity buys
  nothing here.

## 2. Authentication: Spring Security OAuth2 resource server

- **Decision**: `spring-boot-starter-oauth2-resource-server`, validating Cognito-issued JWTs via
  `spring.security.oauth2.resourceserver.jwt.issuer-uri`, with JWKS cached (not fetched per
  request).
- **Rationale**: Cognito already issues M2M tokens (`client_credentials` grant) elsewhere in the
  system; this API only needs to *validate* them, which is exactly what a resource server does out
  of the box, including standard 401 handling for missing/invalid/expired tokens (FR-023).
- **Alternatives considered**: Custom JWT filter — rejected as reinventing a well-supported Spring
  mechanism for no added benefit; would also risk missing edge cases (clock skew, key rotation)
  that the standard resource server already handles.

## 3. client_id extraction and propagation

- **Decision**: Extract `client_id` from a JWT claim in the `Authentication` object at the
  controller boundary; pass it as the mandatory first parameter into every `UseCase` port method.
- **Rationale**: Makes the A01 isolation invariant (constitution principle VI) a compile-time
  requirement — a use case literally cannot be invoked without a `client_id` — rather than a
  runtime check that could be forgotten in one code path.
- **Alternatives considered**: Thread-local / request-scoped "current client" bean read implicitly
  inside repositories — rejected because it hides the isolation dependency, making it easy to miss
  in a new use case or repository method, and harder to unit-test in isolation.

## 4. Notification detail lookup by non-partition-key identifier

- **Decision**: `findById(clientId, notificationId)` resolves via the `notification_event_id`
  index/query, then **validates** that the returned item's `client_id` matches the token's
  `client_id` before returning it; a mismatch is treated identically to "not found."
- **Rationale**: The natural detail-lookup key (`notification_event_id`) is not the table's
  partition key (`client_id` is); an index lookup alone could technically return another tenant's
  item, so the explicit post-query ownership check is what actually enforces A01 here — not the
  index shape.
- **Alternatives considered**: Querying by `client_id` PK with a filter expression on
  `notification_event_id` — viable but the deterministic id is already globally unique
  (`hash(event_id + subscription_id)`), so an index lookup is more direct; both approaches still
  require the same post-query ownership check.

## 5. Pagination cursor

- **Decision**: Opaque, base64-encoded cursor wrapping DynamoDB's `LastEvaluatedKey`. Query params:
  `limit` (default 50, max 100), `cursor` (opaque). Response includes `nextCursor` only when more
  pages exist.
- **Rationale**: Avoids ever performing a `Scan` (a constitution/constraint requirement and
  SC-002), while keeping the cursor's internal shape a private implementation detail the client
  never needs to parse — satisfying FR-002/FR-005/SC-006 (no repeats/omissions across pages) as
  long as the underlying key is stable.
- **Alternatives considered**: Offset-based pagination — rejected; DynamoDB has no efficient offset
  semantics, and offset pagination is well-known to skip/repeat records when the underlying data
  set changes between pages, which directly conflicts with SC-006.

## 6. Replay mechanism

- **Decision**: `ReplayNotificationUseCase` loads the notification (with ownership check), rejects
  if status is not `FAILED` (409/422), otherwise builds a `DeliveryTask` reusing the *existing*
  `notification_event_id` and `webhook_url`, and publishes it to the `deliveries` SQS queue via
  `DeliveryTaskPublisher`. Responds 202 Accepted.
- **Rationale**: Reuses the exact idempotency mechanism the delivery worker already relies on
  (constitution principle III); this API does no delivery/retry logic itself (constitution
  boundary), it only re-injects a task, which keeps the "single terminal write" invariant
  (principle IV) intact even under concurrent replay attempts.
- **Alternatives considered**: Having this API call the client's webhook directly for an immediate
  "sync" retry — rejected; violates the constitution's boundary (delivery is exclusively the
  worker's job) and would duplicate retry/backoff logic that already exists in
  `notification-events-delivery`.

## 7. Webhook URL SSRF validation

- **Decision**: A `WebhookUrl` value object in the domain that cannot be constructed from an
  invalid value — scheme must be `https`; resolved address must not fall in loopback, private,
  or link-local ranges (including the `169.254.169.254` metadata endpoint) or `::1`/private IPv6.
  Applied identically on create and update.
- **Rationale**: Centralizing the rule inside a value object (pure domain, no framework) means the
  validation is enforced everywhere a `WebhookUrl` is used, satisfying FR-015 without relying on
  callers to remember to validate.
- **Alternatives considered**: A Bean Validation annotation/validator on the DTO — rejected as an
  adapter-layer solution; it would validate the raw string before it reaches the domain, but
  wouldn't stop a second, non-HTTP entry path (if one is ever added) from skipping validation,
  since the domain type itself would still accept unsafe values.

## 8. Testing strategy per layer

- **Decision**: JUnit 5 + mocks for the domain (`core/usecase`), Testcontainers + LocalStack for
  `infrastructure/adapter/out` (DynamoDB query/GSI/pagination, SQS publish), MockMvc with a stubbed
  JWT for `infrastructure/adapter/in/rest`.
- **Rationale**: Matches constitution principle II (TDD on the domain, no containers needed there)
  and gives fast unit feedback on the isolation/replay/SSRF rules while still proving the real
  DynamoDB access patterns (GSI query, pagination, no `Scan`) against a real (local) DynamoDB
  implementation rather than a mock that could hide query-shape mistakes.
- **Alternatives considered**: Mocking DynamoDB entirely (e.g., `DynamoDbEnhancedClient` mocks) —
  rejected for the adapter layer; a mock can't catch an accidental `Scan`, a wrong GSI key
  condition, or incorrect `LastEvaluatedKey` pagination behavior, which are exactly the risks this
  layer needs covered.
