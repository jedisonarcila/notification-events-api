# Quickstart: Validating the Notification Events Self-Service API

This guide proves the feature end-to-end against a local environment. It does not contain
implementation code — see `data-model.md` for entity shapes, `contracts/openapi.yaml` for the
full request/response contracts, and `tasks.md` (once generated) for build-out steps.

## Prerequisites

- Java 21, Maven.
- Docker (for Testcontainers + LocalStack — DynamoDB and SQS).
- Two DynamoDB tables provisioned in LocalStack matching the existing production schema
  (`notification_events` with GSI `gsi-status`; `subscriptions`) — see `data-model.md` for the
  key/attribute shapes. In production these already exist; locally they must be created by the
  Testcontainers/LocalStack test setup before running integration tests.
- A `deliveries` SQS queue provisioned in LocalStack for replay-publish tests.
- A way to produce a test JWT with a `client_id` claim (e.g., a fixed test signing key configured
  as the resource server's JWKS source in the `test` Spring profile) — no real Cognito call is
  needed locally.

## Running the tests

```bash
# Domain unit tests only (no containers, fast feedback)
mvn test -Dtest=com.cobre.notifications.api.core.**

# Full suite, including Testcontainers + LocalStack integration tests and MockMvc controller tests
mvn verify
```

**Expected outcome**: all tests pass, in particular:
- Isolation tests: a use case invoked with client A's `clientId` never returns/mutates a fixture
  seeded under client B (SC-001).
- Replay tests: replay on a `FAILED` fixture publishes exactly one SQS message reusing the
  fixture's `notification_event_id`; replay on a `COMPLETED` fixture is rejected and publishes
  nothing (SC-003).
- SSRF tests: `WebhookUrl` construction rejects `http://...`, `https://169.254.169.254/...`,
  `https://localhost/...`, and private-range hosts; accepts a normal public `https://` URL
  (SC-004).
- Pagination tests: iterating all pages of a 10,000+ item fixture via `nextCursor` yields each
  item exactly once (SC-006).

## Manual smoke test (against a running instance)

Assumes the service is running locally (e.g., `mvn spring-boot:run` with the LocalStack profile
active) and `$TOKEN` holds a valid JWT for a test client.

```bash
# US-1: list notifications, most recent first
curl -s -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/notification-events?status=FAILED&limit=10"

# US-2: detail of one notification
curl -s -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/notification-events/$NOTIFICATION_ID"

# US-3: replay a failed notification (expect 202)
curl -s -o /dev/null -w "%{http_code}\n" -X POST -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/notification-events/$NOTIFICATION_ID/replay"

# US-4: create a subscription (expect 201)
curl -s -X POST -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"event_type":"payment.completed","webhook_url":"https://example.com/hooks/cobre"}' \
  "http://localhost:8080/subscriptions"

# US-4 (negative): SSRF-unsafe URL is rejected (expect 400)
curl -s -o /dev/null -w "%{http_code}\n" -X POST -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"event_type":"payment.completed","webhook_url":"http://169.254.169.254/latest/meta-data"}' \
  "http://localhost:8080/subscriptions"

# US-5: list my subscriptions
curl -s -H "Authorization: Bearer $TOKEN" "http://localhost:8080/subscriptions"

# US-6: deactivate a subscription (expect 204)
curl -s -o /dev/null -w "%{http_code}\n" -X DELETE -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/subscriptions/$SUBSCRIPTION_ID"

# Cross-tenant isolation check: a token for a different client requesting the same notification
# or subscription id must return 404, never the other client's data or a 403.
curl -s -o /dev/null -w "%{http_code}\n" -H "Authorization: Bearer $OTHER_CLIENT_TOKEN" \
  "http://localhost:8080/notification-events/$NOTIFICATION_ID"

# No token at all → 401
curl -s -o /dev/null -w "%{http_code}\n" "http://localhost:8080/notification-events"
```

## Success checklist

- [ ] `mvn verify` passes with no `Scan` operations observed against LocalStack DynamoDB (check
      the LocalStack request log / Testcontainers output).
- [ ] Every manual smoke-test call above returns the status code documented in
      `contracts/openapi.yaml`.
- [ ] The cross-tenant check returns 404, not 403 and not the other client's payload.
- [ ] The no-token check returns 401.
