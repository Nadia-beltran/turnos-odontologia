# Evidencia de uso: C-09 configuracion-consultorio-ui

Fuente: contador de costo de la sesión de Claude Code (app de escritorio), informado por Nadia (m1) el 2026-11-29 antes de archivar. Es una sola sesión: propuesta, mockups, implementación, verificación contra el backend local, PR y cierre. Tuvo una pausa por el límite de uso del cliente.

| Dato | Valor |
|---|---|
| Costo de la sesión (equivalente a tarifa API) | USD 19.99 |
| Costo del último tramo al leer el contador | USD 0.84 |
| Duración del último tramo informada por el cliente | 54 min 34 s |
| Reutilización de caché informada por el cliente | 0 % |
| Intervalo registrado por el agente | desde 2026-11-29T18:54:56Z (creación de la rama) hasta el merge del PR #31 (2026-11-29T23:05:38Z), con una pausa por el límite de uso |
| Modelo | Claude Opus 5.5 (`claude-opus-5-5`) |
| Contribuyentes | m1 con el agente, sin subagentes ni revisor IA. m1 revisó y fusionó el PR. |

## Límites de esta evidencia

- Es un total en USD, sin desglose de tokens por categoría (entrada, salida, lectura y escritura de caché). El validador `usage.py` de active-delivery exige tokens y tarifas, así que no puede validar este formato.
- Tampoco se puede correr en esta máquina: falta Python 3.8 o superior.
- El tiempo de trabajo no descuenta la pausa por el límite de uso, porque el cliente no informa cuánto duró.
- Una parte del cierre (esta rama de archivo) se hizo después de leer el contador.
- PR: https://github.com/Nadia-beltran/turnos-odontologia/pull/31, fusionado el 2026-11-29T23:05:38Z con merge `eab51cc094b1b9330642d47edec0b8508b0a643c` (ancestro de `origin/main`).
