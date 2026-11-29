// /verificar-email?token= (spec auth-pages: Verificación del email desde el link).
import { api, ApiError } from '../../shared/api';
import { el } from '../../shared/dom';
import { alerta, mensajeDe } from '../../shared/form';
import { cargando, enlaceBoton, esTokenVencido, montarSiSigue, paginaAuth, resultado, tomarToken } from './comun';

export function paginaVerificarEmail(): Node {
  const token = tomarToken(); // se quita de la URL antes de cualquier request (design D8)
  const { raiz, main } = paginaAuth();
  if (token === null) main.replaceChildren(invalido());
  else verificar(main, token);
  return raiz;
}

function verificar(main: HTMLElement, token: string): void {
  main.replaceChildren(cargando('Verificando tu email…'));
  api('/api/auth/verificar-email', { method: 'POST', body: { token } }).then(
    () =>
      montarSiSigue(
        main,
        resultado('ok', 'Tu email quedó verificado', 'Tu consultorio ya está activo y tus pacientes pueden reservar online.', enlaceBoton('/panel', 'Ir al panel')),
      ),
    (e: unknown) => {
      if (e instanceof ApiError && e.status === 400) {
        montarSiSigue(
          main,
          esTokenVencido(e.type)
            ? resultado(
                'warn',
                'Este link venció',
                'Los links de verificación duran 48 horas. Ingresá a tu panel y pedí uno nuevo desde el aviso de arriba.',
                enlaceBoton('/panel', 'Ingresar para pedir otro link'),
              )
            : invalido(),
        );
        return;
      }
      const reintentar = el('button', { attrs: { class: 'btn btn--secondary btn--sm', type: 'button' }, text: 'Probar de nuevo', on: { click: () => verificar(main, token) } });
      montarSiSigue(main, el('h1', { text: 'Verificá tu email' }), alerta('danger', 'No pudimos verificar tu email', mensajeDe(e), reintentar));
    },
  );
}

function invalido(): Node {
  return resultado(
    'error',
    'Este link no es válido',
    'Puede que ya lo hayas usado o que esté incompleto. Si tu email ya está verificado, podés ingresar normalmente.',
    enlaceBoton('/login', 'Ir a ingresar', 'secondary'),
  );
}
