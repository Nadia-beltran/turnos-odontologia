# Proposal

## Why

La API de la ficha clínica (C-19) ya está fusionada, pero el odontólogo no tiene pantalla para usarla: no puede marcar estados en el odontograma, ver el historial de una pieza ni escribir evoluciones (US-061, US-062).

## What Changes

- **Sección "Ficha clínica"** al pie de la ficha del paciente (`/panel/pacientes?id=…`), **solo para `ODONTOLOGO`** (RN-CL-02). Recepción no la ve ni la pide.
- **Se abre a pedido** con "Abrir ficha clínica", porque cada lectura se audita como `FICHA_LEIDA`. Abierta, queda en la URL (`&clinica=1`).
- **Odontograma** (US-061, RN-CL-03):
  - Dentición permanente, temporaria o mixta. La edad sugiere una por defecto (menos de 6 años temporaria, de 6 a 12 mixta) y el odontólogo la cambia.
  - Piezas FDI con el dibujo de 5 caras del design system, colores por estado, "a realizar", ausente y extracción indicada, más leyenda y la marca "Catálogo provisorio (PA-05)".
  - Clic en una cara elige pieza y cara. Por teclado, una parada de Tab y flechas entre piezas.
  - Panel de la pieza: estados vigentes, formulario (cara, estado, situación, nota) y la opción "Corrige el registro vigente", que envía `reemplazaId`. Debajo, el historial de la pieza con fecha, autor ("por vos" o "por otro profesional"), "Corrección" y "Corregido".
- **Evoluciones** (US-062):
  - Nota nueva asociable a un turno del paciente que ya empezó; si hay uno de hoy, se preselecciona.
  - Lista de la más reciente a la más antigua.
  - "Rectificar" crea una nota nueva con `rectificaId`; la original queda visible y marcada como rectificada.
- Nada se edita ni se borra (RN-CL-01): la pantalla no ofrece esas acciones.

Fuera de alcance:

- Backend o cambios en la API de C-19.
- Cerrar PA-05 (catálogo de estados) o PA-07 (marco legal).
- Botón "Escribir evolución" desde el detalle del turno en la agenda: queda como mejora.
- Impresión o exportación de la ficha (C-21/C-22).

## Capabilities

### New Capabilities
- `clinical-record-pages`: pantalla de la ficha clínica del paciente para el odontólogo (odontograma, historial por pieza y evoluciones).

### Modified Capabilities
- `clinic-agenda-pages` (C-13): la ficha del paciente agrega la sección clínica para `ODONTOLOGO`.

## Impact

- **Código**:
  - `frontend/src/pages/panel/pacientes/ficha/` (nuevo), con sus tests.
  - `frontend/src/pages/panel/pacientes/index.ts`: pasa el usuario a la ficha, monta la sección y conserva `clinica=1` en la URL.
  - `frontend/src/styles/components.css`: bloque C-20.
- **Dependencia**: se apoya en C-13 (ficha del paciente y helpers de `agenda/`). Se fusiona después de C-13.
