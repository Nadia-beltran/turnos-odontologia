# Design

## Context

C-19 expone, bajo `/api/pacientes/{id}`, `GET /odontograma` (`vigente` e `historial`), `POST /odontograma/registros`, y `GET` y `POST /evoluciones`. Todo es append-only, solo `ODONTOLOGO`, y cada `GET` audita `FICHA_LEIDA`. Los instantes vienen en UTC (`Instant`). Una pieza o cara sin registros no aparece en `vigente`; la dentición la decide la UI. C-13 dejó la ficha del paciente (`pacientes/index.ts`) y helpers de fechas y diálogos en `agenda/`.

## Decisions

- **D1. Solo odontólogo y a pedido.** La sección no se monta para `RECEPCION` (además, la API responde 403). Se abre con un botón porque cada lectura se audita: mirar el teléfono de un paciente no lee su historia clínica. `&clinica=1` en la URL la deja abierta al recargar o al volver a la ficha del mismo paciente.
- **D2. Sin relecturas después de guardar.** Tras un `POST` se agrega el registro o la evolución en memoria (`conRegistro`: pasa a ser el vigente de su pieza y cara), en vez de volver a pedir la ficha. Así no se generan `FICHA_LEIDA` de más. La API sigue siendo la fuente: al reabrir se lee de nuevo.
- **D3. Geometría FDI.** Las filas se ven como en la ficha en papel: el lado derecho del paciente a la izquierda (18→11 | 21→28; 48→41 | 31→38; temporarias 55→51 | 61→65, 85→81 | 71→75). La mixta muestra cuatro filas. En el dibujo de 5 caras, arriba es vestibular en la arcada superior y lingual o palatina en la inferior; mesial es el lado que mira a la línea media (derecha en los cuadrantes 1, 4, 5 y 8). El centro se nombra "Incisal" en las piezas 1 a 3.
- **D4. Colores.** El color sale del estado vigente de la cara o, si no tiene, del de "pieza completa". La situación `A_REALIZAR` usa el color "a realizar" del design system. Ausente baja la opacidad y extracción indicada agrega una cruz. Todo con tokens; el catálogo es provisorio (PA-05) y se rotula así.
- **D5. Accesibilidad.** Cada pieza es un `<button>` con nombre accesible completo ("Pieza 16: mesial caries, existente."). La grilla tiene un solo `tabindex="0"` (roving): flechas izquierda y derecha, arriba y abajo (posición proporcional entre filas de distinto largo), Inicio y Fin. La cara también se elige con radios, sin depender del dibujo.
- **D6. Corrección explícita.** Un registro nuevo sobre una cara con vigente es una evolución clínica normal. Solo si se marca "Corrige el registro vigente" se envía `reemplazaId` (error de carga). Un 409 avisa que ese registro ya fue corregido.
- **D7. Evoluciones.** Se asocian a turnos del paciente que ya empezaron y no están cancelados ni reprogramados; si hay uno de hoy, se preselecciona. "Rectificar" precarga el texto y el turno de la original y no deja enviar el mismo texto. La original queda visible, atenuada y marcada.
- **D8. Fechas.** Los `Instant` se muestran en la zona del consultorio (`GET /api/consultorio`; por defecto Buenos Aires) con `Intl`. Los tests corren con el navegador en otra zona.
- **D9. Autor.** La API da el id del autor, sin nombre: se muestra "por vos" o "por otro profesional".

## Risks / Trade-offs

- PA-05 abierta: si cambia el catálogo, cambian `tipos.ts` (textos) y los colores en `components.css`.
- `shortcut:` sin paginación (como la API v1); una ficha muy larga se dibuja completa.
- Si otro profesional carga registros mientras la ficha está abierta, no se ven hasta reabrirla (D2).

## Visual verify

- Capturas a 1440×900 y 390×844 en `mockups/previews/`, con la API simulada y sin errores de consola.
- Corregido en la verificación: en escritorio cada hemiarcada se partía en dos renglones; ahora el panel tiene ancho fijo desde 1200 px y las piezas miden hasta 36 px.

## UI Mockups

- Design system revision: 1
- Decision: yes (2026-11-30)
- Mockups: `openspec/changes/c-20-ficha-clinica-ui/mockups/`
- Approval: approved (2026-11-30, by user)
- Preview: rendered (2026-11-30, `mockups/previews/`, 390×844 y 1440×900)
- Visual verify: manual (2026-11-30, recorrido contra el backend local sin capturas nuevas ni diferencias; las capturas de `mockups/previews/` son de la API simulada)
