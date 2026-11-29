# admin-page Specification

## Purpose

Da al `ADMIN_SAAS` una página interna `/admin` para ver las métricas de la plataforma y administrar el plan y el estado de cada consultorio, usando solo la API de administración y sin mostrar datos de pacientes.

## Requirements

### Requirement: Guard de la página de administración
`/admin` SHALL consultar la sesión al abrirse: sin sesión MUST ir a `/login?volver=/admin`, con un rol distinto de `ADMIN_SAAS` MUST ir a `/panel`, y con `ADMIN_SAAS` muestra la página. Mientras consulta muestra un estado de carga.

#### Scenario: Administrador
- **GIVEN** (DADO) una sesión del `ADMIN_SAAS`
- **WHEN** (CUANDO) abre `/admin`
- **THEN** (ENTONCES) ve las métricas y la tabla de consultorios

#### Scenario: Odontólogo en /admin
- **GIVEN** (DADO) una sesión de un `ODONTOLOGO`
- **WHEN** (CUANDO) abre `/admin`
- **THEN** (ENTONCES) termina en `/panel` sin que se pida la API de administración

#### Scenario: Sin sesión
- **WHEN** (CUANDO) una persona sin sesión abre `/admin`
- **THEN** (ENTONCES) termina en `/login?volver=/admin`

### Requirement: Métricas en la página
La página SHALL mostrar los consultorios por estado, los turnos del mes actual, los emails enviados y fallidos del mes actual, y la cuota de hoy como "enviados de cuota" con su porcentaje, más una tabla con los 6 meses. Desde el 80 % de la cuota MUST mostrar un aviso, y desde el 100 % un aviso de cuota agotada. Los avisos indican la hora en que se reinicia la cuota (00:00 UTC) en hora de Buenos Aires, y si ocurre hoy o mañana según el calendario de Buenos Aires.

#### Scenario: Cuota por debajo del umbral
- **GIVEN** (DADO) métricas con 120 enviados hoy de una cuota de 300
- **WHEN** (CUANDO) se muestra la página
- **THEN** (ENTONCES) se lee "120 de 300 (40 %)" y no hay aviso de cuota

#### Scenario: Cuota al 80 %
- **GIVEN** (DADO) métricas con 250 enviados hoy de 300
- **WHEN** (CUANDO) se muestra la página
- **THEN** (ENTONCES) aparece un aviso de que hasta las 21:00 (hora de Buenos Aires) solo salen los emails prioritarios

#### Scenario: Cuota agotada de día
- **GIVEN** (DADO) métricas con 300 enviados hoy de 300 y 12 pendientes vencidos, y que son las 12:00 en Buenos Aires
- **WHEN** (CUANDO) se muestra la página
- **THEN** (ENTONCES) aparece un aviso de cuota agotada con los 12 pendientes que salen hoy desde las 21:00 (hora de Buenos Aires, el reinicio de la cuota a las 00:00 UTC)

#### Scenario: Cuota agotada de noche
- **GIVEN** (DADO) métricas con la cuota agotada, y que son las 22:00 en Buenos Aires
- **WHEN** (CUANDO) se muestra la página
- **THEN** (ENTONCES) el aviso dice que los pendientes salen mañana desde las 21:00

### Requirement: Tabla de consultorios
La página SHALL listar cada consultorio con nombre, slug, email de contacto, plan, estado (como etiqueta) y fecha de alta en formato local, y MUST mostrar un estado vacío si no hay consultorios.

#### Scenario: Lista con consultorios
- **GIVEN** (DADO) la API devuelve los consultorios ficticios A (`ACTIVO`) y C (`SUSPENDIDO`)
- **WHEN** (CUANDO) se muestra la página
- **THEN** (ENTONCES) se ven dos filas con su plan y la etiqueta de estado de cada uno

#### Scenario: Sin consultorios
- **GIVEN** (DADO) la API devuelve una lista vacía
- **WHEN** (CUANDO) se muestra la página
- **THEN** (ENTONCES) se ve el estado vacío "Todavía no hay consultorios registrados"

### Requirement: Cambiar plan desde la página
Cada fila SHALL ofrecer un selector de plan. Al elegir otro plan la página MUST enviar el `PATCH`, deshabilitar el control mientras espera y actualizar la fila con la respuesta.

#### Scenario: Cambio de plan exitoso
- **GIVEN** (DADO) el consultorio A en `GRATUITO`
- **WHEN** (CUANDO) el `ADMIN_SAAS` elige `PAGO`
- **THEN** (ENTONCES) se envía `{"plan":"PAGO"}` y la fila muestra `PAGO` con un aviso de éxito

#### Scenario: Error al cambiar el plan
- **GIVEN** (DADO) la API responde un error al cambiar el plan
- **WHEN** (CUANDO) el `ADMIN_SAAS` elige otro plan
- **THEN** (ENTONCES) el selector vuelve al plan anterior y se muestra el mensaje de error

### Requirement: Suspender y reactivar desde la página
Una fila `ACTIVO` SHALL ofrecer "Suspender" y una `SUSPENDIDO` "Reactivar"; una `PENDIENTE_VERIFICACION` no ofrece ninguna. Suspender MUST pedir confirmación con el nombre del consultorio y sus efectos antes de enviar el `PATCH`.

#### Scenario: Suspender con confirmación
- **GIVEN** (DADO) el consultorio A `ACTIVO`
- **WHEN** (CUANDO) el `ADMIN_SAAS` toca "Suspender" y confirma
- **THEN** (ENTONCES) se envía `{"estado":"SUSPENDIDO"}` y la fila pasa a `SUSPENDIDO` con el botón "Reactivar"

#### Scenario: Cancelar la suspensión
- **WHEN** (CUANDO) el `ADMIN_SAAS` toca "Suspender" y después "Cancelar" o Escape
- **THEN** (ENTONCES) no se envía ninguna request y el foco vuelve al botón "Suspender"

#### Scenario: Conflicto al reactivar
- **GIVEN** (DADO) la API responde 409 al reactivar
- **WHEN** (CUANDO) el `ADMIN_SAAS` toca "Reactivar"
- **THEN** (ENTONCES) la fila no cambia y se muestra el mensaje del error

### Requirement: Horas en la zona horaria de Buenos Aires
La página SHALL mostrar toda fecha y hora en la zona `America/Argentina/Buenos_Aires` y MUST NOT mostrar horas en UTC.

#### Scenario: Hora de reinicio de la cuota
- **GIVEN** (DADO) métricas con la cuota agotada
- **WHEN** (CUANDO) se muestra el aviso
- **THEN** (ENTONCES) dice "desde las 21:00" (hora de Buenos Aires) y no muestra ninguna hora en UTC

#### Scenario: Fecha de alta cerca de la medianoche UTC
- **GIVEN** (DADO) un consultorio con `creadoEn` `2026-11-27T01:30:00Z`
- **WHEN** (CUANDO) se muestra la tabla
- **THEN** (ENTONCES) la fecha de alta es `26/11/2026`

### Requirement: Error de carga
Si la API de administración falla al cargar, la página SHALL mostrar un aviso de error con "Probar de nuevo", sin cerrar la sesión. Un 401 MUST llevar a `/login?volver=/admin` como en el resto del panel.

#### Scenario: Falla de red al cargar
- **GIVEN** (DADO) la API de métricas no responde
- **WHEN** (CUANDO) se abre `/admin`
- **THEN** (ENTONCES) se ve el aviso de error con "Probar de nuevo"

### Requirement: Cierre de sesión desde la administración
La página SHALL mostrar el email del `ADMIN_SAAS` y un botón "Cerrar sesión" que cierra la sesión y lleva a `/login`.

#### Scenario: Cerrar sesión
- **WHEN** (CUANDO) el `ADMIN_SAAS` toca "Cerrar sesión"
- **THEN** (ENTONCES) la sesión se cierra y termina en `/login`
