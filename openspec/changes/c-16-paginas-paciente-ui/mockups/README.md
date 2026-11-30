# Mockups C-16: páginas del paciente

- **Design system**: revisión 1 (`design-system/README.md`). Importan `tokens.css`, `brand.js` y `assets/logo.svg`. Los componentes salen de `design-system/components.html` §Páginas del paciente. Tono según `brand.md` §Tono de voz (voseo, errores directos, sin culpa).
- **Approval**: approved (2026-11-30, by user). Decisión al aprobar: con menos de 24 h "Confirmar asistencia" sigue disponible; solo se restringen cancelar y reprogramar.
- **Preview**: capturas con Edge headless (2026-11-30), datos ficticios. No se probaron en un celular real.

## Pantallas

| Archivo | Ruta | Estados |
|---|---|---|
| `reserva.html` | `/c/{slug}` | 1 cargando · 2 paso 1 prestación · 3 paso 2 día y horario · 4 sin horarios (enlace a lista de espera) · 5 paso 3 datos · 6 errores por campo · 7 enviando · 8 409 con alternativas · 9 409 sin alternativas · 10 422 apellido/DNI · 11 422 tope de turnos · 12 429 · 13 consultorio no disponible · 14 slug inexistente · 15 reserva lista |
| `turno.html` | `/t/{token}` | 1 cargando · 2 reservado · 3 confirmando · 4 confirmado · 5 confirmar cancelación · 6 cancelando · 7 cancelado · 8 reprogramar · 9 reprogramar 409 · 10 reprogramado · 11 menos de 24 h (reservado) · 12 menos de 24 h (confirmado) · 13 409 por plazo vencido · 14 turno cerrado · 15 link no válido con contacto · 16 link no válido sin contacto · 17 error de red |

Ambos llevan `<meta name="referrer" content="no-referrer">`; en la implementación, además, el header `Referrer-Policy: no-referrer`.

## Decisiones visuales

- Una sola columna: 390 px en el celular y 560 px centrada en escritorio (horarios en 4 columnas). Sin layout propio de escritorio.
- Componente nuevo (solo con tokens): `.opcion`, para elegir prestación, con objetivo táctil de 56 px.
- No se incluye "Agregar a mi calendario" (aparece en `components.html`, fuera del alcance de la ficha).
- La inscripción en la lista de espera es de C-18: C-16 solo enlaza.
- La confirmación de cancelación es una pantalla propia, no un diálogo modal.
- Si faltan menos de 24 h, "Confirmar asistencia" sigue disponible; solo cancelar y cambiar pasan al contacto (aprobado así).

## Cómo verlos

Abrí `reserva.html` y `turno.html` en el navegador: funcionan directo desde el disco, sin servidor. Para el celular, usá las herramientas de desarrollo a 390×844.

## Capturas (`previews/`)

`reserva-390-full.png`, `reserva-1440-full.png`, `turno-390-full.png`, `turno-1440-full.png` (todos los estados apilados) y `reserva-1440.png` (primer pantallazo). `_frame.html` solo sirve para capturar a 390 px.
