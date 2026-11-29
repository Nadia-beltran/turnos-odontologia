// Pestaña "Bloqueos" (spec clinic-settings-pages: listado, alta con turnos afectados y eliminación; RN-AG-06).
import { api, ApiError } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, marcarError, mensajeDe, ocupar, validarRequeridos } from '../../../shared/form';
import { botonEnviar, cargable, confirmar, tarjeta, zonaAviso, type Contexto } from './comun';

type TipoBloqueo = 'FERIADO' | 'VACACIONES' | 'OTRO';

/** Contrato de /api/bloqueos (spec schedule-blocks): instantes con el desplazamiento del consultorio. */
export interface Bloqueo {
  id: string;
  inicio: string;
  fin: string;
  tipo: TipoBloqueo;
  motivo: string | null;
}

interface TurnoAfectado {
  id: string;
  /** Instante en UTC. */
  inicio: string;
  paciente: string;
  prestacion: string;
}

interface BloqueoCreado {
  bloqueo: Bloqueo;
  turnosAfectados: TurnoAfectado[];
}

const TIPOS: Record<TipoBloqueo, string> = { FERIADO: 'Feriado', VACACIONES: 'Vacaciones', OTRO: 'Otro' };

/**
 * "2026-12-25T00:00:00-03:00" → "25/12/2026 00:00" tomando la hora tal cual viene: la API ya la
 * entrega en la zona del consultorio, así que no se convierte a la del navegador (design D5).
 */
export function fechaLocal(iso: string): string {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso);
  return m ? `${m[3]}/${m[2]}/${m[1]} ${m[4]}:${m[5]}` : iso;
}

/** Instante UTC → "Jue 31/12/2026 10:30" en la zona del consultorio (design D5). */
export function instanteEnZona(iso: string, zona: string): string {
  const partes = new Intl.DateTimeFormat('es-AR', {
    timeZone: zona,
    weekday: 'short',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(new Date(iso));
  const p = (t: Intl.DateTimeFormatPartTypes): string => partes.find((x) => x.type === t)?.value ?? '';
  const dia = p('weekday').replace('.', '');
  return `${dia.charAt(0).toUpperCase()}${dia.slice(1)} ${p('day')}/${p('month')}/${p('year')} ${p('hour')}:${p('minute')}`;
}

export function pestañaBloqueos(ctx: Contexto): HTMLElement {
  const aviso = zonaAviso();
  const lista = el('div');
  const recargar = (): void => mount(lista, cargable('los bloqueos', () => api<Bloqueo[]>('/api/bloqueos'), (b) => tabla(b, aviso, recargar)));
  recargar();
  return el('div', { attrs: { class: 'panel-tab' } }, formulario(ctx, aviso, recargar), aviso, lista);
}

function formulario(ctx: Contexto, aviso: HTMLElement, creado: () => void): HTMLElement {
  const tipo = el('select', { attrs: { class: 'input select', name: 'tipo', id: 'bloqueo-tipo' } }, ...Object.entries(TIPOS).map(([v, t]) => el('option', { attrs: { value: v }, text: t })));
  const desde = campo({ name: 'inicio', label: 'Desde', type: 'datetime-local' });
  const hasta = campo({ name: 'fin', label: 'Hasta', type: 'datetime-local' });
  const motivo = campo({ name: 'motivo', label: 'Motivo (opcional)', maxlength: 120, hint: 'Hasta 120 caracteres. Solo lo ve el consultorio.' });
  motivo.wrap.style.gridColumn = '1 / -1';

  const boton = botonEnviar('Crear bloqueo');
  const form = tarjeta(
    'form',
    'Nuevo bloqueo',
    'En un bloqueo no se ofrecen turnos online. Si ya hay turnos en ese rango, te los mostramos para que decidas: no se cancelan solos.',
    el(
      'div',
      { attrs: { class: 'form-grid form-grid--3' } },
      el('div', { attrs: { class: 'field' } }, el('label', { attrs: { for: 'bloqueo-tipo' }, text: 'Tipo' }), tipo),
      desde.wrap,
      hasta.wrap,
      motivo.wrap,
    ),
    el('div', { attrs: { class: 'form-actions' } }, boton),
  ) as HTMLFormElement;

  alEnviar(form, boton, 'Creando…', async () => {
    aviso.replaceChildren();
    validarRequeridos([desde, hasta]);
    // datetime-local da "YYYY-MM-DDTHH:MM": se compara como texto y se envía sin desplazamiento (design D5).
    if (desde.input.value && hasta.input.value && hasta.input.value <= desde.input.value) {
      marcarError(hasta, 'El fin tiene que ser posterior al inicio.');
    }
    if (enfocarPrimerError([desde, hasta])) return;
    try {
      const r = await api<BloqueoCreado>('/api/bloqueos', {
        method: 'POST',
        body: { tipo: tipo.value, inicio: desde.input.value, fin: hasta.input.value, motivo: motivo.input.value.trim() || null },
      });
      desde.input.value = '';
      hasta.input.value = '';
      motivo.input.value = '';
      aviso.append(await resultado(ctx, r.turnosAfectados));
      creado();
    } catch (e) {
      if (!(e instanceof ApiError && e.status === 400 && erroresDeApi({ inicio: desde, fin: hasta, motivo }, e))) {
        aviso.append(alerta('danger', 'No pudimos crear el bloqueo', mensajeDe(e)));
      }
    }
  });
  return form;
}

async function resultado(ctx: Contexto, afectados: TurnoAfectado[]): Promise<HTMLElement> {
  if (afectados.length === 0) return alerta('success', 'Bloqueo creado.', 'No había turnos en ese rango.');
  // La zona del consultorio sale de GET /api/consultorio; si no se pudo leer, se usa la por defecto (KB 04).
  const zona = await ctx.consultorio().then(
    (c) => c.zonaHoraria,
    () => 'America/Argentina/Buenos_Aires',
  );
  const n = afectados.length;
  return alerta(
    'warning',
    `Bloqueo creado. Hay ${n} ${n === 1 ? 'turno' : 'turnos'} en ese rango`,
    'Estos turnos siguen activos: no se cancelaron. Reprogramalos o cancelalos desde la agenda.',
    el('ul', { attrs: { class: 'afectados' } }, ...afectados.map((t) => el('li', { text: `${instanteEnZona(t.inicio, zona)} · ${t.paciente} · ${t.prestacion}` }))),
  );
}

function tabla(bloqueos: Bloqueo[], aviso: HTMLElement, recargar: () => void): HTMLElement {
  if (bloqueos.length === 0) {
    return el(
      'div',
      { attrs: { class: 'empty-state' } },
      el('h2', { text: 'No hay bloqueos cargados' }),
      el('p', { attrs: { class: 'muted' }, text: 'Cargá feriados y vacaciones para que no se ofrezcan esos días.' }),
    );
  }
  // shortcut: lista todos los bloqueos, también los pasados; si crece mucho, filtrar los terminados con "Ver anteriores".
  const fila = (b: Bloqueo): HTMLTableRowElement => {
    const descripcion = `${TIPOS[b.tipo]} del ${fechaLocal(b.inicio)} al ${fechaLocal(b.fin)}${b.motivo ? ` (${b.motivo})` : ''}`;
    const eliminar: HTMLButtonElement = el('button', {
      attrs: { class: 'btn btn--ghost-danger btn--sm', type: 'button', 'aria-label': `Eliminar bloqueo del ${fechaLocal(b.inicio)}` },
      text: 'Eliminar',
      on: {
        click: () =>
          void confirmar('¿Eliminar el bloqueo?', `${descripcion}. Esos horarios vuelven a ofrecerse para reservar online.`, 'Eliminar').then((ok) => {
            if (!ok) return;
            const restaurar = ocupar(eliminar, 'Eliminando…');
            api(`/api/bloqueos/${b.id}`, { method: 'DELETE' }).then(recargar, (e: unknown) => {
              restaurar();
              aviso.replaceChildren(alerta('danger', 'No pudimos eliminar el bloqueo', mensajeDe(e)));
            });
          }),
      },
    });
    return el(
      'tr',
      {},
      el('td', {}, el('span', { attrs: { class: `chip chip--${b.tipo.toLowerCase()}` }, text: TIPOS[b.tipo] })),
      el('td', { attrs: { class: 'num', 'data-label': 'Desde' }, text: fechaLocal(b.inicio) }),
      el('td', { attrs: { class: 'num', 'data-label': 'Hasta' }, text: fechaLocal(b.fin) }),
      el('td', { attrs: { 'data-label': 'Motivo' }, text: b.motivo ?? '—' }),
      el('td', { attrs: { class: 'table__acciones' } }, eliminar),
    );
  };
  return el(
    'div',
    { attrs: { class: 'table-wrap' } },
    el(
      'table',
      { attrs: { class: 'table table--cards' } },
      el('caption', { attrs: { class: 'sr-only' }, text: 'Bloqueos y feriados' }),
      el(
        'thead',
        {},
        el('tr', {}, ...['Tipo', 'Desde', 'Hasta', 'Motivo'].map((t) => el('th', { attrs: { scope: 'col' }, text: t })), el('th', { attrs: { scope: 'col' } }, el('span', { attrs: { class: 'sr-only' }, text: 'Acciones' }))),
      ),
      el('tbody', {}, ...bloqueos.map(fila)),
    ),
  );
}
