# Especificación Técnica — notification-events-api

## Propósito
Implementar la API self-service del sistema de notificaciones de Cobre, reutilizando el núcleo de dominio hexagonal compartido con `notification-events-delivery`. Este documento alimenta la fase `/plan` de Spec Kit.

## Stack (idéntico al delivery, por coherencia)
- **Java 21** (virtual threads habilitados).
- **Spring Boot 3.3.4**, Maven.
- **Arquitectura hexagonal** estricta (puertos y adaptadores).
- **Spring Web** (MVC con RestController) como adaptador de entrada HTTP.
- **Spring Security** como resource server OAuth2 (valida JWT de Cognito con JWKS cacheado).
- **Spring Cloud AWS**: `DynamoDbTemplate` (Enhanced Client) para las tablas, cliente SQS para el replay.
- **Micrometer + CloudWatch Metrics** para observabilidad.
- **JUnit 5 + Testcontainers + LocalStack** para tests (DynamoDB y SQS locales).
- Paquete base: `com.cobre.notifications.api` (paralelo a `com.cobre.notifications.delivery`).

## Principios (heredados de la constitución del proyecto)
- Hexagonal estricta: el dominio no conoce HTTP, DynamoDB ni AWS. Depende de interfaces (puertos).
- TDD test-first: los casos de uso y las reglas de aislamiento se cubren con tests unitarios sin infra.
- Aislamiento A01 en el núcleo: el `client_id` del token entra al dominio como parámetro; toda operación lo exige. No es un `if` opcional, es un argumento obligatorio de cada caso de uso.

## Estructura hexagonal

### Dominio (núcleo puro, sin dependencias de framework)
Modelos de dominio (reutiliza los del delivery donde aplique):
- `NotificationEvent` (o `DeliveryOutcome`): el desenlace persistido — id, event_type, status, date, attempt_count, last_error, webhook_url.
- `Subscription`: client_id, subscription_id, event_type, webhook_url, active.
- `DeliveryStatus` (enum): `COMPLETED`, `FAILED`.
- `Page<T>`: envoltura de paginación (items + cursor de continuación).
- `WebhookUrl` (value object): encapsula la validación SSRF; no se puede construir una `WebhookUrl` inválida.

### Puertos de entrada (casos de uso — interfaces que el adaptador HTTP invoca)
- `ListNotificationsUseCase`: `Page<NotificationEvent> list(clientId, filtro, cursor)`.
- `GetNotificationUseCase`: `Optional<NotificationEvent> get(clientId, notificationId)`.
- `ReplayNotificationUseCase`: `void replay(clientId, notificationId)` — valida estado FAILED y re-encola.
- `CreateSubscriptionUseCase`, `ListSubscriptionsUseCase`, `GetSubscriptionUseCase`, `UpdateSubscriptionUseCase`, `DeactivateSubscriptionUseCase`.

Cada caso de uso recibe el `clientId` como **primer parámetro obligatorio** — así el aislamiento es explícito y testeable.

### Puertos de salida (interfaces que el dominio usa; los adaptadores las implementan)
- `NotificationRepository`: `Page<NotificationEvent> query(clientId, filtro, cursor)`, `Optional<NotificationEvent> findById(clientId, notificationId)`.
- `SubscriptionRepository`: CRUD scoped por clientId (reutiliza/extiende el del delivery).
- `DeliveryTaskPublisher`: `void publish(DeliveryTask)` — para el replay, encola en la cola `deliveries` (mismo puerto/adaptador SQS que el delivery usa para el fan-out).

### Adaptadores de entrada
- `NotificationController` (REST): mapea los 3 endpoints de notificaciones. Extrae el `client_id` del `Authentication` (JWT claim), nunca del path/body. Traduce filtros de query params a objetos de dominio.
- `SubscriptionController` (REST): mapea el CRUD de suscripciones. Mismo patrón de extracción de `client_id`.
- `GlobalExceptionHandler` (`@RestControllerAdvice`): traduce excepciones de dominio a códigos HTTP (404, 400, 409, etc.) con cuerpos de error consistentes.

### Adaptadores de salida
- `DynamoNotificationRepository`: implementa `NotificationRepository`. Query principal por PK=client_id + SK range (fecha); query por estado vía el GSI `gsi-status` (PK=client_id#delivery_status). Paginación con `LastEvaluatedKey` de DynamoDB, serializado/deserializado como cursor opaco.
- `DynamoSubscriptionRepository`: ya existe en el delivery; se reutiliza o se extiende con las operaciones de escritura (put, update, delete lógico). **Importante:** usa las entidades con `@DynamoDbAttribute` en snake_case (client_id, sk, etc.) — mismo fix que se aplicó en el delivery.
- `SqsDeliveryTaskPublisher`: implementa `DeliveryTaskPublisher`; publica en la cola `deliveries` para el replay.

## Detalles de implementación por endpoint

### GET /notification-events (list)
- Query params: `from` (ISO-8601), `to` (ISO-8601), `status` (COMPLETED|FAILED), `cursor` (opaco), `limit` (default 50, máx 100).
- Sin `status`: Query por PK=client_id, SK between `from`/`to` sobre la tabla base.
- Con `status`: Query sobre el GSI `gsi-status`, PK=`client_id#status`, SK range por fecha.
- Paginación: el `cursor` codifica el `LastEvaluatedKey` de DynamoDB (base64 de la clave). La respuesta incluye `nextCursor` si hay más páginas.
- Nunca hace `Scan`.

### GET /notification-events/{id} (detail)
- `findById(clientId, id)`: el repositorio DEBE incluir el `client_id` en la búsqueda. Como el id determinista no es la PK (la PK es client_id), se resuelve con Query por client_id + filtro por notification_event_id, o vía el GSI `notification_event_id-index` **validando después que el `client_id` del ítem coincide con el del token**.
- Si el ítem no existe o su client_id ≠ token → 404.

### POST /notification-events/{id}/replay
- Carga la notificación con `findById(clientId, id)` (mismo aislamiento).
- Si no existe / otro cliente → 404.
- Si `status != FAILED` → 409/422.
- Si FAILED → construye una `DeliveryTask` reutilizando el `notification_event_id` existente y la `webhook_url` de la notificación, y la publica en la cola `deliveries` vía `DeliveryTaskPublisher`.
- Responde 202 Accepted.
- La idempotencia la garantiza el `notification_event_id` determinista: si el replay se procesa y ya estaba completed por otra vía, el delivery lo maneja idempotente.

### CRUD /subscriptions
- POST: valida `webhook_url` construyendo el value object `WebhookUrl` (falla → 400). Genera `subscription_id` (UUID). Escribe con PK=client_id, SK=`event_type#subscription_id`.
- GET (lista): Query por PK=client_id (todas las suscripciones del cliente).
- GET /{id}: Query/GetItem scoped; 404 si no es del cliente.
- PUT /{id}: revalida `webhook_url`; actualiza la fila.
- DELETE /{id}: soft-disable (`active=false`), no borra.

## Seguridad
- **Resource server**: `spring-boot-starter-oauth2-resource-server`. Configurar el issuer/JWKS de Cognito (`spring.security.oauth2.resourceserver.jwt.issuer-uri`). Las llaves se cachean; el emisor no está en el hot path.
- **Extracción de client_id**: de un claim del JWT (el que Cognito use para el M2M client, típicamente `client_id` o un custom claim). Se expone como parámetro a los casos de uso.
- **Autorización por objeto (A01)**: en el núcleo, cada caso de uso exige el client_id; los repositorios lo usan como PK. Ningún endpoint acepta client_id externo.
- **SSRF**: el value object `WebhookUrl` centraliza la validación (esquema https, no rangos privados, no metadata endpoint). Se aplica en create y update.
- **Errores**: 404 para recursos de otro cliente (no 403), para no revelar existencia.

## Configuración (application.yml, patrón del delivery)
- Nombres de tabla y cola por variable de entorno con default: `${TABLE_EVENTS:notification_events}`, `${TABLE_SUBS:subscriptions}`, `${QUEUE_DELIVERIES_URL:deliveries}`.
- Issuer de Cognito por variable de entorno.
- Región AWS por entorno.

## Infraestructura (ya existe, se reutiliza)
- La API se despliega en el ECS Fargate ya provisionado (servicio `notification-events-api`, hoy en `desired_count = 0`; se sube a ≥1 al desplegar).
- Entra por el API Gateway HTTP API ya creado (rutas + JWT authorizer de Cognito + VPC Link a Fargate).
- Usa las tablas DynamoDB y la cola `deliveries` ya existentes.
- **Permisos IAM del task role de la API** (a añadir en `iam.tf`, aprendidos del delivery): `dynamodb:Query/GetItem/PutItem/UpdateItem` sobre ambas tablas **y sus índices** (`.../index/*`); `kms:Decrypt`/`kms:GenerateDataKey` sobre la CMK (tablas cifradas); `sqs:SendMessage` sobre `deliveries` (para el replay); `cloudwatch:PutMetricData` (métricas). Mismo patrón de menor privilegio que el delivery.
- Imagen: nuevo repo ECR `notification-events-api` (ya creado); build multi-stage igual que el delivery; variable `image_tag_api`.

## Testing
- Unitarios de dominio: casos de uso con repositorios mock — probar aislamiento (client_id A no ve datos de B), reglas de replay (solo FAILED), validación SSRF de WebhookUrl.
- Integración con Testcontainers + LocalStack: DynamoDB (query, GSI, paginación) y SQS (publish del replay).
- Tests de controlador (MockMvc) con JWT mockeado: verificar 401 sin token, 404 cross-tenant, 400 SSRF, 409 replay de completed.

## Entregables Spec Kit esperados
Al correr el flujo (`/speckit-constitution` reusa la del delivery, `/speckit-specify` desde este funcional, `/plan` desde este técnico, `/speckit-tasks`, `/speckit-implement`), se esperan en `specs/00X-notification-api/`: spec.md, plan.md, tasks.md, data-model.md (reusa el del delivery), research.md, quickstart.md, contracts/ (OpenAPI de los 8 endpoints), checklists/requirements.md.
