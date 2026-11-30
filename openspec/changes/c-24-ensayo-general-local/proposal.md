# Proposal

## Why

Las 23 fichas anteriores están fusionadas en `main` y cada una se probó por separado, pero nunca se probó el sistema integrado: nadie lo levantó desde cero ni recorrió el flujo completo de punta a punta. Por DD-17 el proyecto no se despliega, así que el cierre de v1 es un ensayo general en local con una demo que se pueda repetir. Esta máquina además tiene una restricción: en local no se usa Docker. Por eso el arranque se valida contra el PostgreSQL 18 nativo de Windows y un Mailpit nativo, y no con `docker compose`.

## What Changes

- **Arranque desde cero sin Docker**: un procedimiento probado para crear la base `turnos` en el PostgreSQL nativo, correr todas las migraciones de Flyway (V1 a V10, con `btree_gist`) sobre la base vacía, levantar Mailpit como binario de Windows y arrancar `./gradlew bootRun` (perfil `dev`) y `vite dev`. `docker-compose.yml` queda como alternativa para quien sí usa Docker, sin cambios.
- **Prueba de integración de punta a punta** (`backend/src/test/java/ar/turnos/e2e/`): un único test que recorre el flujo principal por la API real, con Testcontainers (PostgreSQL y Mailpit):
  1. Registro del odontólogo y verificación con el token leído del email en Mailpit.
  2. Login y configuración del consultorio.
  3. Inscripción de un paciente en la lista de espera.
  4. Reserva online de otro paciente.
  5. Email de confirmación entregado por el outbox mediante el tick.
  6. Cancelación por el paciente con el link del email.
  7. Oferta de hueco enviada a la lista de espera y aceptada con el link del email.
  8. Registro de asistencia después del inicio, con el reloj de prueba.
  9. Reporte de ausentismo coherente.

  El test corre solo en CI. En local, `./gradlew test` lo omite como al resto de los tests de Testcontainers.
- **Ensayo manual en el navegador** del mismo flujo, con los emails revisados en Mailpit. Los defectos se registran en `docs/demo.md` §Defectos y cada uno se deriva a la ficha que lo originó o a un change nuevo. Este change no corrige defectos de otras zonas.
- **Guion y checklist de la demo** en `docs/demo.md`:
  - Requisitos de la máquina.
  - Arranque.
  - Datos ficticios creados por el propio guion desde la UI (sin migraciones de seed).
  - Pasos de la demo con lo que se espera ver.
  - Cómo reiniciar el entorno entre ensayos.
- **Fila "Local" de `knowledge-base/12`**: agrega la variante nativa (PostgreSQL y Mailpit sin Docker) junto a la de `docker compose`.

Fuera de alcance (DD-17): despliegue en Neon, Render o Netlify, headers del hosting, SPF/DKIM/DMARC, copias de seguridad en la nube, límites del plan gratuito, checklist legal, consultorio piloto y línea base de ausentismo. PA-01, PA-07, PA-08 y PA-13 siguen abiertas. También queda fuera la corrección de los defectos que aparezcan.

## Capabilities

### New Capabilities
Ninguna.

### Modified Capabilities
Ninguna. El change no agrega ni modifica comportamiento del sistema: suma un test que verifica requisitos existentes (`account-registration`, `clinic-settings-pages`, `online-booking`, `email-notifications`, `internal-tick`, `appointment-self-service`, `waitlist`, `clinic-agenda`, `clinic-reports`), documentación y un procedimiento local. Por eso el change declara `skip_specs: true`.

## Impact

- **Zona propia**:
  - `docs/demo.md` (nuevo).
  - `backend/src/test/java/ar/turnos/e2e/` (nuevo test de punta a punta y helpers propios).
- **Fuera de zona** (cambios mínimos):
  - `knowledge-base/12_despliegue_y_entornos.md`: fila Local.
  - Posible ajuste de `backend/src/test/java/ar/turnos/shared/` solo si el test necesita exponer algo de la infraestructura ya existente (por ejemplo, `MailpitClient`). Se lista en el design.
- **Sin cambios** de código de producción, migraciones, APIs ni dependencias. `docker-compose.yml` no se toca.
- **Herramientas locales**:
  - Mailpit v1.34.0 (`mailpit-windows-amd64.zip`, unos 11 MB, release oficial de `axllent/mailpit`). Se instala fuera del repo y se descarga con permiso explícito durante el apply.
  - PostgreSQL 18 nativo (ya instalado, con `btree_gist`).
- **CI**: el test de punta a punta corre en `backend.yml` (Testcontainers). En local no corre, y el handoff y el PR lo dicen.
