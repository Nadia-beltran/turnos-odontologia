# Estudio Sonrisa (turnos-odontologia)

SaaS multi-tenant para odontólogos independientes con un sillón. Ataca el ausentismo y los turnos perdidos con reserva online sin cuenta, gestión del turno por email y una lista de espera que ofrece cada horario liberado.

- **Backend**: Spring Boot 4.2, Java 17, Gradle, PostgreSQL 15 y Flyway.
- **Frontend**: TypeScript sin framework con Vite.

## Requisitos

| Herramienta | Para qué | Notas |
|---|---|---|
| Git | Clonar el repo | |
| **JDK 17** (por ejemplo, Temurin 17) | Backend | No hace falta instalar Gradle: el wrapper lo descarga. |
| **Docker** | Tests de integración del backend, y PostgreSQL y Mailpit en local | Debe estar corriendo. Sin Docker, `gradlew test` omite los tests de integración. |
| **Node.js y npm** | Frontend | Se usó Node 24. El repo no fija una versión. |

## Clonar

```sh
git clone https://github.com/Nadia-beltran/turnos-odontologia.git
cd turnos-odontologia
```

## Tests del backend

Desde `backend/`. En Windows (PowerShell o cmd) usá `.\gradlew.bat` en lugar de `./gradlew`.

```sh
cd backend
./gradlew test
```

- Con Docker corriendo, corre todos los tests, incluidos los de integración, que levantan un PostgreSQL 15 real con Testcontainers. La primera vez descarga la imagen y la corrida completa tarda unos 15 minutos (718 tests, 0 omitidos).
- Sin Docker, corre los tests unitarios y omite los de integración.
- Para el build completo, como en CI: `./gradlew build`.

## Tests del frontend

Desde `frontend/`:

```sh
cd frontend
npm ci
npm test
```

Otros comandos útiles: `npm run check:reglas` (falla si hay `innerHTML` o `any` explícito en `src/`) y `npm run build` (tipos estrictos y build de Vite).

## Correr la aplicación en local (opcional)

```sh
docker compose up -d          # desde la raíz: PostgreSQL 15 y Mailpit
cd backend && ./gradlew bootRun
cd frontend && npm run dev    # http://localhost:5173, /api se reenvía a http://localhost:8080
```

El backend arranca en unos 20 segundos en http://localhost:8080. Toda ruta requiere sesión salvo las públicas, así que un `GET /actuator/health` sin sesión responde 401. Para apagar todo: `docker compose down`.

En el perfil `dev` (el de por defecto) el backend usa valores que coinciden con `docker-compose.yml`: base `turnos` en el puerto 5432 y SMTP en `localhost:1025`. Los emails se ven en http://localhost:8025. En el perfil `prod` no hay valores por defecto y las variables se cargan en el entorno, nunca en el repo. Más detalle en [backend/README.md](backend/README.md) y [frontend/README.md](frontend/README.md).

## Estructura del repo

| Ruta | Qué contiene |
|---|---|
| `backend/` | API REST en Spring Boot. |
| `frontend/` | Cliente en TypeScript y Vite. |
| `design-system/` | Tokens, estilos y logo que usa el frontend. |
| `knowledge-base/` | Fuente de verdad del dominio: visión, roles, modelo de datos, reglas de negocio, historias, flujos, arquitectura, decisiones y preguntas abiertas. Empezá por [knowledge-base/README.md](knowledge-base/README.md). `entrega/` guarda el handoff de cada ficha. |
| [CHANGES.md](CHANGES.md) | Roadmap: 24 changes (C-01 a C-24) en 9 fases, con responsable y dependencias. |
| `openspec/` | Specs y changes de OpenSpec. `specs/` son los specs vigentes, `changes/` los changes en curso y `changes/archive/` los terminados. |
| `discovery/` | Investigación previa: [discovery/discovery.md](discovery/discovery.md) y `research/` (análisis competitivo). |
| `.github/` | Workflows de CI, plantilla de PR y CODEOWNERS. |
| [CLAUDE.md](CLAUDE.md) y [AGENTS.md](AGENTS.md) | Reglas para agentes de IA. |

### Ver los changes archivados

Cada change terminado vive en una carpeta con fecha en `openspec/changes/archive/`, por ejemplo `openspec/changes/archive/2026-11-28-c-01-backend-scaffolding/`. Dentro están sus artefactos (proposal, design, specs y tasks).

```sh
ls openspec/changes/archive
```

Los que siguen en curso están en `openspec/changes/`. Los specs vigentes, ya sincronizados, están en `openspec/specs/`.

## Contribuir

Una rama por ficha (`<id>-slug`), todo cambio entra por pull request y los commits siguen Conventional Commits (`feat(C-05): outbox de emails`). Nunca pongas datos reales de pacientes ni secretos en el repo. Las reglas completas están en [AGENTS.md](AGENTS.md).


## Integrantes y autoría de commits

Nadia Beltran, Noelia López, Juan Ignacio Canales, Guadalupe Santibáñez y Melanie Ochoa.

Los commits de Guadalupe Santibáñez (C-13, C-18 y C-20) fueron subidos desde la cuenta de GitHub "Octa-Skumanic".