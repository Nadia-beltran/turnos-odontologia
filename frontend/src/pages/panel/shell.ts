// Shell del panel del consultorio (spec panel-shell, mockups aprobados de C-07).
import logoUrl from '../../../../design-system/assets/logo.svg?url';
import { api, ApiError } from '../../shared/api';
import { el, mount } from '../../shared/dom';
import { alerta, mensajeDe, ocupar } from '../../shared/form';
import { consultarSesion, type Rol, type UsuarioActual } from '../../shared/sesion';
import { navegar, type Route } from '../../router';
import { paginaAuth, sinLayout } from '../auth/comun';
import { pantallaAgenda } from './agenda';
import { pantallaConfiguracion } from './configuracion';
import { pantallaListaEspera } from './lista-espera';
import { pantallaPacientes } from './pacientes';
import { pantallaReportes } from './reportes';

type Forma = readonly [tag: 'path' | 'rect' | 'circle', attrs: Record<string, string>];

export interface Seccion {
  slug: string;
  titulo: string;
  roles: readonly Rol[];
  icono: readonly Forma[];
  /** Pantalla real de la sección. Sin render se muestra "Disponible pronto" (design D4). */
  render?: (usuario: UsuarioActual) => Node;
}

const CALENDARIO: readonly Forma[] = [
  ['rect', { x: '3', y: '5', width: '18', height: '16', rx: '2' }],
  ['path', { d: 'M3 10h18M8 3v4M16 3v4' }],
];

// Roles por sección según la matriz RBAC (knowledge-base/03).
export const SECCIONES: Seccion[] = [
  { slug: 'agenda', titulo: 'Agenda', roles: ['ODONTOLOGO', 'RECEPCION'], icono: CALENDARIO, render: pantallaAgenda },
  {
    slug: 'pacientes',
    titulo: 'Pacientes',
    roles: ['ODONTOLOGO', 'RECEPCION'],
    icono: [['circle', { cx: '9', cy: '8', r: '3.5' }], ['path', { d: 'M2.5 20c.8-3.5 3.4-5.5 6.5-5.5s5.7 2 6.5 5.5M16 4.5a3.5 3.5 0 0 1 0 7M18.5 14.8c1.6.8 2.6 2.6 3 5.2' }]],
    render: pantallaPacientes,
  },
  {
    slug: 'lista-espera',
    titulo: 'Lista de espera',
    roles: ['ODONTOLOGO', 'RECEPCION'],
    icono: [['circle', { cx: '12', cy: '12', r: '9' }], ['path', { d: 'M12 7v5l3 2' }]],
    render: pantallaListaEspera,
  },
  { slug: 'reportes', titulo: 'Reportes', roles: ['ODONTOLOGO'], icono: [['path', { d: 'M4 20V10M10 20V4M16 20v-7M22 20H2' }]], render: pantallaReportes },
  {
    slug: 'configuracion',
    titulo: 'Configuración',
    roles: ['ODONTOLOGO', 'RECEPCION'], // RECEPCION lee los datos del consultorio (RBAC: R)
    icono: [
      ['path', { d: 'M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12' }],
      ['circle', { cx: '16', cy: '6', r: '2' }],
      ['circle', { cx: '10', cy: '12', r: '2' }],
      ['circle', { cx: '18', cy: '18', r: '2' }],
    ],
    render: pantallaConfiguracion,
  },
];

export const ROL_TEXTO: Record<Rol, string> = { ODONTOLOGO: 'Odontóloga/o', RECEPCION: 'Recepción', ADMIN_SAAS: 'Administración' };

export const rutasPanel: Route[] = [
  {
    path: '/panel',
    layout: sinLayout,
    render: () => {
      // Diferido: navegar dentro de un render pisaría la vista nueva con la de /panel.
      queueMicrotask(() => navegar('/panel/agenda', { reemplazar: true }));
      return cargandoPanel();
    },
  },
  { path: '/panel/:seccion', layout: sinLayout, render: (p) => panel(p['seccion'] ?? '') },
];

function cargandoPanel(): HTMLElement {
  return el(
    'div',
    { attrs: { class: 'loading', role: 'status', 'aria-live': 'polite' } },
    el('span', { attrs: { class: 'spinner spinner--lg', 'aria-hidden': 'true' } }),
    el('span', { text: 'Cargando tu panel…' }),
  );
}

/** Guard (design D3): consulta la sesión en cada apertura y recién ahí arma el shell. */
function panel(slug: string): Node {
  const raiz = el('div', {}, cargandoPanel());
  const ruta = location.pathname;
  const montar = (contenido: Node): void => {
    if (!raiz.isConnected) return;
    mount(raiz, contenido);
    if (document.activeElement === document.body || document.activeElement === null) {
      raiz.querySelector<HTMLElement>('main')?.focus();
    }
  };
  consultarSesion().then(
    (usuario) => {
      if (!raiz.isConnected) return;
      if (!usuario) navegar(`/login?volver=${encodeURIComponent(ruta)}`, { reemplazar: true });
      else if (usuario.rol === 'ADMIN_SAAS') navegar('/admin', { reemplazar: true });
      else montar(shell(usuario, slug));
    },
    (e: unknown) => {
      const reintentar = el('button', {
        attrs: { class: 'btn btn--secondary btn--sm', type: 'button' },
        text: 'Probar de nuevo',
        on: { click: () => navegar(ruta, { reemplazar: true }) },
      });
      const { raiz: tarjeta } = paginaAuth(el('h1', { text: 'Panel del consultorio' }), alerta('danger', 'No pudimos cargar tu panel', mensajeDe(e), reintentar));
      montar(tarjeta);
    },
  );
  return raiz;
}

function svg(formas: readonly Forma[]): SVGSVGElement {
  const NS = 'http://www.w3.org/2000/svg';
  const s = document.createElementNS(NS, 'svg');
  s.setAttribute('viewBox', '0 0 24 24');
  s.setAttribute('aria-hidden', 'true');
  for (const [tag, attrs] of formas) {
    const f = document.createElementNS(NS, tag);
    for (const [k, v] of Object.entries(attrs)) f.setAttribute(k, v);
    s.append(f);
  }
  return s;
}

function iniciales(nombre: string): string {
  return nombre
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() ?? '')
    .join('');
}

function marca(clase: string): HTMLAnchorElement {
  return el('a', { attrs: { class: clase, href: '/panel' } }, el('img', { attrs: { src: logoUrl, alt: '' } }), el('span', { text: window.BRAND.name }));
}

async function cerrarSesion(boton: HTMLButtonElement): Promise<void> {
  ocupar(boton, 'Cerrando…');
  try {
    await api('/api/auth/logout', { method: 'POST' });
  } catch {
    // Spec panel-shell: si la API falla, igual se va al login.
  }
  navegar('/login');
}

function botonLogout(clase: string): HTMLButtonElement {
  const b: HTMLButtonElement = el('button', {
    attrs: { class: clase, type: 'button' },
    text: 'Cerrar sesión',
    on: { click: () => void cerrarSesion(b) },
  });
  return b;
}

function shell(u: UsuarioActual, slug: string): HTMLElement {
  const actual = SECCIONES.find((s) => s.slug === slug);
  const visibles = SECCIONES.filter((s) => s.roles.includes(u.rol));

  const nav = el(
    'nav',
    { attrs: { class: 'shell__nav', id: 'nav-panel', 'aria-label': 'Secciones del panel' } },
    marca('shell__brand shell__nav-brand'),
    el('div', { attrs: { class: 'shell__clinic' } }, el('strong', { text: u.consultorio?.nombre ?? '' }), 'Consultorio'),
    el(
      'ul',
      { attrs: { class: 'nav-list' } },
      ...visibles.map((s) => {
        const a = el('a', { attrs: { href: `/panel/${s.slug}` } }, svg(s.icono), s.titulo);
        if (s === actual) a.setAttribute('aria-current', 'page');
        return el('li', {}, a);
      }),
    ),
    el(
      'div',
      { attrs: { class: 'shell__user' } },
      el('div', { attrs: { class: 'avatar', 'aria-hidden': 'true' }, text: iniciales(u.nombre) }),
      el('div', { attrs: { class: 'shell__user-text' } }, el('strong', { text: u.nombre }), el('span', { text: ROL_TEXTO[u.rol] })),
      botonLogout('btn btn--ghost btn--sm'),
    ),
  );

  // Menú móvil (design D12): disclosure, no diálogo modal.
  const menu = el(
    'button',
    { attrs: { class: 'btn btn--secondary btn--sm shell__menu-btn', type: 'button', 'aria-expanded': 'false', 'aria-controls': 'nav-panel' } },
    svg([['path', { d: 'M4 7h16M4 12h16M4 17h16' }]]),
    'Menú',
  );
  const abrir = (abierto: boolean): void => {
    menu.setAttribute('aria-expanded', String(abierto));
    nav.classList.toggle('is-open', abierto);
  };
  menu.addEventListener('click', () => abrir(menu.getAttribute('aria-expanded') !== 'true'));
  nav.addEventListener('click', (e) => {
    if ((e.target as Element | null)?.closest('a')) abrir(false);
  });
  const raiz = el(
    'div',
    { attrs: { class: 'shell' } },
    el('header', { attrs: { class: 'shell__top' } }, marca('shell__brand'), menu),
    nav,
    el('main', { attrs: { class: 'shell__main', tabindex: '-1' } }, ...avisoVerificacion(u), contenido(u, actual)),
  );
  const alEscape = (e: KeyboardEvent): void => {
    if (!raiz.isConnected) return document.removeEventListener('keydown', alEscape);
    if (e.key === 'Escape' && menu.getAttribute('aria-expanded') === 'true') {
      abrir(false);
      menu.focus();
    }
  };
  document.addEventListener('keydown', alEscape);
  return raiz;
}

function contenido(u: UsuarioActual, s: Seccion | undefined): Node {
  if (!s) {
    return el(
      'section',
      {},
      el('h1', { text: 'Página no encontrada' }),
      el('p', { text: 'La dirección que abriste no existe o cambió.' }),
      el('a', { attrs: { href: '/panel' }, text: 'Volver al panel' }),
    );
  }
  const titulo = el('div', { attrs: { class: 'page-head' } }, el('h1', { text: s.titulo }));
  if (!s.roles.includes(u.rol)) {
    return el('section', {}, titulo, alerta('danger', 'No tenés permiso para ver esta sección', 'Esta sección es solo para la odontóloga o el odontólogo del consultorio.'));
  }
  if (s.render) return s.render(u);
  return el(
    'section',
    {},
    titulo,
    el(
      'div',
      { attrs: { class: 'empty-state' } },
      el('div', { attrs: { class: 'empty-state__icon', 'aria-hidden': 'true' } }, svg(s.icono)),
      el('h2', { text: 'Disponible pronto' }),
      el('p', { attrs: { class: 'muted' }, text: 'Esta sección llega en una próxima versión del panel.' }),
    ),
  );
}

function avisoVerificacion(u: UsuarioActual): Node[] {
  if (u.emailVerificado) return [];
  const texto = `Te enviamos un link a ${u.email}. Hasta verificarlo, tu página pública no acepta turnos.`;
  const titulo = 'Verificá tu email para activar las reservas online';
  if (u.rol !== 'ODONTOLOGO') return [alerta('warning', titulo, texto)];

  const acciones = el('div', { attrs: { class: 'alert__actions' } });
  const aviso = alerta('warning', titulo, texto, acciones);
  const boton: HTMLButtonElement = el('button', {
    attrs: { class: 'btn btn--secondary btn--sm', type: 'button' },
    text: 'Reenviar link',
    on: {
      click: () => {
        const restaurar = ocupar(boton, 'Enviando…');
        api('/api/auth/verificar-email/reenviar', { method: 'POST' }).then(
          () => aviso.replaceWith(alerta('success', 'Te enviamos un link nuevo.', `Revisá ${u.email}.`)),
          (e: unknown) => {
            if (e instanceof ApiError && e.status === 409) {
              // Ya estaba verificado: se vuelve a consultar el usuario actual.
              aviso.remove();
              navegar(location.pathname, { reemplazar: true });
              return;
            }
            restaurar();
            mount(acciones, boton, el('span', { attrs: { class: 'small', role: 'alert' }, text: mensajeDe(e) }));
          },
        );
      },
    },
  });
  acciones.append(boton);
  return [aviso];
}
