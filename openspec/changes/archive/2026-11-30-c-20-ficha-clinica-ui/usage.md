# Evidencia de uso: C-20 ficha-clinica-ui

**Sin evidencia de costo.** La sesión que cerró la ficha no puede leer el contador de costo de Claude Code, y no hay una cifra registrada por m3 (código original) ni por m1.

| Dato | Valor |
|---|---|
| Código original | m3, commit `989ed3a` (PR #36, fusionado en `C-13-agenda-pacientes-ui`) |
| Cierre | revisión, resolución de conflicto, corrección de dos bugs menores, verificación local y fusión del PR #44 |
| Costo, tokens y modelo | no registrados |
| Tiempo | no registrado |

## Límites de esta evidencia

- No hay costo, tokens, modelo ni intervalos de trabajo. El validador `usage.py` de active-delivery no se puede correr (no hay Python en la máquina de m1).
- PR: https://github.com/Nadia-beltran/turnos-odontologia/pull/44, fusionado el 2026-11-30 con merge `69172e27c6deaebab74c6c3f763b8d255974ea3f`. CI `build` en verde. Incluye el contenido del PR #36 (`cd780fb`).
- Verificación: 218 tests, build y `check:reglas` en verde; recorrido contra el backend local el 2026-11-30. No se probó asociar una evolución a un turno (la API no admite turnos pasados).
- Si m1 o m3 tienen el costo, se puede completar esta tabla.
