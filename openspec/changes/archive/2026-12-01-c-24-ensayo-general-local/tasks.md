# Tasks

## 1. Entorno local sin Docker (D4)

- [x] 1.1 Pedir permiso explícito y descargar `mailpit-windows-amd64.zip` v1.34.0 (unos 11 MB) desde las releases oficiales de `axllent/mailpit` a `%LOCALAPPDATA%\mailpit\`, fuera del repo. Verificación: `mailpit.exe version` imprime v1.34.0 y `http://localhost:8025` responde con Mailpit corriendo.
- [x] 1.2 Crear el rol `turnos` y la base `turnos` (dueño `turnos`) en el PostgreSQL 18 nativo. La persona corre el `psql` como superusuario con su propia contraseña. Verificación: `psql -U turnos -d turnos -c "select 1"` responde.
- [x] 1.3 Arrancar el backend con `./gradlew bootRun` (perfil `dev`, `APP_TICK_INTERVALO=PT15S`) sobre la base vacía. Verificación: el log de Flyway aplica V1 a V10 sin errores, `select extname from pg_extension` incluye `btree_gist` y `GET /api/health` responde 200.
- [x] 1.4 Arrancar el frontend con `npm run dev` en `frontend/`. Verificación: `http://localhost:5173` carga y el proxy `/api` llega al backend (por ejemplo, la página de login responde sin errores de red en la consola).

## 2. Prueba de integración de punta a punta (D1, D2, D3)

- [x] 2.1 Crear `backend/src/test/java/ar/turnos/e2e/FlujoPrincipalE2EIntegrationTest.java`. Extiende `AbstractIntegrationTest` y usa `@AutoConfigureMockMvc`, `@Import(TurnosTestConfig.class)`, límites de tasa altos y helpers privados para extraer tokens de los links de los emails de Mailpit filtrados por destinatario. Verificación: compila con `./gradlew compileTestJava`.
- [x] 2.2 Tramo de alta y configuración: registro, tick, verificación con el token del email, login con sesión real y CSRF, y configuración mínima del consultorio (horario y prestación compatibles con la reserva). Verificación: aserciones de 201/200 por paso y consultorio `ACTIVO`.
- [x] 2.3 Tramo de reserva y lista de espera: inscripción en la lista de espera de un paciente compatible, reserva online de otro paciente en un horario a más de 24 h, tick y email `RESERVA_CONFIRMADA` en Mailpit con link de gestión. Verificación: aserciones sobre el estado del turno y el email recibido.
- [x] 2.4 Tramo de cancelación y oferta: cancelación del paciente con el token de gestión, tick, email `OFERTA_HUECO` al inscripto, aceptación con el token de la oferta y turno `CONFIRMADO` con origen `LISTA_ESPERA`. Verificación: aserciones sobre la agenda del panel y el estado de la inscripción (`ASIGNADA`).
- [x] 2.5 Tramo de asistencia y reporte: avanzar `RelojDePrueba` después del inicio del turno, registrar `ATENDIDO` con `PATCH /api/turnos/{id}/estado` y consultar `GET /api/reportes/ausentismo` en el rango. Verificación: atendidos 1, cancelaciones 1 por paciente, liberados 1 y reasignados 1.
- [x] 2.6 Correr `./gradlew test` en `backend/`. Verificación: compila y pasa, con el test nuevo omitido por falta de Docker. Se registra en el handoff que el test de punta a punta solo corre en el CI del PR.

## 3. Guion de la demo y ensayo manual (D5, D6, D7, D8)

- [ ] 3.1 Escribir `docs/demo.md`:
  - Requisitos de la máquina.
  - Arranque nativo (grupo 1) y la alternativa `docker compose`.
  - Datos ficticios (nombres, DNI y emails `example.test`).
  - Guion paso a paso con el resultado esperado de cada paso, incluido el turno manual a 3 minutos (D6).
  - Reinicio entre ensayos (D7) y tabla de defectos vacía (D8).

  Verificación: cada comando del documento se ejecutó tal como está escrito en el ensayo de 3.2.
- [x] 3.2 Ensayo manual completo en el navegador siguiendo `docs/demo.md`, con los emails revisados en Mailpit (verificación, confirmación, oferta y confirmación de la oferta). Verificación: checklist de `docs/demo.md` completo con fecha, y defectos encontrados cargados en la tabla.
- [x] 3.3 Reiniciar el entorno con el procedimiento de D7 y repetir el arranque. Verificación: Flyway vuelve a aplicar V1 a V10 sobre la base recreada y Mailpit queda vacío.
- [x] 3.4 Resolver cada defecto según D8: los bloqueantes se corrigen antes de cerrar C-24 y se repite el ensayo; los mayores y menores se derivan a una ficha nueva. Verificación: ningún defecto queda sin destino en la tabla y ningún bloqueante queda abierto.

## 4. Documentación fuera de zona

- [x] 4.1 Actualizar la fila "Local" de `knowledge-base/12_despliegue_y_entornos.md` con la variante nativa (PostgreSQL y Mailpit sin Docker) y un enlace a `docs/demo.md`. Verificación: la fila menciona las dos variantes y el enlace resuelve.

## 5. Cierre

- [x] 5.1 Crear o actualizar el handoff `knowledge-base/entrega/C-24.md` con lo hecho, la verificación (incluido que el test de punta a punta no corrió en local), los defectos derivados y lo que sigue. Verificación: el handoff tiene los seis campos de equipo.
- [x] 5.2 `openspec validate c-24-ensayo-general-local`. Verificación: el comando termina sin errores.

## Workflow follow-up

- Commit, push y PR solo con autorización de la persona. El PR declara que el test de punta a punta se valida en el CI (`backend.yml`).
- Al fusionar: marcar C-24 `[x]` en `CHANGES.md` con el PR y el merge, y dejar la evidencia de uso según el precedente de archivado (rama `<id>-archive`).
- Archivar el change con `openspec archive` después de la fusión.

## Archivado con tareas pendientes (2026-12-01)

Se archivó con 16 de 17 tareas completas. Queda pendiente:

- **3.1**: `docs/demo.md` está escrito y se ensayó el flujo completo (3.2 y 3.3), pero los comandos no se corrieron literalmente tal como están escritos: backend y frontend se levantaron con las configuraciones equivalentes de `.claude/launch.json`, y el rol y la base ya existían. El comando de `psql` con `CREATE ROLE` y el `bootRun` con `$env:APP_TICK_INTERVALO` quedan sin verificar al pie de la letra.

Las tareas 2.2 a 2.5 se verificaron en el CI del PR #50: `FlujoPrincipalE2EIntegrationTest` corrió con Docker, 1 test, 0 fallos, 0 omitidos (run 46472459400, merge `62109e1`).
