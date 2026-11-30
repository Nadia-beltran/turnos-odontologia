// Tabla de rutas de la aplicación (separada de main.ts para poder testearla).
import { layoutPublico } from './layouts';
import type { Route } from './router';
import { el } from './shared/dom';
import { paginaLogin } from './pages/auth/login';
import { paginaRegistro } from './pages/auth/registro';
import { paginaVerificarEmail } from './pages/auth/verificar-email';
import { paginaRecuperar } from './pages/auth/recuperar';
import { sinLayout } from './pages/auth/comun';
import { paginaReserva } from './pages/publico/reserva';
import { paginaTurno } from './pages/publico/turno';
import { rutasListaEspera } from './pages/publico/lista-espera';
import { rutasPanel } from './pages/panel/shell';
import { rutasAdmin } from './pages/admin/admin';

/** Landing mínima hasta que se defina la definitiva (design, Migration Plan). */
function landing(): Node {
  return el(
    'section',
    { attrs: { class: 'stack' } },
    el('h1', { text: window.BRAND.name }),
    el('p', { text: window.BRAND.tagline }),
    el(
      'p',
      { attrs: { class: 'row' } },
      el('a', { attrs: { class: 'btn btn--primary', href: '/login' }, text: 'Ingresar' }),
      el('a', { attrs: { class: 'btn btn--secondary', href: '/registro' }, text: 'Registrá tu consultorio' }),
    ),
  );
}

export const rutas: Route[] = [
  { path: '/', layout: layoutPublico, render: landing },
  { path: '/login', layout: sinLayout, render: paginaLogin },
  { path: '/registro', layout: sinLayout, render: paginaRegistro },
  { path: '/verificar-email', layout: sinLayout, render: paginaVerificarEmail },
  { path: '/recuperar', layout: sinLayout, render: paginaRecuperar },
  { path: '/c/:slug', layout: sinLayout, render: paginaReserva },
  { path: '/t/:token', layout: sinLayout, render: paginaTurno },
  ...rutasListaEspera,
  ...rutasPanel,
  ...rutasAdmin,
];
