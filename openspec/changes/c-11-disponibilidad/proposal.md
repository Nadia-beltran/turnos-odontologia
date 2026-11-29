## Why

La reserva online (C-14), la reprogramación y la lista de espera (C-17) necesitan saber qué horarios se pueden ofrecer. Hoy esa lógica no existe: hay franjas (C-08), bloqueos (C-08) y turnos (C-10), pero nadie los combina. C-11 es la columna vertebral de todo lo que sigue (C-12 depende de él), por lo que el cálculo debe vivir en un único lugar probado.

## What Changes

- Nuevo `DisponibilidadService.calcular(consultorio, prestacion, desde, hasta)` en `ar.turnos.agenda`, que devuelve los inicios de turno disponibles (RN-AG-04, RN-AG-05).
- Núcleo de cálculo puro (sin base de datos ni reloj propio) para cubrir los casos de borde con tests unitarios; el servicio solo carga franjas, bloqueos y turnos activos y se lo entrega.
- Cálculo en la zona horaria del consultorio; el resultado son `Instant` en UTC (RN-EX-02).
- Sin endpoints ni migraciones: la API pública de disponibilidad es de C-14.

## Capabilities

### New Capabilities
- `availability`: cálculo de los horarios disponibles de un consultorio para una prestación en un rango de fechas.

### Modified Capabilities
<!-- Ninguna: no cambian requisitos de specs existentes. -->

## Impact

- Código nuevo: `backend/src/main/java/ar/turnos/agenda/`.
- Reutiliza `HorarioAtencionRepository`, `BloqueoRepository` y `TurnoService.turnosActivosEntre`. Se agrega una consulta por rango en `BloqueoRepository`.
- Sin cambios de esquema ni de API. Governance MEDIO.
