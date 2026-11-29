// Pestaña "Prestaciones" (spec clinic-settings-pages: listado, alta, edición, desactivar y reactivar).
import { api, ApiError } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, marcarError, mensajeDe, ocupar, validarRequeridos } from '../../../shared/form';
import { botonEnviar, cargable, confirmar, tarjeta, zonaAviso, type Contexto } from './comun';

/** Contrato de /api/prestaciones (spec treatment-catalog). */
export interface Prestacion {
  id: string;
  nombre: string;
  duracionMin: number;
  reservableOnline: boolean;
  activa: boolean;
}

export const ERROR_DURACION = 'Usá un valor de 5 a 480, en múltiplos de 5.';

export function duracionValida(texto: string): boolean {
  const n = Number(texto);
  return texto.trim() !== '' && Number.isInteger(n) && n >= 5 && n <= 480 && n % 5 === 0;
}

export function pestañaPrestaciones(ctx: Contexto): HTMLElement {
  const raiz = el('div', { attrs: { class: 'panel-tab' } });
  const recargar = (): void => mount(raiz, cargable('las prestaciones', () => api<Prestacion[]>('/api/prestaciones'), (lista) => vista(ctx, lista, recargar)));
  recargar();
  return raiz;
}

function vista(ctx: Contexto, lista: Prestacion[], recargar: () => void): HTMLElement {
  const aviso = zonaAviso();
  const zonaForm = el('div');
  const abrirForm = (p: Prestacion | null): void => {
    aviso.replaceChildren();
    mount(zonaForm, formulario(p, () => zonaForm.replaceChildren(), recargar));
    zonaForm.querySelector('input')?.focus();
  };
  const acciones = (p: Prestacion): HTMLElement => {
    const editar = el('button', { attrs: { class: 'btn btn--ghost btn--sm', type: 'button', 'aria-label': `Editar ${p.nombre}` }, text: 'Editar', on: { click: () => abrirForm(p) } });
    const cambiar: HTMLButtonElement = p.activa
      ? el('button', {
          attrs: { class: 'btn btn--ghost-danger btn--sm', type: 'button', 'aria-label': `Desactivar ${p.nombre}` },
          text: 'Desactivar',
          on: {
            click: () =>
              void confirmar(
                `¿Desactivar ${p.nombre}?`,
                'Deja de ofrecerse para turnos nuevos. Los turnos ya reservados con esta prestación no cambian. Podés reactivarla cuando quieras.',
                'Desactivar',
              ).then((ok) => ok && ejecutar(cambiar, 'Desactivando…', api(`/api/prestaciones/${p.id}`, { method: 'DELETE' }))),
          },
        })
      : el('button', {
          attrs: { class: 'btn btn--secondary btn--sm', type: 'button', 'aria-label': `Reactivar ${p.nombre}` },
          text: 'Reactivar',
          on: {
            click: () =>
              ejecutar(
                cambiar,
                'Reactivando…',
                api(`/api/prestaciones/${p.id}`, {
                  method: 'PUT',
                  body: { nombre: p.nombre, duracionMin: p.duracionMin, reservableOnline: p.reservableOnline, activa: true },
                }),
              ),
          },
        });
    return el('td', { attrs: { class: 'table__acciones' } }, editar, cambiar);
  };
  const ejecutar = (boton: HTMLButtonElement, carga: string, pedido: Promise<unknown>): void => {
    const restaurar = ocupar(boton, carga);
    pedido.then(recargar, (e: unknown) => {
      restaurar();
      aviso.replaceChildren(alerta('danger', 'No pudimos cambiar la prestación', mensajeDe(e)));
    });
  };

  const filas = lista.map((p) =>
    el(
      'tr',
      { attrs: p.activa ? {} : { class: 'is-inactiva' } },
      el('td', { text: p.nombre }),
      el('td', { attrs: { class: 'num', 'data-label': 'Duración' }, text: `${p.duracionMin} min` }),
      el('td', { attrs: { 'data-label': 'Reserva online' } }, el('span', { attrs: { class: `chip chip--${p.reservableOnline ? 'si' : 'no'}` }, text: p.reservableOnline ? 'Sí' : 'No' })),
      el('td', { attrs: { 'data-label': 'Estado' } }, p.activa ? 'Activa' : el('span', { attrs: { class: 'chip chip--inactiva' }, text: 'Inactiva' })),
      ctx.puedeEditar ? acciones(p) : null,
    ),
  );
  const tabla =
    lista.length === 0
      ? el('div', { attrs: { class: 'empty-state' } }, el('h2', { text: 'Todavía no hay prestaciones' }), el('p', { attrs: { class: 'muted' }, text: 'Creá la primera para que se puedan reservar turnos.' }))
      : el(
          'div',
          { attrs: { class: 'table-wrap' } },
          el(
            'table',
            { attrs: { class: 'table table--cards' } },
            el('caption', { attrs: { class: 'sr-only' }, text: 'Prestaciones del consultorio' }),
            el(
              'thead',
              {},
              el(
                'tr',
                {},
                ...['Prestación', 'Duración', 'Reserva online', 'Estado'].map((t) => el('th', { attrs: { scope: 'col' }, text: t })),
                ctx.puedeEditar ? el('th', { attrs: { scope: 'col' } }, el('span', { attrs: { class: 'sr-only' }, text: 'Acciones' })) : null,
              ),
            ),
            el('tbody', {}, ...filas),
          ),
        );

  return el(
    'div',
    { attrs: { class: 'panel-tab' } },
    el('p', { attrs: { class: 'muted' }, text: 'La duración define cuánto ocupa cada turno. Desactivar una prestación no cambia los turnos ya reservados.' }),
    ctx.puedeEditar
      ? el('div', { attrs: { class: 'row' } }, el('button', { attrs: { class: 'btn btn--primary', type: 'button' }, text: '+ Nueva prestación', on: { click: () => abrirForm(null) } }))
      : null,
    zonaForm,
    aviso,
    tabla,
  );
}

function formulario(p: Prestacion | null, cerrar: () => void, guardada: () => void): HTMLElement {
  const nombre = campo({ name: 'nombre', label: 'Nombre', maxlength: 80 });
  const duracionMin = campo({ name: 'duracionMin', label: 'Duración (minutos)', type: 'number', attrs: { inputmode: 'numeric', min: '5', max: '480', step: '5' } });
  const reservable = el('input', { attrs: { type: 'checkbox', name: 'reservableOnline' } });
  nombre.input.value = p?.nombre ?? '';
  duracionMin.input.value = p ? String(p.duracionMin) : '30';
  reservable.checked = p?.reservableOnline ?? true;

  const aviso = zonaAviso();
  const boton = botonEnviar(p ? 'Guardar prestación' : 'Crear prestación');
  const cancelar = el('button', { attrs: { class: 'btn btn--secondary', type: 'button' }, text: 'Cancelar', on: { click: cerrar } });
  const form = tarjeta(
    'form',
    p ? 'Editar prestación' : 'Nueva prestación',
    null,
    el(
      'div',
      { attrs: { class: 'form-grid form-grid--2' } },
      nombre.wrap,
      duracionMin.wrap,
      el('label', { attrs: { class: 'check field--wide' } }, reservable, 'Se puede reservar online'),
    ),
    el('div', { attrs: { class: 'form-actions' } }, boton, cancelar),
    aviso,
  ) as HTMLFormElement;

  alEnviar(form, boton, 'Guardando…', async () => {
    aviso.replaceChildren();
    validarRequeridos([nombre]);
    marcarError(duracionMin, duracionValida(duracionMin.input.value) ? null : ERROR_DURACION);
    if (enfocarPrimerError([nombre, duracionMin])) return;
    // En la edición, activa nulo conserva el estado (PrestacionRequest de C-08).
    const body = { nombre: nombre.input.value.trim(), duracionMin: Number(duracionMin.input.value), reservableOnline: reservable.checked, activa: null };
    try {
      await (p ? api(`/api/prestaciones/${p.id}`, { method: 'PUT', body }) : api('/api/prestaciones', { method: 'POST', body }));
      guardada();
    } catch (e) {
      if (e instanceof ApiError && e.status === 409) {
        marcarError(nombre, 'Ya tenés una prestación con ese nombre.');
        nombre.input.focus();
      } else if (!(e instanceof ApiError && e.status === 400 && erroresDeApi({ nombre, duracionMin }, e))) {
        aviso.append(alerta('danger', 'No pudimos guardar la prestación', mensajeDe(e)));
      }
    }
  });
  return form;
}
