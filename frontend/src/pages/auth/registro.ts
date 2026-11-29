// /registro (spec auth-pages: Registro del consultorio, Errores por campo del servidor).
import { api, ApiError } from '../../shared/api';
import { el, mount } from '../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, marcarError, mensajeDe, validarRequeridos } from '../../shared/form';
import { consultarSesion } from '../../shared/sesion';
import { navegar } from '../../router';
import { cargando, enlaceBoton, montarSiSigue, paginaAuth, resultado } from './comun';

const MIN_PASSWORD = 10; // RN-AU-04

export function paginaRegistro(): Node {
  const { raiz, main } = paginaAuth(cargando('Cargando…'));
  consultarSesion().then(
    (usuario) => {
      if (!main.isConnected) return;
      if (usuario) navegar('/panel', { reemplazar: true });
      else montarSiSigue(main, ...formulario(main));
    },
    () => montarSiSigue(main, ...formulario(main)),
  );
  return raiz;
}

function formulario(main: HTMLElement): Node[] {
  const campos = {
    nombreConsultorio: campo({
      name: 'nombreConsultorio',
      label: 'Nombre del consultorio',
      autocomplete: 'organization',
      maxlength: 120,
      hint: 'Así lo van a ver tus pacientes. Lo podés cambiar después.',
    }),
    nombre: campo({ name: 'nombre', label: 'Tu nombre', autocomplete: 'name', maxlength: 120 }),
    email: campo({ name: 'email', label: 'Email', type: 'email', autocomplete: 'email', maxlength: 254 }),
    password: campo({ name: 'password', label: 'Contraseña', type: 'password', autocomplete: 'new-password', hint: 'Al menos 10 caracteres.' }),
  };
  const lista = Object.values(campos);
  const avisos = el('div', {});
  const boton = el('button', { attrs: { class: 'btn btn--primary btn--block', type: 'submit' }, text: 'Crear mi cuenta' });
  const form = el('form', {}, avisos, ...lista.map((c) => c.wrap), boton);

  alEnviar(form, boton, 'Creando tu cuenta…', async () => {
    mount(avisos);
    const completos = validarRequeridos(lista);
    if (campos.password.input.value !== '' && campos.password.input.value.length < MIN_PASSWORD) {
      marcarError(campos.password, 'Usá al menos 10 caracteres.');
    }
    if (!completos || campos.password.input.getAttribute('aria-invalid') === 'true') {
      enfocarPrimerError(lista);
      return;
    }
    try {
      await api('/api/auth/registro', {
        method: 'POST',
        body: {
          nombreConsultorio: campos.nombreConsultorio.input.value.trim(),
          nombre: campos.nombre.input.value.trim(),
          email: campos.email.input.value.trim(),
          password: campos.password.input.value,
        },
      });
      // Mismo mensaje exista o no la cuenta (US-001).
      montarSiSigue(
        main,
        resultado(
          'mail',
          'Revisá tu email',
          'Si el email es correcto, te enviamos un link para verificar tu cuenta. Vence en 48 horas.',
          enlaceBoton('/login', 'Ir a ingresar'),
          el('p', { attrs: { class: 'small muted' }, text: '¿No llegó? Revisá la carpeta de spam. Desde el panel podés pedir un link nuevo.' }),
        ),
      );
    } catch (e) {
      campos.password.input.value = '';
      if (e instanceof ApiError && e.status === 400 && erroresDeApi(campos, e)) return;
      mount(avisos, alerta('danger', 'No pudimos crear tu cuenta', mensajeDe(e)));
    }
  });

  return [
    el('h1', { text: 'Registrá tu consultorio' }),
    el('p', { attrs: { class: 'muted' }, text: 'Plan gratuito, sin tarjeta. Tus pacientes van a poder reservar online apenas verifiques tu email.' }),
    form,
    el('div', { attrs: { class: 'auth-card__links' } }, el('span', { attrs: { class: 'muted' } }, '¿Ya tenés cuenta? ', el('a', { attrs: { href: '/login' }, text: 'Ingresá' }))),
  ];
}
