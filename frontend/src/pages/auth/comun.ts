// Piezas comunes de las páginas de autenticación (mockups aprobados de C-07).
import logoUrl from '../../../../design-system/assets/logo.svg?url';
import { el, mount } from '../../shared/dom';
import type { Layout } from '../../router';

/** Las páginas de auth arman su propio fondo y marca. */
export const sinLayout: Layout = (content) => content;

export interface PaginaAuth {
  raiz: HTMLElement;
  /** Tarjeta principal: recibe el foco del router al navegar. */
  main: HTMLElement;
}

export function paginaAuth(...contenido: Node[]): PaginaAuth {
  const main = el('main', { attrs: { class: 'card auth-card', tabindex: '-1' } }, ...contenido);
  const raiz = el(
    'div',
    { attrs: { class: 'auth' } },
    el(
      'a',
      { attrs: { class: 'auth__brand', href: '/' } },
      el('img', { attrs: { src: logoUrl, alt: '' } }),
      el('span', { text: window.BRAND.name }),
    ),
    main,
  );
  return { raiz, main };
}

/** Monta en la tarjeta solo si la vista sigue en pantalla (design D2). */
export function montarSiSigue(main: HTMLElement, ...contenido: Node[]): void {
  if (main.isConnected) mount(main, ...contenido);
}

export function cargando(texto: string): HTMLElement {
  return el(
    'div',
    { attrs: { class: 'auth-status', role: 'status', 'aria-live': 'polite' } },
    el('span', { attrs: { class: 'spinner spinner--lg', 'aria-hidden': 'true' } }),
    el('p', { attrs: { class: 'muted' }, text: texto }),
  );
}

type Icono = 'ok' | 'warn' | 'mail' | 'error' | 'info';
const SIMBOLO: Record<Icono, string> = { ok: '✓', warn: '!', mail: '✉', error: '×', info: 'i' };

/** Resultado de una página (verificado, revisá tu email, link vencido…). */
export function resultado(icono: Icono, titulo: string, texto: string, ...acciones: Node[]): HTMLElement {
  return el(
    'div',
    { attrs: { class: 'auth-status', role: icono === 'warn' || icono === 'error' ? 'alert' : 'status' } },
    el('div', { attrs: { class: `auth-status__icon auth-status__icon--${icono}`, 'aria-hidden': 'true' }, text: SIMBOLO[icono] }),
    el('h1', { text: titulo }),
    el('p', { attrs: { class: 'muted' }, text: texto }),
    ...acciones,
  );
}

export function enlaceBoton(href: string, texto: string, variante: 'primary' | 'secondary' = 'primary'): HTMLAnchorElement {
  return el('a', { attrs: { class: `btn btn--${variante} btn--block`, href }, text: texto });
}

/** Lee `token` de la URL y lo quita de la barra sin sumar historial (design D8). */
export function tomarToken(): string | null {
  const token = new URLSearchParams(location.search).get('token');
  if (token !== null) history.replaceState(null, '', location.pathname);
  return token || null;
}

export const esTokenVencido = (type: string): boolean => type.endsWith(':token-vencido');
