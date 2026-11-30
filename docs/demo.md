# Demo y ensayo general en local (C-24)

Guion para levantar Estudio Sonrisa desde cero en una máquina local, recorrer el flujo completo con datos ficticios y reiniciar el entorno entre ensayos. No hay despliegue en la nube (DD-17).

Este documento tiene seis partes:

1. Requisitos.
2. Arranque.
3. Datos ficticios.
4. Guion de la demo.
5. Reinicio.
6. Registro de ensayos y defectos.

```mermaid
flowchart LR
    Nav[Navegador] -->|:5173| Vite[vite dev]
    Vite -->|proxy /api| API[Spring Boot :8080<br/>perfil dev]
    API -->|JDBC :5432| PG[(PostgreSQL<br/>base turnos)]
    API -->|SMTP :1025| MP[Mailpit]
    Nav -->|:8025| MP
    Tick[TickProgramado<br/>cada APP_TICK_INTERVALO] --> API
```

## 1. Requisitos de la máquina

| Herramienta | Versión | Comprobación |
|---|---|---|
| Java (JDK) | 17 | `java -version` |
| Node.js y npm | Los de `frontend/package.json` | `node -v` |
| PostgreSQL | 15 o más, con `btree_gist` (viene en la distribución oficial) | `psql --version` |
| Mailpit | 1.x | `mailpit version` |

Hay dos variantes. Usá una.

- **Nativa, sin Docker** (Windows de m1): PostgreSQL instalado como servicio y Mailpit como binario. Es la que sigue este guion.
- **Con Docker**: `docker compose up -d` en la raíz levanta PostgreSQL 15 y Mailpit con las mismas credenciales y puertos. Con eso se saltean los pasos 2.1 y 2.2.

## 2. Arranque desde cero

Los comandos son de PowerShell y se corren desde la raíz del repo, salvo que se indique otra carpeta.

### 2.1 Base de datos (una sola vez por máquina, o después de cada reinicio)

Corré como superusuario `postgres`. `psql` te pide **tu** contraseña de `postgres`: no la guardes en ningún archivo del repo.

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -h localhost -c "CREATE ROLE turnos LOGIN PASSWORD 'turnos'"
```

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -h localhost -c "CREATE DATABASE turnos OWNER turnos"
```

- La contraseña `turnos` es la de desarrollo que usa el perfil `dev` (`application.yml`). No es una credencial real.
- La base queda con dueño `turnos`. Así, `V1__extensiones.sql` puede crear `btree_gist`, que es una extensión *trusted*, sin permisos de superusuario.
- Si el rol ya existe, el primer comando falla con `already exists`: seguí con el segundo.
- Si la base ya existe con datos de otras pruebas, vaciala con el paso 2 de la sección 5: el arranque desde cero necesita una base vacía.

Comprobación:

```powershell
$env:PGPASSWORD = 'turnos'; & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U turnos -h localhost -d turnos -c "select 1"
```

### 2.2 Mailpit

Bajá `mailpit-windows-amd64.zip` desde las releases oficiales de `axllent/mailpit` en GitHub y descomprimilo **fuera del repo**, por ejemplo en `%LOCALAPPDATA%\mailpit\`. Después, en una terminal propia:

```powershell
& "$env:LOCALAPPDATA\mailpit\mailpit.exe"
```

- Escucha SMTP en `localhost:1025`, que es donde envía el backend en `dev`.
- La interfaz web está en http://localhost:8025.
- Guarda los mensajes en memoria: al cerrarlo, la bandeja queda vacía.

### 2.3 Backend

En una terminal propia, desde `backend/`:

```powershell
$env:APP_TICK_INTERVALO = 'PT15S'; ./gradlew bootRun
```

- `APP_TICK_INTERVALO=PT15S` hace que el outbox entregue los emails cada 15 segundos en lugar de cada 5 minutos. Sin esa variable, la demo tiene esperas largas.
- **Opcional, para mostrar `/admin`**: definí `$env:APP_ADMIN_EMAIL = 'admin@example.test'` y `$env:APP_ADMIN_PASSWORD` con una contraseña de prueba de 10 caracteres o más antes de `bootRun`.
- Si el wrapper de Gradle falla por certificado SSL, agregá antes `$env:JAVA_TOOL_OPTIONS = '-Djavax.net.ssl.trustStoreType=WINDOWS-ROOT -Djavax.net.ssl.trustStore=NUL'`.

Qué se espera:

- En el log, Flyway aplica de V1 a V10 sobre la base vacía (`Successfully applied 11 migrations`, porque V5 y V5.1 cuentan por separado).
- La app arranca en el puerto 8080.
- http://localhost:8080/api/health responde 200.

### 2.4 Frontend

En una terminal propia, desde `frontend/`. La primera vez corré `npm ci`; después:

```powershell
npm run dev
```

Abrí http://localhost:5173. La página de inicio carga sin errores de red en la consola del navegador. `/api` se reenvía al backend.

## 3. Datos ficticios

Todos los datos son inventados. Nunca uses datos reales de pacientes.

| Rol | Nombre | DNI | Email |
|---|---|---|---|
| Odontóloga | Ana Ficticia, «Consultorio Demo» | — | `ana@example.test` |
| Paciente que reserva y cancela | Carla Prueba | 30111222 | `carla@example.test` |
| Paciente en lista de espera | Bruno Esperanza | 30333444 | `bruno@example.test` |
| Paciente de la carga manual | Diego Asistencia | 30555666 | `diego@example.test` |

- Teléfono para todos: `011 5555-0000`.
- Contraseña de la odontóloga: `demo-ensayo-2026`. Es solo para esta cuenta ficticia en la base local; no la uses en ningún otro lado.
- `example.test` es un dominio reservado: ningún email sale a Internet porque todo va a Mailpit.

## 4. Guion de la demo (unos 15 minutos)

Llamamos **día D** al primer día hábil (lunes a viernes) que esté **a dos días o más** de hoy. Hace falta tanta distancia porque la reserva tiene que poder cancelarse, y eso se permite hasta 24 h antes.

| # | Paso | Dónde | Resultado esperado |
|---|---|---|---|
| 1 | Registrar el consultorio «Consultorio Demo» con los datos de Ana | http://localhost:5173/registro | Aviso de «revisá tu email». En Mailpit llega «Confirmá tu email» |
| 2 | Abrir el link del email de verificación | Mailpit → link | «Tu email quedó verificado» y el consultorio pasa a activo |
| 3 | Iniciar sesión como Ana | `/login` | Entra al panel (`/panel`) |
| 4 | Configuración: revisar los datos y el slug (`consultorio-demo`), agregar dirección y teléfono, guardar. Revisar el horario por defecto (lunes a viernes de 9 a 18) y las prestaciones sugeridas | `/panel/configuracion` | Cambios guardados sin errores |
| 5 | **Turno para la asistencia** (D6): crear el paciente Diego y cargarle un turno de «Control» para **hoy, unos 3 minutos más tarde** | `/panel/pacientes` y `/panel/agenda` | El turno aparece en la agenda de hoy como reservado |
| 6 | En otra ventana (como paciente), anotar a Bruno en la lista de espera: prestación «Consulta», desde hoy hasta una semana después del día D | `/c/consultorio-demo` → «Lista de espera» | Confirmación de la inscripción. En Mailpit llega «Te anotamos en la lista de espera» |
| 7 | Reservar como Carla el primer horario de «Consulta» del día D | `/c/consultorio-demo` | Confirmación con fecha y hora. En Mailpit llega «Tu turno está confirmado» con link de gestión |
| 8 | Como Carla, abrir el link de gestión del email y cancelar | Mailpit → `/t/…` | «Turno cancelado». En Mailpit llega «Tu turno fue cancelado» |
| 9 | A Bruno le llega la oferta del horario liberado | Mailpit | «Se liberó un turno para vos» con el horario de Carla |
| 10 | Como Bruno, abrir el link de la oferta y aceptar | Mailpit → `/o/…` | «El turno es tuyo». En Mailpit llega «Tu turno está confirmado» para Bruno |
| 11 | Ver el panel: la agenda del día D muestra el turno de Bruno confirmado (origen lista de espera) y la lista de espera muestra la oferta tomada | `/panel/agenda` y `/panel/lista-espera` | Coincide |
| 12 | Cuando ya pasó la hora del turno de Diego (paso 5), registrar su asistencia como «Atendido» | `/panel/agenda` | El turno queda atendido |
| 13 | Reportes del período que incluye hoy y el día D | `/panel/reportes` | 1 atendido, 1 cancelación del paciente, 1 liberado y 1 reasignado |
| 14 | (Opcional) Exportar los datos del consultorio | `/panel/reportes` | Se descarga un ZIP |
| 15 | (Opcional) Entrar como `ADMIN_SAAS` | `/admin` | Lista con «Consultorio Demo» y las métricas, sin datos de pacientes |

## 5. Reinicio entre ensayos

1. Detené el backend (Ctrl+C en su terminal). El frontend puede seguir corriendo.
2. Vaciá la base. Alcanza con el usuario `turnos`, sin superusuario: como dueño de la base, puede borrar y recrear el esquema `public`. Se pierden todas las tablas, los datos y la extensión `btree_gist`, que V1 vuelve a crear.

   ```powershell
   $env:PGPASSWORD = 'turnos'; & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U turnos -h localhost -d turnos -v ON_ERROR_STOP=1 -c "DROP SCHEMA public CASCADE" -c "CREATE SCHEMA public"
   ```

   Alternativa con superusuario: `DROP DATABASE turnos WITH (FORCE)` y después el `CREATE DATABASE` del paso 2.1. El rol `turnos` no puede hacerlo porque no tiene `CREATEDB`.

3. Vaciá Mailpit: botón «Delete all» en http://localhost:8025, o cerrá y volvé a abrir `mailpit.exe`.
4. Volvé a arrancar el backend (paso 2.3). Flyway recrea el esquema completo sobre la base vacía.
5. Cerrá la sesión del navegador o borrá las cookies de `localhost:5173`: la sesión anterior ya no existe.

Con Docker: `docker compose down -v` y después `docker compose up -d` en lugar de los pasos 2 y 3.

## 6. Registro de ensayos y defectos

Severidad (design D8 de C-24):

- **Bloqueante**: impide completar el flujo. Se corrige antes de cerrar C-24 y se repite el ensayo.
- **Mayor o menor**: se deriva a una ficha nueva.

### Ensayos

| Fecha | Quién | Variante | Pasos completados | Resultado |
|---|---|---|---|---|
| 2026-11-30 | m1 (con agente, navegador integrado) | Nativa: PostgreSQL 18.7 y Mailpit v1.34.0, sin Docker | 1 a 14 (el 15, opcional, no se corrió) | Flujo completo sin bloqueantes. Ver abajo |

Detalle del ensayo del 2026-11-30:

- **Arranque**: Flyway aplicó 11 migraciones (V1 a V10, con V5.1) sobre la base vacía y creó `btree_gist`. `/api/health` respondió 200. El proxy `/api` de `vite dev` llega al backend.
- **Emails** (todos en Mailpit, en menos de 20 s con `APP_TICK_INTERVALO=PT15S`):
  - Verificación.
  - Dos «Tu turno está confirmado» (Diego por la carga manual y Carla por la reserva online).
  - Inscripción en la lista de espera.
  - Cancelación.
  - Oferta del horario liberado.
  - Confirmación del turno de Bruno.
- **Agenda del día D**: turno de Bruno «Confirmado», con origen «Lista de espera».
- **Lista de espera**: oferta «Tomada», 1 avisado y 1 turno recuperado.
- **Asistencia**: el turno de Diego pasó a «Pendiente de registrar» a la hora de inicio y quedó «Atendido».
- **Reporte** (30/11 a 02/12): tasa de ausentismo del 0 %, 1 atendido, 1 cancelado por el paciente, 1 liberado y 1 recuperado. La auditoría registra cada paso.
- **Exportación**: 200, `application/zip`, `exportacion-2026-11-30.zip`.
- **Reinicio** (sección 5): el esquema se vació con el usuario `turnos` y, al volver a arrancar, Flyway reaplicó las 11 migraciones.

### Defectos

| # | Fecha | Paso | Observado | Esperado | Severidad | Destino |
|---|---|---|---|---|---|---|
| 1 | 2026-11-30 | 5 y 7 | El email `RESERVA_CONFIRMADA` lleva como asunto «Tu turno está confirmado», pero el turno queda «Reservado» («Sin confirmar» en la agenda) y el cuerpo dice «tu turno quedó reservado. Para confirmarlo…» | Asunto coherente con el estado, por ejemplo «Tu turno está reservado» | Menor | Ficha nueva: el asunto está en `TipoNotificacion` (C-05) y se usa para reserva online, carga manual y oferta aceptada (C-14, C-12 y C-17). Al revisarlo hay que tener en cuenta que el turno tomado de una oferta sí queda confirmado |
