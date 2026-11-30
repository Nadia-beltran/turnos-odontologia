# Mockup C-22: reportes y auditoría

- **Design system**: revisión 1. `kpi` de `components.html` §Panel del consultorio; tabla, `alert` y `empty-state` del panel existente.
- **Approval**: aprobado visualmente por la usuaria (2026-11-30).
- **Archivo**: `reportes.html` (abrir en el navegador). Ruta prevista: `/panel/reportes`. Datos ficticios.

## Contenido

- Filtro de período (desde/hasta, por defecto el mes en curso) y botón «Descargar exportación (.zip)» → `GET /api/exportacion`.
- Indicadores desde `GET /api/reportes/ausentismo`: tasa (nula → «Sin datos»), atendidos, ausentes, liberados, recuperados (`reasignados`) y cancelados por origen.
- Tabla de auditoría desde `GET /api/auditoria`: fecha, actor, acción, entidad, IP. Estados vacío y de error de período.
- En el celular la tabla desplaza horizontalmente (`table-wrap`) y los indicadores se acomodan en grilla.
