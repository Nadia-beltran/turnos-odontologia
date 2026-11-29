# Proposal

## Why

C-19 es la ficha clínica del paciente (`CHANGES.md`, fase 7): la parte del producto donde se guardan **datos de salud**, que la Ley 25.326 trata como datos sensibles y que la Ley 26.529 exige conservar **inalterables** (DD-10). Hoy no existe ninguna de las dos tablas: `paciente` y `turno` ya están desde C-10, pero el odontograma y las evoluciones no tienen dónde guardarse. C-20 (la pantalla de la ficha) depende de esta API.

La inalterabilidad no puede quedar en una convención del código: si un `UPDATE` o un `DELETE` son técnicamente posibles, la historia clínica deja de cumplir la ley. Por eso el *append-only* tiene que estar en la base antes de que exista cualquier endpoint que escriba en la ficha, igual que la restricción de exclusión de C-10 vive en la base y no en el servicio.

## What Changes

- **Migración `V9__clinica.sql`** (número reservado en `CHANGES.md`):
  - `odontograma_registro`: `pieza` (FDI), `cara`, `estado`, `situacion`, `nota`, `registrado_por`, `registrado_at` y `reemplaza_id` (KB 04).
  - `evolucion_clinica`: `texto`, `autor_id`, `turno_id` opcional y `rectifica_id` (KB 04).
  - **Inmutabilidad en la base** para las dos tablas, con el mismo mecanismo que `auditoria` en `V3`: un *trigger* `BEFORE UPDATE OR DELETE` que aborta la sentencia (RN-CL-01). El *trigger* alcanza también al dueño de la base, que es con quien se conecta la aplicación; la revocación de privilegios que menciona la ficha se suma como defensa adicional para roles no dueños (design D2).
  - **Validación de los códigos FDI en la base**: solo los cuadrantes y las piezas que existen (11–18, 21–28, 31–38, 41–48 permanentes; 51–55, 61–65, 71–75, 81–85 temporarias), no el rango numérico completo que la KB 04 escribe de forma abreviada.
- **Entidades inmutables** `OdontogramaRegistro` y `EvolucionClinica` en `ar.turnos.clinica`, sobre `BaseTenantEntity`, sin *setters* y marcadas como inmutables para Hibernate, de modo que ni un descuido del código pueda emitir un `UPDATE`.
- **Estado vigente del odontograma**: se **calcula**, no se guarda. Es el último registro por (`paciente_id`, `pieza`, `cara`) según `registrado_at` (KB 04). Una corrección es un registro nuevo que referencia al anterior con `reemplaza_id`.
- **Rectificación de evoluciones por referencia**: una corrección es una evolución nueva con `rectifica_id` apuntando a la original, que sigue existiendo y sigue siendo legible.
- **API, solo para `ODONTOLOGO`** (RN-CL-02; `RECEPCION` no entra, y `ADMIN_SAAS` tampoco por RN-SG-03):
  - `GET /api/pacientes/{pacienteId}/odontograma`: estado vigente por pieza y cara, más el historial por pieza.
  - `POST /api/pacientes/{pacienteId}/odontograma/registros`: alta de un registro, con `reemplazaId` opcional.
  - `GET /api/pacientes/{pacienteId}/evoluciones` y `POST /api/pacientes/{pacienteId}/evoluciones`, con `rectificaId` opcional.
- **Auditoría de cada lectura (`FICHA_LEIDA`)**: toda lectura de la ficha deja una fila en `auditoria`, en la misma transacción que la lectura (RN-CL-02). Las escrituras auditan `ODONTOGRAMA_REGISTRO` y `EVOLUCION_REGISTRO`.
- **Catálogo de estados provisorio** (PA-05, abierta): se implementa la propuesta de KB 04 (`SANO`, `CARIES`, `OBTURADO`, `AUSENTE`, `EXTRACCION_INDICADA`, `CORONA`, `ENDODONCIA`, `IMPLANTE`, `SELLADOR`) y las tres situaciones (`EXISTENTE`, `A_REALIZAR`, `REALIZADO`), **marcadas como provisorias** hasta que el odontólogo de referencia las confirme. La ficha de C-19 autoriza expresamente avanzar con un catálogo provisorio; no se cierra PA-05 en este change.
- **Tests con Testcontainers** (PostgreSQL real, nunca H2 ni mocks): inmutabilidad por SQL directo, cálculo del estado vigente, cadenas de corrección, permisos por rol, aislamiento entre consultorios, `FICHA_LEIDA` por lectura y ausencia de datos clínicos en los logs.

### Fuera de C-19

- **Pantalla de la ficha y elección de dentición** (RN-CL-03): es C-20. El backend acepta códigos FDI de las dos denticiones y no decide cuál se muestra.
- **Exportación de la historia clínica y consulta de auditoría** (RN-SG-04, US-071): es C-23.
- **`GET /api/pacientes?q=` y `GET/PUT /api/pacientes/{id}`** (US-060): es C-12. C-19 no agrega ni modifica endpoints de pacientes; solo cuelga sub-recursos de `/api/pacientes/{pacienteId}`.
- **Plazo de conservación, baja de cuenta y derechos de acceso y rectificación del paciente**: dependen de la revisión legal PA-07, que sigue abierta y **no se resuelve acá**.

## Capabilities

### New Capabilities
- `clinical-record-access`: quién puede entrar a la ficha clínica de un paciente y cómo queda registrada cada lectura. Rol `ODONTOLOGO` únicamente, aislamiento por consultorio y auditoría `FICHA_LEIDA` atómica con la lectura.
- `dental-chart`: el odontograma del paciente como registros *append-only* por pieza y cara en notación FDI, con estado vigente calculado, historial por pieza y corrección por referencia.
- `clinical-notes`: las evoluciones clínicas como notas *append-only*, opcionalmente asociadas a un turno, con rectificación por referencia.

### Modified Capabilities
<!-- Ninguna.
     - audit-log ya especifica el registro de "cada acción auditada" sin enumerar los nombres de acción, y ya exige atomicidad con la operación que la origina, inalterabilidad y ausencia del detalle en los logs. `FICHA_LEIDA`, `ODONTOGRAMA_REGISTRO` y `EVOLUCION_REGISTRO` son usos de esos requisitos, no cambios en ellos; la obligación de auditar *cada lectura* es propia de la ficha y vive en `clinical-record-access`.
     - tenant-isolation ya exige filtro por consultorio y asignación del consultorio por el servidor para toda entidad de negocio; las dos entidades nuevas lo cumplen tal cual.
     - patient-registry no cambia: C-19 lee un paciente por su servicio y no toca su alta ni su modificación.
     - user-session ya especifica "Autorización por rol" de forma genérica; la restricción concreta a ODONTOLOGO es un requisito de la ficha.
     - schema-migrations no cambia: V9 es una migración más, aditiva. -->

## Impact

- **Código nuevo** (zona de C-19):
  - `backend/src/main/java/ar/turnos/clinica/`: `OdontogramaRegistro`, `CaraDental`, `EstadoPieza`, `SituacionPieza`, `PiezaFdi`, `OdontogramaRepository`, `OdontogramaService`, `EvolucionClinica`, `EvolucionRepository`, `EvolucionService`, los DTO de request y response, el controller (o los dos controllers) de la ficha, un `@RestControllerAdvice` propio y las excepciones de dominio.
  - `backend/src/main/resources/db/migration/V9__clinica.sql`.
  - Tests en `backend/src/test/java/ar/turnos/clinica/`.
- **Usa de C-10** (en `main`): `PacienteService.obtener(id)` para resolver el paciente por el filtro de tenant (un paciente de otro consultorio o inexistente → 404), y `turno` como FK opcional de `evolucion_clinica`. Según el handoff de C-10, el acceso entre módulos pasa por el servicio, no por `PacienteRepository`.
- **Usa de C-04 y C-06**: `BaseTenantEntity`, `TenantContext`, `AuditService.registrar(...)` y `ActorAuditoriaProvider`.
- **Usa de C-01 y C-06**: `SecurityConfig` (rutas cerradas por defecto, CSRF) y `@PreAuthorize`, y `shared/web/ApiExceptionHandler` + `ProblemResponses` para el formato `ProblemDetail`.
- **No se toca**: `V1` a `V8`, `shared/`, `auditoria/`, `pacientes/`, `turnos/`, `consultorio/` ni `notificaciones/`. Sin dependencias nuevas, sin variables de entorno nuevas y sin emails (la ficha no notifica nada).
- **Convive con C-12**: C-12 define `/api/pacientes` y `/api/pacientes/{id}`; C-19 solo agrega sub-rutas `/odontograma` y `/evoluciones`, así que no hay mapeos duplicados. C-19 no depende de C-12 y puede fusionarse antes.
- **Orden de migraciones**: `V8` está reservada para C-17 y C-19 no depende de C-17. Si C-19 se fusiona primero, una base ya migrada a `V9` rechazará `V8` más adelante (Flyway sin `out-of-order`). Afecta solo a bases de desarrollo con volumen persistente, no a los tests ni a una base nueva (design, Risks).
- **Desbloquea**: C-20 (pantalla de la ficha clínica) y aporta a C-23 (exportación de la historia clínica).
- **Governance CRITICO**: datos de salud. El apply requiere aprobación humana explícita y revisión de CODEOWNERS; PA-05 y PA-07 quedan abiertas y marcadas.
