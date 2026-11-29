## 1. Núcleo de cálculo (TDD, unitario)

- [x] 1.1 `CalculadorDisponibilidad`: franja simple, fin de franja y pasos de 15 min (RN-AG-04.1/6, RN-AG-05), incluida una franja que empieza a las 09:10
- [x] 1.2 Franjas partidas, varios días y días sin franja
- [x] 1.3 Bloqueos: parcial, borde exacto y día completo
- [x] 1.4 Turnos ocupados: superposición, borde exacto y sobreturno
- [x] 1.5 Anticipación mínima y horizonte (recorte del rango)
- [x] 1.6 Zona horaria: conversión a UTC, cambio de día en UTC y día con cambio de horario de verano (zona distinta de Buenos Aires)

## 2. Servicio

- [x] 2.1 `BloqueoRepository`: consulta por rango
- [x] 2.2 `DisponibilidadService.calcular(consultorio, prestacion, desde, hasta)` con `Clock`, dentro de `TenantContext`
- [x] 2.3 Test de integración (Testcontainers): un turno cancelado o reprogramado libera el horario, bloqueo real y aislamiento entre consultorios

## 3. Cierre

- [x] 3.1 `./gradlew build` en verde
- [x] 3.2 Handoff `knowledge-base/entrega/C-11.md` (cómo usar el servicio desde C-12 y C-14)
