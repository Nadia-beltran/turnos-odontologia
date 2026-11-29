// /recuperar y /recuperar?token= (spec auth-pages: Pedido de recuperación, Restablecimiento desde el link).
import { api, ApiError } from '../../shared/api';
import { el, mount } from '../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, marcarError, mensajeDe, validarRequeridos } from '../../shared/form';
import { enlaceBoton, montarSiSigue, paginaAuth, resultado, tomarToken } from './comun';

const MIN_PASSWORD = 10; // RN-AU-04

export function paginaRecuperar(): Node {
  const token = tomarToken(); // se quita de la URL antes de cualquier request (design D8)
  const { raiz, main } = paginaAuth();
  main.replaceChildren(...(token === null ? pedido(main) : restablecer(main, token)));
  return raiz;
}

function pedido(main: HTMLElement): Node[] {
  const email = campo({ name: 'email', label: 'Email de tu cuenta', type: 'email', autocomplete: 'email', maxlength: 254 });
  const avisos = el('div', {});
  const boton = el('button', { attrs: { class: 'btn btn--primary btn--block', type: 'submit' }, text: 'Enviar link' });
  const form = el('form', {}, avisos, email.wrap, boton);

  alEnviar(form, boton, 'Enviando…', async () => {
    mount(avisos);
    if (!validarRequeridos([email])) {
      email.input.focus();
      return;
    }
    try {
      await api('/api/auth/recuperar', { method: 'POST', body: { email: email.input.value.trim() } });
      // Mismo mensaje exista o no la cuenta (US-004).
      montarSiSigue(
        main,
        resultado(
          'mail',
          'Revisá tu email',
          'Si existe una cuenta con ese email, te llega un link para crear una contraseña nueva. Vale por 1 hora y sirve una sola vez.',
          enlaceBoton('/login', 'Volver a ingresar', 'secondary'),
        ),
      );
    } catch (e) {
      if (e instanceof ApiError && e.status === 400 && erroresDeApi({ email }, e)) return;
      mount(avisos, alerta('danger', 'No pudimos enviar el link', mensajeDe(e)));
    }
  });

  return [
    el('h1', { text: 'Recuperá tu contraseña' }),
    el('p', { attrs: { class: 'muted' }, text: 'Te enviamos un link para crear una nueva.' }),
    form,
    el('div', { attrs: { class: 'auth-card__links' } }, el('a', { attrs: { href: '/login' }, text: 'Volver a ingresar' })),
  ];
}

function restablecer(main: HTMLElement, token: string): Node[] {
  const password = campo({ name: 'password', label: 'Contraseña nueva', type: 'password', autocomplete: 'new-password', hint: 'Al menos 10 caracteres.' });
  const confirmacion = campo({ name: 'confirmacion', label: 'Repetí la contraseña', type: 'password', autocomplete: 'new-password' });
  const lista = [password, confirmacion];
  const avisos = el('div', {});
  const boton = el('button', { attrs: { class: 'btn btn--primary btn--block', type: 'submit' }, text: 'Guardar contraseña' });
  const form = el('form', {}, avisos, password.wrap, confirmacion.wrap, boton);

  alEnviar(form, boton, 'Guardando…', async () => {
    mount(avisos);
    validarRequeridos(lista);
    const nueva = password.input.value;
    if (nueva !== '' && nueva.length < MIN_PASSWORD) marcarError(password, 'Usá al menos 10 caracteres.');
    if (confirmacion.input.value !== '' && confirmacion.input.value !== nueva) marcarError(confirmacion, 'Las contraseñas no coinciden.');
    if (enfocarPrimerError(lista)) return;
    try {
      await api('/api/auth/restablecer', { method: 'POST', body: { token, password: nueva } });
      montarSiSigue(main, resultado('ok', 'Listo, cambiaste tu contraseña', 'Ya podés ingresar con la contraseña nueva.', enlaceBoton('/login', 'Ingresar')));
    } catch (e) {
      if (e instanceof ApiError && e.status === 400 && erroresDeApi({ password }, e)) return;
      if (e instanceof ApiError && e.status === 400) {
        montarSiSigue(
          main,
          resultado('warn', 'Este link ya no sirve', 'Venció (dura 1 hora) o ya se usó. Pedí uno nuevo y usalo apenas te llegue.', enlaceBoton('/recuperar', 'Pedir otro link')),
        );
        return;
      }
      mount(avisos, alerta('danger', 'No pudimos guardar la contraseña', mensajeDe(e)));
    }
  });

  return [el('h1', { text: 'Creá una contraseña nueva' }), form];
}
