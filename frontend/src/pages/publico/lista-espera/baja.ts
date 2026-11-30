// /lista-espera/baja/:token (C-18, US-052): salir de la lista con el link del email de inscripción o de una oferta.
// Pide confirmación con un botón: abrir el link no da de baja, porque algunos correos abren los links solos.
import type { Params } from '../../../router';
import { api, ApiError } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alerta, mensajeDe, ocupar } from '../../../shared/form';
import { encabezadoMarca, marco, montar, pila } from '../comun';

export function paginaBaja(params: Params): Node {
  const token = params['token'] ?? '';
  const p = marco(encabezadoMarca());
  const avisos = el('div', { attrs: { class: 'stack', 'aria-live': 'polite' } });
  const salir: HTMLButtonElement = el('button', { attrs: { class: 'btn btn--primary btn--block', type: 'button' }, text: 'Salir de la lista de espera' });

  salir.addEventListener('click', () => {
    avisos.replaceChildren();
    const restaurar = ocupar(salir, 'Saliendo…');
    api(`/api/public/lista-espera/baja/${encodeURIComponent(token)}`, { method: 'POST' }).then(
      () =>
        montar(
          p,
          el('h1', { text: 'Listo, saliste de la lista' }),
          el('p', { attrs: { class: 'muted' }, text: 'No te vamos a mandar más avisos de turnos liberados. Si cambiás de idea, podés volver a anotarte desde la página del consultorio.' }),
        ),
      (e: unknown) => {
        if (e instanceof ApiError && e.status === 404) {
          return montar(
            p,
            el('h1', { text: 'Este link no es válido' }),
            el('p', { attrs: { class: 'muted' }, text: 'Puede que esté incompleto o que ya no estés en la lista. Revisá el último email que te mandamos.' }),
          );
        }
        restaurar();
        avisos.append(alerta('danger', 'No pudimos sacarte de la lista', mensajeDe(e)));
      },
    );
  });

  // Primer pintado con mount: montar() solo actúa con la página ya en pantalla (design D2 de C-16).
  mount(
    p.main,
    el('h1', { text: '¿Salir de la lista de espera?' }),
    el('p', { attrs: { class: 'muted' }, text: 'Si salís, no te vamos a avisar cuando se libere un turno. Los turnos que ya tengas reservados no cambian.' }),
    avisos,
    pila(salir),
  );
  return p.raiz;
}
