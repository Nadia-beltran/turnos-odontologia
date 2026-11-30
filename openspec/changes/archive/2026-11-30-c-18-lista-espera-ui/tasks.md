# Tasks

> Gate de mockups: **pendiente de aprobación**. Las capturas de `mockups/previews/` son la propuesta visual (hechas sobre la implementación con la API simulada). Hasta que el equipo las apruebe, el PR no se fusiona.

## 1. Paciente

- [x] 1.1 Inscripción con rango, prestación, datos y sus errores (409, 422, 400, 404).
- [x] 1.2 Oferta: abierta, aceptada, tomada, expirada y link no válido (D5).
- [x] 1.3 Baja con confirmación (D2).
- [x] 1.4 Rutas públicas con `sinLayout` y piezas de C-16 (D1).

## 2. Panel

- [x] 2.1 Sección con resumen, inscriptos (baja con confirmación) y ofertas (D3, D6).
- [x] 2.2 Ofertas abiertas en la agenda y en su leyenda (D4).

## 3. Verificación

- [x] 3.1 Tests: `publico/lista-espera/lista-espera.test.ts` (18) y `panel/lista-espera/lista-espera.test.ts` (7); agenda, pacientes, shell y router sin regresiones.
- [x] 3.2 `check:reglas` y chequeo de tipos.
- [x] 3.3 Capturas a 390×844 y 1440×900.
- [ ] 3.4 `npm test` y `npm run build` en la máquina de desarrollo.
- [ ] 3.5 Recorrido contra el backend local con Mailpit: anotarse, cancelar un turno, recibir la oferta, aceptarla desde otro navegador, ver "ya fue tomado" en el segundo y darse de baja.
- [ ] 3.6 Aprobación de los mockups por el equipo.
- [ ] 3.7 Marcar C-18 en `CHANGES.md` y archivar el change: hecho en esta rama; el change se archivó con 3.4, 3.5 y 3.6 abiertas.
