# Tasks

> Los tests de integración usan PostgreSQL y Mailpit reales con Testcontainers (`AbstractIntegrationTest`); sin Docker en local se validan en CI. Datos siempre ficticios (`@example.com`). En local se corre al menos `./gradlew compileJava compileTestJava` y los tests unitarios.

## 0. Decisiones previas

- [ ] 0.1 Revisar con el equipo las Open Questions 1 a 12 de `design.md` (las 14 a 17 quedan fuera de C-06 y no bloquean el apply) y registrar la decisión de cada una en ese mismo archivo (o confirmar el valor por defecto). Si cambia la 1 (evento de alta), la 2 (modo sistema) o la 5 (número de migración), actualizar specs y tareas con `openspec-update-change` antes de seguir. Verificar que ninguna queda sin decisión ni valor por defecto confirmado

## 1. Dependencias y esquema (design D3)

- [x] 1.1 Agregar a `build.gradle` (fuera de zona) `org.springframework.boot:spring-boot-starter-session-jdbc`, `testImplementation 'org.springframework.boot:spring-boot-starter-session-jdbc-test'` y `com.bucket4j:bucket4j_jdk17-core` con versión fija. Verificar con `./gradlew dependencies --configuration runtimeClasspath` que resuelve `org.springframework.session:spring-session-jdbc:4.2.0`, y con `jar tf` que el jar trae el script `schema-postgresql.sql` (anotar su ruta en design D3)
- [x] 1.2 Crear `V5__spring_session.sql` con el esquema oficial de Spring Session JDBC para PostgreSQL y `V5_1__auth_cuentas.sql` con las columnas de bloqueo de `usuario` y la tabla `token_cuenta` (design D3). Configurar `spring.session.jdbc.initialize-schema: never`. Verificar que `V1` a `V4` no cambiaron (`git diff --stat main -- backend/src/main/resources/db/migration/V[1-4]__*` vacío)
- [x] 1.3 Escribir `AuthSchemaIntegrationTest extends AbstractIntegrationTest` (JDBC): `V5` y `5.1` aplicadas en `flyway_schema_history`, tablas `spring_session` y `token_cuenta` presentes, `token_hash` UNIQUE, CHECK de `tipo` y defaults de `intentos_fallidos`. Verificar que pasa en CI junto con los tests de esquema de C-01 y C-04 sin cambios

## 2. Entidades (design D1)

- [x] 2.1 Crear `Consultorio` y `Sillon` (`consultorio/`) con sus repositorios, mapeados exactamente a `V2`. Verificar que el contexto arranca con `ddl-auto: validate`
- [x] 2.2 Crear `Usuario` (`auth/`) con `@Filter(name = "tenant")`, las columnas de `V5_1` y las guardas de design D1, y su repositorio. Verificar que el contexto arranca con `ddl-auto: validate`
- [x] 2.3 Escribir `UsuarioAislamientoIntegrationTest` y `SillonAislamientoIntegrationTest extends AbstractTenantIsolationTest`: listado propio (un `ADMIN_SAAS` nunca aparece), búsqueda por id ajeno, alta en A, alta con consultorio ajeno, modificación ajena, consulta sin contexto y, para `Usuario`, borrado rechazado y alta `ADMIN_SAAS` sin consultorio (spec `user-session` "Usuarios y sillones aislados por consultorio"). Verificar que pasan en CI

## 3. Tokens de cuenta (design D4)

- [x] 3.1 Crear `TokenCuenta`, su repositorio y el servicio que emite (256 bits, hash SHA-256) y consume de forma atómica (`UPDATE … WHERE usado_at IS NULL`). Vencimientos en `app.auth.*` con los valores de KB 11. Verificar con un test unitario del hash y con `TokenCuentaIntegrationTest`: solo se guarda el hash de 64 hex, un token vencido o usado se rechaza y dos consumos simultáneos del mismo token dejan uno solo exitoso

## 4. Seguridad web y sesión (design D5, D7, D9 y D10)

- [x] 4.1 Modificar `SecurityConfig`: `permitAll` solo para las 5 rutas públicas, `csrf.spa()` y el filtro que publica la cookie `XSRF-TOKEN`, `SecurityContextRepository` en sesión, `@EnableMethodSecurity` y los manejadores Problem Details existentes. Configurar en `application.yml` la cookie `SESSION` (`HttpOnly`, `Secure`, `SameSite=Lax`) y el vencimiento de 8 h, confirmando en los metadatos de `spring-boot-session` 4.2 si la propiedad es `spring.session.timeout` o `server.servlet.session.timeout` (anotarlo en design D5). Verificar que `ApiProblemDetailsTest` sigue pasando sin cambios
- [x] 4.2 Crear `UsuarioSesion`, `TenantSesionFilter` y `ActorSesionProvider` (`@Primary`). Verificar con `ContextoSesionIntegrationTest` (controller solo de test): consultorio ajeno en el cuerpo ignorado, contexto no heredado entre requests del mismo hilo, `ADMIN_SAAS` sin acceso a datos de negocio, y actor `USUARIO` con sesión y `SISTEMA` sin ella (specs "Consultorio de la request tomado de la sesión" y "Actor de auditoría desde la sesión")
- [x] 4.3 Crear `LimiteTasaAuthFilter` (Bucket4j por IP, 429 Problem Details, capacidad en `app.auth.limite-tasa.*`). Verificar con `LimiteTasaIntegrationTest` usando un límite de prueba: el cuarto pedido de la misma IP responde 429 sin sumar intentos al bloqueo, y otra IP no se ve afectada

## 5. Login, sesión y bloqueo (design D2, D5 y D8)

- [x] 5.1 Crear `CuentaPorEmail` (único `comoSistema(` de C-06), el `UserDetailsService`, el servicio de login con bloqueo y los endpoints `POST /api/auth/login`, `POST /api/auth/logout` y `GET /api/auth/me`. Verificar con `grep -rn "comoSistema(" backend/src/main/java/ar/turnos/auth backend/src/main/java/ar/turnos/consultorio` que hay una sola ocurrencia
- [x] 5.2 Escribir `LoginIntegrationTest` (MockMvc con CSRF): login exitoso con email en mayúsculas, atributos de la cookie, cambio del id de sesión, login con email sin verificar, contraseña incorrecta, email inexistente y usuario inactivo (401 sin sesión), `/me` con y sin sesión, logout y CSRF (login sin token → 403; cookie `XSRF-TOKEN` en la 401 de `/me`), rutas no abiertas → 401, y rol no permitido → 403 contra un controller solo de test con `@PreAuthorize`. Verificar que pasa en CI
- [x] 5.3 Escribir `BloqueoLoginIntegrationTest` con un `Clock` controlable: quinto fallo bloquea aunque después la contraseña sea correcta, fin del bloqueo a los 15 min y 1 s, y fallos no consecutivos sin bloqueo. Verificar que pasa en CI
- [x] 5.4 Escribir `SesionPersistenteIntegrationTest`: tras el login existe la fila en `spring_session`, y la sesión vence tras 8 h y 1 min de inactividad (manipulando `LAST_ACCESS_TIME` o el `Clock` de Spring Session) pero no tras 1 h. Verificar que pasa en CI

## 6. Registro y verificación (design D6 y D11)

- [x] 6.1 Crear las plantillas `templates/email/verificacion_email.{html,txt}` con el layout de C-05 (solo `th:text`, sin datos clínicos). Verificar con un test de `PlantillasEmail` que se renderizan con un link ficticio
- [x] 6.2 Crear `ConsultorioRegistrado`, el generador de slug y `RegistroService` con el endpoint `POST /api/auth/registro` (202 con cuerpo fijo; email existente traducido fuera de la transacción). Verificar con un test unitario del slug: `Consultorio Ñandú Sur` → `consultorio-nandu-sur`, nombre `**` → slug válido, recorte a 60 con sufijo
- [x] 6.3 Escribir `RegistroIntegrationTest`: registro exitoso (consultorio, usuario, sillón, token y notificación `VERIFICACION_EMAIL`), email normalizado, hash BCrypt, contraseña de 9 y de 10 caracteres, campo faltante, email existente con respuesta idéntica y sin datos nuevos, slug repetido, falla a mitad del alta sin restos (listener de test de `ConsultorioRegistrado` que lanza) y el evento publicado dentro de la transacción con el contexto del consultorio. Verificar que pasa en CI
- [x] 6.4 Crear `POST /api/auth/verificar-email`, con auditoría `CONSULTORIO_REGISTRADO` y `EMAIL_VERIFICADO` (design D10). Verificar con `VerificacionEmailIntegrationTest`: token vigente activa el consultorio, vencido (49 h) y reutilizado con su `type`, consultorio `SUSPENDIDO` sigue suspendido, y las filas de auditoría sin email ni token
- [x] 6.5 Crear `POST /api/auth/verificar-email/reenviar` (`@PreAuthorize("hasRole('ODONTOLOGO')")`, contexto del consultorio desde la sesión, design D5). Verificar con `ReenvioVerificacionIntegrationTest` (spec "Reenvío del link de verificación"), obteniendo la sesión con un `POST /api/auth/login` real de un odontólogo sin verificar (no con un principal simulado), para probar el recorrido completo: con un token vencido (49 h) el reenvío encola una `VERIFICACION_EMAIL` nueva y el token nuevo activa el consultorio; 409 sin notificación si el email ya está verificado; 401 sin notificación sin sesión
- [x] 6.6 Crear `AdminSeed` (design D11). Verificar con `AdminSeedIntegrationTest`: crea el `ADMIN_SAAS` verificado y sin consultorio, no lo modifica en un segundo arranque, falla con contraseña corta nombrando `APP_ADMIN_PASSWORD` sin su valor, y no hace nada sin variables

## 7. Recuperación de contraseña (design D2 y D4)

- [x] 7.1 Crear las plantillas `templates/email/recuperacion_contrasena.{html,txt}`. Verificar con un test de `PlantillasEmail` que se renderizan con un link ficticio
- [x] 7.2 Crear `POST /api/auth/recuperar` y `POST /api/auth/restablecer` (BCrypt, auditoría `CONTRASENA_RESTABLECIDA`). Verificar con `RecuperacionIntegrationTest`: cuenta existente con notificación en su consultorio, inexistente, inactiva y `ADMIN_SAAS` con respuesta idéntica y sin notificación, email inválido 400, restablecimiento exitoso (login nuevo sí, viejo no), token reutilizado y vencido (61 min) y contraseña corta sin consumir el token

## 8. Integración y entrega

- [ ] 8.1 Correr `./gradlew build` en CI con todos los tests (C-01 a C-06) en verde y sin tests omitidos por Docker. Verificar en el run del PR
- [ ] 8.2 Verificación manual contra `docker compose up` y `vite dev`: registro, email en Mailpit, verificación, login, `/me`, logout y recuperación desde el navegador con la cookie `Secure` en `localhost`, y la sesión sigue válida después de reiniciar el backend (spec "Sesión persistente ante reinicios"). Dejar la evidencia en el PR
- [x] 8.3 Escribir `knowledge-base/entrega/C-06.md` (qué se hizo, cómo se verificó, cómo usar `UsuarioSesion`, `@PreAuthorize` y `ConsultorioRegistrado` desde C-07 y C-08, decisiones de las Open Questions, las preguntas 14 a 17 que quedan para un change posterior, y correcciones a la KB: `token_cuenta` y columnas de bloqueo en KB 04). Verificar que el archivo existe y cubre esos puntos

## Workflow follow-up

- Abrir el PR solo con autorización de la responsable y pedir revisión al responsable de la siguiente ficha (C-07 o C-08) y a CODEOWNERS por la zona CRITICO.
- Al fusionar, marcar `[x]` C-06 en `CHANGES.md`, sincronizar las specs y archivar el change.

## Archivado con tareas pendientes (2026-11-28)

Este change se archivó con tareas sin marcar. No se marcaron como hechas:

- **0.1** Decisiones del equipo sobre las Open Questions 1 a 12 de `design.md`: pendiente de revisión con el equipo.
- **8.2** Verificación manual contra `docker compose up` y `vite dev`: pendiente.
- **8.1** Build de CI en verde con todos los tests: sigue sin marcar en el momento del archivo (no estaba en la lista de pendientes indicada); confirmar en el run del PR.
