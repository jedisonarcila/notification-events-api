<!--
Sync Impact Report
==================
Version change: 1.0.0 → 2.0.0
Rationale: MAJOR bump. The v1.0.0 text was copied verbatim from the sibling
`notification-events-delivery` repo's CLAUDE.md and incorrectly described
THIS repo (`notification-events-api`) as a "headless worker" that must not
expose HTTP endpoints. That is a hard, incompatible contradiction: this
repo's entire purpose (per api-spec-funcional.md and api-spec-tecnico.md)
is a self-service HTTP API. This amendment corrects the scope statement,
the technology stack, the package convention, and the explicit
prohibitions to match this repo's actual role, while preserving every
domain-level principle shared with the delivery service (hexagonal
architecture, TDD, idempotency, single terminal write, no Thread.sleep,
multi-tenant isolation) unchanged in substance.

Modified principles:
- I–VI: unchanged in substance; wording clarified to note applicability to
  both sibling services where relevant (still Java-pure domain, still
  TDD-first, still idempotent, still single terminal write, still no
  Thread.sleep, still A01 isolation by client_id).

Redefined (incompatible → MAJOR):
- Removed: "Este es un worker headless: no expone endpoints HTTP" (Stack).
- Removed: "Prohibido: exponer endpoints HTTP" (Convenciones).
- Replaced with: this repo IS the HTTP-facing self-service API; the
  headless/no-HTTP constraint belongs to the sibling `delivery` repo, not
  this one. Added the mirrored boundary instead: this repo MUST NOT
  consume SQS delivery messages or perform webhook delivery/retry
  logic — that remains exclusively the delivery service's job.

Added sections:
- Scope clarification (this repo vs. the sibling delivery repo)
- HTTP-specific stack entries (Spring Web/MVC, Spring Security OAuth2
  resource server) and package convention (`com.cobre.notifications.api`)

Removed sections: none (content corrected in place)

Deferred / TODO items:
- TODO(CLAUDE_MD): `CLAUDE.md` at the repo root still contains the original
  delivery-worded text and should be updated separately to match this
  constitution (out of scope for this command — flagged for the user).
-->

# notification-events-api Constitution

## Scope

This repository (`notification-events-api`) implements the **self-service
HTTP API** of Cobre's notification system: clients query their delivered-
notification history, inspect a notification's detail, replay a
definitively-failed one, and manage their event subscriptions (CRUD). It
is one of **two sibling services** built around the same hexagonal domain
concepts; the other, `notification-events-delivery`, is a headless SQS
worker that performs the actual webhook delivery and retries. The two
share domain principles (below) but have opposite entry adapters and
opposite exclusions: delivery MUST NOT expose HTTP; this API MUST NOT
consume delivery SQS messages or perform webhook delivery/retry logic —
its only queue interaction is *publishing* a replay task.

## Core Principles

### I. Arquitectura Hexagonal Estricta
El paquete `domain` NO puede importar Spring, el AWS SDK, ni ninguna
librería de infraestructura: solo Java puro. Toda dependencia externa
(HTTP entrante, persistencia, colas, secretos) entra al dominio a través
de un puerto (interface) implementado en `adapter`. Los puertos de entrada
usan el sufijo `UseCase`; los puertos de salida se nombran por el rol que
cumplen (`NotificationRepository`, `SubscriptionRepository`,
`DeliveryTaskPublisher`, etc.). Cada puerto tiene un único adaptador por
tecnología, y el nombre del adaptador indica esa tecnología
(`DynamoNotificationRepository`, `SqsDeliveryTaskPublisher`). Los
adaptadores solo traducen; no contienen lógica de negocio. Cada caso de
uso recibe el `clientId` como **primer parámetro obligatorio**.
**Rationale**: el dominio es la parte crítica y más costosa de tener
incorrecta (aislamiento, reglas de replay, validación SSRF). Mantenerlo
libre de infraestructura permite probarlo con JUnit puro, sin
contenedores, y sustituir HTTP/DynamoDB/SQS sin tocar la lógica de
negocio. Es el mismo principio aplicado en `notification-events-delivery`,
solo que aquí el adaptador de entrada es HTTP en vez de SQS.

### II. TDD (NON-NEGOTIABLE)
Para el núcleo del dominio, el test (JUnit) se escribe antes que la
implementación. El ciclo es: test → falla → implementación → pasa.
**Rationale**: el dominio encapsula las reglas más sensibles del reto
(aislamiento por cliente, reglas de replay, validación SSRF); construirlo
test-first evita que estas reglas se descubran o rompan en producción.

### III. Idempotencia
Toda operación de escritura debe tolerar reprocesamiento sin efectos
duplicados. El `notification_event_id` es determinista
(`hash(event_id + subscription_id)`, generado por el delivery) y el
replay de esta API **reutiliza ese mismo identificador** al re-encolar,
nunca genera uno nuevo.
**Rationale**: si el replay generara un id nuevo, o si SQS reprocesa el
mensaje re-encolado, se producirían entregas o registros duplicados hacia
los webhooks de clientes.

### IV. Escritura Única de Desenlace
Cada notificación tiene exactamente una escritura de desenlace terminal:
`COMPLETED` o `FAILED`. No existen estados intermedios persistidos en
DynamoDB, y esta API nunca los expone ni los escribe.
**Rationale**: estados intermedios abren la puerta a inconsistencias bajo
reprocesamiento concurrente y complican el análisis de auditoría; el
desenlace debe ser una decisión final, no un work-in-progress visible.

### V. Sin Espera Bloqueante para Reintentos
Está prohibido usar `Thread.sleep` (u otra espera bloqueante de hilo) en
cualquier flujo, incluido el replay. El replay de esta API no reintenta
nada directamente: solo valida el estado y publica una tarea de entrega;
la espera y el conteo de intentos siguen siendo responsabilidad exclusiva
del `notification-events-delivery`.
**Rationale**: bloquear un hilo (incluso virtual) para esperar desperdicia
recursos y acopla el temporizado a la vida del proceso; el mecanismo de
reintento real ya vive, correctamente, en el worker de delivery.

### VI. Aislamiento Multi-cliente (A01)
Toda consulta o mutación de datos usa `client_id` como parte de la clave
primaria (partition key) y ese `client_id` se extrae **únicamente** del
claim del JWT autenticado — nunca de un valor recibido en el path o el
body de la request. No se permiten consultas que crucen datos de
distintos clientes sin ese filtro. Para recursos de otro cliente, la
respuesta es **404**, nunca 403, para no revelar su existencia.
**Rationale**: este es un requisito de seguridad (OWASP A01 - Broken
Access Control) en un sistema multi-tenant; una fuga de datos entre
clientes es inaceptable en un producto de notificaciones de Cobre. Al ser
esta API el único punto de entrada externo autenticado por credenciales de
cliente, es donde este riesgo se materializa con más facilidad.

## Stack Tecnológico (decisiones cerradas)

Estas decisiones están cerradas y no deben cambiarse sin justificación
explícita documentada en una enmienda a esta constitución:

- Java 21 con virtual threads (`spring.threads.virtual.enabled=true`).
- Spring Boot 3.3.4, Maven.
- **Spring Web (MVC, `RestController`)** como adaptador de entrada HTTP —
  esta API SÍ expone endpoints HTTP; es su función central.
- **Spring Security como resource server OAuth2**, validando JWT de
  Cognito con JWKS cacheado (`spring.security.oauth2.resourceserver.jwt.issuer-uri`).
- Spring Cloud AWS: `DynamoDbTemplate` (Enhanced Client) para las tablas;
  cliente SQS únicamente para **publicar** la tarea de replay en la cola
  `deliveries` (nunca para consumir mensajes).
- Métricas con Micrometer hacia CloudWatch, etiquetadas únicamente con
  `client_id` y `event_type`; no se promueven más dimensiones de métricas.
- Tests: JUnit 5 para el núcleo de dominio; Testcontainers + LocalStack
  para adaptadores de infraestructura (DynamoDB, SQS); MockMvc con JWT
  simulado para los controladores.
- Paquete raíz: `com.cobre.notifications.api` (paralelo a
  `com.cobre.notifications.delivery` del worker).

## Convenciones de Código y Prohibiciones Explícitas

- Paquete raíz: `com.cobre.notifications.api`.
- Prohibido: anotaciones de Spring dentro de `domain`.
- Prohibido: `Thread.sleep` para cualquier espera.
- Prohibido: escribir o exponer estados intermedios de notificación en
  DynamoDB (solo `COMPLETED`/`FAILED`).
- Prohibido: aceptar un `client_id` proveniente del path o del body de una
  request; siempre se deriva del JWT autenticado.
- Prohibido: que esta API consuma mensajes de la cola `deliveries` o
  implemente lógica de entrega/reintento de webhooks — eso es exclusivo de
  `notification-events-delivery`. Esta API solo **publica** una tarea de
  replay.
- Prohibido: agregar dimensiones de métricas más allá de `client_id` y
  `event_type`.

## Governance

Esta constitución prevalece sobre cualquier otra práctica, guía o
preferencia individual dentro de este repositorio. En caso de conflicto
entre esta constitución y otro documento (README, `CLAUDE.md`,
comentarios de código, convención no escrita), esta constitución tiene
precedencia.

**Procedimiento de enmienda**: cualquier cambio a un principio, al stack
tecnológico cerrado, o a una prohibición explícita debe proponerse como un
cambio a este archivo (`.specify/memory/constitution.md`), justificando el
motivo en el mensaje de commit o PR correspondiente. Un cambio de stack
tecnológico requiere justificación explícita, no solo preferencia.

**Política de versionado** (versionado semántico aplicado a la
constitución):
- MAJOR: eliminación o redefinición incompatible de un principio o regla
  existente.
- MINOR: adición de un nuevo principio o expansión material de una guía.
- PATCH: aclaraciones, correcciones de redacción, cambios no semánticos.

**Revisión de cumplimiento**: todo PR debe verificarse contra los
principios de esta constitución antes de fusionarse, en particular
Arquitectura Hexagonal Estricta (I), Idempotencia (III) y Aislamiento
Multi-cliente (VI), por ser las reglas de mayor riesgo si se violan.
Cualquier complejidad añadida que se desvíe de estos principios debe
justificarse explícitamente en la descripción del PR.

**Version**: 2.0.0 | **Ratified**: 2026-08-22 | **Last Amended**: 2026-08-22
