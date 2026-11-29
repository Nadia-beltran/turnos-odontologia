# Evidencia de uso: C-12 turnos-consultorio-api

Fuente: contador de costo de la sesión de Claude Code (app de escritorio) informado por Nadia (m1) el 2026-11-29. Cubre una sola sesión, que hizo propuesta, implementación, PR y handoff.

| Dato | Valor |
|---|---|
| Costo de la sesión (equivalente a tarifa API) | USD 9.88 |
| Costo del último turno al leer el contador | USD 0.26 |
| Duración informada por el cliente | 38 min 23 s |
| Intervalo registrado por el agente | 2026-11-29T13:14:41Z a 13:51:28Z (implementación, PR y handoff) |
| Modelo | Claude Opus 5.5 (`claude-opus-5-5`) |
| Contribuyentes | m1 con el agente; sin subagentes ni revisor IA |

## Límites de esta evidencia

- Es un total en USD, sin desglose de tokens por categoría (entrada, salida, lectura y escritura de caché). El validador `usage.py` de active-delivery exige tokens y tarifas, así que no se puede validar con este formato.
- El validador tampoco se puede correr en esta máquina: falta Python 3.8 o superior.
- La duración del cliente (38 min 23 s) y el intervalo del agente (36 min 47 s) difieren porque el intervalo no cubre la etapa de propuesta.
- PR: https://github.com/Nadia-beltran/turnos-odontologia/pull/20, fusionado el 2026-11-29T13:55:53Z con merge `46489ea25fba38e8df24a685eb644bb58ddbc8f1` (ancestro de `origin/main`).
