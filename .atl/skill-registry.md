# Skill registry: Estudio Sonrisa

Skills instaladas en el repo. Generado a mano (no existe la skill `skill-registry` en `.agents/skills` ni en `.claude/skills`) a partir del frontmatter de cada `SKILL.md`. Este archivo no se versiona (`.atl/` está en `.gitignore`).

Las 7 skills están duplicadas, idénticas, en `.agents/skills/` (agentes genéricos) y `.claude/skills/` (Claude Code). Todas son de OpenSpec (autor `openspec`, licencia MIT, requieren el CLI `openspec`).

| Skill | Descripción | Uso en el proyecto |
|-------|-------------|--------------------|
| `openspec` | Punto de entrada para cualquier tarea de OpenSpec: cuando no se nombra una skill concreta, hay dudas o se piden varios pasos juntos. | Orientarse sobre el estado de un change y decidir el próximo paso. |
| `openspec-explore` | Modo exploración: pensar ideas, investigar problemas y aclarar requisitos antes o durante un change. | Explorar el dominio antes de proponer un change. |
| `openspec-propose` | Propone un change nuevo con todos los artefactos (proposal, design, specs, tasks) en un solo paso. | Crear los changes de `openspec/changes/` (C-01 a C-23). |
| `openspec-update-change` | Revisa los artefactos de planificación de un change y los mantiene coherentes entre sí. Nunca edita código. | Ajustar el plan de un change cuando cambiaba una decisión. |
| `openspec-apply-change` | Implementa las tareas (`tasks.md`) de un change. | Implementar cada ficha del backend y del frontend. |
| `openspec-sync-specs` | Sincroniza los delta specs de un change con los specs principales, sin archivar. | Actualizar `openspec/specs/` a partir de un change. |
| `openspec-archive-change` | Archiva un change terminado. | Mover los changes terminados a `openspec/changes/archive/`. |

## Rol de cada agente (según CLAUDE.md)

| Agente | Skills que carga |
|--------|------------------|
| Backend Core, Backend Aux | `openspec-apply-change` (y `active-delivery`, no instalada en este repo) |
| Frontend | `openspec-apply-change` (y `design-system`, `emil-design-eng`, `design-taste-frontend-v1`, no instaladas en este repo) |
| Planificación | `openspec`, `openspec-propose`, `openspec-explore`, `openspec-update-change`, `openspec-sync-specs`, `openspec-archive-change` |

Skills que `CLAUDE.md` menciona pero **no están instaladas** en el repo: `active-delivery`, `design-system`, `emil-design-eng`, `design-taste-frontend-v1`, `active-orchestrator`, `kb-creator`, `roadmap-generator`, `agent-instruction`, `skill-registry`, `design-mockups`.


## Decisiones de find-skill

find-skill se corrió una vez, en la fundación (2026-11-28), en modo recomendación. No aparecieron skills específicas para Spring Boot, Flyway ni Testcontainers. No se instaló ninguna skill nueva: trabajamos con las de OpenSpec y las reglas del proyecto.

| Skill (origen) | Resultado | Justificación |
|---|---|---|
| `supabase-postgres-best-practices` (supabase/agent-skills) | Recomendada, no instalada | Encaje medio: buenas prácticas de PostgreSQL, pero orientada a Supabase y no a JPA. |
| `code-review` (mattpocock/skills) | Recomendada, no instalada | Encaje medio: revisión de PR para el equipo; complementa el `/code-review` incluido. |
| `web-design-guidelines` (vercel-labs/agent-skills) | Recomendada, no instalada | Encaje medio: guías de UI y accesibilidad, sin verificar si aplican a TypeScript sin framework. |
| `prisma-*` (prisma/skills) | Descartada | El ORM del proyecto es Hibernate, no Prisma. |
