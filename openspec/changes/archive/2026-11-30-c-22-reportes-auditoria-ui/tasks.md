## 1. Lógica del período (TDD)

- [x] 1.1 `periodo.ts`: `mesEnCurso`, `validarPeriodo` (hasta < desde, > 92 días) y `formatearTasa` (nula → "Sin datos") con tests.

## 2. Pantalla

- [x] 2.1 `index.ts`: filtro, indicadores, tabla de auditoría, estados vacío/error/carga y enlace de exportación; test de pantalla con la API simulada.
- [x] 2.2 Registrar `render: pantallaReportes` en `shell.ts` y agregar `.kpi` a `components.css`.

## 3. Verificación

- [x] 3.1 `npm test`, `npm run build`, `openspec validate --strict` y handoff `knowledge-base/entrega/C-22.md`.
