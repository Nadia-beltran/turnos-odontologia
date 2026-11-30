# Design

## Context

C-17 expone:
- `POST /api/public/c/{slug}/lista-espera`: 201; 409 `/problems/inscripcion-activa`; 422 como la reserva; 400 por campo para el rango y el DNI.
- `GET /api/public/ofertas/{token}`, con los instantes con el desplazamiento del consultorio, y `POST …/aceptar`: 409 `/problems/oferta-tomada` o 410 `/problems/oferta-expirada`.
- `POST /api/public/lista-espera/baja/{token}`: 204 o 404.
- `GET /api/lista-espera`, con los instantes de las ofertas en UTC, y `DELETE /api/lista-espera/{id}`.

C-16 dejó el marco de las páginas del paciente (`pages/publico/comun.ts`) y la meta `Referrer-Policy: no-referrer`.

## Decisions

- **D1. Reusar C-16.** Las páginas públicas usan `marco`, `encabezadoConsultorio`, `resumenTurno`, `accionesContacto`, `errorConReintento` y `contactoDe` de C-16, con layout `sinLayout`. No se duplican estilos: solo se agregan `.oferta` (borde del design system) y el agrupado de campos.
- **D2. Baja con botón.** `/lista-espera/baja/:token` no llama a la API al abrirse: los antivirus y clientes de correo que abren links no deben sacar a nadie de la lista. El primer pintado usa `mount` porque `montar` de C-16 no actúa hasta que la página está en pantalla.
- **D3. Fechas.** La inscripción calcula "hoy" en la zona del consultorio (viene en el consultorio público). La oferta trae los instantes con desplazamiento y se leen como texto (D5 de C-09). En el panel, los `Instant` UTC pasan a hora del consultorio con `aLocal` (Intl), el mismo formato que la agenda.
- **D4. Ofertas en la agenda.** Se piden con la carga base. Solo se dibujan las `ABIERTA`: una tomada ya es un turno y una expirada ya no se ofrece. Si `GET /api/lista-espera` falla, la agenda sigue sin ofertas. No son clicables: la gestión está en la lista de espera.
- **D5. 409 y 410 como estados, no como errores.** "Ya fue tomado" y "expiró" son pantallas propias, con el contacto del consultorio y el link de baja. Al abrir una oferta `TOMADA` se aclara "si lo aceptaste vos, revisá el email": la API no distingue quién la tomó.
- **D6. Panel apilado.** Inscriptos y ofertas van a ancho completo: lado a lado, la tabla de ofertas se cortaba a 1440 px.

## Risks / Trade-offs

- La oferta no trae la zona del consultorio: "Hoy" y "Mañana" se calculan con la zona por defecto. Solo cambia esa palabra, no la fecha ni la hora.
- `shortcut:` las ofertas de la agenda no se actualizan solas mientras está abierta (no hay tiempo real en v1).

## Visual verify

- Capturas a 390×844 y 1440×900 en `mockups/previews/`, con la API simulada y sin errores de consola.
- Corregido en la verificación: la baja no se pintaba (D2) y la tabla de ofertas se cortaba (D6).
