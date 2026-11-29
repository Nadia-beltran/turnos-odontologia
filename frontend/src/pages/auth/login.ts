// /login (spec auth-pages: Inicio de sesión, Login con sesión abierta; spec panel-shell: Sesión vencida).
import { api, ApiError } from '../../shared/api';
import { destinoSeguro } from '../../shared/destino';
import { el, mount } from '../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, mensajeDe, validarRequeridos } from '../../shared/form';
import { consultarSesion } from '../../shared/sesion';
import { navegar } from '../../router';
import { cargando, montarSiSigue, paginaAuth } from './comun';

export function paginaLogin(): Node {
  const params = new URLSearchParams(location.search);
  const destino = destinoSeguro(params.get('volver'));
  const { raiz, main } = paginaAuth(cargando('Cargando…'));

  // Además de detectar una sesión abierta, este GET deja la cookie XSRF-TOKEN para el POST.
  consultarSesion().then(
    (usuario) => {
      if (!main.isConnected) return;
      if (usuario) navegar('/panel', { reemplazar: true });
      else montarSiSigue(main, ...formulario(destino, params.get('vencida') === '1'));
    },
    () => montarSiSigue(main, ...formulario(destino, params.get('vencida') === '1')),
  );
  return raiz;
}

function formulario(destino: string, vencida: boolean): Node[] {
  const email = campo({ name: 'email', label: 'Email', type: 'email', autocomplete: 'email', maxlength: 254 });
  const password = campo({ name: 'password', label: 'Contraseña', type: 'password', autocomplete: 'current-password', maxlength: 200 });
  const avisos = el('div', {});
  if (vencida) mount(avisos, alerta('info', 'Tu sesión venció', 'Ingresá de nuevo y te llevamos a donde estabas.'));
  const boton = el('button', { attrs: { class: 'btn btn--primary btn--block', type: 'submit' }, text: 'Ingresar' });
  const form = el('form', {}, avisos, email.wrap, password.wrap, boton);

  alEnviar(form, boton, 'Ingresando…', async () => {
    mount(avisos);
    if (!validarRequeridos([email, password])) {
      enfocarPrimerError([email, password]);
      return;
    }
    try {
      await api('/api/auth/login', { method: 'POST', body: { email: email.input.value.trim(), password: password.input.value } });
      navegar(destino);
    } catch (e) {
      if (e instanceof ApiError && e.status === 400 && erroresDeApi({ email, password }, e)) return;
      const credenciales = e instanceof ApiError && e.status === 401;
      mount(avisos, alerta('danger', 'No pudimos ingresar', credenciales ? 'Email o contraseña incorrectos.' : mensajeDe(e)));
      if (credenciales) {
        password.input.value = '';
        password.input.focus();
      }
    }
  });

  return [
    el('h1', { text: 'Ingresá a tu consultorio' }),
    el('p', { attrs: { class: 'muted' }, text: 'Con el email y la contraseña de tu cuenta.' }),
    form,
    el(
      'div',
      { attrs: { class: 'auth-card__links' } },
      el('a', { attrs: { href: '/recuperar' }, text: 'Olvidé mi contraseña' }),
      el('span', { attrs: { class: 'muted' } }, '¿Todavía no tenés cuenta? ', el('a', { attrs: { href: '/registro' }, text: 'Registrá tu consultorio' })),
    ),
  ];
}
