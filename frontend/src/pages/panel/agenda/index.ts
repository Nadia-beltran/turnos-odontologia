// Sección /panel/agenda (C-13, US-020 a US-023): vistas Día y Semana, carga de turnos,
// cancelar, reprogramar y registrar asistencia. La vista y la fecha quedan en la URL (?vista=&fecha=).
import { api } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alerta, mensajeDe } from '../../../shared/form';
import type { UsuarioActual } from '../../../shared/sesion';
import type { Bloqueo } from '../configuracion/bloqueos';
import type { Consultorio } from '../configuracion/comun';
import type { Franja } from '../configuracion/horarios';
import type { Prestacion } from '../configuracion/prestaciones';
import { abrirDetalle, type Resultado } from './detalle';
import { hoyEn, lunesDe, sumarDias, tituloDia, tituloSemana } from './fechas';
import { grilla, type OfertaGrilla } from './grilla';
import { aLocal, type ListaEspera } from '../lista-espera/tipos';
import { abrirNuevoTurno } from './nuevo-turno';
import { nombreCompleto, type TurnoAgenda } from './tipos';

type Vista = 'dia' | 'semana';

interface Base {
  zona: string;
  horarios: Franja[];
  prestaciones: Prestacion[];
  bloqueos: Bloqueo[];
  /** Horarios liberados y ofrecidos a la lista de espera (C-18), en hora del consultorio. */
  ofertas: OfertaGrilla[];
}

const ZONA_POR_DEFECTO = 'America/Argentina/Buenos_Aires';
const FECHA = /^\d{4}-\d{2}-\d{2}$/;

/** Días que muestra la vista para `fecha`. */
export function diasDe(vista: Vista, fecha: string): string[] {
  if (vista === 'dia') return [fecha];
  const lunes = lunesDe(fecha);
  return Array.from({ length: 7 }, (_, i) => sumarDias(lunes, i));
}

export function pantallaAgenda(_usuario: UsuarioActual): HTMLElement {
  const contenido = el('div');
  const nuevo = el('button', { attrs: { class: 'btn btn--primary', type: 'button', disabled: '' }, text: '+ Nuevo turno' });
  const raiz = el('section', { attrs: { class: 'agenda-page' } }, el('div', { attrs: { class: 'page-head' } }, el('h1', { text: 'Agenda' }), nuevo), contenido);

  const cargar = (): void => {
    mount(contenido, cargando('la agenda'));
    // La zona sale del consultorio; si no se puede leer se usa la por defecto (KB 04).
    Promise.all([
      api<Consultorio>('/api/consultorio').then((c) => c.zonaHoraria, () => ZONA_POR_DEFECTO),
      api<Franja[]>('/api/consultorio/horarios'),
      api<Prestacion[]>('/api/prestaciones'),
      // shortcut: GET /api/bloqueos no filtra por rango; se piden todos una vez y se recortan por día en la grilla.
      api<Bloqueo[]>('/api/bloqueos'),
      // Si la lista de espera no responde, la agenda se ve igual, sin las ofertas.
      // shortcut: se leen al abrir la agenda; no se actualizan solas (sin tiempo real en v1).
      api<ListaEspera>('/api/lista-espera').then((l) => l.ofertas.filter((o) => o.estado === 'ABIERTA'), () => []),
    ]).then(
      ([zona, horarios, prestaciones, bloqueos, abiertas]) =>
        agenda(contenido, nuevo, {
          zona,
          horarios,
          prestaciones,
          bloqueos,
          ofertas: abiertas.map((o) => ({ inicio: aLocal(o.inicio, zona), fin: aLocal(o.fin, zona), prestacion: o.prestacion, envios: o.envios })),
        }),
      (e: unknown) => mount(contenido, errorAlCargar('la agenda', e, cargar)),
    );
  };
  cargar();
  return raiz;
}

function agenda(contenido: HTMLElement, nuevo: HTMLButtonElement, base: Base): void {
  const hoy = hoyEn(base.zona);
  const params = new URLSearchParams(location.search);
  let vista: Vista = params.get('vista') === 'semana' ? 'semana' : 'dia';
  const pedida = params.get('fecha') ?? '';
  let fecha = FECHA.test(pedida) ? pedida : hoy;

  const titulo = el('h2', { attrs: { class: 'agenda-toolbar__titulo', 'aria-live': 'polite' } });
  const resumen = el('p', { attrs: { class: 'small muted agenda-toolbar__resumen' } });
  const botonVista = (v: Vista, texto: string): HTMLButtonElement =>
    el('button', { attrs: { type: 'button', 'aria-pressed': 'false', 'data-vista': v }, text: texto, on: { click: () => ir(v, fecha) } });
  const vistas = [botonVista('dia', 'Día'), botonVista('semana', 'Semana')];
  const paso = (): number => (vista === 'dia' ? 1 : 7);
  const navegacion = el(
    'div',
    { attrs: { class: 'row agenda-toolbar__nav' } },
    el('button', { attrs: { class: 'btn btn--secondary btn--sm', type: 'button' }, text: 'Hoy', on: { click: () => ir(vista, hoy) } }),
    el('button', { attrs: { class: 'btn btn--secondary btn--sm', type: 'button', 'aria-label': 'Anterior' }, text: '‹', on: { click: () => ir(vista, sumarDias(fecha, -paso())) } }),
    el('button', { attrs: { class: 'btn btn--secondary btn--sm', type: 'button', 'aria-label': 'Siguiente' }, text: '›', on: { click: () => ir(vista, sumarDias(fecha, paso())) } }),
  );
  const toolbar = el(
    'div',
    { attrs: { class: 'agenda-toolbar' } },
    el('div', { attrs: { class: 'agenda-toolbar__izq' } }, navegacion, el('div', {}, titulo, resumen)),
    el('div', { attrs: { class: 'segmented', role: 'group', 'aria-label': 'Vista' } }, ...vistas),
  );
  const aviso = el('div', { attrs: { class: 'stack agenda-avisos' } });
  const pendientes = el('div');
  const zona = el('div');
  mount(contenido, el('div', { attrs: { class: 'stack' } }, aviso, toolbar, pendientes, zona, leyenda()));

  let pedido = 0;
  const pintar = (): void => {
    const dias = diasDe(vista, fecha);
    titulo.textContent = vista === 'dia' ? tituloDia(fecha) : `Semana del ${tituloSemana(dias[0] ?? fecha)}`;
    vistas.forEach((b) => b.setAttribute('aria-pressed', String(b.dataset['vista'] === vista)));
    const url = new URL(location.href);
    url.searchParams.set('vista', vista);
    url.searchParams.set('fecha', fecha);
    history.replaceState(history.state, '', url.pathname + url.search + url.hash);

    const n = ++pedido;
    resumen.textContent = '';
    pendientes.replaceChildren();
    mount(zona, cargando(vista === 'dia' ? 'el día' : 'la semana'));
    api<TurnoAgenda[]>(`/api/agenda?desde=${dias[0]}&hasta=${dias[dias.length - 1]}`).then(
      (turnos) => {
        if (n !== pedido) return; // llegó tarde: el usuario ya cambió de día
        const cant = turnos.length;
        resumen.textContent = cant === 0 ? 'Sin turnos' : `${cant} ${cant === 1 ? 'turno' : 'turnos'}`;
        const sinRegistrar = turnos.filter((t) => t.pendienteRegistrar).length;
        if (sinRegistrar > 0) {
          pendientes.append(
            alerta(
              'warning',
              `${sinRegistrar} ${sinRegistrar === 1 ? 'turno pendiente' : 'turnos pendientes'} de registrar`,
              'Marcá si los pacientes asistieron para medir tu ausentismo. Tocá el turno para registrarlo.',
            ),
          );
        }
        mount(
          zona,
          grilla({
            dias,
            turnos,
            bloqueos: base.bloqueos,
            ofertas: base.ofertas,
            horarios: base.horarios,
            hoy,
            alAbrir: (t) => abrirDetalle(t, alCambiar),
            ...(vista === 'semana' ? { alElegirDia: (d: string) => ir('dia', d) } : {}),
          }),
        );
      },
      (e: unknown) => {
        if (n === pedido) mount(zona, errorAlCargar(vista === 'dia' ? 'el día' : 'la semana', e, pintar));
      },
    );
  };

  const ir = (v: Vista, f: string): void => {
    vista = v;
    fecha = f;
    pintar();
  };

  const alCambiar = (r: Resultado): void => {
    aviso.replaceChildren(alerta('success', r.titulo, r.texto));
    if (r.fecha && !diasDe(vista, fecha).includes(r.fecha)) ir(vista, r.fecha);
    else pintar();
  };

  nuevo.disabled = false;
  nuevo.onclick = () =>
    abrirNuevoTurno({
      prestaciones: base.prestaciones,
      fecha: fecha < hoy ? hoy : fecha,
      alCrear: (t, p) =>
        alCambiar({
          titulo: t.esSobreturno ? 'Sobreturno cargado' : 'Turno cargado',
          texto: `Le enviamos a ${nombreCompleto(p)} la confirmación con su link para gestionar el turno.`,
          fecha: t.inicio.slice(0, 10),
        }),
    });

  pintar();
}

function leyenda(): HTMLElement {
  const items: readonly [string, string][] = [
    ['reservado', 'Sin confirmar'],
    ['confirmado', 'Confirmado'],
    ['atendido', 'Atendido'],
    ['ausente', 'Ausente'],
    ['pendiente', 'Pendiente de registrar'],
    ['sobreturno', 'Sobreturno'],
    ['oferta', 'Liberado y ofrecido'],
    ['bloqueo', 'Bloqueo o feriado'],
    ['fuera', 'Fuera de horario'],
  ];
  return el(
    'ul',
    { attrs: { class: 'agenda-leyenda', 'aria-label': 'Referencias' } },
    ...items.map(([clase, texto]) => el('li', {}, el('i', { attrs: { class: `agenda-leyenda__${clase}`, 'aria-hidden': 'true' } }), texto)),
  );
}

export function cargando(que: string): HTMLElement {
  return el(
    'div',
    { attrs: { class: 'loading loading--panel', role: 'status' } },
    el('span', { attrs: { class: 'spinner spinner--lg', 'aria-hidden': 'true' } }),
    el('span', { text: `Cargando ${que}…` }),
  );
}

export function errorAlCargar(que: string, e: unknown, reintentar: () => void): HTMLElement {
  const boton = el('button', { attrs: { class: 'btn btn--secondary btn--sm', type: 'button' }, text: 'Reintentar', on: { click: reintentar } });
  return alerta('danger', `No pudimos cargar ${que}`, mensajeDe(e), el('div', { attrs: { class: 'alert__actions' } }, boton));
}
