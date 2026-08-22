# Especificación Funcional — notification-events-api

## Contexto

`notification-events-api` es la **API self-service** del sistema de notificaciones de Cobre. Es uno de los dos servicios del reto (el otro, `notification-events-delivery`, ya está construido y desplegado). Ambos comparten el **mismo núcleo de dominio hexagonal**; lo que cambia es el adaptador de entrada: el delivery entra por colas SQS, la API entra por HTTP.

La API permite a un cliente (tenant) de Cobre:
1. Consultar el historial de sus notificaciones entregadas (con filtros).
2. Ver el detalle de una notificación puntual.
3. Reintentar manualmente ("replay") una notificación que falló definitivamente.
4. Gestionar sus suscripciones (CRUD): a qué eventos se suscribe y a qué URL de webhook.

La API es **multi-tenant**: cada request está autenticada con un token M2M (Cognito `client_credentials`) que porta el `client_id`. **Todo el acceso a datos se acota por ese `client_id`** — un cliente nunca ve ni toca datos de otro. Este aislamiento es la mitigación central de A01 (Broken Access Control) y es la invariante de seguridad principal del sistema.

## Actores

- **Cliente (tenant M2M):** un sistema de un cliente de Cobre, autenticado con token M2M. Es quien consume la API. Cada cliente se identifica por su `client_id`, presente en el token.
- **Emisor de identidad (Cognito):** emite los tokens M2M; fuera del alcance de este servicio (ya desplegado). La API solo **valida** el token.

## Alcance

### Dentro de alcance
- Los 3 endpoints del enunciado: listar notificaciones, detalle de una, replay de una fallida.
- CRUD de suscripciones (crear, listar, obtener, actualizar, desactivar).
- Autorización por objeto: todo scoped por `client_id` del token.
- Validación de URL de webhook contra SSRF al crear/editar suscripciones.
- Paginación de la lista de notificaciones.
- Validación de entrada y manejo de errores con respuestas HTTP correctas.

### Fuera de alcance
- La entrega de notificaciones (es del `notification-events-delivery`, ya construido).
- La emisión de tokens (es de Cognito, ya desplegado).
- El simulador / receptor de webhooks (andamiaje de prueba, no del reto).
- Consulta de notificaciones **en vuelo**: la API solo ve notificaciones con desenlace terminal (`COMPLETED`/`FAILED`), porque el delivery solo persiste el resultado final (lo en-vuelo vive en SQS). Esto es una consecuencia aceptada del diseño del delivery.

## Historias de usuario

### US-1 (P1) — Listar mis notificaciones con filtros
Como cliente, quiero listar las notificaciones de mis eventos entregados, filtrando por rango de fecha y por estado de entrega, para monitorear qué se entregó y qué falló.

**Criterios de aceptación:**
- El listado devuelve **solo** notificaciones del `client_id` del token.
- Soporta filtro por rango de `delivery_date` (desde/hasta).
- Soporta filtro por `delivery_status` (`COMPLETED` / `FAILED`).
- Devuelve resultados paginados (la respuesta incluye un cursor para la siguiente página).
- Si no hay resultados, devuelve una lista vacía (no error).
- Ordenado por `delivery_date` (más reciente primero, o el orden que la clave permita eficientemente).

### US-2 (P1) — Ver el detalle de una notificación
Como cliente, quiero ver el detalle de una notificación por su identificador, para inspeccionar qué pasó con una entrega concreta (estado, intentos, último error, URL destino).

**Criterios de aceptación:**
- Devuelve el detalle **solo si** la notificación pertenece al `client_id` del token.
- Si la notificación existe pero es de **otro** cliente → responde **404** (no 403), para no revelar la existencia del recurso (evita enumeración / IDOR).
- Si no existe → **404**.
- El detalle incluye: `notification_event_id`, `event_type`, `delivery_status`, `delivery_date`, `attempt_count`, `last_error`, `webhook_url`.

### US-3 (P1) — Reintentar (replay) una notificación fallida
Como cliente, quiero reintentar manualmente la entrega de una notificación que falló definitivamente, para recuperarla una vez que arreglé el problema de mi webhook.

**Criterios de aceptación:**
- Solo se puede hacer replay de notificaciones del `client_id` del token (mismo aislamiento que US-2).
- Solo se puede reintentar una notificación en estado **`FAILED`**. Si está `COMPLETED` → **409 Conflict** (o 422), no se reintenta lo ya entregado.
- Si la notificación no existe o es de otro cliente → **404**.
- El replay **re-inyecta** la tarea de entrega en el flujo (encola en la cola `deliveries` una nueva tarea para esa notificación), reutilizando el `notification_event_id` determinista para no romper idempotencia.
- La respuesta confirma que el replay fue **aceptado** (202 Accepted), no que la entrega ya ocurrió (es asíncrona).

### US-4 (P2) — Crear una suscripción
Como cliente, quiero suscribir un tipo de evento a una URL de webhook, para empezar a recibir notificaciones de ese evento.

**Criterios de aceptación:**
- La suscripción se crea bajo el `client_id` del token (no se acepta `client_id` en el body).
- Requiere `event_type` y `webhook_url`.
- La `webhook_url` se **valida contra SSRF** (ver reglas abajo). Si es inválida → **400** con mensaje claro.
- Genera un `subscription_id`.
- Un cliente puede tener **varias** suscripciones para el mismo `event_type` (distintas URLs) — no hay conflicto.
- La suscripción nace `active = true`.

### US-5 (P2) — Listar / obtener mis suscripciones
Como cliente, quiero ver mis suscripciones, para saber a qué eventos estoy suscrito y a qué URLs.

**Criterios de aceptación:**
- Lista solo las suscripciones del `client_id` del token.
- Permite obtener una suscripción puntual por `subscription_id` (404 si no es suya o no existe).

### US-6 (P2) — Actualizar / desactivar una suscripción
Como cliente, quiero cambiar la URL de una suscripción o desactivarla, para mantener mi configuración sin borrar historial.

**Criterios de aceptación:**
- Solo sobre suscripciones del `client_id` del token (404 si no).
- Al cambiar la `webhook_url`, se **revalida contra SSRF**.
- Desactivar = `active = false` (soft-disable, no se borra la fila). El matcher del delivery ya ignora las `active = false`.

## Reglas de negocio transversales

### Aislamiento por cliente (A01 — invariante central)
- **Toda** query y **toda** mutación se acotan por el `client_id` extraído del **token**, nunca por un `client_id` recibido en el path o el body.
- El aislamiento es **estructural**: las tablas DynamoDB tienen `client_id` como partition key, así que una query siempre lleva el `client_id` del token como PK — es imposible traer datos de otro tenant.
- Para recursos de otro cliente, se responde **404**, no 403 (no revelar existencia).

### Validación de URL de webhook (mitigación SSRF — capa de registro)
Al crear o actualizar una suscripción, la `webhook_url` debe:
- Usar esquema **`https`** (rechazar `http`, `file`, `gopher`, etc.).
- **No** resolver a rangos internos/privados: `127.0.0.0/8`, `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `169.254.0.0/16` (link-local, incluye el endpoint de metadata `169.254.169.254`), `::1`, direcciones IPv6 privadas.
- **No** apuntar a `localhost` ni a nombres que resuelvan a las anteriores.
- Rechazar puertos no estándar si se decide restringir (opcional).
Si la URL falla la validación → **400** con mensaje que explique el motivo (sin filtrar detalles internos).

### Autenticación (A07)
- Toda ruta requiere un token M2M válido (Cognito `client_credentials`), validado en dos capas: el **JWT authorizer nativo de API Gateway** (borde) y **Spring Security** (núcleo, resource server con JWKS cacheado).
- Sin token o token inválido/expirado → **401**.
- La autorización por objeto (A01) la resuelve el núcleo, no el borde.

### Estados de notificación
- Una notificación en la tabla solo tiene desenlace terminal: `COMPLETED` o `FAILED`.
- No existe `PENDING`/`IN_FLIGHT` en la tabla (lo en-vuelo vive en SQS). La API no los expone.

## Modelo de datos (lectura — ya existe, creado por el delivery)

La API **lee y escribe sobre las mismas tablas** que usa el delivery (no crea tablas nuevas):

**Tabla `notification_events`** (read model de la API):
- PK = `client_id`, SK = `delivery_date#notification_event_id`.
- GSI `gsi-status`: PK = `client_id#delivery_status`, SK = `delivery_date` → para filtrar por estado eficientemente.
- Campos: `notification_event_id`, `event_type`, `delivery_status`, `delivery_date`, `attempt_count`, `last_error`, `webhook_url`, `ttl`.

**Tabla `subscriptions`** (CRUD de la API):
- PK = `client_id`, SK = `event_type#subscription_id`.
- Campos: `subscription_id`, `event_type`, `webhook_url`, `active`.

## Endpoints (contrato funcional)

| Método | Ruta | Historia | Descripción |
|---|---|---|---|
| GET | `/notification-events` | US-1 | Lista notificaciones del cliente, con filtros `from`, `to`, `status`, `cursor` |
| GET | `/notification-events/{id}` | US-2 | Detalle de una notificación |
| POST | `/notification-events/{id}/replay` | US-3 | Reintenta una notificación fallida |
| POST | `/subscriptions` | US-4 | Crea una suscripción |
| GET | `/subscriptions` | US-5 | Lista suscripciones del cliente |
| GET | `/subscriptions/{subscriptionId}` | US-5 | Obtiene una suscripción |
| PUT | `/subscriptions/{subscriptionId}` | US-6 | Actualiza una suscripción |
| DELETE | `/subscriptions/{subscriptionId}` | US-6 | Desactiva (soft) una suscripción |

## Criterios de éxito medibles
- SC-1: Un request con token del cliente A **nunca** devuelve datos del cliente B (verificable con test de aislamiento).
- SC-2: `GET /notification-events` con filtro de estado `FAILED` devuelve solo fallidas, vía el GSI (no scan completo).
- SC-3: `POST /{id}/replay` sobre una `COMPLETED` es rechazado (409/422); sobre una `FAILED` re-encola en `deliveries` con el mismo `notification_event_id`.
- SC-4: `POST /subscriptions` con una `webhook_url` que apunta a `169.254.169.254` es rechazado (400).
- SC-5: Cualquier request sin token válido devuelve 401.
- SC-6: La lista pagina correctamente: una segunda página con el `cursor` devuelto no repite ni omite elementos.

## Edge cases
- Notificación existente pero de otro cliente → 404 (no 403).
- Replay de una notificación que ya está `COMPLETED` → 409/422.
- Replay de una que no existe → 404.
- `webhook_url` con esquema `http` → 400.
- Lista con rango de fechas invertido (`from` > `to`) → 400.
- `cursor` malformado → 400.
- Crear dos suscripciones idénticas (mismo event_type + URL) → permitido (distinto `subscription_id`), o rechazado si se decide unicidad (decisión a confirmar).

## Supuestos
- El `client_id` siempre viene en el claim del token (Cognito lo inyecta).
- Las tablas ya existen (las creó el delivery vía Terraform); la API no las crea.
- El replay solo aplica a estado terminal `FAILED` (coherente con "definitely failed" del enunciado).
- La cola `deliveries` a la que el replay re-encola es la misma que consume el delivery.
