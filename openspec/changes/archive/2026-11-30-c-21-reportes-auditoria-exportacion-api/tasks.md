# Tasks

## 1. Reporte de ausentismo (D1, D2, D3)

- [x] 1.1 `ReporteAusentismo` (record) con el cálculo de la tasa y `Periodo` (rango local → instantes, topes). Test unitario: tasa 0.25, denominador cero → nula, rango invertido, rango demasiado largo, borde de medianoche por zona
- [x] 1.2 Consultas agrupadas en `TurnoRepository` y `OfertaHuecoRepository`, `ReportesService.ausentismo` y `GET /api/reportes/ausentismo`. Test de integración: escenario de la spec, otro consultorio y fuera de rango no cuentan, 400

## 2. Auditoría (D4)

- [x] 2.1 `ReportesService.auditoria` y `GET /api/auditoria`. Test de integración: solo filas propias, orden, email, 400 por rango largo

## 3. Exportación (D5, D6)

- [x] 3.1 `ReportesService.exportar` y `GET /api/exportacion`. Test de integración: cinco archivos, filas propias y ninguna ajena, auditoría `EXPORTACION`, consultorio suspendido 200

## 4. Acceso (D7)

- [x] 4.1 Test de integración: 401 sin sesión y 403 a `RECEPCION` en los tres endpoints

## 5. Cierre

- [x] 5.1 `./gradlew test` en local (los de Testcontainers se omiten sin Docker)
- [x] 5.2 Handoff en `knowledge-base/entrega/C-21.md` (`CHANGES.md` se marca al fusionar)
