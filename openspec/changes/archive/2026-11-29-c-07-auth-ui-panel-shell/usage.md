# Evidencia de uso: C-07 auth-ui-panel-shell

Fuente: contador de costo de la sesión de Claude Code (app de escritorio) informado por Nadia (m1) el 2026-11-29, al autorizar commit y PR. Cubre una sola sesión, que hizo propuesta, mockups, implementación, verificación contra el backend local, PR y handoff.

| Dato | Valor |
|---|---|
| Costo de la sesión (equivalente a tarifa API) | USD 12.59 |
| Costo del último tramo al leer el contador | USD 2.13 |
| Duración del último tramo informada por el cliente | 14 min 45 s |
| Intervalo registrado por el agente | desde 2026-11-29T14:18:50Z (creación de la rama) hasta el PR #23 |
| Modelo | Claude Opus 5.5 (`claude-opus-5-5`) |
| Contribuyentes | m1 con el agente; sin subagentes ni revisor IA |

## Límites de esta evidencia

- Es un total en USD, sin desglose de tokens por categoría (entrada, salida, lectura y escritura de caché). El validador `usage.py` de active-delivery exige tokens y tarifas, así que no se puede validar con este formato.
- El validador tampoco se puede correr en esta máquina: falta Python 3.8 o superior.
- No incluye el cierre (esta rama de archivo), hecho en la misma sesión después de la lectura del contador.
- PR: https://github.com/Nadia-beltran/turnos-odontologia/pull/23, fusionado el 2026-11-29T17:59:55Z con merge `e64023bdc8f9bc32e05218325bee13b4d1ba57b2` (ancestro de `origin/main`).
