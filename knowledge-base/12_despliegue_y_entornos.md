# Despliegue y Entornos

Restricción: **presupuesto cero**. Por **DD-17** el proyecto funciona **solo en local**: no hay entorno de producción. La fila de producción y los requisitos de abajo quedan como referencia de DD-16 (reemplazada). La guía de despliegue, el `Dockerfile`, `netlify.toml` y `_redirects` se eliminaron; si se retoma un despliegue, se recuperan del historial de Git (merge `8aec157` de C-03).

## Entornos

| Entorno | Frontend | Backend | Base de datos | Email |
|---|---|---|---|---|
| Local | `vite dev`, con proxy `/api` → `localhost:8080` (configurado en `vite.config.ts`) | `./gradlew bootRun` con perfil `dev`. Para la demo, con `APP_TICK_INTERVALO=PT15S` | PostgreSQL 15+ con `btree_gist`, de una de dos formas: en Docker (`docker compose`) o nativo, con la base `turnos` cuyo dueño es el rol `turnos` | Mailpit, de una de dos formas: en Docker o como binario nativo, en los puertos 1025 y 8025. Ningún email sale a Internet |

El arranque, los datos de la demo y el reinicio entre ensayos, en las dos variantes, están en [`docs/demo.md`](../docs/demo.md) (C-24).
| Producción (no se usa, DD-17) | Netlify (`_redirects` reenvía `/api/*` con 200) | Render Free, Docker (`backend/Dockerfile`), tick cada 10 min desde cron-job.org | Neon Free (PG 17 con `btree_gist`) | Pendiente (PA-03): proveedor con API HTTP, porque Render Free bloquea el SMTP (ver 11) |

Un entorno de *staging* no entra en v1 por costo y cuotas. Las ramas se validan en local y en CI.

## Requisitos del hosting (criterios de elección para PA-03)

| Componente | Requisito obligatorio | Por qué |
|---|---|---|
| Frontend | Reenvío (*proxy rewrite*) de `/api/*` a un dominio externo, y *fallback* de rutas a `index.html` | DD-03 y router con History API |
| Backend | Al menos 512 MB de RAM, HTTPS y variables de entorno secretas | JVM de Spring Boot |
| Backend | Que no se apague, o que se pueda mantener despierto con un *ping* externo | Recordatorios, outbox y vencimiento de ofertas dependen de la tarea programada |
| PostgreSQL | Versión 15 o superior **con la extensión `btree_gist`** | Restricción de exclusión (DD-04) |
| PostgreSQL | Plan gratuito sin vencimiento a los 30 días ni pausa prolongada por inactividad | Datos de salud persistentes |

> Las ofertas y condiciones de los planes gratuitos cambian con frecuencia. La elección final se documenta como una DD nueva, con los límites vigentes el día que se elija.

## El problema de la app que "duerme"

Muchos planes gratuitos apagan el servicio tras unos minutos sin tráfico. Consecuencias:

- **Las tareas programadas no corren**: no salen recordatorios ni ofertas, y las ofertas no vencen.
- **Arranque en frío** de la JVM (decenas de segundos): la primera reserva del paciente es lenta.

**Mitigación propuesta**:

1. Endpoint interno `POST /api/internal/tick`, protegido con el header `X-Tick-Secret` (`APP_INTERNAL_TICK_SECRET`). Procesa el outbox, los vencimientos y los recordatorios igual que la tarea programada, de forma idempotente.
2. Un *cron* externo gratuito llama a ese endpoint cada 5 a 10 minutos. Así mantiene despierto el servicio y garantiza el procesamiento aunque el `@Scheduled` interno no corra.
3. Revisar que las llamadas periódicas no agoten las horas mensuales gratuitas del hosting.
4. Ajustar la JVM para memoria baja (`-Xmx` acotado, `spring.main.lazy-initialization` evaluado, sin módulos innecesarios).

## Integración continua (CI)

- **Backend**: `./gradlew build` (compila, corre los tests unitarios y de integración con Testcontainers).
- **Frontend**: `npm ci && npm run build` (verificación de tipos con `tsc --noEmit` y compilación).
- Cada PR corre el pipeline completo. La rama `main` solo recibe merges con CI en verde (se refuerza en la fase team-mode).
- Las migraciones de Flyway se aplican al arrancar el backend en producción. Las migraciones destructivas requieren revisión explícita en el PR.

## Copias de seguridad y datos

- Primero se usan las copias del plan gratuito de la base, verificando su existencia y retención.
- Si no alcanzan: `pg_dump` periódico, **cifrado** antes de salir del entorno. Nunca se guardan dumps sin cifrar con datos de pacientes en artefactos de CI ni en el repositorio (PA-13).
- Las bases de desarrollo usan solo datos ficticios (seed de desarrollo).
