# Proposal

## Why

Hoy todo el backend está cerrado (`SecurityConfig` exige autenticación y no hay forma de autenticarse), las tablas `consultorio`, `usuario` y `sillon` de `V2` no tienen entidades y el contexto de consultorio solo se establece a mano en tests. C-06 es la ficha del camino crítico que abre el producto: sin alta de consultorio, sesión y contexto de tenancy derivado de la sesión, ni C-07 (panel) ni C-08 (configuración) ni el resto del dominio pueden empezar. Cubre US-001 a US-004 y las reglas RN-AU-01 a RN-AU-06, RN-SG-01 y RN-SG-05.

## What Changes

- **Entidades sobre `V2`** (sin editar `V2`, `ddl-auto: validate`): `Consultorio` y `Sillon` en `consultorio/`, `Usuario` en `auth/`. `Sillon` extiende `BaseTenantEntity`. `Usuario` no la extiende (su `consultorio_id` es nullable para `ADMIN_SAAS`): declara `@Filter(name = "tenant")` y guardas propias, como `Notificacion` en C-05.
- **Migraciones nuevas**:
  - `V5__spring_session.sql` (número reservado en `CHANGES.md`): tablas de Spring Session JDBC para PostgreSQL.
  - `V5_1__auth_cuentas.sql`: columnas de bloqueo en `usuario` y tabla `token_cuenta` (hash SHA-256 de los tokens de verificación y de recuperación). Usa una versión intermedia para quedar antes de `V6` (C-08) y no romper el orden de Flyway (ver design D3 y Open Questions).
- **API de autenticación** (`/api/auth/**`):
  - Públicas: `POST /registro`, `POST /login`, `POST /verificar-email`, `POST /recuperar` y `POST /restablecer`.
  - Con sesión: `GET /me`, `POST /logout` y `POST /verificar-email/reenviar`. El reenvío no figura en la lista de endpoints de la ficha, pero lo exige US-002 ("se puede pedir uno nuevo"); el equipo decidió sumarlo a C-06.
- **Alta transaccional** (RN-AU-01): consultorio `PENDIENTE_VERIFICACION` con slug único derivado del nombre (RN-AU-07), usuario `ODONTOLOGO` con BCrypt, `Sillón 1`, token de verificación y notificación `VERIFICACION_EMAIL` encolada en la misma transacción. Las prestaciones sugeridas y el horario por defecto dependen de tablas que crea C-08 (`V6`): C-06 publica un evento de alta dentro de la transacción para que C-08 los cree en ella (design D6, **pregunta abierta 1**).
- **Sesión** (DD-11, SU-06): Spring Security con sesión en el servidor, Spring Session JDBC (sobrevive a reinicios), cookie `SESSION` `HttpOnly`, `Secure` y `SameSite=Lax`, vencimiento por 8 h de inactividad (RN-AU-06), cambio de id de sesión al iniciar sesión.
- **CSRF**: `CookieCsrfTokenRepository` (cookie `XSRF-TOKEN` legible por el frontend, header `X-XSRF-TOKEN`, como ya hace `frontend/src/shared/api.ts`). Sigue activo en todas las rutas, incluidas las públicas de auth.
- **Bloqueo** tras 5 intentos fallidos consecutivos durante 15 minutos (RN-AU-05) y **límite de tasa** por IP en `/api/auth/**` (KB 08 §Seguridad; valores pendientes, **pregunta abierta 4**).
- **Contexto de tenancy desde la sesión**: un filtro de `auth` envuelve cada request autenticada con `TenantContext.ejecutarCon(consultorioId del usuario en sesión)`. Nunca se lee un `consultorio_id` del cuerpo.
- **Modo sistema**: el único llamado a `TenantContext.comoSistema(...)` de C-06 es la búsqueda de usuario por email, que comparten el login y el pedido de recuperación (ver **pregunta abierta 2**).
- **Recuperación de contraseña**: token de un solo uso que vence en 1 h, respuesta idéntica exista o no la cuenta, y notificación `RECUPERACION_CONTRASENA` encolada con `NotificacionService` de C-05.
- **Actor de auditoría real**: `ActorAuditoriaProvider` de `auth` con `@Primary`, que devuelve `USUARIO` con su id si hay sesión y `SISTEMA` si no.
- **Seed del `ADMIN_SAAS`** desde `APP_ADMIN_EMAIL` y `APP_ADMIN_PASSWORD`, si no existe (KB 04 §Seed).
- **Autorización por rol**: `@EnableMethodSecurity` y autoridades `ROLE_ODONTOLOGO`, `ROLE_RECEPCION` y `ROLE_ADMIN_SAAS` para el `@PreAuthorize` de las fichas siguientes.
- **Plantillas de email** `verificacion_email` y `recuperacion_contrasena` (HTML y texto) en `templates/email/`, como indica el handoff de C-05.

## Capabilities

### New Capabilities
- `account-registration`: alta del consultorio con su odontólogo, verificación del email con activación del consultorio, reenvío del link y alta inicial del administrador SaaS.
- `user-session`: inicio y cierre de sesión, usuario actual, persistencia y vencimiento de la sesión, bloqueo por intentos, CSRF, límite de tasa, roles, contexto de consultorio derivado de la sesión y actor de auditoría.
- `password-recovery`: pedido y uso del link de recuperación de contraseña.

### Modified Capabilities
<!-- Ninguna. tenant-isolation ya exige el filtro y la asignación por el servidor para toda entidad de negocio (Usuario y Sillon la cumplen tal cual); audit-log no cambia sus requisitos: C-06 solo aporta el proveedor real del actor. schema-migrations rige V5 y V5_1 sin cambios. -->

## Impact

- **Código nuevo** (zona de C-06):
  - `backend/src/main/java/ar/turnos/auth/`: `Usuario`, repositorios, controller, servicios de registro, login, verificación y recuperación, filtro de contexto, límite de tasa, proveedor del actor y seed.
  - `backend/src/main/java/ar/turnos/consultorio/`: `Consultorio`, `Sillon`, repositorios y el evento de alta.
  - `backend/src/main/resources/db/migration/V5__spring_session.sql` y `V5_1__auth_cuentas.sql`.
  - Tests en `backend/src/test/java/ar/turnos/auth/` y `.../consultorio/`.
- **Fuera de la zona, acotado**:
  - `shared/security/SecurityConfig`: abre las 5 rutas públicas de auth, configura CSRF para SPA, sesión y method security. Es el único cambio en `shared/`.
  - `templates/email/verificacion_email.*` y `recuperacion_contrasena.*` (el handoff de C-05 asigna el texto a la ficha que encola).
  - `application.yml`: cookie de sesión, `spring.session.*` y claves `app.auth.*`.
  - `build.gradle`: `org.springframework.boot:spring-boot-starter-session-jdbc` (y `spring-boot-starter-session-jdbc-test` para tests), sin versión porque los administra el BOM de Boot 4.2; y `com.bucket4j:bucket4j_jdk17-core` con versión fija, porque el BOM no lo incluye.
- **No se toca**: migraciones `V1` a `V4`, `auditoria/` (el proveedor nuevo vive en `auth/`), `notificaciones/` (se usa su API pública), `TenantContext` ni `BaseTenantEntity`.
- **Dependencias nuevas** (verificadas contra el BOM de Boot 4.2.0, design §Context): `spring-boot-starter-session-jdbc` (Spring Session 4.2.0) y Bucket4j núcleo en memoria. Spring Security ya está (7.2.0, con `csrf.spa()`).
- **Desbloquea**: C-07 (`/api/auth/*` y `GET /api/auth/me`) y C-08 (contexto de consultorio por sesión, entidad `Consultorio` y el evento de alta).
