# Evidencia de uso: C-03 despliegue-esqueleto

**Estado de la evidencia: incompleta. La usuaria (Nadia, m1) aceptó el 2026-11-28 archivar el change así.**

## Tiempo (reconstruido desde Git y GitHub)

| Hito | Hora (UTC) | Fuente |
|---|---|---|
| Commit `feat(C-03): endpoints de salud, tick e imagen Docker para el despliegue` (`7148208`) | 2026-11-28T19:44:07Z | `git log` |
| Commit `docs(C-03): DD-16 de hosting, guía de despliegue y change de OpenSpec` (`23cba12`) | 2026-11-28T19:44:09Z | `git log` |
| PR #8 abierto en borrador | 2026-11-28T19:44:35Z | `gh pr view` |
| Commit `fix(C-03): integrar C-05: tick ejecuta TickRunner y SMTP opcional en prod` (`b75b2b8`) | 2026-11-28T22:57:16Z | `git log` |
| PR #8 fusionado | 2026-11-28T23:01:30Z | `gh pr view` |
| PR #12 (merge SHA en el handoff) abierto | 2026-11-28T23:08:15Z | `gh pr view` |
| PR #12 fusionado | 2026-11-28T23:09:41Z | `gh pr view` |

No hay hora registrada del inicio de la exploración, la propuesta ni la implementación. Estos hitos no son intervalos de actividad medidos.

## Integración

| PR | Rama | Merge | Verificación |
|---|---|---|---|
| [#8](https://github.com/Nadia-beltran/turnos-odontologia/pull/8) → `main` | `C-03-despliegue-esqueleto` | `8aec157` (2026-11-28T23:01:30Z) | `git merge-base --is-ancestor b75b2b8 origin/main` (OK, 2026-11-28). CI de backend y frontend en verde sobre `8aec157` |
| [#12](https://github.com/Nadia-beltran/turnos-odontologia/pull/12) → `main` | `C-03-handoff-merge-sha` | `8af24df` (2026-11-28T23:09:41Z) | Solo documentación (handoff) |

## Limitaciones (por qué es incompleta)

- **Sin contadores de tokens**: la sesión de Claude Code (Opus 5.5) no tenía OpenTelemetry habilitado. No hay entrada, salida ni caché por modelo. La sesión también incluyó trabajo ajeno a C-03 (la revisión de C-06), así que su total tampoco sería atribuible entero a esta rama.
- **Sin costo**: no se registró el indicador de costo de la sesión.
- **Sin intervalos de actividad**: el tiempo sale solo de los hitos de Git y GitHub.
- **Sin validación automática**: el validador de `active-delivery` no se corrió porque en esta máquina no hay Python.

## Para las próximas fichas

Configurar `CLAUDE_CODE_ENABLE_TELEMETRY=1` junto con `OTEL_LOGS_EXPORTER` antes de abrir la sesión, usar una sesión por ficha, registrar la hora UTC al iniciar y pausar cada bloque, y anotar el indicador de costo al cierre.
