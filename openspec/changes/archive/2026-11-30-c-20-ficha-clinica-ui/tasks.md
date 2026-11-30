# Tasks

> Gate de mockups: **pendiente de aprobación**. Las capturas de `mockups/previews/` son la propuesta visual (hechas sobre la implementación con la API simulada). Hasta que el equipo las apruebe, el PR no se fusiona.

## 1. Odontograma

- [x] 1.1 Tipos de la API de C-19 y textos del catálogo provisorio (PA-05).
- [x] 1.2 Geometría FDI, dentición sugerida por edad y cara de cada lado del dibujo (D3).
- [x] 1.3 Grilla con colores, leyenda, aviso de piezas ocultas y teclado con roving tabindex (D4, D5).
- [x] 1.4 Panel de pieza: vigentes, formulario, corrección con `reemplazaId` e historial (D6).

## 2. Evoluciones

- [x] 2.1 Formulario con contador y turno opcional (D7).
- [x] 2.2 Lista y rectificación con `rectificaId`.

## 3. Integración

- [x] 3.1 Sección solo para `ODONTOLOGO`, abierta a pedido y con `clinica=1` en la URL (D1).
- [x] 3.2 Sin relecturas tras guardar (D2).

## 4. Verificación

- [x] 4.1 `ficha.test.ts` (18 tests); C-13 y shell sin regresiones.
- [x] 4.2 `check:reglas` y chequeo de tipos.
- [x] 4.3 Capturas a 390×844 y 1440×900.
- [ ] 4.4 `npm test` y `npm run build` en la máquina de desarrollo.
- [ ] 4.5 Recorrido contra el backend local con datos ficticios: abrir la ficha, registrar, corregir, escribir y rectificar una evolución, y ver `FICHA_LEIDA` en la auditoría.
- [ ] 4.6 Aprobación de los mockups por el equipo.
- [x] 4.7 Marcar C-20 en `CHANGES.md` y archivar el change (PR #44, merge 69172e2).
