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
- [x] 4.4 `npm test` (16 archivos, 218 tests), `npm run build` y `check:reglas` en la máquina de desarrollo, 2026-11-30: en verde.
- [x] 4.5 Recorrido contra el backend local (`bootRun` perfil `dev`, 2026-11-30, paciente ficticio de 8 años): abrir la ficha (dentición mixta sugerida), registrar, corregir con `reemplazaId`, escribir y rectificar una evolución; al recargar todo persiste. `FICHA_LEIDA` queda en la auditoría (2 por apertura: odontograma y evoluciones). Sin errores de consola. No se probó asociar un turno: la API no admite cargar turnos en el pasado.
- [x] 4.6 Aprobación de los mockups por el equipo.
- [ ] 4.7 Al fusionar: marcar C-20 en `CHANGES.md` y archivar el change.
