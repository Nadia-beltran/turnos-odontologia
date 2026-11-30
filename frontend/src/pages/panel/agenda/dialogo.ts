// Diálogo modal con contenido libre (<dialog> nativo, como `confirmar` de C-09).
import { el } from '../../../shared/dom';

export interface Dialogo {
  dialogo: HTMLDialogElement;
  cuerpo: HTMLDivElement;
  cerrar: () => void;
}

let secuencia = 0;

/** Abre un diálogo con título y botón de cerrar. Escape o "Cerrar" lo cierran y llaman a `alCerrar`. */
export function abrirDialogo(titulo: string, alCerrar: () => void = () => undefined): Dialogo {
  const tituloId = `dlg-t-${++secuencia}`;
  const cuerpo = el('div', { attrs: { class: 'dialog__cuerpo' } });
  let cerrado = false;
  const cerrar = (): void => {
    if (cerrado) return;
    cerrado = true;
    if (dialogo.open && typeof dialogo.close === 'function') dialogo.close();
    dialogo.remove();
    alCerrar();
  };
  const x = el(
    'button',
    { attrs: { class: 'icon-btn dialog__cerrar', type: 'button', 'aria-label': 'Cerrar' }, on: { click: cerrar } },
    svgX(),
  );
  const dialogo = el(
    'dialog',
    { attrs: { class: 'dialog dialog--ancho', 'aria-labelledby': tituloId } },
    el('div', { attrs: { class: 'dialog__head' } }, el('h2', { attrs: { id: tituloId }, text: titulo }), x),
    cuerpo,
  );
  dialogo.addEventListener('cancel', (e) => {
    e.preventDefault();
    cerrar();
  });
  document.body.append(dialogo);
  if (typeof dialogo.showModal === 'function') dialogo.showModal();
  else dialogo.setAttribute('open', '');
  return { dialogo, cuerpo, cerrar };
}

function svgX(): SVGSVGElement {
  const NS = 'http://www.w3.org/2000/svg';
  const s = document.createElementNS(NS, 'svg');
  s.setAttribute('viewBox', '0 0 24 24');
  s.setAttribute('aria-hidden', 'true');
  const p = document.createElementNS(NS, 'path');
  p.setAttribute('d', 'M6 6l12 12M18 6L6 18');
  s.append(p);
  return s;
}
