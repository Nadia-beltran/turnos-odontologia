# Estudio Sonrisa (turnos-odontologia): Reglas para agentes de IA

> Este archivo es lo PRIMERO que lee cualquier agente de IA (Codex, Cursor, Copilot, Claude Code, etc.) al entrar al repo.
> Es el espejo de [CLAUDE.md](CLAUDE.md): mismas reglas duras, mismo flujo y mismas convenciones. Ante cualquier diferencia prevalece `CLAUDE.md`; si lo cambiás, sincronizá este archivo.

SaaS multi-tenant para odontólogos independientes con un sillón. Ataca el **ausentismo y los turnos perdidos** con reserva online sin cuenta, gestión del turno por email (cancelación y reprogramación hasta 24 h antes) y una **lista de espera** que ofrece automáticamente cada horario liberado.

## Stack

| Capa | Tecnología |
|------|------------|
| Frontend | TypeScript 5.x sin framework + Vite |
| Backend | Spring Boot 4.2.0 (Web MVC, Security, Data JPA, Validation, Mail), Java 17 |
| Build | Gradle (wrapper) |
| ORM y migraciones | Hibernate (Spring Data JPA) + Flyway |
| Base de datos | PostgreSQL 15+ con la extensión `btree_gist` |
| Tests | JUnit 5 + Testcontainers (PostgreSQL real) |
| Email | Outbox con SMTP; en local, Mailpit |
| Hosting | Solo local; sin despliegue en la nube (DD-17) |

Detalle: [knowledge-base/02_descripcion_general.md](knowledge-base/02_descripcion_general.md).

## Antes de escribir código

1. Leé [CHANGES.md](CHANGES.md): identificá tu ficha y verificá que sus dependencias estén `[x]`.
2. Leé la knowledge-base indicada en "Leer antes" de la ficha. La fuente de verdad del dominio es `knowledge-base/` (índice en [knowledge-base/README.md](knowledge-base/README.md)):
   - `03` roles y rutas públicas · `04` modelo de datos · `05` reglas de negocio (RN-XX-NN) · `06` historias (US-NNN) · `07` flujos · `08` arquitectura · `09` decisiones (DD-NN) y supuestos (SU-NN) · `10` preguntas abiertas · `11` emails · `12` entornos.
3. Si la ficha toca pantallas, necesita un mockup aprobado antes de implementar. Los estilos salen de [design-system/README.md](design-system/README.md).
4. Si trabajás con OpenSpec, usá las skills de `.claude/skills/` o `.agents/skills/` (`openspec-*`). Los changes activos están en `openspec/changes/` y los terminados en `openspec/changes/archive/`.

## Reglas duras

Son contrato: romperlas es un defecto.

**Dominio y privacidad**
- NUNCA pongas datos reales de pacientes en el repo, en tests, en ejemplos ni en capturas. Todo dato de ejemplo es ficticio (nombres, DNI, emails, teléfonos inventados).

**Backend**
- NUNCA consultar ni insertar datos de negocio sin el filtro de consultorio, ni aceptar un `consultorio_id` enviado por el cliente → usar `TenantContext` y el filtro de Hibernate (RN-MT-01, RN-MT-02).
- NUNCA cambiar el esquema con `ddl-auto` ni editar una migración de Flyway ya fusionada → crear una migración nueva con el número reservado en `CHANGES.md`.
- NUNCA probar la persistencia con H2 ni con mocks de la base → usar PostgreSQL real con Testcontainers (la restricción de exclusión solo existe ahí).
- NUNCA hacer UPDATE ni DELETE sobre `odontograma_registro`, `evolucion_clinica` o `auditoria` → append-only: una corrección es un registro nuevo (RN-CL-01).
- NUNCA guardar tokens en claro, ni poner DNI o datos clínicos en logs, emails o URLs → guardar solo el hash SHA-256 y registrar solo identificadores (RN-SG-01, RN-SG-06).
- NUNCA enviar un email directamente desde un servicio → encolarlo en `notificacion` (outbox) dentro de la misma transacción (RN-NO-01).
- NUNCA exponer entidades JPA en los controllers → usar DTOs con Bean Validation, inyección por constructor y errores como `ProblemDetail`.
- NUNCA usar la hora local del servidor → guardar en UTC (`timestamptz`) y mostrar en la zona horaria del consultorio (RN-EX-02).

**Frontend**
- NUNCA usar `any` ni `innerHTML` con datos → `tsconfig` estricto y `textContent` o los helpers de `src/shared/dom.ts`.
- NUNCA agregar frameworks de UI (React o similares), fuentes remotas ni CDN → TypeScript sin framework y recursos locales.
- NUNCA escribir colores, tamaños o fuentes a mano → usar los tokens de `design-system/tokens.css`. NUNCA implementar una pantalla sin su mockup aprobado.

**Git**
- Commits con Conventional Commits que referencian la ficha: `feat(C-05): outbox de emails`, `fix(C-12): …`.
- NUNCA agregar líneas de co-autoría de IA (`Co-Authored-By`) en commits ni en PR.

**Entorno local y tests** (máquina Windows de m1)
- NUNCA intentar levantar Docker ni pedir que se configure WSL o `sudo` → en local no se usa Docker: la app corre contra el PostgreSQL nativo de Windows.
- En local, verificar con `./gradlew test` en `backend/`: corre los tests unitarios y omite los de Testcontainers (`@Testcontainers(disabledWithoutDocker = true)`). Los tests de integración los valida solo el CI de GitHub Actions (`backend.yml`) al abrir el PR; el handoff y el PR dicen que no corrieron en local.
- Si el wrapper de Gradle falla por certificado SSL, usar `JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStoreType=WINDOWS-ROOT -Djavax.net.ssl.trustStore=NUL"`.

## Flujo de trabajo

```
1. Identificar tu ficha en CHANGES.md (Responsable)  → respetar dependencias
2. Leer la KB indicada en "Leer antes"               → entender el dominio
3. Acordar alcance y criterios (active-delivery: ODD o SDD con OpenSpec)
4. Si toca pantallas: mockup aprobado antes de implementar
5. Implementar y verificar (tests críticos de 08 §Calidad y tests)
6. PR con la plantilla; revisa el responsable de la siguiente ficha (y CODEOWNERS en zonas de riesgo)
7. Al fusionar: marcar [x] en CHANGES.md y dejar evidencia en el PR
```

Aplicá TODAS las reglas duras en cada paso. Ante un conflicto entre la KB y estas reglas, prevalecen las reglas duras.

## Reglas de equipo

La configuración del equipo vive en `.active-stack/team.json`.

- Una rama y un worktree por ficha: `<id>-slug`. Nunca dos agentes en la misma rama o carpeta. La rama sale de la principal actualizada.
- Nada directo a `main`: todo cambio entra por pull request, sin push a `main` ni force-push. PR chicos.
- Commit, push y PR solo con autorización de la persona.
- No inventes nombres ni cuentas de integrantes: lo que falte queda pendiente hasta que el equipo lo complete.
- Al terminar, dejá el handoff en `knowledge-base/entrega/<id>.md`: qué se hizo, cómo se verificó, qué sigue y qué decisiones quedan abiertas.

## Preguntas abiertas

Las de prioridad **Alta** (PA-07 revisión legal, PA-08 dominio propio, PA-01 límites del plan gratuito) no bloquean C-01 ni C-02. Revisá [knowledge-base/10_preguntas_abiertas.md](knowledge-base/10_preguntas_abiertas.md) antes de codificar.
