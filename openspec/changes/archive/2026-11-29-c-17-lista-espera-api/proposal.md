# Proposal

## Why

La lista de espera es el diferencial del producto (DD-08): cada turno cancelado o reprogramado tiene que volver a ocuparse sin que el consultorio haga nada. C-10 ya publica `TurnoLiberado`, C-12 cancela y reprograma desde el panel y C-14 abrió la API pública, pero hoy un horario liberado solo vuelve a la reserva online común. C-17 es el siguiente paso del camino crítico y bloquea C-18 (pantallas) y C-21 (reporte de reasignados).

## What Changes

- Migración `V8__lista_espera.sql`: tablas `inscripcion_espera` (UNIQUE parcial por paciente con estado `ACTIVA`), `oferta_hueco` (`version`, UNIQUE `turno_liberado_id`) y `oferta_envio` (token por destinatario, solo hash), y columna `oferta_envio_id` en `notificacion`.
- `POST /api/public/c/{slug}/lista-espera`: inscripción sin cuenta con los datos de la reserva, rango de fechas dentro del horizonte y prestación opcional (RN-LE-01). Encola `INSCRIPCION_ESPERA` con link de baja (RN-LE-08).
- `POST /api/public/lista-espera/baja/{token}`: baja desde el email (US-052), con el token de la inscripción o el de una oferta.
- Listener posterior al commit de `TurnoLiberado`: crea la oferta y un envío por inscripción compatible (RN-LE-02), como máximo 20 por antigüedad (SU-14), y encola `OFERTA_HUECO`. Sin compatibles, la oferta nace `EXPIRADA`.
- `GET /api/public/ofertas/{token}` y `POST /api/public/ofertas/{token}/aceptar`: el primero que acepta obtiene un turno `LISTA_ESPERA` `CONFIRMADO` creado por `TurnoService` (lock del sillón y exclusión), la oferta pasa a `TOMADA` y la inscripción a `ASIGNADA` (RN-LE-03, RN-LE-04, RN-LE-06). 409 si ya fue tomada o el horario se ocupó (la oferta queda `ANULADA` en el segundo caso), 410 si expiró o la inscripción ya no está activa.
- Dos tareas del `tick`: ofertas vencidas a `EXPIRADA` (RN-LE-05) e inscripciones con `fecha_hasta` pasada a `VENCIDA` (RN-LE-07).
- `GET /api/lista-espera` y `DELETE /api/lista-espera/{id}` para `ODONTOLOGO` y `RECEPCION` (US-053).
- Plantillas `oferta_hueco` e `inscripcion_espera` (HTML y texto). Auditoría de inscripción, baja, oferta creada, tomada y anulada.

Fuera de scope: pantallas (C-18), reporte de reasignados (C-21), email `OFERTA_TOMADA` (sin disparador en la KB: ver Preguntas abiertas del design), re-verificación de la oferta en el procesador del outbox (zona de C-05).

## Capabilities

### New Capabilities
- `waitlist`: inscripción y baja en la lista de espera, ofertas de horarios liberados, aceptación con el primero que gana, vencimientos periódicos y consulta del panel.

### Modified Capabilities
<!-- Ninguna: `appointment-lifecycle` ya especifica el aviso de turno liberado y el alta con token y email; C-17 los consume sin cambiar sus requisitos. -->

## Impact

- Código nuevo en `backend/src/main/java/ar/turnos/listaespera/` (entidades, repositorios, servicios, listener, tareas, controllers, DTOs, handler de errores).
- Cambios chicos fuera de zona: `ReservaPublicaService` (C-14) expone la resolución de paciente por DNI y apellido (RN-RE-04) para reusarla; `Notificacion` (C-05) permite vincular el envío de oferta. Detalle en design, "Cambios fuera de zona".
- Migración `V8__lista_espera.sql` (número reservado en `CHANGES.md`). Sin dependencias nuevas.
- KB 04: `oferta_envio` suma `consultorio_id` y `created_at`; `inscripcion_espera` y `oferta_hueco` suman `created_at` y `updated_at`.
- Contratos que consumen C-18 (rutas públicas y panel) y C-21 (`turno.origen = LISTA_ESPERA` y estados de `oferta_hueco`).
