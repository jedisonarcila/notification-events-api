# Phase 1 Data Model: Notification Events Self-Service API

Both entities below are persisted in DynamoDB tables that already exist (created by
`notification-events-delivery`'s infrastructure); this feature reads and writes them but does not
create or migrate the tables themselves. Domain model classes are pure Java (no `@DynamoDbBean`
annotations in `core/domain`) — the DynamoDB-specific item shape lives only in the
`infrastructure/adapter/out/dynamo/entity` classes that map to/from these domain models.

## NotificationEvent

Represents one delivery attempt's terminal outcome for a client's subscribed event
(spec.md Key Entity: **Notification**; tech spec: `NotificationEvent`).

| Field | Type | Notes |
|---|---|---|
| `clientId` | String | Owning tenant. Never settable by a request; always derived from the JWT. Table partition key. |
| `notificationEventId` | String | Deterministic id, `hash(event_id + subscription_id)`, generated upstream by the delivery worker. Globally unique; used for detail lookup and replay reuse (FR-012). |
| `eventType` | String | The subscribed event's type. |
| `deliveryStatus` | `DeliveryStatus` enum: `COMPLETED`, `FAILED` | Terminal only — no intermediate value exists or is ever exposed (constitution principle IV, FR-024). |
| `deliveryDate` | Instant / ISO-8601 timestamp | Used for filtering (FR-001) and ordering (FR-004); part of the table sort key (`delivery_date#notification_event_id`) and of the GSI sort key. |
| `attemptCount` | Integer | Number of delivery attempts made by the worker so far. Read-only from this API's perspective. |
| `lastError` | String, nullable | Present only when `deliveryStatus = FAILED`; null/absent when `COMPLETED`. |
| `webhookUrl` | `WebhookUrl` | The destination URL used for this delivery. Reused verbatim by replay (FR-012). |

**Validation rules**: none enforced by this API on write — this API never creates `NotificationEvent`
rows; it only reads them and, on replay, re-publishes a task referencing an existing row's
`notificationEventId` and `webhookUrl` (it does not mutate the row itself; the worker owns writing
the next terminal outcome).

**State transitions**: none within this API's authority. A `NotificationEvent` is always read as
already terminal (`COMPLETED` or `FAILED`); replay does not change the row directly, it enqueues a
new delivery attempt that the worker will eventually resolve to a (possibly new) terminal write —
that write is out of this API's scope (constitution boundary: no delivery/retry logic here).

**Access pattern → persistence shape** (table `notification_events`):
- List without status filter: Query PK = `client_id`, SK range on `delivery_date` (base table).
- List with status filter: Query GSI `gsi-status`, PK = `client_id#delivery_status`, SK range on
  `delivery_date`.
- Detail/replay lookup by id: resolved via the deterministic id (index or targeted query), **then**
  the item's `client_id` is checked against the token's `client_id` — a mismatch is treated as
  not-found (see research.md §4).
- Never a `Scan`.

## Subscription

Represents a client's configured link between an event type and a destination webhook
(spec.md Key Entity: **Subscription**).

| Field | Type | Notes |
|---|---|---|
| `clientId` | String | Owning tenant. Never accepted from a request body (FR-014, FR-022). Table partition key. |
| `subscriptionId` | String (UUID) | Generated on creation. |
| `eventType` | String | Required on create (FR-014). Part of the table sort key (`event_type#subscription_id`). |
| `webhookUrl` | `WebhookUrl` | Required on create; revalidated on every update (FR-015, FR-020). |
| `active` | boolean | Defaults to `true` on creation (FR-017); set to `false` on deactivation (FR-021) — soft delete, the row is never removed. |

**Validation rules**:
- `webhookUrl` must construct successfully as a `WebhookUrl` value object (https scheme; not
  loopback/private/link-local/metadata address) — enforced identically on create and update
  (FR-015).
- Creating a subscription with the exact same (`eventType`, `webhookUrl`) as an existing **active**
  subscription for the same client is rejected as a conflict (FR-025). Different `webhookUrl`
  values for the same `eventType` are always allowed (FR-016).

**State transitions**:
```
(create) → active=true ──deactivate──> active=false
```
There is no reactivation flow in scope (out of scope per spec.md — only create/list/get/update
URL/deactivate are defined user stories).

**Access pattern → persistence shape** (table `subscriptions`):
- Create: `PutItem`, PK = `client_id`, SK = `event_type#subscription_id`.
- List: Query PK = `client_id` (all of a client's subscriptions, across event types).
- Get one / Update / Deactivate: targeted `GetItem`/`UpdateItem` scoped to the client's PK; a
  lookup for a `subscriptionId` not owned by the caller returns not-found (FR-019), never another
  tenant's row.

## Shared value objects

- **`WebhookUrl`**: value object wrapping a validated destination URL. Cannot be constructed from a
  value that fails the SSRF rules (see research.md §7) — invalid input throws at construction time,
  which the HTTP adapter translates to a 400 response.
- **`Page<T>`**: generic pagination envelope — `items: List<T>`, `nextCursor: String | null`. Used
  for `Page<NotificationEvent>` (list notifications). Subscription listing is unpaginated per the
  spec (no pagination requirement stated for US-5).
- **`DeliveryStatus`**: enum, `COMPLETED` | `FAILED` only — no `PENDING`/`IN_FLIGHT` value exists in
  this domain (constitution principle IV, FR-024).
