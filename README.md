# notification-events-api

API HTTP self-service del sistema de notificaciones de Cobre. Permite a un cliente (tenant)
consultar el historial de sus notificaciones entregadas, ver el detalle de una en particular,
reintentar (`replay`) las que fallaron definitivamente, y gestionar sus suscripciones
(qué eventos recibe y a qué URL de webhook).

Es uno de los dos servicios del reto Cobre Notifications. Comparte el núcleo de dominio
hexagonal con `notification-events-delivery` (el worker que consume SQS y hace la entrega
real); esta API solo lee/escribe el desenlace ya persistido y expone el CRUD de suscripciones.
Ver [`api-spec-funcional.md`](./api-spec-funcional.md) y [`api-spec-tecnico.md`](./api-spec-tecnico.md)
para el detalle de negocio y de diseño.

## Stack

- Java 21 (virtual threads habilitados)
- Spring Boot 3.3.4 + Maven
- Spring Security (OAuth2 resource server, valida JWT M2M de Cognito)
- Spring Cloud AWS 3.1.1 — DynamoDB Enhanced Client, SQS
- Micrometer → CloudWatch
- JUnit 5 (núcleo) + Testcontainers/LocalStack (adaptadores)

## Arquitectura

Hexagonal estricta: `core/domain` no depende de Spring ni del SDK de AWS.

```
src/main/java/com/cobre/notifications/api/
├── core/
│   ├── domain/           # Subscription, NotificationEvent, WebhookUrl, DeliveryStatus, Page...
│   ├── ports/in/         # SubscriptionUseCase, NotificationUseCase
│   ├── ports/out/        # SubscriptionRepository, NotificationRepository, DeliveryTaskPublisher
│   └── usecase/          # implementaciones de los puertos de entrada
├── infrastructure/
│   └── adapter/
│       ├── in/rest/      # Controllers, DTOs, ClientIdResolver, GlobalExceptionHandler
│       └── out/
│           ├── dynamo/   # DynamoSubscriptionRepository, DynamoNotificationRepository
│           └── sqs/      # SqsDeliveryTaskPublisher (publica el replay)
└── application/config/   # Beans de Spring: seguridad, AWS, métricas, casos de uso
```

## Prerrequisitos

- JDK 21
- Docker (para Testcontainers/LocalStack — solo se usa en `mvn verify`, no en `mvn test`)
- No hace falta Maven instalado: el repo incluye el wrapper (`./mvnw` / `mvnw.cmd`)

## Configuración

La app se configura por variables de entorno (ver [`application.yml`](./src/main/resources/application.yml)):

| Variable              | Default              | Descripción                                                        |
|-----------------------|-----------------------|---------------------------------------------------------------------|
| `COGNITO_ISSUER_URI`  | *(vacío)*             | Issuer URI del User Pool de Cognito (JWKS se resuelve desde acá). Requerido para validar JWT. |
| `AWS_REGION`          | `us-east-1`           | Región AWS de DynamoDB/SQS.                                        |
| `TABLE_EVENTS`        | `notification_events` | Nombre de la tabla de notificaciones (la crea/escribe el delivery). |
| `TABLE_SUBS`          | `subscriptions`       | Nombre de la tabla de suscripciones.                                |
| `QUEUE_DELIVERIES_URL`| `deliveries`          | Cola SQS donde el replay reencola una tarea de entrega.             |

Credenciales AWS: se resuelven con la cadena estándar del SDK (variables de entorno,
perfil `~/.aws/credentials`, rol de la task en ECS, etc.) — no hay configuración propia
de access key/secret en el proyecto.

## Puesta en marcha local

El servicio necesita: la tabla `notification_events` (PK `client_id`, SK `sk`, GSI
`gsi-status` con PK `client_id_status` / SK `delivery_date`), la tabla `subscriptions`
(PK `client_id`, SK `sk`) y la cola SQS `deliveries`. En un entorno real ya existen
(las crea el `delivery` vía Terraform); para correr localmente sin AWS real, usa LocalStack.

1. **Levantar LocalStack** (DynamoDB + SQS):
   ```bash
   docker run -d --name localstack -p 4566:4566 -e SERVICES=dynamodb,sqs localstack/localstack:3.7
   ```

2. **Crear las tablas y la cola** contra LocalStack con AWS CLI:
   ```bash
   export AWS_ACCESS_KEY_ID=test
   export AWS_SECRET_ACCESS_KEY=test
   export AWS_DEFAULT_REGION=us-east-1
   ENDPOINT=http://localhost:4566

   aws dynamodb create-table --endpoint-url $ENDPOINT \
     --table-name notification_events \
     --billing-mode PAY_PER_REQUEST \
     --attribute-definitions \
       AttributeName=client_id,AttributeType=S \
       AttributeName=sk,AttributeType=S \
       AttributeName=client_id_status,AttributeType=S \
       AttributeName=delivery_date,AttributeType=S \
     --key-schema AttributeName=client_id,KeyType=HASH AttributeName=sk,KeyType=RANGE \
     --global-secondary-indexes '[{
       "IndexName": "gsi-status",
       "KeySchema": [
         {"AttributeName":"client_id_status","KeyType":"HASH"},
         {"AttributeName":"delivery_date","KeyType":"RANGE"}
       ],
       "Projection": {"ProjectionType":"ALL"}
     }]'

   aws dynamodb create-table --endpoint-url $ENDPOINT \
     --table-name subscriptions \
     --billing-mode PAY_PER_REQUEST \
     --attribute-definitions AttributeName=client_id,AttributeType=S AttributeName=sk,AttributeType=S \
     --key-schema AttributeName=client_id,KeyType=HASH AttributeName=sk,KeyType=RANGE

   aws sqs create-queue --endpoint-url $ENDPOINT --queue-name deliveries
   ```

3. **Arrancar la API** apuntando al endpoint de LocalStack (Spring Cloud AWS respeta
   `spring.cloud.aws.*.endpoint` — se puede pasar como propiedades del run):
   ```bash
   ./mvnw spring-boot:run \
     -Dspring-boot.run.jvmArguments="-Dspring.cloud.aws.dynamodb.endpoint=http://localhost:4566 -Dspring.cloud.aws.sqs.endpoint=http://localhost:4566 -Dspring.cloud.aws.credentials.access-key=test -Dspring.cloud.aws.credentials.secret-key=test -Dspring.cloud.aws.region.static=us-east-1"
   ```

   En Windows (PowerShell) usa `mvnw.cmd` en lugar de `./mvnw`.

4. **Autenticación en local**: la app es un resource server OAuth2 puro — sin
   `COGNITO_ISSUER_URI` válido no puede validar tokens. Para probar endpoints sin un
   User Pool real, la forma más simple es levantar el contexto con un perfil de test que
   desactive/mockee seguridad (ver `SecurityTestConfig` / `TestJwt` en `src/test`) en vez
   de correr `spring-boot:run` contra un issuer real.

Sin este setup, la app arranca igual (todos los valores tienen default), pero las
llamadas a DynamoDB/SQS fallarán al no encontrar el endpoint/tablas.

## Tests

```bash
./mvnw test      # unitarios del núcleo (*Test.java) — rápidos, sin Spring ni contenedores
./mvnw verify     # + integración (*IT.java) — levanta LocalStack vía Testcontainers automáticamente
```

No hace falta LocalStack corriendo a mano para `mvn verify`: `LocalStackTestBase` lo
levanta como contenedor Testcontainers y provisiona tablas/cola antes de los tests.

## Build y Docker

```bash
./mvnw clean package                 # genera target/notification-events-api-*.jar
docker build -t notification-events-api .
docker run -p 8080:8080 \
  -e COGNITO_ISSUER_URI=https://cognito-idp.us-east-1.amazonaws.com/us-east-1_XXXXXXX \
  -e AWS_REGION=us-east-1 \
  notification-events-api
```

El `Dockerfile` es multi-stage (build con Maven, runtime solo con JRE 21) y corre como
usuario no-root.

## Endpoints

Todas las rutas requieren `Authorization: Bearer <jwt>` (token M2M de Cognito con claim
`client_id`). Sin token válido → `401`. Un recurso que existe pero es de otro cliente
→ `404` (nunca `403`, para no revelar su existencia).

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/notification_events` | Lista notificaciones del cliente (`from`, `to`, `status`, `cursor`, `limit`) |
| GET | `/notification_events/{id}` | Detalle de una notificación |
| POST | `/notification_events/{id}/replay` | Reintenta una notificación `FAILED` (202 Accepted) |
| POST | `/subscriptions` | Crea una suscripción |
| GET | `/subscriptions` | Lista suscripciones del cliente |
| GET | `/subscriptions/{subscriptionId}` | Obtiene una suscripción |
| PUT | `/subscriptions/{subscriptionId}` | Actualiza la `webhookUrl` de una suscripción |
| DELETE | `/subscriptions/{subscriptionId}` | Desactiva (soft) una suscripción |

Contrato completo en [`specs/001-notification-events-api/contracts/openapi.yaml`](./specs/001-notification-events-api/contracts/openapi.yaml).

### Ejemplos

```bash
TOKEN="<jwt>"
BASE_URL="http://localhost:8080"

# Listar notificaciones fallidas
curl -s "$BASE_URL/notification_events?status=FAILED&limit=20" \
  -H "Authorization: Bearer $TOKEN"

# Detalle
curl -s "$BASE_URL/notification_events/abc123" \
  -H "Authorization: Bearer $TOKEN"

# Replay
curl -s -X POST "$BASE_URL/notification_events/abc123/replay" \
  -H "Authorization: Bearer $TOKEN"

# Crear suscripción
curl -s -X POST "$BASE_URL/subscriptions" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"event_type":"payment.completed","webhook_url":"https://miapp.example.com/webhooks"}'
```

JSON en `snake_case` (request y response), vía `spring.jackson.property-naming-strategy: SNAKE_CASE`.

### Errores

```json
{ "code": "NOT_FOUND", "message": "Subscription not found" }
```

`code` ∈ `NOT_FOUND` (404), `CONFLICT` (409, ej. replay de una `COMPLETED`),
`INVALID_REQUEST` (400, ej. `webhook_url` no-https o apuntando a rango privado/SSRF),
`INTERNAL_ERROR` (500).

## Seguridad

- Aislamiento por `client_id`: siempre viene del claim del JWT, nunca del path/body
  (`ClientIdResolver`); las tablas usan `client_id` como partition key.
- `WebhookUrl` (value object en el dominio) rechaza esquemas no-`https` y URLs que
  resuelven a rangos privados/link-local (incluye `169.254.169.254`, el endpoint de
  metadata) — mitigación SSRF al crear/actualizar suscripciones.

> **Nota:** `GlobalExceptionHandler.handleUnexpected` tiene actualmente un bloque de
> debug marcado explícitamente `DEBUG TEMPORAL — REVERTIR ANTES DE ENTREGAR` que expone
> el detalle real de la excepción (clase + mensaje) en las respuestas 500. Revisar y
> revertir antes de desplegar a un entorno real — filtra información interna.
