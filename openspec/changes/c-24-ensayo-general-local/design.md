# Design

## Context

Ver proposal.md §Why. Estado actual relevante:

- **Infraestructura de tests** (`backend/src/test/java/ar/turnos/shared/`):
  - `AbstractIntegrationTest` levanta PostgreSQL 15 y Mailpit v1.21.8 con Testcontainers. Se omite sin Docker y desactiva el tick programado (`app.tick.programado=false`).
  - `MailpitClient` lista, lee y vacía mensajes.
  - `TurnosTestConfig.RelojDePrueba` reemplaza el `Clock` que usan todos los servicios (turnos, tokens, login, disponibilidad).
  - `TickRunner.ejecutar()` corre las tareas periódicas en forma sincrónica: outbox, recordatorios y expiración de ofertas e inscripciones.
- **Perfil `dev`** (`application.yml`):
  - Apunta a `localhost:5432/turnos` (usuario y contraseña `turnos`) y a SMTP `localhost:1025`, todo sobreescribible por variables de entorno.
  - El tick programado corre cada `app.tick.intervalo` (PT5M por defecto, sobreescribible con `APP_TICK_INTERVALO`).
  - `AdminSeed` crea el `ADMIN_SAAS` solo si están `APP_ADMIN_EMAIL` y `APP_ADMIN_PASSWORD`.
- **Máquina de m1**:
  - PostgreSQL 18 nativo como servicio `postgresql-x64-18`, con `btree_gist` disponible (es extensión *trusted* desde PG 13: el dueño de la base puede crearla).
  - Sin Docker, por regla dura, y sin Mailpit.
- La carga manual de turnos (`POST /api/turnos`) solo acepta inicios futuros. La asistencia solo se registra desde el inicio del turno.

## Goals / Non-Goals

**Goals:**
- Un test de punta a punta que falle si se rompe la integración entre módulos, aunque cada módulo pase sus propios tests.
- Un procedimiento de arranque y reinicio en local que funcione sin Docker y que cualquiera del equipo pueda repetir.
- Una demo de menos de 15 minutos sin esperas muertas.

**Non-Goals:**
- Corregir defectos de otras fichas: se registran y se derivan.
- Tests de UI automatizados en el navegador: el ensayo en el navegador es manual y queda documentado con checklist y capturas.
- Cambiar código de producción, migraciones o configuración del perfil `dev`.

## Decisions

### D1. Un solo test de flujo, por la API HTTP real
`FlujoPrincipalE2EIntegrationTest` en `ar.turnos.e2e` extiende `AbstractIntegrationTest`, usa `MockMvc` y recorre los pasos en orden dentro de un único método, con pasos nombrados como métodos privados.

- **Sesión real**: el odontólogo se autentica con `POST /api/auth/login` y la sesión resultante (más CSRF) se reutiliza en las llamadas del panel. No se usa el `authentication()` sintético de los otros tests, porque el objetivo es probar la cadena real de registro, verificación y login.
- **Tokens desde los emails**: los de verificación, gestión y oferta se extraen de los links en el HTML de los emails que entrega Mailpit, nunca de la base. Así se prueban juntos el outbox, las plantillas y los tokens.
- **Alternativa descartada**: varios tests independientes por tramo. Ya existen por módulo. El valor de C-24 está en encadenar las salidas de un módulo como entradas del siguiente.

### D2. Reloj y tick controlados por el test
El test importa `TurnosTestConfig`, fija `RelojDePrueba` en un instante conocido y llama a `TickRunner.ejecutar()` cada vez que necesita que salgan los emails o que venzan plazos. Para registrar la asistencia avanza el reloj después del inicio del turno.

Sin el reloj, el test dependería de la hora real (ventana de 24 h para cancelar, inicio pasado para la asistencia) y sería inestable.

### D3. Datos del test aislados
Slug, emails y DNI se generan únicos (UUID o secuencia) y solo con dominios `example.test`. El test vacía Mailpit al empezar y filtra los mensajes por destinatario, para no depender del orden de ejecución con otras clases que comparten el contexto y los contenedores. Los límites de tasa públicos se suben con `@TestPropertySource`, como en `AbstractListaEsperaTest`.

### D4. Arranque local nativo, sin Docker
`docs/demo.md` documenta:

1. **Base**: crear el rol y la base `turnos` en el PostgreSQL nativo con `psql` como superusuario. La persona escribe su propia contraseña de `postgres`; el guion nunca la guarda. La base queda con dueño `turnos`, así `V1__extensiones.sql` puede crear `btree_gist` sin permisos de superusuario.
2. **Mailpit**: el binario `mailpit.exe` se instala fuera del repo (por ejemplo `%LOCALAPPDATA%\mailpit\`) y corre en los puertos por defecto: SMTP 1025 e interfaz web 8025.
3. **Backend**: `./gradlew bootRun` con `APP_TICK_INTERVALO=PT15S` para que los emails lleguen en segundos durante la demo. Opcionalmente, `APP_ADMIN_EMAIL` y `APP_ADMIN_PASSWORD` para mostrar `/admin`.
4. **Frontend**: `npm run dev` en `frontend/`, con el proxy `/api` que ya está configurado.

`docker-compose.yml` sigue documentado como alternativa.

- **Alternativa descartada**: cambiar `app.tick.intervalo` en el perfil `dev`. Afectaría a todos los desarrolladores. La variable de entorno alcanza.

### D5. Datos ficticios creados por el guion, sin seed
La demo crea todo desde la UI: registro, configuración, inscripción en la lista de espera y reservas, con nombres y DNI ficticios listados en `docs/demo.md`.

- **Alternativa descartada**: una migración o script de seed. Una migración en `db/migration` llegaría a cualquier entorno, y un script SQL aparte se desincroniza del esquema. Crear los datos desde la UI además es parte de lo que se ensaya.

### D6. Asistencia sin esperas en la demo
La asistencia exige que el turno haya empezado y la carga manual exige un inicio futuro. El guion carga un turno desde el panel unos 3 minutos adelante al comenzar la demo y registra su asistencia al final.

### D7. Reinicio entre ensayos
1. Detener el backend.
2. `DROP SCHEMA public CASCADE` y `CREATE SCHEMA public`, con el propio usuario `turnos`. Se ajustó durante el apply: el rol `turnos` no tiene `CREATEDB`, así que no puede recrear la base, pero como dueño sí puede vaciar el esquema. `DROP DATABASE` queda como alternativa con superusuario.
3. Vaciar Mailpit: botón "Delete all" o reiniciar el binario, porque guarda en memoria por defecto.
4. Volver a arrancar.

Flyway recrea el esquema completo, lo que también verifica las migraciones sobre una base vacía en cada ensayo.

### D8. Registro de defectos
`docs/demo.md` §Defectos es una tabla con fecha, paso, comportamiento observado, esperado, severidad (bloqueante, mayor, menor) y destino. El handoff de C-24 la referencia.

Decisión de la persona (2026-11-30):
- **Bloqueante** (impide completar el flujo de la demo): se registra y se corrige antes de cerrar C-24, en esta rama o en una rama `fix-…` según la zona. El ensayo se repite después de la corrección.
- **Mayor o menor**: se registra y se deriva a una ficha nueva. C-24 no lo corrige.

## UI Mockups

- Design system revision: 1
- Decision: no (no UI) (2026-11-30): C-24 no agrega ni cambia pantallas. El ensayo usa las pantallas aprobadas de C-07, C-09, C-13, C-16, C-18, C-20 y C-22.
- Mockups: no aplica
- Approval: no aplica
- Preview: no aplica
- Visual verify: no aplica. El ensayo manual compara lo observado con el comportamiento esperado del guion, no con mockups.

## Risks / Trade-offs

- **[Riesgo] El test de punta a punta no corre en local**, porque necesita Docker. → Corre en el CI del PR, y el ensayo manual cubre el mismo flujo en local. El handoff y el PR dicen que no corrió en local.
- **[Riesgo] El CI usa PostgreSQL 15 y la máquina usa 18.** → Los tests cubren la versión de referencia (15+). El ensayo valida las migraciones en 18. Una diferencia se registra como defecto.
- **[Riesgo] Contexto compartido entre clases de test**: el test podría ver datos o emails de otras clases. → D3: datos únicos y filtro por destinatario.
- **[Riesgo] Mailpit nativo v1.34.0 distinto del v1.21.8 de los tests.** → Solo se usa la interfaz web en local. La API que lee `MailpitClient` corre contra la imagen fija de los tests.
- **[Trade-off] Ensayo manual sin automatización de navegador.** → Checklist con resultado esperado por paso y capturas en `docs/demo/`, solo si se toman.

## Migration Plan

No aplica: sin cambios de esquema ni de producción. Para revertir alcanza con quitar `docs/demo.md`, la carpeta `e2e/` y la fila agregada en KB 12.

