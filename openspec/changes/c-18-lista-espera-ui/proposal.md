# Proposal

## Why

La API de la lista de espera (C-17) ya manda los emails de inscripción y de oferta, pero sus links (`/o/{token}` y `/lista-espera/baja/{token}`) y el enlace "Anotate en la lista de espera" de la reserva online (C-16) llevan a "Página no encontrada". El consultorio tampoco ve quién espera ni qué pasó con cada horario liberado (US-050 a US-053).

## What Changes

- **Páginas del paciente** (con el marco y las piezas de C-16):
  - `/c/:slug/lista-espera`: inscripción con rango de fechas (por defecto, hoy y los 13 días siguientes, en la zona del consultorio), prestación opcional ("Cualquiera") y datos personales. Cubre el 409 "ya estás en la lista", el 422 "comunicate con el consultorio" (con su contacto), los errores por campo del rango y el consultorio inexistente.
  - `/o/:token`: oferta abierta con "Quiero este turno". Si se acepta, muestra "¡El turno es tuyo!"; con 409, "ya fue tomado"; con 410, "expiró". También cubre la oferta tomada o expirada al abrirla y el link no válido.
  - `/lista-espera/baja/:token`: salir de la lista con un botón de confirmación. Abrir el link no da de baja, porque algunos clientes de correo abren los links solos.
- **Panel** `/panel/lista-espera` (`ODONTOLOGO` y `RECEPCION`):
  - Resumen: cuántos esperan, ofertas abiertas y turnos recuperados.
  - Inscriptos activos en orden de inscripción, con enlace al paciente y "Dar de baja" (con confirmación).
  - Ofertas desde hoy con horario (enlaza al día en la agenda), prestación, cantidad de avisados y estado.
- **Agenda**: los horarios con oferta abierta se ven como "Liberado · ofrecido" (`.evento--oferta` del design system), con la prestación y a cuántos se avisó. Hay una entrada nueva en la leyenda. Si la lista de espera no responde, la agenda carga igual.

Fuera de alcance:

- Backend o cambios en la API de C-17.
- Inscribir pacientes desde el panel: la API v1 solo tiene alta pública.
- Notificaciones en tiempo real en la agenda: las ofertas se leen al abrirla.

## Capabilities

### New Capabilities
- `waitlist-pages`: páginas públicas de inscripción, oferta y baja, y la sección del panel de la lista de espera.

### Modified Capabilities
- `clinic-agenda-pages` (C-13): la agenda muestra los horarios liberados y ofrecidos.

## Impact

- **Código (zona)**: `frontend/src/pages/publico/lista-espera/` y `frontend/src/pages/panel/lista-espera/` (nuevos), con sus tests.
- **Fuera de zona**:
  - `frontend/src/rutas.ts`: rutas públicas.
  - `pages/panel/shell.ts`: `render` de `lista-espera`.
  - `pages/panel/shell.test.ts`: el ejemplo de "Disponible pronto" pasa a Reportes.
  - `pages/panel/agenda/index.ts` y `grilla.ts`: ofertas en la agenda.
  - `styles/components.css`: bloque C-18.
