# Design

## Context

Datos que ya existen: `turno` (estado, `cancelado_por`, `inicio`), `oferta_hueco` (C-17: una fila por horario liberado ofrecido, `TOMADA` cuando se reasigna), `auditoria` (C-04, sin `BaseTenantEntity`), `paciente`, `odontograma_registro` y `evolucion_clinica` (C-19). La suspensión (C-23) solo corta la reserva online y el outbox: el panel sigue accesible, así que la exportación no necesita una excepción en la seguridad.

## Decisiones

- **D1. Período en fechas locales.** `desde` y `hasta` son `LocalDate` inclusivas; se convierten a `[desde 00:00, hasta+1 00:00)` en la zona del consultorio, igual que `AgendaService.agenda`. Los turnos se ubican por `inicio`; las ofertas, por `inicio` del horario; la auditoría, por `created_at`. Topes: 366 días para el reporte, 92 para la auditoría (sin paginación). Rango inválido → 400 con `ResponseStatusException`, como la agenda.
- **D2. Liberados y reasignados salen de `oferta_hueco`.** Liberados = ofertas creadas (horarios devueltos a la lista de espera), reasignados = ofertas `TOMADA`. Las liberaciones que C-17 no ofrece (sobreturno, demasiado cerca) no cuentan: no tenían chance de reasignarse.
- **D3. Tasa en un record puro.** `ReporteAusentismo` calcula la tasa (nula con denominador cero) y se prueba con test unitario sin base. Los conteos salen de dos consultas JPQL agrupadas sobre `Turno` y `OfertaHueco`, que pasan por el filtro de Hibernate.
- **D4. Auditoría con filtro explícito.** `Auditoria` no tiene filtro de Hibernate (su consultorio es nullable), así que la consulta agrega `consultorio_id = TenantContext.requerido()`. Une `usuario` para mostrar el email: el usuario id solo no le sirve a la pantalla. El `datos` jsonb se devuelve como JSON, no como string.
- **D5. Exportación en JSON armado por PostgreSQL.** Una consulta nativa por tabla con `coalesce(json_agg(t ORDER BY ...), '[]')` y `WHERE consultorio_id = :consultorio` con `TenantContext.requerido()`. Exporta todas las columnas sin mapear entidades ni DTOs, y JSON evita los problemas de escapado de CSV. No se exportan tablas de tokens (`token_gestion`, `token_cuenta`): son secretos, aunque sean hashes.
- **D6. ZIP en memoria y auditado en la misma transacción.** El servicio lee las tablas, audita `EXPORTACION` (detalle: la lista de archivos, sin datos de pacientes) y devuelve los bytes. Si algo falla antes de responder, no queda auditada una exportación que no salió. `shortcut:` el ZIP vive entero en memoria; alcanza para un consultorio de un sillón y se pasa a streaming si un consultorio supera algunas decenas de MB.
- **D7. Solo `ODONTOLOGO`.** `@PreAuthorize("hasRole('ODONTOLOGO')")` en un único `ReportesController` con los tres endpoints (03 §matriz). Las consultas de reporte y auditoría son de solo lectura; la exportación no, porque inserta la auditoría.

## Riesgos

- Exportar sin el filtro de consultorio filtraría datos de salud de otros consultorios: cada consulta nativa lleva el `WHERE` explícito y hay un test de aislamiento con dos consultorios.
- Los tests de integración requieren Docker: en local se omiten y los valida el CI (`backend.yml`).
