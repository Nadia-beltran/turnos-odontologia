// Sección /panel/configuracion (C-09): pestañas con carga perezosa (design D1 y D2).
import { el } from '../../../shared/dom';
import type { UsuarioActual } from '../../../shared/sesion';
import { pestañaBloqueos } from './bloqueos';
import { Contexto } from './comun';
import { pestañaDatos } from './datos';
import { pestañaHorarios } from './horarios';
import { pestañaPrestaciones } from './prestaciones';
import { pestañaReglas } from './reglas';

const PESTAÑAS: readonly { id: string; titulo: string; crear: (ctx: Contexto) => HTMLElement }[] = [
  { id: 'datos', titulo: 'Datos y link', crear: pestañaDatos },
  { id: 'horarios', titulo: 'Horarios', crear: pestañaHorarios },
  { id: 'prestaciones', titulo: 'Prestaciones', crear: pestañaPrestaciones },
  { id: 'bloqueos', titulo: 'Bloqueos', crear: pestañaBloqueos },
  { id: 'reglas', titulo: 'Reglas', crear: pestañaReglas },
];

export function pantallaConfiguracion(usuario: UsuarioActual): HTMLElement {
  const ctx = new Contexto(usuario);
  const tabs = PESTAÑAS.map((p) =>
    el('button', { attrs: { role: 'tab', type: 'button', id: `tab-${p.id}`, 'aria-controls': `panel-${p.id}`, 'aria-selected': 'false', tabindex: '-1' }, text: p.titulo }),
  );
  const paneles = PESTAÑAS.map((p) => el('section', { attrs: { role: 'tabpanel', id: `panel-${p.id}`, 'aria-labelledby': `tab-${p.id}`, tabindex: '0' } }));
  paneles.forEach((p) => (p.hidden = true));

  const activar = (i: number, foco: boolean): void => {
    const p = PESTAÑAS[i];
    const panel = paneles[i];
    if (!p || !panel) return;
    tabs.forEach((t, j) => {
      t.setAttribute('aria-selected', String(j === i));
      t.tabIndex = j === i ? 0 : -1;
    });
    paneles.forEach((x, j) => (x.hidden = j !== i));
    // Cada pestaña se crea y carga la primera vez; después solo se oculta y conserva lo editado.
    if (!panel.hasChildNodes()) panel.append(p.crear(ctx));
    // replaceState y no un enlace: el router volvería a renderizar todo y repetiría el guard (D1).
    history.replaceState(history.state, '', `#${p.id}`);
    const tab = tabs[i];
    tab?.scrollIntoView?.({ block: 'nearest', inline: 'nearest' });
    if (foco) tab?.focus();
  };

  tabs.forEach((t, i) => {
    t.addEventListener('click', () => activar(i, false));
    t.addEventListener('keydown', (e) => {
      const paso = { ArrowRight: 1, ArrowLeft: -1 }[e.key];
      const destino = e.key === 'Home' ? 0 : e.key === 'End' ? tabs.length - 1 : paso === undefined ? null : (i + paso + tabs.length) % tabs.length;
      if (destino === null) return;
      e.preventDefault();
      activar(destino, true);
    });
  });

  const inicial = PESTAÑAS.findIndex((p) => `#${p.id}` === location.hash);
  activar(inicial === -1 ? 0 : inicial, false);

  return el(
    'section',
    {},
    el('div', { attrs: { class: 'page-head' } }, el('h1', { text: 'Configuración' })),
    el('div', { attrs: { class: 'tabs', role: 'tablist', 'aria-label': 'Configuración del consultorio' } }, ...tabs),
    ...paneles,
  );
}
