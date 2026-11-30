# Tasks

> Gate de mockups: **pendiente de aprobación**. Las capturas de `mockups/previews/` son la propuesta visual (hechas sobre la implementación con la API simulada). Hasta que el equipo las apruebe, el PR no se fusiona.

## 1. Agenda

- [x] 1.1 Helpers de fechas sin conversión de zona (D1) y tipos de la API de C-12.
- [x] 1.2 Grilla Día y Semana: turnos, sobreturnos, pendientes, bloqueos y fuera de horario (D4, D5).
- [x] 1.3 Barra: Hoy, anterior, siguiente, Día/Semana y estado en la URL (D2); aviso de pendientes; leyenda.
- [x] 1.4 Modal de nuevo turno con búsqueda, alta de paciente y sobreturno ante el 409 (D7).
- [x] 1.5 Modal de detalle: cancelar con confirmación, reprogramar, Atendido/Ausente y corrección (D6).

## 2. Pacientes

- [x] 2.1 Búsqueda con validación de 2 caracteres, resultados y estado en la URL.
- [x] 2.2 Ficha con contacto, ausencias y turnos enlazados a la agenda.
- [x] 2.3 Formulario compartido de alta y edición de contacto (D8).

## 3. Verificación

- [x] 3.1 Tests: `agenda.test.ts` (18) y `pacientes.test.ts` (9).
- [x] 3.2 `check:reglas` y chequeo de tipos.
- [x] 3.3 Capturas a 390×844 y 1440×900 en `mockups/previews/`.
- [x] 3.4 `npm test` (15 archivos, 198 tests) y `npm run build` en la máquina de desarrollo, 2026-11-30: en verde.
- [x] 3.5 Recorrido manual contra el backend local (`bootRun` perfil `dev`, 2026-11-30): cargar, buscar paciente por DNI, sobreturno, reprogramar, cancelar y editar contacto OK. **Marcar asistencia no se probó**: solo se habilita desde la hora de inicio del turno y la API no admite cargar turnos en el pasado.
- [ ] 3.6 Aprobación de los mockups por el equipo.
- [ ] 3.7 Al fusionar: marcar C-13 en `CHANGES.md` y archivar el change.
