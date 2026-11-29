# Design

## Context

C-10 dejó en `ar.turnos.turnos` el dominio completo: `Turno` con sus transiciones (RN-TU-01), `TurnoService` como único punto de escritura (audita y publica `TurnoLiberado`), `TokenService`, la exclusión `turno_sin_solapamiento` traducida a `HorarioOcupadoException` y `TurnoRepository` con `activosEntre` y `afectadosEntre`. En `ar.turnos.pacientes` están `PacienteService` (alta, `actualizarContacto`, `obtener`, `buscarPorDni`) y sus excepciones. Todo filtra por consultorio con `TenantContext` y el filtro de Hibernate (C-04).

Falta la capa HTTP, la agenda, la búsqueda de pacientes, el token del alta y los emails. `TurnoService.crear` hoy no emite token, y no existen las plantillas `reserva_confirmada`, `turno_cancelado` ni `turno_reprogramado` (los tipos sí están en el enum y en `notificacion_tipo_check`, así que no hace falta migración).

Patrones a reutilizar: controllers con `@PreAuthorize("hasAnyRole('ODONTOLOGO','RECEPCION')")` y DTOs `record` con Bean Validation (`BloqueoController`); entrada en hora local del consultorio y salida ISO-8601 con desplazamiento (`schedule-blocks`); handlers `@RestControllerAdvice @Order(HIGHEST_PRECEDENCE)` por módulo (`ConfiguracionExceptionHandler`); emails con `NotificacionService.encolar` y link `baseUrl + ruta + token` (`RegistroService`).

## Goals / Non-Goals

**Goals:**
- Endpoints del consultorio para agenda, turnos y pacientes según las specs.
- Emails del turno encolados desde `TurnoService`, así C-14, C-15 y C-17 los heredan.
- Tests de integración con PostgreSQL real: reprogramación atómica, asistencia, aislamiento, emails y 409 de sobreturno.

**Non-Goals:**
- Reglas del paciente online (24 h, límite por DNI, coincidencia de apellido): C-14 y C-15.
- Reacción a `TurnoLiberado` (lista de espera): C-17.
- Pantallas: C-13 (con su mockup).
- Búsqueda sin tildes y control de versión del cliente en `PUT /api/pacientes/{id}`.

## Decisions

### D1. `AgendaService` orquesta el caso de uso del consultorio; `TurnoService` sigue siendo el dominio
Un servicio nuevo en `ar.turnos.turnos` convierte la hora local del consultorio a `Instant`, valida "inicio futuro" (alta y reprogramación) y "antes del inicio" (cancelar y reprogramar, RN-TU-04), decide si el `PATCH` es registro o corrección, y arma los DTOs. Llama a `TurnoService` para escribir.
- **Por qué**: RN-TU-04 es una regla del consultorio; el paciente tiene otra (24 h, C-15) y el sistema puede cancelar sin límite. Ponerla en `Turno` o `TurnoService` obligaría a parametrizar por actor.
- **Alternativa**: lógica en los controllers. Descartada: los controllers quedan finos y la regla se testea sin HTTP.

### D2. Token y emails dentro de `TurnoService`
`crear` emite el token (`TokenService.emitir`) y encola `RESERVA_CONFIRMADA`; `cancelar` encola `TURNO_CANCELADO` sea cual sea el actor; `reprogramar` encola `TURNO_REPROGRAMADO` con el token nuevo que ya emite. Un método privado arma el payload: nombre del paciente, prestación, fecha y hora formateadas en `es-AR` con la zona del consultorio, dirección y `link` (`baseUrl + "/t/" + token` o `baseUrl + "/c/" + slug`). Sin DNI ni datos clínicos.
- **Por qué**: KB 11 dice que `RESERVA_CONFIRMADA` sale en reserva online, carga manual y oferta aceptada, y `TURNO_CANCELADO` en toda cancelación. Un solo punto evita que una ficha posterior se olvide. `encolar` exige transacción (`MANDATORY`) y `TurnoService` ya la tiene, así que un rollback descarta el email.
- **Fecha formateada al encolar**: la plantilla no conoce la zona del consultorio; formatear al encolar fija lo que el paciente ve. Se usa `Consultorio.getZonaHoraria()` leído por el id de `TenantContext`.
- **Token en el payload**: igual que la verificación de email de C-06, el link con el token vive en `notificacion.payload` hasta enviarse. En `token_gestion` solo queda el hash (RN-SG-01). Se acepta: el outbox es interno y es la única forma de enviar el link después del commit.
- **Riesgo**: tests de C-10 que cuentan filas o crean turnos con datos mínimos pueden romperse; se ajustan en la tarea correspondiente.

### D3. Hora local de entrada, desplazamiento de salida
`inicio` de `POST /api/turnos` y `/reprogramar` es `LocalDateTime` en la zona del consultorio (como `bloqueos`). Las respuestas usan `OffsetDateTime` con esa zona. La agenda recibe `LocalDate desde/hasta` y consulta `[desde 00:00, hasta+1 00:00)` convertido a UTC.

### D4. Agenda con proyección JPQL
Una consulta en `TurnoRepository`, como `afectadosEntre`, une turno, paciente y prestación y devuelve solo lo que la agenda muestra (sin DNI ni contacto). Filtra por estado activo y `inicio` en el rango. `pendienteRegistrar` se calcula en `AgendaService` con el `Clock` inyectado. Máximo 31 días para acotar la respuesta.

### D5. `409` de horario ocupado con `sobreturnoPosible`
Un `TurnosExceptionHandler` (`@Order(HIGHEST_PRECEDENCE)`) traduce: `TurnoNoEncontrado`, `PacienteNoEncontrado`, `PrestacionNoEncontrada` → 404; `HorarioOcupado`, `TransicionInvalida`, `DniDuplicado` y `ObjectOptimisticLockingFailureException` → 409; `DniInvalido` → 400. Para `HorarioOcupado` el Problem Details lleva `type` `/problems/horario-ocupado` y `sobreturnoPosible`, que es verdadero solo en un alta sin sobreturno. `AgendaService` lo sabe y lanza una variante con ese dato (o el handler lo lee de un campo de la excepción).
- El reintento como sobreturno es otra request y otra transacción, como pide el Javadoc de `TurnoService`.
- `ObjectOptimisticLockingFailureException` se atrapa solo con `basePackages` de turnos y pacientes para no cambiar otros módulos.

### D6. Pacientes: búsqueda y ficha
- `PacienteRepository` suma una búsqueda por prefijo de apellido con `lower(...) like lower(:q) || '%'`, ordenada por apellido y nombre, limitada a 20. Si `q` normalizado son solo dígitos, se usa `buscarPorDni`. `shortcut: sin unaccent (tildes distinguen), sumar la extensión si la recepción lo pide`.
- `PacienteController` (en `pacientes`) atiende búsqueda, alta y `PUT`.
- `GET /api/pacientes/{id}` necesita los turnos y las ausencias, que viven en `turnos`. `turnos` ya depende de `pacientes`; para no crear el ciclo inverso, ese endpoint vive en un controller de `ar.turnos.turnos` que usa `PacienteService.obtener` y dos consultas nuevas de `TurnoRepository` (turnos del paciente por inicio descendente y conteo de `AUSENTE`).
- `PUT` sin versión del cliente: la protección de concurrencia es la `@Version` de la entidad dentro de la transacción. Suficiente para un consultorio de un sillón.

### D7. Plantillas de email
Tres pares `html`/`txt` en `templates/email/` siguiendo `_layout.html` y el estilo de `verificacion_email`. Las variables son las del payload de D2 más `consultorio`, `marca` y `baseUrl`.

## Risks / Trade-offs

- **Turnos de C-10 creados en tests sin email válido** → `encolar` falla con `IllegalArgumentException`. Mitigación: los pacientes ya exigen email; revisar fixtures en la tarea de ajuste.
- **Doble emisión de token si una ficha posterior también emite** → C-14 y C-17 deben usar `TurnoService.crear` y no emitir otro. Queda en el handoff.
- **Sin control de versión en `PUT` de pacientes** → dos ediciones separadas en el tiempo se pisan (gana la última). Aceptado; la concurrencia simultánea sí da 409.
- **Formato de fecha en el payload** → si el consultorio cambia de zona después de encolar, el email muestra la zona vieja. Aceptado.

## UI Mockups

- Design system revision: 1
- Decision: no (no UI) (2026-11-29). C-12 es solo API; las plantillas de email siguen el layout existente de C-05. Las pantallas son de C-13, que tiene su propio gate de mockup.
