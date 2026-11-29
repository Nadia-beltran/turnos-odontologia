// Piezas compartidas por las pestañas de Configuración (C-09).
import { api } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alerta, mensajeDe } from '../../../shared/form';
import type { UsuarioActual } from '../../../shared/sesion';

/** Contrato de GET/PUT /api/consultorio (spec clinic-profile de C-08). */
export interface Consultorio {
  nombre: string;
  slug: string;
  emailContacto: string;
  telefono: string | null;
  direccion: string | null;
  zonaHoraria: string;
  estado: string;
  anticipacionMinimaReservaMin: number;
  horizonteReservaDias: number;
  horasRecordatorio: number;
}

export type DatosConsultorio = Pick<Consultorio, 'nombre' | 'slug' | 'emailContacto' | 'telefono' | 'direccion'>;
export type ReglasConsultorio = Pick<Consultorio, 'anticipacionMinimaReservaMin' | 'horizonteReservaDias' | 'horasRecordatorio'>;

/**
 * Estado de la sección (design D3): el último Consultorio recibido es la base de cada PUT,
 * porque la API reemplaza datos y reglas juntos.
 */
export class Contexto {
  private actual: Promise<Consultorio> | null = null;

  constructor(readonly usuario: UsuarioActual) {}

  get puedeEditar(): boolean {
    return this.usuario.rol === 'ODONTOLOGO';
  }

  consultorio(): Promise<Consultorio> {
    if (!this.actual) {
      const pedido = api<Consultorio>('/api/consultorio');
      // Si falla, el próximo pedido (Reintentar) vuelve a la API.
      pedido.catch(() => {
        if (this.actual === pedido) this.actual = null;
      });
      this.actual = pedido;
    }
    return this.actual;
  }

  async guardar(cambios: Partial<DatosConsultorio & ReglasConsultorio>): Promise<Consultorio> {
    const base = await this.consultorio();
    const body = {
      nombre: base.nombre,
      slug: base.slug,
      emailContacto: base.emailContacto,
      telefono: base.telefono,
      direccion: base.direccion,
      anticipacionMinimaReservaMin: base.anticipacionMinimaReservaMin,
      horizonteReservaDias: base.horizonteReservaDias,
      horasRecordatorio: base.horasRecordatorio,
      ...cambios,
    };
    const nuevo = await api<Consultorio>('/api/consultorio', { method: 'PUT', body });
    this.actual = Promise.resolve(nuevo);
    return nuevo;
  }
}

/**
 * Carga los datos de una pestaña con estado de carga, y ante un error muestra el mensaje con
 * "Reintentar" (spec: Carga y error al cargar). `pintar` arma el contenido con los datos.
 */
export function cargable<T>(que: string, cargar: () => Promise<T>, pintar: (datos: T) => Node): HTMLElement {
  const raiz = el('div', { attrs: { class: 'panel-tab' } });
  const intentar = (): void => {
    mount(
      raiz,
      el(
        'div',
        { attrs: { class: 'loading loading--panel', role: 'status' } },
        el('span', { attrs: { class: 'spinner spinner--lg', 'aria-hidden': 'true' } }),
        el('span', { text: `Cargando ${que}…` }),
      ),
    );
    cargar().then(
      (datos) => mount(raiz, pintar(datos)),
      (e: unknown) => {
        const reintentar = el('button', { attrs: { class: 'btn btn--secondary btn--sm', type: 'button' }, text: 'Reintentar', on: { click: intentar } });
        mount(raiz, alerta('danger', `No pudimos cargar ${que}`, mensajeDe(e), el('div', { attrs: { class: 'alert__actions' } }, reintentar)));
      },
    );
  };
  intentar();
  return raiz;
}

/** Confirmación modal con <dialog> nativo (design D6). Resuelve true solo si se elige la acción. */
export function confirmar(titulo: string, texto: string, accion: string): Promise<boolean> {
  return new Promise((resolver) => {
    const tituloId = `dlg-${Math.random().toString(36).slice(2)}`;
    const cerrar = (ok: boolean): void => {
      dialogo.remove();
      resolver(ok);
    };
    const cancelar = el('button', { attrs: { class: 'btn btn--secondary', type: 'button' }, text: 'Cancelar', on: { click: () => cerrar(false) } });
    const dialogo = el(
      'dialog',
      { attrs: { class: 'dialog', 'aria-labelledby': tituloId } },
      el('h2', { attrs: { id: tituloId }, text: titulo }),
      el('p', { attrs: { class: 'muted' }, text: texto }),
      el(
        'div',
        { attrs: { class: 'dialog__acciones' } },
        cancelar,
        el('button', { attrs: { class: 'btn btn--danger', type: 'button' }, text: accion, on: { click: () => cerrar(true) } }),
      ),
    );
    // Escape dispara "cancel" en un <dialog> modal.
    dialogo.addEventListener('cancel', (e) => {
      e.preventDefault();
      cerrar(false);
    });
    document.body.append(dialogo);
    if (typeof dialogo.showModal === 'function') dialogo.showModal();
    else dialogo.setAttribute('open', '');
    cancelar.focus();
  });
}

/** Tarjeta con título y bajada opcional (mismo marcado que los mockups). */
export function tarjeta(tag: 'div' | 'form', titulo: string | null, bajada: string | null, ...hijos: Node[]): HTMLElement {
  const head = titulo || bajada ? el('div', { attrs: { class: 'card__head' } }, titulo ? el('h2', { text: titulo }) : null, bajada ? el('p', { attrs: { class: 'muted' }, text: bajada }) : null) : null;
  return el(tag, { attrs: { class: 'card' } }, head, ...hijos);
}

/** Zona donde una pestaña muestra el resultado de guardar (alertas). */
export function zonaAviso(): HTMLDivElement {
  return el('div', { attrs: { class: 'stack' } });
}

/** Lista de solo lectura para RECEPCION (design D8). */
export function datosLectura(pares: readonly (readonly [string, string])[]): HTMLDListElement {
  return el('dl', { attrs: { class: 'datos-lectura' } }, ...pares.map(([dt, dd]) => el('div', {}, el('dt', { text: dt }), el('dd', { text: dd }))));
}

/** Botón principal de envío de un formulario. */
export function botonEnviar(texto: string): HTMLButtonElement {
  return el('button', { attrs: { class: 'btn btn--primary', type: 'submit' }, text: texto });
}
