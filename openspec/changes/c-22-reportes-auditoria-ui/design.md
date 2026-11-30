## Context

C-21 expone reportes, auditoría y exportación; la sección `reportes` del shell existe sin `render`. El panel ya tiene patrones (C-13): `el`/`mount`, `campo`, `alerta`, `cargando`, `errorAlCargar`, `table-wrap`, `empty-state`. Mockup aprobado: `mockups/reportes.html`.

## Goals / Non-Goals

**Goals:** pantalla fiel al mockup, contratos reales de C-21, reutilizando componentes.
**Non-Goals:** backend, gráficos, paginación, comparación entre períodos.

## Decisions

- **D1. Módulo `pages/panel/reportes/index.ts`** con `pantallaReportes`, registrado en `SECCIONES`. Lógica pura (`validarPeriodo`, `mesEnCurso`, `formatearTasa`) testeable aparte en `periodo.ts`.
- **D2. Ambas consultas en paralelo** con el mismo período y tope de 92 días (el límite de la auditoría; el de ausentismo es 366). Así el filtro es uno solo.
- **D3. Zona del consultorio** desde `GET /api/consultorio` (`zonaHoraria`), con la zona por defecto si falla, como la agenda. La fecha de auditoría (`Instant` UTC) se formatea con `Intl.DateTimeFormat` en esa zona.
- **D4. Exportación como enlace `<a download>`** a `/api/exportacion`: es un GET con cookie de sesión, sin tocar `api.ts`. Limitación: si el servidor falla, el navegador muestra su propio error de descarga (`shortcut`: sin manejo propio; mejorar con `fetch` + blob si molesta).
- **D5. Actor**: `usuarioEmail` o, si es nulo, el tipo (`Sistema`, `Paciente`…). El `datos` JSON de la auditoría no se muestra (el mockup no lo incluye).
- **D6. Estilos**: se agrega `.kpi` a `components.css` copiada de `design-system/components.html`; sin colores ni tamaños a mano.

## Risks / Trade-offs

- Si C-16 toca `shell.ts`, puede haber un conflicto trivial de merge de una línea.
