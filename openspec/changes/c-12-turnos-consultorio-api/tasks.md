## 1. Token y emails en `TurnoService` (D2, D7)

- [x] 1.1 Plantillas `reserva_confirmada`, `turno_cancelado` y `turno_reprogramado` (`.html` y `.txt`) siguiendo `_layout.html`; verificar con un test de `PlantillasEmail.render` para los tres tipos sin DNI en la salida
- [x] 1.2 `TurnoService.crear` emite token y encola `RESERVA_CONFIRMADA`; `cancelar` encola `TURNO_CANCELADO`; `reprogramar` encola `TURNO_REPROGRAMADO` con el token nuevo; fecha y hora en `es-AR` con la zona del consultorio. Test de integración: cada operación deja su notificación con el link correcto (el `/t/` resuelve al turno), un alta rechazada y una asistencia no dejan ninguna
- [x] 1.3 Ajustar los tests de C-10 que cuentan filas o usan fixtures sin email; `./gradlew test` en verde

## 2. Agenda y turnos del consultorio (D1, D3, D4, D5)

- [x] 2.1 `TurnoRepository`: proyección de agenda (turno + paciente + prestación, activos, por `inicio` en rango); verificado por el test de 2.4
- [x] 2.2 `AgendaService`: conversión local↔UTC, inicio futuro, "antes del inicio" para cancelar y reprogramar, `PATCH` como registro o corrección (mismo estado = sin cambios), `pendienteRegistrar` con `Clock`, rango máximo de 31 días
- [x] 2.3 `AgendaController` y `TurnoController` con DTOs `record` y Bean Validation; `TurnosExceptionHandler` (404, 409 con `sobreturnoPosible`, 400, conflicto de concurrencia → 409)
- [x] 2.4 Tests de integración MockMvc + Testcontainers: agenda (rango, sobreturno, pendiente, cancelados fuera, 400), alta fuera de horario, alta en el pasado, 409 y reintento como sobreturno, cancelar antes y después del inicio, reprogramación atómica (éxito y ocupado), asistencia (antes, después, corrección auditada, estado inválido), 401/403 y aislamiento entre consultorios

## 3. Pacientes (D6)

- [x] 3.1 `PacienteRepository`: búsqueda por prefijo de apellido, máx. 20, ordenada; `TurnoRepository`: turnos del paciente y conteo de `AUSENTE`
- [x] 3.2 `PacienteController` (`GET ?q=`, `POST`, `PUT /{id}`) y el controller de ficha `GET /api/pacientes/{id}` en `turnos`; errores en el handler
- [x] 3.3 Tests de integración: búsqueda por DNI con puntos y por apellido sin el paciente de otro consultorio, `q` corto 400, alta y DNI duplicado 409, ficha con turnos y `ausencias`, paciente ajeno 404, `PUT` auditado

## 4. Cierre

- [x] 4.1 `./gradlew build` en verde y revisión de logs de los tests sin DNI, email ni teléfono
- [x] 4.2 Handoff `knowledge-base/entrega/C-12.md`: endpoints, contrato del 409 de sobreturno para C-13, y que C-14/C-17 deben usar `TurnoService.crear` sin emitir otro token ni otro email

## Workflow follow-up

- PR a `main` con autorización; al fusionar, marcar `[x]` C-12 en `CHANGES.md`, evidencia de uso (active-delivery) y archivar el change.
