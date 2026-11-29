## Context

C-08 dejó `HorarioAtencion` (día ISO, `LocalTime` local), `Bloqueo` (`Instant` UTC) y los parámetros del consultorio (`zonaHoraria`, anticipación, horizonte). C-10 dejó `TurnoService.turnosActivosEntre(desde, hasta)`, que ya excluye `CANCELADO` y `REPROGRAMADO` e incluye sobreturnos. Falta combinarlos. `ar.turnos.agenda` solo tiene `package-info.java`. Hay un solo sillón por consultorio (DD-04), así que no se modela por sillón.

## Goals / Non-Goals

**Goals:**
- Un único lugar con RN-AG-04 y RN-AG-05, fácil de probar en los bordes.
- Resultado en `Instant` UTC.

**Non-Goals:**
- Endpoints (C-14), re-verificación al confirmar (RN-RE-05, C-14), límite de tasa.
- Ofrecer horarios fuera de franja al consultorio (RN-AG-07): no pasa por acá.
- Cache.

## Decisions

- **D1. Núcleo puro + servicio fino.** `CalculadorDisponibilidad` es una función estática sin I/O (zona, franjas, bloqueos, turnos ocupados, duración, rango, `ahora`, anticipación, horizonte); `DisponibilidadService` carga los datos y le pasa el `Clock`. Los tests de borde son unitarios y rápidos; un test de integración cubre cancelaciones y aislamiento.
- **D2. Retorno `List<Instant>`** de inicios, ordenados. El fin se deriva con la duración; no se crea un tipo nuevo hasta que C-14 lo pida.
- **D3. Rango de fechas.** `desde` y `hasta` son `LocalDate` en la zona del consultorio, ambos inclusivos. El rango real se recorta a `[ahora + anticipación, ahora + horizonte]`, lo que también acota el costo.
- **D4. Aritmética de tiempo real.** Para cada día se arma `fecha.atTime(horaInicio).atZone(zona)` y los pasos de 15 min se suman sobre `Instant`, no sobre hora local, para no duplicar horarios en un cambio de horario de verano.
- **D5. Superposición semiabierta** `[inicio, fin)`: tocar el borde no cuenta como superposición.
- **D6. Datos.** Franjas por `HorarioAtencionRepository`; turnos por `TurnoService.turnosActivosEntre`; bloqueos con una consulta nueva por rango en `BloqueoRepository`. Todo corre dentro de `TenantContext`, que ya filtra por consultorio.
- **D7. Prestación no reservable o inactiva.** El servicio no lo valida: es regla de C-14. Solo usa `duracionMin`.

## Risks / Trade-offs

- [Argentina no usa horario de verano] → un test con otra zona evita depender de ese supuesto.
- [Consulta por rango grande] → acotada por el horizonte (60 días por defecto).
- [SU-10, pasos de 15 min] → constante única, fácil de volver configurable.
