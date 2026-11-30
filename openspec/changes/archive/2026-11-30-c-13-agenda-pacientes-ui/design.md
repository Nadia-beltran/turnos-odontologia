# Design

## Context

C-12 expone `GET /api/agenda`, `POST /api/turnos`, `/cancelar`, `/reprogramar`, `PATCH /estado` y `/api/pacientes`. Los instantes vienen con el desplazamiento del consultorio (RN-EX-02) y cada turno trae `pendienteRegistrar`. C-09 dejó `confirmar`, los tipos de horarios, prestaciones y bloqueos, y estilos de tabla, chip y diálogo.

## Decisions

- **D1. Fechas como texto.** La fecha y la hora de un turno se leen del ISO tal cual (`slice`), sin `new Date()` ni la zona del navegador, igual que D5 de C-09. "Hoy" se calcula con `Intl` en la zona del consultorio. La aritmética de días usa fechas a mediodía UTC para no sufrir cambios de horario.
- **D2. Estado en la URL con `replaceState`.** `?vista=&fecha=` en la agenda y `?q=` o `?id=` en pacientes, sin pasar por el router (no repite el guard, como D1 de C-09). Abrir la URL restaura la vista.
- **D3. Carga base + carga por rango.** Al abrir la agenda se piden una vez consultorio (zona), horarios, prestaciones y bloqueos; cada cambio de día o semana pide solo `GET /api/agenda`. Una respuesta que llega tarde (el usuario ya cambió de día) se descarta con un contador.
- **D4. Grilla.** 64 px por hora como `.agenda__hour` del design system. El rango visible es el del horario de atención ampliado para incluir turnos fuera de horario (RN-AG-07). Los bloqueos de varios días se recortan por día. El sobreturno va en la mitad derecha (design system) y el turno común que se le superpone pasa a la mitad izquierda para que no quede tapado. Los turnos cortos van en una línea; en la vista Semana, solo el nombre.
- **D5. Turnos como botones.** Cada turno es un `<button>` con `aria-label` completo, en orden temporal en el DOM. Los bloqueos son `role="note"`. Cada día es un `role="group"` con su nombre.
- **D6. Acciones según estado y hora.** Reprogramar y Cancelar solo si el turno está `RESERVADO` o `CONFIRMADO` y no empezó (RN-TU-04); Atendido y Ausente desde el inicio, también para corregir (RN-AS-01). La API sigue siendo la autoridad: un 409 se muestra con su mensaje.
- **D7. Sobreturno.** El 409 con `type: /problems/horario-ocupado` en la carga ofrece reenviar con `esSobreturno: true`. En la reprogramación no se ofrece (la API responde `sobreturnoPosible: false`).
- **D8. Formulario de paciente compartido.** `pacientes/formulario.ts` hace el alta (POST) o la edición de contacto (PUT); lo usan la sección Pacientes y el modal de nuevo turno. Sin errores por campo, un 400 o 409 del alta se marca en el DNI.
- **D9. Diálogo con contenido.** `agenda/dialogo.ts` arma un `<dialog>` modal con título y "Cerrar"; Escape lo cierra. Las confirmaciones reutilizan `confirmar` de C-09.

## Risks / Trade-offs

- La hora del navegador decide si se muestran las acciones de antes o después del inicio; si el reloj del equipo está corrido, la API responde 409 y la pantalla lo muestra.
- La vista Semana en el celular usa desplazamiento horizontal (columnas de 7.5 rem).
- `shortcut:` los bloqueos se piden completos (`GET /api/bloqueos` no filtra por rango); alcanza mientras sean pocos.

## Visual verify

- Capturas a 1440×900 y 390×844 en `mockups/previews/` (agenda día y semana, detalle de un turno pendiente, nuevo turno con búsqueda y con 409, búsqueda y ficha de pacientes), con la API simulada. Sin errores de consola salvo el 409 simulado.
- Corregido en la verificación: el sobreturno tapaba la mitad del turno común (D4) y los turnos de 30 min cortaban la segunda línea.
