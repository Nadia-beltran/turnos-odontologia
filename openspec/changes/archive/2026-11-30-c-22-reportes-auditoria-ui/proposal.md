## Why

El odontólogo todavía no puede ver cuánto ausentismo tiene ni cuántos turnos recuperó, ni consultar la auditoría o descargar su exportación: la sección `/panel/reportes` del panel dice "Disponible pronto" aunque C-21 ya entrega los datos (US-070, US-071, US-072).

## What Changes

- Nueva pantalla `/panel/reportes` (solo `ODONTOLOGO`) con filtro de período, indicadores de ausentismo y recuperados, tabla de auditoría y botón de exportar.
- Consume los contratos reales de C-21: `GET /api/reportes/ausentismo`, `GET /api/auditoria` y `GET /api/exportacion`.
- Se registra como `render` de la sección `reportes` del shell. Mockup aprobado en `mockups/reportes.html`.
- Fuera de alcance: cambios de backend, gráficos, paginación de la auditoría y comparación con el período anterior.

## Capabilities

### New Capabilities
- `reports-audit-pages`: pantalla de reportes del panel (indicadores, auditoría, exportación).

### Modified Capabilities
<!-- ninguna -->

## Impact

- `frontend/src/pages/panel/reportes/` (nuevo), `frontend/src/pages/panel/shell.ts` (una línea), `frontend/src/styles/components.css` (clase `kpi`).
- Sin cambios de API ni de base de datos. Governance BAJO.
