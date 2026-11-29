# Design

## Context

La motivación está en `proposal.md` y el comportamiento exigible en las tres specs (`clinical-record-access`, `dental-chart`, `clinical-notes`). Lo que condiciona el enfoque:

- **Governance CRITICO**: datos de salud. Este change es solo planificación: el apply necesita aprobación humana explícita y revisión de CODEOWNERS.
- **Tenancy (C-04)**: `BaseTenantEntity` (`@MappedSuperclass`) aporta `consultorio_id`, el filtro `tenant` (`autoEnabled`, `applyToLoadByKey`) y las guardas `@PrePersist`/`@PreUpdate`/`@PreRemove`. Cada entidad declara su `@Id` con `@UuidGenerator`. El filtro **no** se aplica a SQL nativo: toda consulta nativa debe incluir `consultorio_id = :consultorioId`. `comoSistema(` se revisa en cada PR; C-19 **no** lo necesita en ningún punto.
- **Auditoría (C-04 y C-06)**: `AuditService.registrar(accion, entidad, entidadId, datos)` se une a la transacción de quien llama, serializa `datos` como JSON y loguea solo la acción y el id. El actor sale de `ActorAuditoriaProvider` (`USUARIO` con sesión). `auditoria` ya es *append-only* por el *trigger* `auditoria_append_only` de `V3`, que es el patrón a copiar.
- **Seguridad (C-01 y C-06)**: `SecurityConfig` cierra todo lo que no esté en `RUTAS_PUBLICAS` y exige CSRF en toda modificación; el consultorio de la request lo pone la sesión, nunca el cuerpo. La autorización por rol se declara con `@PreAuthorize("hasRole('ODONTOLOGO')")` sobre el controller, como ya hacen `PrestacionController` y `HorarioController`.
- **Errores (C-01)**: `shared/web/ApiExceptionHandler` (`@RestControllerAdvice`) resuelve los errores estándar de Spring MVC y el 500 genérico en `ProblemDetail`, y re-lanza `AccessDeniedException`/`AuthenticationException` para que Spring Security dé 401/403. Un módulo que necesita 400/404/409 propios agrega su `@RestControllerAdvice` con `@Order(HIGHEST_PRECEDENCE)`, como `ConfiguracionExceptionHandler` de C-08.
- **C-10 en `main`**: `V7__pacientes_turnos.sql` crea `paciente` y `turno`. El handoff de C-10 (`knowledge-base/entrega/C-10.md`) fija que el acceso entre módulos pasa por el servicio: `PacienteService.obtener(id)` resuelve un paciente por el filtro de tenant y lanza `PacienteNoEncontradoException` si no existe o es ajeno. `turnos` no publica todavía un servicio de lectura de un turno por id (ver D8).
- **Migraciones en `main`**: `V1` a `V7` (más `V5_1`). **`V8` es de C-17** (lista de espera) y **`V9` es de C-19**, según `CHANGES.md`. `spring.flyway.out-of-order` no está activado.
- **`ddl-auto: validate`**: las entidades tienen que coincidir exactamente con `V9`.
- **Tests**: PostgreSQL real con Testcontainers (`AbstractIntegrationTest`, `AbstractTenantIsolationTest`). Nunca H2 ni mocks de la base.
- **PA-05 abierta** (catálogo de estados del odontograma) y **PA-07 abierta** (revisión legal). La ficha de C-19 autoriza avanzar con un catálogo *provisorio*; PA-07 no se toca acá.

## Goals / Non-Goals

**Goals:**
- Que la inalterabilidad de la historia clínica (RN-CL-01, Ley 26.529) viva en la base, no en una convención del código: aunque un servicio futuro intente un `UPDATE`, la base lo aborta.
- Que el estado vigente del odontograma sea una **derivación** de los registros, para que no exista ningún dato mutable que pueda quedar fuera de sincronía con el historial.
- Que la ficha tenga un único punto de entrada que siempre audite la lectura, para que una pantalla o un reporte futuro no puedan leerla sin dejar rastro.
- Que ningún texto clínico libre salga a logs, URLs ni a `auditoria` (RN-SG-06, minimización de la Ley 25.326).

**Non-Goals:**
- Decidir el catálogo definitivo de estados y si se distinguen las tres situaciones (PA-05): se implementa la propuesta de KB 04 marcada como provisoria.
- Resolver la revisión legal: plazo de conservación, derechos de acceso y rectificación del paciente, encargado del tratamiento e inscripción ante la AAIP (PA-07).
- La pantalla y la elección de dentición (RN-CL-03): es C-20.
- La exportación de la historia clínica y la consulta de auditoría (RN-SG-04, US-071): es C-23.
- Firma digital, sellado de tiempo o cadena de *hashes* de la historia clínica: ninguna norma del marco de KB 09 lo exige hoy y PA-07 podría pedirlo (ver Open Questions).

## Decisions

### D1 — Migración `V9__clinica.sql`

Mismas convenciones que `V2` a `V7`: `varchar` + `CHECK (col IN (…))` en lugar de tipos `ENUM`, UUID generados por la aplicación y `timestamptz` siempre.

- **`odontograma_registro`**: `id`, `consultorio_id`, `paciente_id`, `pieza smallint`, `cara varchar(20)`, `estado varchar(25)`, `situacion varchar(15)`, `nota varchar(500)` NULL, `registrado_por` FK `usuario`, `registrado_at timestamptz NOT NULL DEFAULT now()`, `reemplaza_id` FK a sí misma NULL.
  - `CHECK` de `cara` con las seis caras de KB 04 (`OCLUSAL`, `MESIAL`, `DISTAL`, `VESTIBULAR`, `LINGUAL_PALATINA`, `PIEZA_COMPLETA`).
  - `CHECK` de `estado` con el catálogo provisorio de KB 04 y `CHECK` de `situacion` con las tres situaciones.
  - **`CHECK` de pieza FDI real** (ver D3), no `BETWEEN 11 AND 48`.
  - `UNIQUE (reemplaza_id)`: un registro se corrige una sola vez, así la cadena de correcciones no se bifurca (D5).
  - Índices: `(consultorio_id, paciente_id, pieza, cara, registrado_at DESC)` para el estado vigente y el historial.
- **`evolucion_clinica`**: `id`, `consultorio_id`, `paciente_id`, `turno_id` FK NULL, `texto text NOT NULL`, `autor_id` FK `usuario`, `created_at timestamptz NOT NULL DEFAULT now()`, `rectifica_id` FK a sí misma NULL.
  - `CHECK (length(btrim(texto)) BETWEEN 1 AND 5000)`: el largo también en la base, igual que el `CHECK` de DNI de `V7`.
  - `UNIQUE (rectifica_id)`: una evolución se rectifica una sola vez.
  - Índice `(consultorio_id, paciente_id, created_at DESC)`.
- **No se toca** ninguna migración anterior. `V9` es aditiva sobre `V7` (FK a `paciente`, `turno` y `usuario`).

### D2 — Inmutabilidad en la base: *trigger*, y la revocación como defensa adicional

La ficha de C-19 pide "revocación de UPDATE y DELETE a nivel de base si el hosting lo permite". La decisión es **invertir el orden**: el *trigger* es el mecanismo principal y la revocación es un extra.

- **Mecanismo principal — *trigger***: una función `clinica_inmutable()` y dos *triggers* `BEFORE UPDATE OR DELETE … FOR EACH ROW`, uno por tabla, que levantan una excepción. Es exactamente el patrón de `auditoria_append_only` en `V3`, así que no se introduce un mecanismo nuevo en el proyecto.
- **Por qué el *trigger* y no solo `REVOKE`**: la aplicación se conecta con el **dueño** de las tablas (un único usuario de base en `docker compose` y en los tests). `REVOKE UPDATE, DELETE` no afecta al dueño, así que por sí solo no garantizaría nada en el entorno real del proyecto. El *trigger* sí corre para el dueño.
- **La revocación se agrega igual**, en la misma migración y de forma condicional (sin fallar si el rol no existe): protege un escenario futuro con un rol de aplicación distinto del dueño, y deja escrita la intención. No es la garantía.
- **Alternativa descartada — regla solo en la aplicación** (`@Immutable` y ningún método mutador): depende de que nadie escriba un `UPDATE` por JPQL o SQL nativo, y la ley no admite "confiamos en la revisión de código".
- **Alternativa descartada — `REVOKE` al dueño + `SECURITY DEFINER`**: habría que crear un rol de aplicación propio y cambiar la configuración de conexión, que es de C-01 y C-03. Fuera de la zona de C-19.
- **Consecuencia para los tests**: la prueba de inmutabilidad se hace por SQL directo (JDBC) y espera que la base **aborte** la sentencia, no que el ORM no la emita.

### D3 — Validación real de los códigos FDI

KB 04 abrevia "11–48 permanentes, 51–85 temporarias", pero en ese rango hay códigos que no existen (`19`, `20`, `29`, `30`, `39`, `40`, `49`, `50`, `56`–`60`, …). La notación FDI es un estándar, no una decisión de producto, así que se valida de verdad en los dos lados:

- **En la base**: `CHECK` sobre el cuadrante y la pieza derivados del número — cuadrantes 1 a 4 con piezas 1 a 8 (permanentes) y cuadrantes 5 a 8 con piezas 1 a 5 (temporarias).
- **En el dominio**: un *value object* `PiezaFdi` en `clinica/` con la validación y la clasificación en permanente o temporaria, y una excepción propia para el código inválido. Lo usan el alta y, más adelante, C-20.
- **Por qué no `BETWEEN 11 AND 48`**: aceptaría piezas inexistentes, que después contaminarían el estado vigente y el historial sin forma de corregirlos (la tabla es *append-only*: un registro con una pieza inválida ya no se puede borrar). La validación estricta es la única barrera real.
- **La elección de dentición no es del backend** (RN-CL-03): el backend acepta códigos de las dos y C-20 decide qué muestra.

### D4 — Estado vigente calculado, nunca guardado

- El estado vigente se resuelve con **una consulta** que toma, por cada (`paciente_id`, `pieza`, `cara`), el registro más reciente por `registrado_at` (desempatando por `id` para que el resultado sea determinista si dos registros comparten el instante). Se implementa con `DISTINCT ON` o con una función de ventana en JPQL/SQL filtrado por tenant; el índice de D1 la sostiene.
- **Por qué no una columna o una tabla de estado vigente**: sería un dato mutable al lado de una tabla *append-only*. Cualquier fallo lo dejaría fuera de sincronía con el historial y habría que actualizarlo con un `UPDATE`, que es justo lo que D2 prohíbe. Con un sillón y un paciente por consulta, el costo de calcularlo es irrelevante.
- **No hay estado por defecto**: una pieza o cara sin registros no aparece. Si el estado vigente devolviera `SANO` para todo lo no registrado, el sistema afirmaría un diagnóstico que nadie hizo. C-20 decide cómo dibuja una pieza sin datos.
- **Situación y vigencia (abierta, ver Open Questions 1)**: se sigue KB 04 **al pie de la letra** — el vigente es el último registro de la combinación, cualquiera sea su `situacion`. Es decir, cargar un `A_REALIZAR` tapa el `EXISTENTE` anterior en la vista de vigentes. El historial por pieza sigue mostrando todo, así que no se pierde información. Si PA-05 decide separar el plan de tratamiento del estado existente, cambia esta consulta y el escenario "Último registro de la misma cara" de la spec, no el modelo de datos.

### D5 — Corrección por referencia, en cadena y sin bifurcaciones

- `odontograma_registro.reemplaza_id` y `evolucion_clinica.rectifica_id` apuntan al registro corregido. El corregido no se modifica: **no** se le pone una marca. "Está corregido" se deriva de que exista otra fila que lo referencia.
- **Por qué derivarlo y no marcarlo**: marcar el registro anterior exigiría un `UPDATE` sobre una tabla *append-only*. La derivación es gratis (la FK ya está) y no rompe la inmutabilidad.
- `UNIQUE` sobre la columna de referencia (D1) evita dos correcciones del mismo registro, que dejarían la cadena ambigua y el "vigente" indefinido.
- **Validación en el servicio**: el registro referenciado se carga por el filtro de tenant (ajeno o inexistente → error de referencia inexistente) y se comprueba que sea del mismo paciente y, en el odontograma, de la misma pieza y cara. La `UNIQUE` cubre la carrera de dos correcciones simultáneas, traducida con `shared.persistence.Restricciones` como hizo C-10.
- `reemplazaId`/`rectificaId` son **opcionales** en el request: un registro nuevo sin corrección previa no los lleva.

### D6 — Entidades inmutables

- `OdontogramaRegistro` y `EvolucionClinica` en `ar.turnos.clinica`, sobre `BaseTenantEntity`, con todos los campos asignados en el constructor, sin *setters*, y anotadas como inmutables para Hibernate (`@Immutable`) para que el *dirty checking* no pueda emitir un `UPDATE`.
- **Sin `@Version`**: no hay actualizaciones concurrentes posibles sobre una fila que nunca cambia.
- **Relaciones como ids, no `@ManyToOne`** (misma decisión que C-10 D2): `pacienteId`, `turnoId`, `autorId`/`registradoPor` y la autorreferencia como `UUID`. KB 08 prohíbe que un módulo use el mapeo de otro; `clinica` no debe acoplarse a `Paciente`, `Turno` ni `Usuario`.
- `registrado_at`/`created_at` los pone el servidor desde el `Clock` inyectado (bean ya existente), nunca el cliente ni la hora local sin zona (RN-EX-02: todo en UTC).

### D7 — API y autorización

- **Rutas** (sub-recursos de un paciente, como pide la ficha):
  | Método | Ruta | Resultado |
  |---|---|---|
  | GET | `/api/pacientes/{pacienteId}/odontograma` | estado vigente + historial por pieza |
  | POST | `/api/pacientes/{pacienteId}/odontograma/registros` | 201 con el registro creado |
  | GET | `/api/pacientes/{pacienteId}/evoluciones` | listado cronológico |
  | POST | `/api/pacientes/{pacienteId}/evoluciones` | 201 con la evolución creada |
- **No hay PUT, PATCH ni DELETE en toda la ficha**: la ausencia de esos verbos es parte del contrato (RN-CL-01). Spring responde 405 por sí solo.
- **Autorización**: `@PreAuthorize("hasRole('ODONTOLOGO')")` a nivel de clase del controller. `RECEPCION` recibe 403 y una request sin sesión 401, resueltos por Spring Security y el re-lanzado de `ApiExceptionHandler`. `ADMIN_SAAS` queda afuera por el mismo `hasRole` y, además, no tiene consultorio en el contexto (RN-SG-03).
- **DTO, nunca entidades** (regla dura del proyecto): *records* de request con Bean Validation (`@NotNull`, `@Size`) y *records* de response. El `consultorio_id` **no** figura en ningún request (RN-MT-02).
- **Errores**: `ClinicaExceptionHandler` (`@RestControllerAdvice`, `@Order(HIGHEST_PRECEDENCE)`) traduce paciente inexistente o ajeno → 404, referencia inválida o datos incoherentes → 400, registro ya corregido → 409, todo como `ProblemDetail`. Los mensajes **no** incluyen texto clínico.
- **Un solo controller** (`FichaClinicaController`) con las cuatro operaciones, o dos (`OdontogramaController` y `EvolucionController`) si queda más claro; es indistinto para el contrato. Ninguno declara `/api/pacientes` ni `/api/pacientes/{id}` a secas, que son de C-12.

### D8 — Lectura de paciente y de turno desde `clinica`

- **Paciente**: `PacienteService.obtener(pacienteId)` (C-10). Un id ajeno o inexistente lanza `PacienteNoEncontradoException`, que se traduce a 404. Así el aislamiento no se reimplementa y el 404 es indistinguible entre "no existe" y "es de otro consultorio".
- **Turno**: `turnos` no publica hoy una lectura de un turno por id. Para no abrir una dependencia nueva ni tocar `turnos/` (fuera de la zona de C-19), la validación de `turno_id` se hace con una consulta **de solo lectura** sobre `turno` desde `clinica`, filtrada por tenant, que comprueba que el turno exista y sea de ese paciente. Queda como Open Question 4, con el mismo criterio que la pregunta 5 de C-10 (repositorios de solo lectura hasta que el módulo dueño exponga un servicio).
- La FK de la base garantiza que el turno exista; la consulta agrega "y es de este paciente", que la FK no puede expresar.

### D9 — Auditoría: qué se guarda y qué no

| Operación | Acción | `entidad` / `entidad_id` | `datos` |
|---|---|---|---|
| Leer el odontograma | `FICHA_LEIDA` | `paciente` / `pacienteId` | `{"seccion":"ODONTOGRAMA"}` |
| Leer las evoluciones | `FICHA_LEIDA` | `paciente` / `pacienteId` | `{"seccion":"EVOLUCIONES"}` |
| Registrar en el odontograma | `ODONTOGRAMA_REGISTRO` | `odontograma_registro` / id del registro | `{"pieza":NN,"cara":"…"}` |
| Registrar una evolución | `EVOLUCION_REGISTRO` | `evolucion_clinica` / id de la evolución | ninguno |

- **`datos` mínimo, por diseño**: la fila de la ficha es inmutable y ya contiene todo, así que duplicar el estado, la nota o el texto en `auditoria` no agrega trazabilidad y sí multiplica la exposición de datos de salud (minimización, Ley 25.326; RN-SG-06). `auditoria.datos` del odontograma lleva pieza y cara solo para que una consulta de auditoría (C-23) sea legible sin abrir la ficha. **Ni `estado`, ni `nota`, ni `texto` van a `auditoria`.** Esto también evita agravar la pregunta 1 del handoff de C-04 (datos personales en `auditoria.datos`).
- **`ODONTOGRAMA_REGISTRO`** es el nombre que KB 04 ya usa como ejemplo; `EVOLUCION_REGISTRO` se nombra por simetría (las acciones existentes del proyecto son `PACIENTE_CREADO`, `TURNO_CREADO`, …; acá se prefiere la coherencia con el nombre que la KB fijó para la ficha).
- **`FICHA_LEIDA` por sección y por lectura**: una fila por request exitosa. No se agrupa ni se deduplica: RN-CL-02 dice "cada lectura".
- **Las lecturas no pueden ser `@Transactional(readOnly = true)`**: la auditoría inserta una fila. Los métodos de lectura del servicio son `@Transactional` normales, y la fila de auditoría se confirma con la lectura (requisito "Cada lectura de la ficha auditada"). Es el detalle más fácil de romper de todo el change: una optimización futura a `readOnly` haría fallar la auditoría.
- **El rechazo no audita**: la auditoría se registra en el servicio, después de resolver el paciente y pasar la autorización, así un 401, un 403 o un 404 nunca dejan `FICHA_LEIDA`.

### D10 — Sin datos clínicos en logs ni en mensajes de error

- Los servicios loguean solo `pacienteId`, el id del registro y la acción. Ninguna firma de log recibe `texto` ni `nota`.
- Los mensajes de las excepciones de `clinica` no interpolan texto clínico, porque van al `detail` del `ProblemDetail` y al log.
- Los ids van en la ruta; nada clínico viaja en *query params* (RN-SG-06).
- Se verifica con un test de `OutputCaptureExtension`, como `SinDatosSensiblesEnLogsIntegrationTest` de C-10.

### D11 — Tests

Todos sobre PostgreSQL real (`AbstractIntegrationTest`, `AbstractTenantIsolationTest`), con datos evidentemente ficticios: pacientes `Paciente Ficticio`, DNI `11111111`–`99999999`, emails `@example.com`, textos `TEXTO-CLINICO-FICTICIO` y notas `NOTA-FICTICIA`.

- **Esquema (JDBC)**: `V9` aplicada; `CHECK` de pieza (`19`, `20`, `56`, `99` rechazados; `11`, `48`, `51`, `85` aceptados); `CHECK` de cara, estado y situación; `CHECK` de largo de `texto`; `UNIQUE` de `reemplaza_id` y de `rectifica_id`.
- **Inmutabilidad (JDBC, el test más importante del change)**: `UPDATE` y `DELETE` sobre cada una de las dos tablas abortados por la base, con la fila intacta después. Se verifica por SQL directo, no por el ORM.
- **Estado vigente e historial**: los escenarios de `dental-chart`, incluidos caras independientes, paciente sin odontograma y pieza sin registros.
- **Correcciones**: cadena válida, referencia a otra pieza, registro ya corregido, referencia inexistente, referencia a un registro de otro consultorio.
- **Permisos por rol (por la API real, con `MockMvc` y sesión)**: `ODONTOLOGO` 200/201; `RECEPCION` 403 en las cuatro operaciones; sin sesión 401; `ADMIN_SAAS` rechazado; `PUT`/`PATCH`/`DELETE` 405.
- **Auditoría**: `FICHA_LEIDA` por lectura y por sección, dos lecturas → dos filas, rechazo sin fila, y `datos` sin texto clínico.
- **Aislamiento**: `OdontogramaAislamientoIntegrationTest` y `EvolucionAislamientoIntegrationTest` sobre `AbstractTenantIsolationTest`, con los casos del handoff de C-04 (listado propio, id ajeno, alta en A, alta con consultorio ajeno, consulta sin contexto).
- **Logs**: un test con `OutputCaptureExtension` que cubre las cuatro operaciones y verifica que ni el log ni `auditoria` contienen `TEXTO-CLINICO-FICTICIO`, `NOTA-FICTICIA` ni el DNI.

## Risks / Trade-offs

- [**Orden de migraciones `V8`/`V9`**: `V8` está reservada para C-17, que C-19 no necesita. Si C-19 se fusiona primero, una base de desarrollo con volumen persistente que ya aplicó `V9` rechazará `V8` más adelante, porque Flyway no acepta migraciones fuera de orden por defecto] → en los tests y en una base nueva no pasa (se aplican en orden de versión). Para el desarrollo local se documenta en el handoff: recrear la base (`docker compose down -v`) o activar `spring.flyway.out-of-order` solo en el perfil local. **No se renumera**: `CHANGES.md` reserva `V9` para C-19 y la regla dura del proyecto es usar el número reservado. Decisión del equipo si prefieren otra salida (Open Question 5).
- [**`readOnly = true` en una lectura futura rompería la auditoría `FICHA_LEIDA`**] → se documenta en el Javadoc del servicio y lo cubre el test de auditoría por lectura; además, cualquier `readOnly` haría fallar el insert de forma visible, no silenciosa.
- [**El catálogo de estados es provisorio (PA-05)**: cambiarlo después implica una migración nueva que ajuste el `CHECK`, y los registros ya cargados con un estado que se quite quedan ahí para siempre, porque la tabla es *append-only*] → en v1 solo hay datos de desarrollo; se recomienda cerrar PA-05 con el odontólogo de referencia **antes** de cargar datos reales. El `CHECK` se amplía con una migración aditiva sin tocar `V9`.
- [**PA-07 sin resolver**: plazo de conservación, derechos de acceso y rectificación del paciente, encargado del tratamiento, inscripción ante la AAIP e impacto de la Ley 27.706] → el *append-only* cubre la inalterabilidad, que es la exigencia que sí está clara (DD-10). Lo demás queda abierto y **no se decide en este change**: no se implementa borrado, anonimización ni exportación, así que nada de lo que se construye acá contradice una decisión legal futura. Es la mitigación posible, no un cierre de PA-07.
- [**El vigente tapa el `EXISTENTE` con un `A_REALIZAR`** (D4), que puede no ser lo que espera el odontólogo] → el historial conserva todo y la consulta de vigentes es el único punto a cambiar si PA-05 decide separarlos. Está marcado en Open Question 1 y en la spec como escenario explícito.
- [**`UNIQUE` sobre `reemplaza_id` impide una segunda corrección del mismo registro**: si el odontólogo quiere corregir dos veces, debe corregir el último de la cadena] → es el comportamiento buscado (cadena lineal, vigente definido). La API devuelve 409 con un mensaje que indica corregir el registro vigente.
- [**Un registro con una pieza equivocada no se puede borrar**: *append-only*] → se corrige con un registro nuevo por referencia; las piezas inexistentes las bloquea el `CHECK` de D3 y la validación del dominio.
- [**Sin firma digital ni cadena de *hashes***: un `DROP TRIGGER` por un superusuario de la base podría abrir la puerta a un `UPDATE`] → fuera del alcance de v1 y de lo que exige el marco de KB 09; queda anotado para PA-07 (Open Question 3).
- [**Conflicto de mapeo con C-12**, que define `/api/pacientes`] → C-19 solo declara sub-rutas; ningún mapeo coincide. Se verifica en el apply de C-12 cuando las dos ramas converjan.

## Migration Plan

- `V9` es aditiva sobre `V7`: no hay filas previas de `odontograma_registro` ni de `evolucion_clinica`, así que no hay *backfill*.
- Sin variables de entorno nuevas, sin dependencias nuevas y sin cambios en `SecurityConfig` (las rutas ya están cerradas por defecto; la autorización se declara con `@PreAuthorize`).
- Rollback antes del merge: descartar la rama. Después del merge, `V9` no se edita: se corrige con una migración nueva.
- **Al aplicar en una base de desarrollo que ya tenga datos**: ver el riesgo de orden `V8`/`V9`.

## Open Questions

Ninguna bloquea la especificación. Cada una tiene un valor por defecto aplicado y marcado para revisión **antes** del apply. Las que no están en la KB **no** se tratan como reglas aprobadas.

1. **Catálogo de estados y situaciones del odontograma (PA-05, abierta en la KB)**: *por defecto* se implementa la propuesta de KB 04 (`SANO`, `CARIES`, `OBTURADO`, `AUSENTE`, `EXTRACCION_INDICADA`, `CORONA`, `ENDODONCIA`, `IMPLANTE`, `SELLADOR`) con las tres situaciones, y el vigente es el último registro de la combinación cualquiera sea su `situacion` (D4). **Queda explícitamente provisorio.** Decide: odontólogo de referencia, con el product owner. Si cambia, se ajustan el `CHECK` de `V9` con una migración nueva, la consulta de vigentes y el escenario "Último registro de la misma cara".
2. **Coherencia entre estado y cara**: KB 04 incluye `PIEZA_COMPLETA` entre las caras, pero no dice qué estados corresponden a la pieza entera (`AUSENTE`, `IMPLANTE`, `ENDODONCIA`, `CORONA`) y cuáles a una cara (`CARIES`, `OBTURADO`, `SELLADOR`). *Por defecto*: **no se valida** esa coherencia en v1; cualquier estado del catálogo se acepta en cualquier cara. Decide: odontólogo de referencia, junto con PA-05.
3. **Revisión legal (PA-07, abierta en la KB y de prioridad Alta)**: plazo de conservación de la historia clínica (Ley 26.529), derechos de acceso y rectificación del paciente, rol de encargado del tratamiento e inscripción ante la AAIP (Ley 25.326), e impacto de la Ley 27.706 (interoperabilidad y formato de la historia clínica electrónica, que podría pedir firma o sellado). **No se resuelve en C-19 y no se asume ninguna respuesta**: el change no implementa borrado, anonimización, exportación ni firma. Decide: product owner con asesoría legal, antes del lanzamiento con datos reales.
4. **Lectura de `turno` desde `clinica`** (D8): KB 08 pide pasar por el servicio del módulo dueño. *Por defecto*: consulta de solo lectura sobre `turno` desde `clinica`, filtrada por tenant, hasta que `turnos` exponga una lectura por id. Mismo criterio que la pregunta 5 de C-10. Decide: responsable de C-12, que es quien va a tocar `turnos/` después.
5. **Número de migración y orden** (Risks): *por defecto* se usa `V9`, el número reservado en `CHANGES.md`, y se acepta el riesgo de orden fuera de secuencia en bases de desarrollo persistentes si C-19 se fusiona antes de C-17. Decide: equipo (alternativas: activar `out-of-order` en el perfil local, o reasignar los números reservados en `CHANGES.md`).
6. **Largo máximo del texto de una evolución**: KB 04 lo modela como `text` sin límite. *Por defecto*: 5000 caracteres, en la base y en el DTO, para que un cuerpo desmedido no sea un vector de abuso. Decide: product owner.
7. **Nombre de la acción de auditoría de las evoluciones**: KB 04 solo nombra `ODONTOGRAMA_REGISTRO` como ejemplo. *Por defecto*: `EVOLUCION_REGISTRO`, por simetría (D9). Decide: responsable de C-23, que va a mostrar la auditoría.
8. **Qué entra en `auditoria.datos` de la ficha** (D9): *por defecto* el mínimo (sección en la lectura; pieza y cara en el odontograma; nada en la evolución), nunca estado, nota ni texto. Es una interpretación restrictiva de RN-SG-02 a favor de RN-SG-06 y de la minimización. Decide: product owner, junto con la pregunta 1 abierta del handoff de C-04.
9. **Paginación del historial y de las evoluciones**: *por defecto* se devuelve todo, porque en v1 el volumen por paciente es chico. Decide: responsable de C-20, cuando se vea la pantalla.

## Decisiones registradas (aprobación humana, 2026-11-29)

La responsable de C-19 (m4) autorizó explícitamente el Apply bajo governance CRITICO y confirmó los valores por defecto:

1. **Catálogo de estados (PA-05)**: se confirma el catálogo provisorio de KB 04 y el estado vigente como último registro de la combinación. PA-05 **sigue abierta**.
2. **Coherencia estado/cara**: sin validación adicional en v1.
3. **PA-07**: permanece abierta. Solo datos ficticios.
4. **Turno**: consulta de solo lectura desde `clinica`, filtrada por tenant.
5. **Migración**: se mantiene `V9__clinica.sql`. C-17 (`V8`) aún no está implementado; el riesgo de orden `V8`/`V9` se documenta en el handoff para coordinar su integración.
6. **Texto de evolución**: máximo 5000 caracteres.
7. **Acción de auditoría**: `EVOLUCION_REGISTRO`.
8. **`auditoria.datos`**: mínimo, según D9.
9. **Paginación**: sin paginación en v1.

Se aprueba el *trigger* de PostgreSQL como mecanismo principal de inmutabilidad y la revocación condicional (D2).
