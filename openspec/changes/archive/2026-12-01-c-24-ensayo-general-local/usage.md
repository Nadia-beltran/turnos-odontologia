# Evidencia de uso: C-24 ensayo-general-local

Fuente: contador de costo de la sesión de Claude Code (app de escritorio) informado por Nadia (m1) el 2026-12-01. **Cubre solo una parte del trabajo** (ver Límites).

| Dato | Valor |
|---|---|
| Costo informado por el contador | USD 1.47 (equivalente a tarifa API) |
| Costo del último turno al leer el contador | USD 1.47 |
| Duración informada por el cliente | 2 min 7 s |
| Segmento que cubre el contador | Lo ocurrido en el proceso reanudado el 2026-12-01: comprobación del merge y del CI de #50, preparación del cierre y archivado. Modelo Claude Sonnet 5.5 (`claude-sonnet-5-5`) |
| Segmento sin medir | Propuesta, implementación, ensayo en el navegador, PR y handoff, del 2026-11-30. Modelo Claude Opus 5.5 (`claude-opus-5-5`) |
| Sesión | `local_c91fb0bc-c1cf-489d-917a-ff857c89f0dc`, creada el 2026-11-30T16:07:52Z |
| Contribuyentes | m1 con el agente; sin subagentes ni revisor IA |

## Límites de esta evidencia

- **El costo del segmento de Opus 5.5 (el grueso del trabajo) no está medido.** El contador del cliente marca igual el total y el último turno, y solo 2 min 7 s, lo que indica que se reinició al reanudar la sesión. El USD 1.47 no debe leerse como el costo de C-24.
- Hay un intervalo de calendario, no de actividad medida: la sesión se creó el 2026-11-30T16:07:52Z y el PR se fusionó el 2026-11-30T17:25:38Z.
- Es un total en USD, sin desglose de tokens por categoría. El validador `usage.py` de active-delivery exige tokens y tarifas, así que no se puede validar con este formato. Tampoco se puede correr en esta máquina: falta Python 3.8 o superior.
- Si la app de escritorio conserva el costo acumulado de la sesión del 2026-11-30, se puede sumar acá sin tocar el resto.
- PR: https://github.com/Nadia-beltran/turnos-odontologia/pull/50, fusionado el 2026-11-30T17:25:38Z con merge `62109e170059c26cad3849bcfb52c8dbf86191b0` (ancestro de `origin/main`, verificado el 2026-12-01).
