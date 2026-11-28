# Design

## Context

Motivación y alcance en `proposal.md`; requisitos en `specs/`. Estado real de `main` (después de C-01, C-04 y C-05) que condiciona el enfoque:

- `SecurityConfig` (`shared/security`): dos cadenas: `publicSecurity` de C-03 (`@Order(1)`, solo salud, tick y cookie-probe, sin sesión ni CSRF) y `apiSecurity` (`@Order(2)`, sin matcher, `anyRequest().authenticated()`), sin form login ni Basic, CSRF por defecto (repositorio en sesión), 401 y 403 en Problem Details con `ProblemResponses`.
- `TenantContext`: `ejecutarCon(UUID, …)` y `comoSistema(…)` como bloques con `finally`; no hay `set` público. `BaseTenantEntity` exige `consultorio_id` no nulo, filtro `tenant` auto-habilitado con `applyToLoadByKey` y guardas `@PrePersist/@PreUpdate/@PreRemove`.
- `V2__tenancy.sql`: `consultorio` (sin columnas de reglas, que agrega `V6`), `usuario` (CHECK rol/consultorio, `email` UNIQUE, sin columnas de bloqueo) y `sillon` (`UNIQUE (consultorio_id)`). `ddl-auto: validate`.
- `AuditoriaConfig`: bean por defecto de `ActorAuditoriaProvider` con `@ConditionalOnMissingBean`, que devuelve `SISTEMA`.
- `NotificacionService.encolar(tipo, destinatario, payload, programadaPara)`: `@Transactional(MANDATORY)`, toma el consultorio del contexto (en modo sistema admite `null`), exige plantillas `templates/email/<tipo>.html` y `.txt`. `TipoNotificacion` ya tiene `VERIFICACION_EMAIL` y `RECUPERACION_CONTRASENA` (prioridad 1) y `V4` ya los admite en su CHECK: no hace falta migración para los tipos.
- `RequiredEnvironment.PROD` ya exige `APP_ADMIN_EMAIL` y `APP_ADMIN_PASSWORD`; `application.yml` los mapea a `app.admin.*` solo en `prod`.
- `frontend/src/shared/api.ts` lee la cookie `XSRF-TOKEN` y envía `X-XSRF-TOKEN` en los métodos que modifican.
- Las tablas `prestacion` y `horario_atencion` las crea `V6` (C-08), que depende de C-06.

**Versiones verificadas** (2026-11-28, con `./gradlew dependencies --configuration runtimeClasspath` desde `backend/` y el BOM `spring-boot-dependencies-4.2.0.pom` de la caché de Gradle, no de memoria):

| Pieza | Resultado |
|---|---|
| Spring Security | `spring-boot-starter-security` 4.2.0 resuelve `spring-security-config`, `-web` y `-core` **7.2.0** |
| `csrf.spa()` | **Existe** en `CsrfConfigurer` 7.2.0 (`javap`). Configura `CookieCsrfTokenRepository.withHttpOnlyFalse()` y un `SpaCsrfTokenRequestHandler` (XOR al renderizar, valor plano o XOR al resolver el header). Su `handle` **no** carga el token diferido: la cookie `XSRF-TOKEN` no se escribe hasta que alguien lo lee, por eso se mantiene el filtro de D5 |
| Spring Session JDBC | El BOM administra `org.springframework.boot:spring-boot-starter-session-jdbc` (y `spring-boot-starter-session-jdbc-test`), que trae `spring-boot-session-jdbc` y `org.springframework.session:spring-session-jdbc` **4.2.0** (`spring-session-bom`). **No está** hoy en `build.gradle`: hay que agregarlo (cambio fuera de zona, ver Impact de `proposal.md`) |
| Bucket4j | **No** está en el BOM de Boot 4.2: se agrega con versión explícita (cambio fuera de zona) |
| Caffeine | Está en el BOM (3.3.1) pero no en el classpath. No se agrega (ver D9) |

No se pudo verificar, porque los jars de Spring Session no están descargados: la ruta del script `schema-postgresql.sql` dentro de `spring-session-jdbc` y el nombre de la propiedad de vencimiento en Boot 4.2 (`spring.session.timeout` o `server.servlet.session.timeout`). Las tareas 1.1 y 4.1 los comprueban contra el jar al agregar la dependencia.

## Goals / Non-Goals

**Goals:**
- Un único punto de entrada al modo sistema en C-06, fácil de auditar.
- Que C-07 y C-08 consuman la sesión y el contexto sin tocar `auth/`.
- Que todo lo que no está en la KB quede como valor por defecto explícito y revisable (ver Open Questions).

**Non-Goals:**
- Invitación y gestión de usuarios `RECEPCION` (US-005, PA-04). El rol se modela, no se crea desde la API.
- Modo solo lectura del consultorio `SUSPENDIDO` (RN-MT-03): C-06 no lo impone; lo decide C-23.
- Cambio de contraseña con sesión, cambio de email y baja de cuenta.
- Cabeceras reenviadas para la IP real (C-03) y cadena de seguridad de `/api/health` e `/api/internal/tick` (C-03).
- Prestaciones sugeridas y horario por defecto (los crea C-08 al recibir el evento de D6).

## Decisions

### D1 — Entidades sobre `V2`
- `Consultorio` (`consultorio/`): mapea exactamente las columnas de `V2`, con `plan` y `estado` como `@Enumerated(STRING)`. No lleva filtro: es el tenant y no tiene `consultorio_id` (C-04 D2). C-08 suma sus columnas de reglas junto con `V6`.
- `Sillon` (`consultorio/`): `extends BaseTenantEntity`. Se crea solo en el alta.
- `Usuario` (`auth/`): no extiende `BaseTenantEntity` (su `consultorio_id` es nullable). Declara `@Filter(name = "tenant")` (el `@FilterDef` es global) y guardas propias, siguiendo el modelo de `Notificacion`:
  - `@PrePersist`: con `consultorioId` nulo exige `rol = ADMIN_SAAS`; con valor, exige que coincida con el contexto, salvo en modo sistema.
  - `@PreUpdate`: exige modo sistema o que `consultorioId` coincida con el contexto. Un `ADMIN_SAAS` solo se modifica en modo sistema.
  - `@PreRemove`: siempre lanza; en v1 los usuarios no se borran (`activo = false`).
- Ids con `@UuidGenerator`, `created_at` y `updated_at` como en las entidades existentes. Las tres pasan `ddl-auto: validate`; las columnas nuevas de `V5_1` se mapean en `Usuario`.
- **Alternativa descartada**: que `Usuario` extienda una variante de `BaseTenantEntity` con columna nullable. Tocaría `shared/tenancy` (zona de C-04) por un único caso.

### D2 — Un solo bloque de modo sistema
- `CuentaPorEmail` (`auth/`, de paquete) es la **única** clase de C-06 que llama a `TenantContext.comoSistema(...)`. Expone `conUsuario(email, Function<Optional<Usuario>, T>)`: busca por email normalizado y ejecuta el callback **dentro** del bloque y dentro de la transacción de quien llama, así la entidad queda administrada y las escrituras del callback (contador de intentos, `ultimo_login_at`, emisión del token) pasan las guardas de D1.
- La usan exactamente dos flujos, porque en ambos el consultorio todavía no se conoce: el login (incluido el `UserDetailsService`) y el pedido de recuperación. Dentro del callback de recuperación, el encolado se hace con `TenantContext.ejecutarCon(usuario.consultorioId, …)` para que la notificación quede en el consultorio correcto.
- **Seed del administrador sin modo sistema**: `INSERT … ON CONFLICT (email) DO NOTHING` por JDBC. No lee filas de negocio, así que no necesita el bloque ni rompe la regla de las consultas nativas (la fila `ADMIN_SAAS` no pertenece a ningún consultorio).
- **Tokens sin modo sistema**: ver D4.
- **Alternativa descartada**: un `comoSistema` por flujo. Multiplica los puntos a revisar en cada PR.
- La ficha pedía "la búsqueda por email del login es el único uso". La recuperación también busca por email sin consultorio conocido; por eso comparten el mismo bloque (pregunta abierta 2).

### D3 — Migraciones `V5` y `V5_1`
- `V5__spring_session.sql` (verificado en la tarea 1.1: el jar `spring-session-jdbc:4.2.0` trae el script en `org/springframework/session/jdbc/schema-postgresql.sql`, tal como supone este diseño): copia del esquema oficial de Spring Session JDBC para PostgreSQL (`SPRING_SESSION` y `SPRING_SESSION_ATTRIBUTES` con sus índices). `spring.session.jdbc.initialize-schema: never`: el esquema lo maneja Flyway (DD-13). No hay entidades sobre esas tablas, así que `validate` no las toca.
- `V5_1__auth_cuentas.sql`:
  - `ALTER TABLE usuario ADD intentos_fallidos smallint NOT NULL DEFAULT 0, ADD bloqueado_hasta timestamptz`.
  - `token_cuenta`: `id uuid PK`, `usuario_id uuid NOT NULL FK`, `consultorio_id uuid NULL FK`, `tipo varchar(30) CHECK IN ('VERIFICACION_EMAIL', 'RECUPERACION_CONTRASENA')`, `token_hash char(64) NOT NULL UNIQUE`, `expira_at timestamptz NOT NULL`, `usado_at timestamptz`, `created_at`. Índice por `(usuario_id, tipo)`.
- **Asignación en `CHANGES.md`** (revisada): `V1` C-01, `V2` y `V3` C-04, `V4` C-05, **`V5__spring_session.sql` C-06** (ficha C-06, Scope), `V6` C-08, `V7` C-10, `V8` C-17 y `V9` C-19. `V5` es de C-06: no hay que renumerar nada.
- **Por qué `V5_1` y no `V10`**: `V6` a `V9` están reservadas en `CHANGES.md` para fichas que dependen de C-06. Si `V10` se aplicara en producción antes que `V6`, Flyway (sin `outOfOrder`) rechazaría `V6` en el siguiente despliegue. `5.1` queda entre `V5` y `V6` y respeta el orden.
- **Por qué no meter todo en `V5`**: su nombre reservado describe Spring Session; mezclarlo dificulta la revisión. Es una preferencia: si el equipo prefiere un solo archivo, se fusionan antes del merge (pregunta abierta 5).
- KB 04 no modela los tokens de cuenta ni las columnas de bloqueo: el handoff registra la corrección.

### D4 — Tokens de cuenta
- 32 bytes de `SecureRandom` (256 bits, más que los 128 de RN-SG-01) en Base64 URL sin relleno. En la base solo `token_hash` = SHA-256 en hexadecimal.
- `TokenCuenta` (`auth/`) **no** lleva filtro de tenant: como `consultorio`, es una tabla de soporte de identidad, no un dato de negocio, y se busca por hash antes de conocer el consultorio. `consultorio_id` se copia del usuario al emitir (lo asigna el servidor, nunca el cliente).
- Uso (verificar y restablecer): buscar por hash → validar `usado_at` nulo y `expira_at` futuro → `TenantContext.ejecutarCon(token.consultorioId, …)` para cargar el `Usuario` (el filtro lo deja pasar) y aplicar el cambio. Así no hace falta modo sistema. Los tokens de un `ADMIN_SAAS` no existen (no se le emiten; ver spec `password-recovery`).
- Consumo atómico: `UPDATE token_cuenta SET usado_at = now() WHERE id = ? AND usado_at IS NULL` y comprobar 1 fila, para que dos requests simultáneas no usen el mismo token.
- Emitir un token nuevo **no** invalida los anteriores: cada uno vale hasta vencer o usarse (pregunta abierta 14).
- Vencimientos como configuración con los valores de KB 11: `app.auth.verificacion-vence: PT48H`, `app.auth.recuperacion-vence: PT1H`.
- Links: `{app.base-url}/verificar-email?token=…` (KB 07 Flujo 1) y `{app.base-url}/recuperar?token=…` (C-07 solo tiene la página `/recuperar`; se coordina con C-07).
- El token viaja en el `payload` de la notificación, porque el outbox arma el email después del commit (ver riesgo y pregunta abierta 3).

### D5 — Seguridad web y sesión
- **Cadena**: dos cadenas en `SecurityConfig`: `publicSecurity` de C-03 (`@Order(1)`, con `securityMatcher`) y la de C-06, `apiSecurity` (`@Order(2)`, sin matcher; pregunta abierta 10, resuelta). `permitAll` solo para `POST /api/auth/{registro,login,verificar-email,recuperar,restablecer}`; el resto sigue `authenticated()`. Se mantienen los manejadores Problem Details existentes.
- **Login JSON** en un controller propio (no `formLogin`): `AuthenticationManager` con `DaoAuthenticationProvider` (BCrypt, `UserDetailsService` sobre D2), y después `SecurityContextRepository.saveContext`, cambio de id de sesión (`ChangeSessionIdAuthenticationStrategy`) y rotación del token CSRF (`CsrfAuthenticationStrategy`), compuestos en la `SessionAuthenticationStrategy`.
- **Principal en sesión**: un record serializable `UsuarioSesion(usuarioId, consultorioId, rol, email)`. Solo identificadores: `GET /me` relee usuario y consultorio de la base (spec "Usuario actual"). Autoridad `ROLE_<rol>`.
- **CSRF para SPA**: `csrf.spa()` (verificado en Spring Security 7.2.0, ver Context). Como su handler no carga el token diferido, un filtro mínimo después de `CsrfFilter` llama a `CsrfToken.getToken()` para que la cookie `XSRF-TOKEN` salga desde la primera respuesta, incluida la 401 de `/me`.
- **Spring Session JDBC**: `org.springframework.boot:spring-boot-starter-session-jdbc` (versión del BOM 4.2.0; Spring Session 4.2.0) y `spring-boot-starter-session-jdbc-test` para tests. Cookie `SESSION` con `server.servlet.session.cookie.http-only: true`, `secure: true`, `same-site: lax`; vencimiento por inactividad de 8 h (RN-AU-06) con `spring.session.timeout` (confirmada en los metadatos de `spring-boot-session` 4.2.0; la tarea 1.2 ya la puso en `application.yml`). La limpieza de sesiones vencidas usa el cron propio de Spring Session.
- **Method security**: `@EnableMethodSecurity`. En C-06 solo lo usa `POST /verificar-email/reenviar` (`hasRole('ODONTOLOGO')`); el 403 por rol se prueba con un controller solo de test, y las fichas siguientes anotan sus controllers.
- **Reenvío de verificación**: con sesión, dentro del contexto del consultorio que pone D7; carga el usuario de la sesión, rechaza con 409 si ya está verificado y, si no, emite un token nuevo (D4) y encola `VERIFICACION_EMAIL`. No necesita modo sistema.
- **Logout**: endpoint propio que invalida la sesión y expira la cookie; responde 204.

### D6 — Alta transaccional y evento de consultorio
- `RegistroService.registrar` (`@Transactional`):
  1. Normaliza el email. **No** consulta antes si existe (eso exigiría otro bloque de modo sistema): intenta el alta y, si falla el UNIQUE de `usuario.email`, la transacción se revierte entera. Quien llama al servicio (fuera de la transacción) traduce esa violación en la respuesta genérica de 202. En PostgreSQL una transacción con un error queda abortada, por eso la traducción y cualquier reintento ocurren afuera.
  2. Crea el `Consultorio` (sin contexto: no tiene filtro), con `email_contacto` = email del odontólogo (dato `NOT NULL` en `V2`; ver pregunta abierta 6).
  3. Dentro de `TenantContext.ejecutarCon(consultorio.id, …)`: crea `Usuario`, `Sillon`, el token y encola `VERIFICACION_EMAIL`; publica `ConsultorioRegistrado(consultorioId)` con `ApplicationEventPublisher`.
- `ConsultorioRegistrado` (record en `consultorio/`) se publica de forma **síncrona**, dentro de la transacción y del contexto del consultorio. C-08 agrega un `@EventListener` que crea las prestaciones sugeridas y el horario por defecto de KB 04 §Seed; si falla, se revierte todo el alta (RN-AU-01). Mientras C-08 no exista, nadie escucha y el alta crea lo que C-06 tiene.
- **Slug**: minúsculas, sin acentos (`Normalizer` NFD sin diacríticos), lo que no es letra o número pasa a `-`, se colapsan y recortan guiones, máximo 60. Si quedan menos de 3 caracteres, se usa `consultorio`. Antes de insertar se consulta si el slug existe (`consultorio` no tiene filtro); si existe, se agrega `-` y un sufijo aleatorio corto, recortando para no pasar de 60. Si dos altas simultáneas chocan en el UNIQUE del slug, quien llama reintenta el alta completa una vez, en una transacción nueva.
- **Respuesta**: 202 con un cuerpo fijo para alta nueva y email existente (spec "Email ya registrado").
- **Alternativa descartada**: que C-06 cree las tablas `prestacion` y `horario_atencion`. Invadiría el `V6` y el scope de C-08.
- **Alternativa descartada**: `@TransactionalEventListener(AFTER_COMMIT)`. Rompería la atomicidad de RN-AU-01.

### D7 — Contexto de consultorio por request
- `TenantSesionFilter` (`auth/`, `OncePerRequestFilter`) va en la cadena de seguridad después de `AuthorizationFilter`: si el `Authentication` es un `UsuarioSesion` con `consultorioId`, ejecuta el resto de la cadena dentro de `TenantContext.ejecutarCon(consultorioId, …)`; si no (anónimo o `ADMIN_SAAS`), sigue sin contexto, y el filtro de Hibernate falla cerrado ante datos de negocio.
- Ningún DTO de C-06 tiene `consultorioId`. El test de "Consultorio ajeno en el cuerpo" usa un controller solo de test (como `PruebaErroresController`).
- `Usuario.activo = false` no cierra sesiones abiertas: C-06 no desactiva usuarios (lo hará quien implemente US-005 o C-23).

### D8 — Bloqueo por intentos
- Dentro del callback de D2: si `bloqueado_hasta > now`, se responde 401 sin comprobar la contraseña. Si la contraseña falla, `intentos_fallidos++`; al llegar a 5, `bloqueado_hasta = now + 15 min` y el contador vuelve a 0. Un login exitoso pone ambos en cero. Restablecer la contraseña **no** toca el bloqueo (pregunta abierta 17).
- Valores en configuración (`app.auth.max-intentos: 5`, `app.auth.bloqueo: PT15M`), con los números de RN-AU-05 (suposición SU-11).
- Un email inexistente no deja rastro (no hay fila que actualizar). El texto del 401 y la igualdad de tiempos entre casos no se especifican en C-06 (pregunta abierta 16).
- Concurrencia: dos fallos simultáneos pueden contar uno solo (sin bloqueo optimista). Se acepta: el límite de tasa de D9 acota el ataque.

### D9 — Límite de tasa
- Filtro `LimiteTasaAuthFilter` (`auth/`) sobre `/api/auth/**`, antes de la autenticación, con Bucket4j en memoria y un balde por IP (`getRemoteAddr()`, ver C-04 pregunta 2). Al agotarse responde 429 con `ProblemResponses`.
- Capacidad y ventana en `app.auth.limite-tasa.*`. El valor por defecto queda pendiente (pregunta abierta 4); los tests fijan su propio valor.
- Bucket4j no está en el BOM de Boot 4.2: se agrega `com.bucket4j:bucket4j_jdk17-core` con versión fija en `build.gradle` (fuera de zona).
- Baldes en un `ConcurrentHashMap` con limpieza periódica sencilla, para no crecer sin límite. Caffeine está en el BOM pero no se suma solo para esto.

### D10 — Actor de auditoría y auditoría de cuentas
- `ActorSesionProvider` (`auth/`, `@Component @Primary`) implementa `ActorAuditoriaProvider`: con `UsuarioSesion` autenticado devuelve `USUARIO` con su id; si no, `ActorAuditoria.SISTEMA`. Con `@Primary`, el bean condicional de `AuditoriaConfig` puede coexistir sin ambigüedad, sea cual sea el orden de registro (nota del handoff de C-04).
- Acciones auditadas (RN-SG-02 cubre "configuración"): `CONSULTORIO_REGISTRADO`, `EMAIL_VERIFICADO` (cambia el estado del consultorio) y `CONTRASENA_RESTABLECIDA`. `datos` solo con ids y estados, nunca email, contraseña ni token. Login, logout y bloqueo no se auditan (pregunta abierta 7).

### D11 — Seed del `ADMIN_SAAS`
- `AdminSeed` (`auth/`, `ApplicationRunner`): lee `app.admin.email` y `app.admin.password`. Sin valores (perfil `dev` o tests) no hace nada. Con contraseña de menos de 10 caracteres falla el arranque nombrando `APP_ADMIN_PASSWORD`. Inserta con D2 (JDBC, `ON CONFLICT DO NOTHING`): no actualiza un administrador existente.

## Trazabilidad del alcance

Cada requisito de las tres specs contra la ficha de C-06 (`CHANGES.md`) y la KB. **Respaldo**: *Ficha* = lo nombra el texto de la ficha; *Ficha vía US/RN* = lo exige una historia o regla que la ficha cita (US-001 a US-004, §RN-AU, §RN-SG), aunque el texto no lo nombre; *C-01, KB y C-04* = no lo nombra la ficha, pero lo exigen el código ya fusionado, la KB y los compromisos de C-04; el equipo decidió dejarlo en C-06; *Sacado* = salió de las specs y de `tasks.md` por decisión del equipo y quedó como pregunta abierta.

| # | Spec | Requisito | Punto de la ficha C-06 | Regla o documento de la KB | Respaldo |
|---|---|---|---|---|---|
| 1 | account-registration | Alta del consultorio en una sola operación | "Alta transaccional: consultorio `PENDIENTE_VERIFICACION`, usuario `ODONTOLOGO`, sillón, prestaciones sugeridas y horario por defecto" | RN-AU-01, US-001, KB 07 Flujo 1 paso 2 | Ficha (prestaciones y horario diferidos a C-08, pregunta 1) |
| 2 | account-registration | Datos de registro válidos | `POST /api/auth/registro` (US-001) | US-001 (campos), RN-AU-03, RN-AU-04 | Ficha vía US/RN |
| 3 | account-registration | Contraseña guardada con BCrypt | "BCrypt" | RN-AU-04, KB 08 §Seguridad | Ficha |
| 4 | account-registration | Email ya registrado sin revelar la cuenta | `POST /registro` (US-001) | US-001 ("error genérico"), KB 07 Flujo 1 casos de error | Ficha vía US/RN (la forma de la respuesta, pregunta 11) |
| 5 | account-registration | Slug único derivado del nombre | Alta del consultorio (el slug es `NOT NULL` en `V2`) | RN-AU-07, US-001 | Ficha vía US/RN |
| 6 | account-registration | Verificación del email | `POST /verificar-email` (US-002) | RN-AU-02, US-002, KB 07 Flujo 1 pasos 4-5, KB 11 (48 h) | Ficha |
| 7 | account-registration | Tokens de cuenta guardados solo como hash | "Tokens de verificación y recuperación guardados como hash" | RN-SG-01, KB 04 §Convenciones | Ficha |
| 8 | account-registration | Reenvío del link de verificación | No figura en la lista de endpoints | US-002 ("se puede pedir uno nuevo"), KB 11 ("o pedido de reenvío"), KB 07 Flujo 1 ("se ofrece reenviar") | Ficha vía US/RN: el equipo lo sumó a C-06 por US-002 (con sesión y 409 si ya está verificado: pregunta 11) |
| 9 | account-registration | Administrador SaaS inicial | "Seed del `ADMIN_SAAS` desde variables de entorno" | KB 04 §Seed, KB 08 §Variables de entorno | Ficha (validación de largo y no actualizar: pregunta 11) |
| 10 | user-session | Inicio de sesión con email y contraseña | `POST /login` (US-003) | US-003, RN-AU-03, KB 08 §Seguridad ("login por formulario JSON") | Ficha (login con email sin verificar: pregunta 11) |
| 11 | user-session | Cookie de sesión segura | "cookie `HttpOnly`, `Secure` y `SameSite=Lax`" | DD-11, US-003, KB 08 §Seguridad | Ficha |
| 12 | user-session | Login rechazado sin abrir sesión | `POST /login` (US-003) | US-003, KB 08 §Seguridad | Ficha. La parte del mensaje idéntico en todos los casos: **Sacado** → pregunta abierta 16 |
| 13 | user-session | Bloqueo por intentos fallidos | "bloqueo tras 5 intentos fallidos" | RN-AU-05 (15 min, suposición), SU-11, US-003 | Ficha |
| 14 | user-session | Usuario actual | `GET /api/auth/me` | KB 02 §API REST | Ficha |
| 15 | user-session | Cierre de sesión | `POST /logout` | US-003, KB 02 §API REST | Ficha |
| 16 | user-session | Vencimiento por inactividad | "vencimiento de 8 h" | RN-AU-06 (suposición), US-003 | Ficha |
| 17 | user-session | Sesión persistente ante reinicios | "Spring Session JDBC (`V5__spring_session.sql`)"; Resultado: "la sesión sobrevive a un reinicio del backend" | SU-06, KB 08 §Seguridad | Ficha |
| 18 | user-session | Protección CSRF en toda modificación | "`CookieCsrfTokenRepository`"; Tests: "CSRF" | KB 08 §Seguridad, US-003 | Ficha |
| 19 | user-session | Rutas cerradas por defecto | No lo dice | KB 03 §Rutas públicas; `SecurityConfig` de C-01 (cerrado por defecto, "C-03 y C-06 abren explícitamente lo que corresponda") | **C-01, KB y C-04**: se queda en C-06 |
| 20 | user-session | Límite de tasa en autenticación | "límite de tasa en `/api/auth/**`" | KB 08 §Seguridad, KB 03 §Rutas públicas, RN-SG-05 (sin valores para auth) | Ficha (valores: pregunta 4) |
| 21 | user-session | Consultorio de la request tomado de la sesión | No lo dice (solo "Tests: aislamiento") | KB 08 §Multi-tenancy puntos 2 y 4, RN-MT-01, RN-MT-02; C-04 design D2 y handoff ("C-06: un filtro web propio de `auth`…") | **C-01, KB y C-04**: se queda en C-06 |
| 22 | user-session | Autorización por rol | "`@PreAuthorize` por rol" | KB 03 §RBAC, KB 08 §Seguridad | Ficha |
| 23 | user-session | Actor de auditoría desde la sesión | No lo dice | RN-SG-02 (actor de cada acción); C-04 design D5 y handoff ("C-06 aporta el suyo"); Javadoc de `ActorAuditoriaProvider` | **C-01, KB y C-04**: se queda en C-06 |
| 24 | user-session | Usuarios y sillones aislados por consultorio | Tests: "aislamiento" | RN-MT-01, KB 08 §Multi-tenancy punto 5; handoff C-04 (entidades de C-06) | Ficha |
| 25 | password-recovery | Pedido de recuperación sin revelar la cuenta | `POST /recuperar` (US-004) | US-004 ("la respuesta es la misma"), KB 11 | Ficha (exclusión de inactivos y `ADMIN_SAAS`: pregunta 11) |
| 26 | password-recovery | Un solo link de recuperación vigente | No lo dice | — | **Sacado** → pregunta abierta 14 |
| 27 | password-recovery | Restablecimiento con token de un solo uso | `POST /restablecer` (US-004) | US-004 ("sirve una sola vez"), RN-AU-04, KB 11 | Ficha. La parte del reinicio del bloqueo: **Sacado** → pregunta abierta 17 |
| 28 | password-recovery | Token de recuperación vencido | `POST /restablecer` (US-004) | US-004 ("vence en 1 h"), KB 11 | Ficha vía US/RN |
| 29 | password-recovery | Contraseña nueva válida | `POST /restablecer` | RN-AU-04 | Ficha vía US/RN (no consumir el token ante error: design) |
| 30 | password-recovery | Sesiones cerradas al restablecer | No lo dice | — | **Sacado** → pregunta abierta 15 |

Decisiones del equipo (2026-11-28): 19, 21 y 23 se quedan en C-06; 26, 30 y las partes sin respaldo de 12 y 27 salen de las specs y de `tasks.md` y pasan a las preguntas abiertas 14 a 17, para decidir si van en un change posterior. El 8 (reenvío) salió y después volvió a C-06, porque lo exige US-002. Los requisitos que quedan en las specs son 28 (filas 1 a 30 menos 26 y 30).

Los dos ejemplos de la consigna anterior **sí** están en la ficha: el límite de tasa ("límite de tasa en `/api/auth/**`") y el alta del `ADMIN_SAAS` ("Seed del `ADMIN_SAAS` desde variables de entorno"). Lo que no está en la KB son los **valores** del límite de tasa (pregunta 4).

## Risks / Trade-offs

- [El token de verificación o recuperación queda en claro en `notificacion.payload` hasta que se borre la fila] → es necesario porque el outbox arma el email después del commit. Se mitiga con vencimientos cortos (1 h y 48 h), consumo de un solo uso y sin logs del payload (C-05 ya lo garantiza). Queda como pregunta abierta 3 para el responsable de C-05 (por ejemplo, vaciar el link al pasar a `ENVIADA`).
- [Una cuenta de un consultorio `SUSPENDIDO` no recibe el email de recuperación: C-05 deja sus notificaciones en `PENDIENTE`] → pregunta abierta 8.
- [Serialización del principal en Spring Session JDBC: cambiar la clase invalida las sesiones guardadas al desplegar] → `UsuarioSesion` es un record mínimo con `serialVersionUID` fijo; un cambio incompatible solo obliga a volver a iniciar sesión.
- [La cookie `Secure` en `http://localhost`] → Chrome y Firefox la aceptan en `localhost`; Safari antiguo no. Se verifica a mano con el proxy de Vite en la tarea de verificación.
- [Límite de tasa en memoria: se pierde al reiniciar y no se comparte entre instancias] → v1 corre una sola instancia en plan gratuito (KB 08).
- [IP del proxy en lugar de la del cliente: todos comparten un balde detrás del reenvío `/api`] → hasta que C-03 configure las cabeceras reenviadas, el límite debe ser holgado; se revisa en C-03.
- [Contraseñas de más de 72 bytes: BCrypt ignora el resto] → se valida un máximo (pregunta abierta 9).
- [Conflicto con la cadena de seguridad de C-03] → resuelto al fusionar `main`: dos cadenas con `securityMatcher` disjuntos, la de C-03 en `@Order(1)` y la de C-06 en `@Order(2)` sin matcher (pregunta abierta 10). Riesgo residual: una cadena futura sin matcher o con orden menor taparía a las otras.

## Cambios fuera de zona durante el apply

- **Fixtures de test de C-05 borrados**: `backend/src/test/resources/templates/email/verificacion_email.{html,txt}`. *Motivo*: las plantillas reales de C-06 (`src/main/resources/templates/email/verificacion_email.*` y `recuperacion_contrasena.*`) tienen el mismo nombre; en el classpath de test el fixture tapaba a la real y ningún test podía renderizarla. Autorizado por el equipo (2026-11-28). No existía fixture de `recuperacion_contrasena`; los demás fixtures y el código main de C-05 no se tocaron, y los tests de C-05 pasan sin modificarlos.

## Migration Plan

- `V5` y `V5_1` son aditivas sobre `V4`; `usuario` no tiene filas en producción todavía (las columnas nuevas tienen default).
- Variables nuevas: ninguna obligatoria. `APP_ADMIN_*` ya existen; los valores de `app.auth.*` tienen defaults en `application.yml`.
- Rollback antes del merge: descartar la rama. Después del merge, nunca se editan `V5` ni `V5_1`: se corrige con una migración nueva.

## Open Questions

Ninguna bloquea la especificación: cada una tiene un valor por defecto aplicado en las specs o en este diseño, marcado para revisión antes del apply. Las que no están en la KB **no** se tratan como reglas de negocio aprobadas.

1. **Prestaciones sugeridas y horario por defecto (RN-AU-01 vs. orden C-06 → C-08)**: sus tablas son de `V6` (C-08). *Por defecto*: C-06 publica `ConsultorioRegistrado` dentro de la transacción y C-08 los crea en un listener (D6). Hasta que C-08 se fusione, un consultorio registrado no tiene prestaciones ni horario. Decide: responsables de C-06 y C-08. Si se rechaza, C-08 tendría que adelantar sus tablas o C-06 absorberlas, y cambian las tareas.
2. **Alcance del modo sistema**: el compromiso decía que el login es el único uso. El pedido de recuperación también busca por email sin consultorio. *Por defecto*: ambos comparten el único bloque de `CuentaPorEmail` (D2); seed y tokens no lo usan. Decide: revisor de la zona de riesgo de C-04.
3. **Token en claro en el outbox** (RN-SG-01): ver Risks. *Por defecto*: se acepta en v1. Decide: responsables de C-05 y C-06.
4. **Valores del límite de tasa en `/api/auth/**`**: RN-SG-05 solo fija reservas (10/h) y disponibilidad (60/min). *Por defecto*: valor provisional configurable que se fija con el equipo antes del apply; la spec no depende del número. Decide: equipo técnico (SU-11).
5. **Número de la segunda migración**: `V5_1__auth_cuentas.sql` (D3) o todo en `V5`. Conviene registrarlo en `CHANGES.md`. Decide: equipo.
6. **`consultorio.email_contacto` en el alta**: US-001 no lo pide y `V2` lo exige. *Por defecto*: el email del odontólogo, editable en C-08. Decide: product owner.
7. **Qué acciones de cuenta se auditan**: *por defecto* alta, verificación y restablecimiento (D10); no login, logout ni bloqueo. Decide: equipo.
8. **Recuperación con consultorio `SUSPENDIDO`**: RN-MT-03 permite entrar en solo lectura, pero C-05 no envía sus emails. *Por defecto*: se encola igual y queda pendiente. Decide: product owner junto con C-23.
9. **Reglas de contraseña no definidas**: largo máximo (BCrypt corta a 72 bytes), complejidad y listas de contraseñas comunes. *Por defecto*: mínimo 10 (RN-AU-04) y máximo 72 bytes. Decide: product owner.
10. ~~**Cadena de seguridad de C-03**~~ **Resuelta (2026-11-28, al fusionar `main` en C-06)**: C-03 sumó su propia cadena `publicSecurity` (`@Order(1)`, `securityMatcher` de `/api/health`, `/api/internal/tick` y `/api/internal/cookie-probe`, sin sesión ni CSRF). Se conservó tal cual y la cadena de C-06 quedó como `apiSecurity` con `@Order(2)` y sin matcher, que captura el resto. Los matchers son disjuntos y la de C-03 va primero, así que ninguna tapa a la otra: la `publicSecurity` no puede ser alcanzada por `apiSecurity` ni al revés, y las rutas de `/api/auth` y el resto de la API siguen bajo CSRF, sesión y filtro de tenancy.
11. **Respuestas no definidas en la KB**: login permitido con email sin verificar, sin limitar el acceso (la KB solo restringe la página pública del consultorio, RN-AU-02); reenvío de verificación solo con sesión de `ODONTOLOGO` y 409 si el email ya está verificado. **Estas dos van juntas**: el reenvío con sesión funciona porque el login no exige el email verificado (revisado 2026-11-28: spec `user-session`, escenario "Login con email sin verificar"). Si se decide bloquear o limitar el login sin verificar, el reenvío tiene que quedar accesible para ese usuario o pasar a un endpoint público por email con respuesta idéntica exista o no la cuenta, que usaría el mismo bloque de modo sistema de D2; registro con email existente con 202 idéntico al éxito y sin email al titular; el `ADMIN_SAAS` no usa la recuperación (cambia su contraseña por variable de entorno, y el seed no la actualiza). Decide: product owner antes del apply; cada una cambia solo escenarios puntuales.
12. **Ruta del link de recuperación** (`/recuperar?token=`): se coordina con C-07.

### Fuera de C-06: para decidir si van en un change posterior

Salieron de las specs y de `tasks.md` por decisión del equipo (ver Trazabilidad). No bloquean el apply de C-06. Cada una indica qué hace C-06 mientras tanto.

13. *(Resuelta: el reenvío del link de verificación se sumó a C-06 por US-002. Se conserva el número para no renumerar las referencias a 14 a 17.)*
14. **Un solo link de recuperación vigente** (fila 26). *Origen*: propuesta de design D4; no está en la KB. *Mientras tanto*: cada pedido emite un token nuevo y los anteriores siguen valiendo hasta vencer (1 h) o usarse.
15. **Cerrar las sesiones abiertas al restablecer la contraseña** (fila 30). *Origen*: propuesta de seguridad; no está en la KB. *Mientras tanto*: restablecer no cierra las otras sesiones del usuario; una sesión robada sigue viva hasta vencer por inactividad (8 h). Spring Session JDBC permite buscar las sesiones por usuario, así que es un cambio acotado.
16. **Mismo mensaje en todos los rechazos de login** (parte de la fila 12). *Origen*: propuesta de seguridad contra la enumeración de cuentas; la KB solo lo pide en el registro (US-001) y en la recuperación (US-004), no en el login. *Mientras tanto*: la spec exige 401 sin sesión, pero no fija el texto ni que sea igual para email inexistente, contraseña incorrecta, usuario inactivo y cuenta bloqueada, ni igualar los tiempos de respuesta. También queda abierto si al usuario bloqueado se le avisa que está bloqueado.
17. **Restablecer la contraseña reinicia el bloqueo** (parte de la fila 27). *Origen*: propuesta de design D8; no está en la KB. *Mientras tanto*: quien restablece su contraseña con la cuenta bloqueada espera a que termine el bloqueo (hasta 15 min, RN-AU-05) para iniciar sesión.
