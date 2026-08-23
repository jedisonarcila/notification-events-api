# Feature Specification: Notification Events Self-Service API

**Feature Branch**: `001-notification-events-api`

**Created**: 2026-08-22

**Status**: Draft

**Input**: User description: "@api-spec-funcional.md" — self-service API for Cobre's notification system, allowing a client (tenant) to query delivered-notification history, view a single notification's detail, manually replay a definitively-failed notification, and manage (CRUD) their event subscriptions. Multi-tenant, every request authenticated with an M2M token carrying `client_id`; every access strictly scoped to that `client_id`.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - List my delivered notifications with filters (Priority: P1)

As a client, I want to list the notifications from my delivered events, filtering by delivery date range and delivery status, so I can monitor what was delivered and what failed.

**Why this priority**: This is the primary monitoring capability of the API — without it, a client has no visibility into whether their integrations are receiving events at all. It is one of the three endpoints explicitly required by the challenge.

**Independent Test**: Can be fully tested by authenticating as a client with known delivered notifications, calling the listing endpoint with various date-range and status filters, and verifying only that client's matching notifications are returned, correctly paginated and ordered.

**Acceptance Scenarios**:

1. **Given** a client with both completed and failed notifications, **When** they list notifications without filters, **Then** they receive all of their own notifications, ordered by delivery date (most recent first), and none belonging to other clients.
2. **Given** a client with notifications in multiple states, **When** they filter by `delivery_status = FAILED`, **Then** only their failed notifications are returned.
3. **Given** a client with notifications across several dates, **When** they filter by a `from`/`to` delivery date range, **Then** only notifications delivered within that range are returned.
4. **Given** a client with more notifications than fit on one page, **When** they request a page and then request the next page using the returned cursor, **Then** the second page contains the following records with no repeats or omissions.
5. **Given** a client with no notifications matching the filters, **When** they list notifications, **Then** they receive an empty list, not an error.

---

### User Story 2 - View the detail of a single notification (Priority: P1)

As a client, I want to view the detail of a notification by its identifier, so I can inspect what happened with a specific delivery (status, attempts, last error, destination URL).

**Why this priority**: Complements listing by giving the drill-down needed to diagnose a specific delivery failure. Required by the challenge.

**Independent Test**: Can be fully tested by requesting the detail of a notification owned by the authenticated client and verifying the full set of fields is returned; and by requesting a notification owned by another client or a nonexistent one and verifying a not-found response in both cases.

**Acceptance Scenarios**:

1. **Given** a notification belonging to the authenticated client, **When** they request its detail, **Then** they receive its identifier, event type, delivery status, delivery date, attempt count, last error, and destination webhook URL.
2. **Given** a notification that exists but belongs to a different client, **When** the authenticated client requests its detail, **Then** they receive a not-found response (not a forbidden response), so the existence of the other client's record is not revealed.
3. **Given** a notification identifier that does not exist at all, **When** any authenticated client requests its detail, **Then** they receive a not-found response.

---

### User Story 3 - Replay a failed notification (Priority: P1)

As a client, I want to manually retry the delivery of a notification that failed definitively, so I can recover it once I've fixed the problem on my webhook.

**Why this priority**: This is the recovery mechanism that makes the monitoring in User Stories 1–2 actionable, and is required by the challenge.

**Independent Test**: Can be fully tested by triggering a replay on a notification in `FAILED` status owned by the client and verifying it is accepted and a new delivery attempt is queued using the same deterministic identifier; and by attempting replay on a `COMPLETED`, not-owned, or nonexistent notification and verifying the appropriate rejection.

**Acceptance Scenarios**:

1. **Given** a notification owned by the client in `FAILED` status, **When** they request a replay, **Then** the request is accepted (confirming acceptance, not completed delivery) and a new delivery attempt is queued reusing the same deterministic notification identifier.
2. **Given** a notification owned by the client already in `COMPLETED` status, **When** they request a replay, **Then** the request is rejected with a conflict response and no new delivery attempt is queued.
3. **Given** a notification that does not exist or belongs to another client, **When** a replay is requested, **Then** a not-found response is returned.

---

### User Story 4 - Create a subscription (Priority: P2)

As a client, I want to subscribe an event type to a webhook URL, so I can start receiving notifications for that event.

**Why this priority**: Enables self-service onboarding of new event flows without depending on manual provisioning, but is secondary to the monitoring/recovery capabilities above.

**Independent Test**: Can be fully tested by submitting a subscription request with an event type and a valid HTTPS webhook URL and verifying it is created, active, and owned by the caller's client; and by submitting an unsafe webhook URL and verifying rejection.

**Acceptance Scenarios**:

1. **Given** an authenticated client, **When** they create a subscription with an `event_type` and a valid `webhook_url`, **Then** a new subscription is created under their own `client_id` (ignoring any client identifier supplied in the request body), marked active, with a generated identifier.
2. **Given** an authenticated client, **When** they submit a `webhook_url` that fails the security validation (e.g., non-HTTPS scheme, or resolves to an internal/private/loopback/link-local address), **Then** the request is rejected with a clear, non-sensitive error message.
3. **Given** a client who already has a subscription for a given `event_type`, **When** they create another subscription for the same `event_type` with a different `webhook_url`, **Then** the new subscription is created without conflict.
4. **Given** a client who already has an active subscription for a given `event_type` and `webhook_url`, **When** they attempt to create another subscription with the exact same `event_type` and `webhook_url`, **Then** the request is rejected as a conflict.

---

### User Story 5 - List and view my subscriptions (Priority: P2)

As a client, I want to see my subscriptions, so I know which events I'm subscribed to and at which URLs.

**Why this priority**: Read visibility into configuration is needed to manage subscriptions, but has no urgency ahead of the P1 monitoring/recovery flows.

**Independent Test**: Can be fully tested by listing subscriptions for a client and verifying only their own are returned; and by requesting a specific subscription by identifier, including one owned by another client, and verifying correct visibility.

**Acceptance Scenarios**:

1. **Given** a client with multiple subscriptions, **When** they list their subscriptions, **Then** they receive only their own.
2. **Given** a subscription identifier owned by the client, **When** they request it directly, **Then** its details are returned.
3. **Given** a subscription identifier that does not exist or belongs to another client, **When** it is requested, **Then** a not-found response is returned.

---

### User Story 6 - Update or deactivate a subscription (Priority: P2)

As a client, I want to change a subscription's URL or deactivate it, so I can maintain my configuration without losing history.

**Why this priority**: Ongoing configuration maintenance; lower urgency than initial setup and monitoring.

**Independent Test**: Can be fully tested by updating the webhook URL of an owned subscription and verifying the new URL is revalidated and applied; and by deactivating a subscription and verifying it stops receiving new deliveries while its record remains queryable.

**Acceptance Scenarios**:

1. **Given** a subscription owned by the client, **When** they update its `webhook_url` to a new valid HTTPS URL, **Then** the URL is revalidated under the same security rules and updated.
2. **Given** a subscription owned by the client, **When** they update its `webhook_url` to an unsafe URL, **Then** the update is rejected.
3. **Given** a subscription owned by the client, **When** they deactivate it, **Then** it is marked inactive (its record is preserved, not deleted) and it no longer receives new deliveries.
4. **Given** a subscription identifier that does not exist or belongs to another client, **When** an update or deactivation is attempted, **Then** a not-found response is returned.

---

### Edge Cases

- A notification exists but belongs to another client → treated as not found, not forbidden.
- Replaying a notification already in `COMPLETED` status → rejected with a conflict response; no new attempt is queued.
- Replaying a notification identifier that does not exist → not found.
- Creating or updating a subscription with a `webhook_url` using a non-secure scheme (e.g., `http`) → rejected.
- Creating a subscription with the exact same `event_type` and `webhook_url` as an existing active subscription for that client → rejected as a conflict.
- Listing notifications with an inverted date range (`from` later than `to`) → rejected as an invalid request.
- Listing notifications with a malformed pagination cursor → rejected as an invalid request.
- A request without a valid, unexpired credential, on any endpoint → rejected before any data is accessed.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST allow an authenticated client to list their own delivered notifications, filterable by delivery date range (`from`/`to`) and by delivery status (`COMPLETED` / `FAILED`).
- **FR-002**: System MUST return notification listings in paginated form, providing a cursor that allows retrieving the next page without omitting or duplicating records.
- **FR-003**: System MUST return an empty list, not an error, when no notifications match the requested filters.
- **FR-004**: System MUST order notification listings by delivery date, most recent first.
- **FR-005**: System MUST reject a listing request whose date range is inverted (`from` later than `to`) or whose pagination cursor is malformed, as an invalid request.
- **FR-006**: System MUST allow an authenticated client to retrieve the full detail of a single notification they own, including its identifier, event type, delivery status, delivery date, attempt count, last error, and destination webhook URL.
- **FR-007**: System MUST return a not-found response (never a forbidden response) when a client requests a notification that exists but belongs to a different client, so the existence of the other client's record is never revealed.
- **FR-008**: System MUST return a not-found response when a requested notification does not exist at all.
- **FR-009**: System MUST allow an authenticated client to trigger a manual replay of a notification they own only when its delivery status is `FAILED`.
- **FR-010**: System MUST reject a replay request for a notification whose delivery status is `COMPLETED` with a conflict response, without performing any retry action.
- **FR-011**: System MUST reject a replay request for a notification that does not exist or does not belong to the requesting client, using the same not-found response used elsewhere.
- **FR-012**: System MUST re-submit a replayed notification for delivery reusing the same deterministic identifier as the original notification, so that downstream idempotent processing is preserved and no duplicate notification record is created.
- **FR-013**: System MUST respond to an accepted replay request confirming the retry was accepted for processing, not that delivery has completed, since replay is asynchronous.
- **FR-014**: System MUST allow an authenticated client to create a subscription associating an event type with a destination webhook URL, deriving the owning client solely from the caller's credential and ignoring any client identifier supplied in the request.
- **FR-015**: System MUST validate every webhook URL, at both creation and update, to ensure it uses a secure transport scheme and does not resolve to an internal, private, loopback, or link-local network destination (including the cloud metadata address), rejecting the request with a clear, non-sensitive error message when validation fails.
- **FR-016**: System MUST allow a client to hold multiple subscriptions for the same event type pointing to different webhook URLs, without treating this as a conflict.
- **FR-017**: System MUST mark every newly created subscription as active by default.
- **FR-018**: System MUST allow an authenticated client to list all of their own subscriptions and to retrieve one of their own subscriptions by its identifier.
- **FR-019**: System MUST return a not-found response when a client requests a subscription that does not exist or does not belong to them.
- **FR-020**: System MUST allow an authenticated client to update the webhook URL of their own subscription, re-validating the new URL under the same rules used at creation.
- **FR-021**: System MUST allow an authenticated client to deactivate their own subscription without deleting its historical record, and a deactivated subscription MUST NOT receive new notification deliveries thereafter.
- **FR-022**: System MUST scope every read and write operation on notifications and subscriptions to the client identifier carried by the caller's authenticated credential, never to a client identifier supplied in the request path or body.
- **FR-023**: System MUST reject any request that lacks a valid, unexpired credential, without executing the requested operation.
- **FR-024**: System MUST expose only notifications with a terminal delivery outcome (`COMPLETED` or `FAILED`); notifications still in progress MUST NOT be visible through the API.
- **FR-025**: System MUST reject a subscription creation request as a conflict when the requesting client already has an active subscription with the exact same `event_type` and `webhook_url`; creating subscriptions for the same `event_type` with different `webhook_url` values remains allowed.

### Key Entities

- **Notification**: A record of one delivery attempt outcome for a client's subscribed event, owned by exactly one client. Key attributes: notification identifier, event type, delivery status (terminal: completed or failed), delivery date, number of delivery attempts made, the last error encountered (if any), and the destination webhook URL used.
- **Subscription**: A client's configured link between an event type and a destination webhook URL, owned by exactly one client. Key attributes: subscription identifier, event type, destination webhook URL, and an active/inactive flag. A client may hold several subscriptions across different event types and, potentially, several per event type.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A request authenticated as one client never returns or modifies data belonging to a different client — verified with 100% pass rate across isolation tests covering every endpoint.
- **SC-002**: Filtering notifications by delivery status returns only the matching notifications, with response times that stay flat as total notification volume grows (no full-dataset scan behavior).
- **SC-003**: Replaying a notification already in a completed state is rejected 100% of the time without triggering a new delivery attempt; replaying a failed notification is accepted 100% of the time and results in exactly one new delivery attempt with no duplicate notification record created.
- **SC-004**: 100% of subscription requests whose webhook URL targets an internal, private, loopback, or link-local network destination (including the cloud metadata address) are rejected before being stored.
- **SC-005**: 100% of requests without a valid credential are rejected before any business logic executes.
- **SC-006**: Paginated notification listings never repeat or omit a record across consecutive pages, verified across listings of at least 10,000 notifications.

## Assumptions

- The client's identifier always arrives as a claim on the caller's authentication credential; the API only reads it, never issues or manages credentials.
- The underlying data stores already exist, created by the companion delivery service; this feature reads and writes to them but does not create them.
- Replay only applies to notifications in a terminal `FAILED` state, consistent with "definitively failed" in the source requirements.
- Non-standard ports on webhook URLs are not restricted by default; only scheme and network-destination validation are enforced, per the source requirements marking port restriction as optional.
- Identity issuance and the webhook-receiving system on the client's side are external dependencies, fully out of scope for this feature.
