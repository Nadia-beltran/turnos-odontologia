// Sección /panel/reportes (C-22, US-070 a US-072): indicadores por período, auditoría y exportación.
// Contratos de C-21: GET /api/reportes/ausentismo, GET /api/auditoria y GET /api/exportacion.
import { api } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alerta, campo } from '../../../shared/form';
import type { UsuarioActual } from '../../../shared/sesion';
import { hoyEn } from '../agenda/fechas';
import { cargando, errorAlCargar } from '../agenda/index';
import { formatearTasa, mesEnCurso, validarPeriodo } from './periodo';

const ZONA_POR_DEFECTO = 'America/Argentina/Buenos_Aires';

interface ReporteAusentismo {
  atendidos: number;
  ausentes: number;
  tasaAusentismo: number | null;
  cancelados: { paciente: number; consultorio: number; sistema: number };
  liberados: number;
  reasignados: number;
}

interface FilaAuditoria {
  fecha: string;
  actorTipo: string;
  usuarioEmail: string | null;
  accion: string;
  entidad: string;
  ip: string | null;
}

const ACTOR: Record<string, string> = { SISTEMA: 'Sistema', PACIENTE: 'Paciente', USUARIO: 'Usuario' };

/** "2030-11-27T13:42:00Z" → "27/11/2030 10:42" en la zona del consultorio (RN-EX-02). */
function fechaHoraEn(zona: string, iso: string): string {
  const partes = new Intl.DateTimeFormat('es-AR', { timeZone: zona, day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).formatToParts(new Date(iso));
  const p = (tipo: string): string => partes.find((x) => x.type === tipo)?.value ?? '';
  return `${p('day')}/${p('month')}/${p('year')} ${p('hour')}:${p('minute')}`;
}

export function pantallaReportes(_usuario: UsuarioActual): HTMLElement {
  const contenido = el('div', { attrs: { class: 'stack' } });
  const exportar = el('a', { attrs: { class: 'btn btn--secondary', href: '/api/exportacion', download: '' }, text: 'Descargar exportación (.zip)' });
  const raiz = el('section', {}, el('div', { attrs: { class: 'page-head' } }, el('h1', { text: 'Reportes' }), exportar), contenido);

  api<{ zonaHoraria: string }>('/api/consultorio').then(
    (c) => c.zonaHoraria,
    () => ZONA_POR_DEFECTO,
  ).then((zona) => armar(contenido, zona));
  mount(contenido, cargando('los reportes'));
  return raiz;
}

function armar(contenido: HTMLElement, zona: string): void {
  const params = new URLSearchParams(location.search);
  const porDefecto = mesEnCurso(hoyEn(zona));
  const desde = campo({ name: 'desde', label: 'Desde', type: 'date' });
  const hasta = campo({ name: 'hasta', label: 'Hasta', type: 'date' });
  desde.input.value = params.get('desde') ?? porDefecto.desde;
  hasta.input.value = params.get('hasta') ?? porDefecto.hasta;
  const aplicar = el('button', { attrs: { class: 'btn btn--primary', type: 'submit' }, text: 'Aplicar' });
  const form = el('form', { attrs: { class: 'periodo', 'aria-label': 'Período' } }, desde.wrap, hasta.wrap, aplicar);
  form.noValidate = true;
  const aviso = el('div');
  const indicadores = el('div');
  const auditoria = el('div');
  mount(contenido, form, aviso, indicadores, el('section', {}, el('h2', { text: 'Auditoría' }), auditoria));

  let pedido = 0;
  const consultar = (): void => {
    const d = desde.input.value;
    const h = hasta.input.value;
    const error = validarPeriodo(d, h);
    if (error) {
      mount(aviso, alerta('danger', 'Revisá el período', error));
      return;
    }
    mount(aviso);
    history.replaceState(history.state, '', `${location.pathname}?desde=${d}&hasta=${h}`);
    const n = ++pedido;
    const q = `?desde=${d}&hasta=${h}`;
    mount(indicadores, cargando('los indicadores'));
    mount(auditoria, cargando('la auditoría'));
    api<ReporteAusentismo>(`/api/reportes/ausentismo${q}`).then(
      (r) => n === pedido && mount(indicadores, vistaIndicadores(r, d, h)),
      (e: unknown) => n === pedido && mount(indicadores, errorAlCargar('los indicadores', e, consultar)),
    );
    api<FilaAuditoria[]>(`/api/auditoria${q}`).then(
      (f) => n === pedido && mount(auditoria, tablaAuditoria(f, zona)),
      (e: unknown) => n === pedido && mount(auditoria, errorAlCargar('la auditoría', e, consultar)),
    );
  };
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    consultar();
  });
  consultar();
}

const fechaCorta = (f: string): string => `${f.slice(8, 10)}/${f.slice(5, 7)}/${f.slice(0, 4)}`;

function vistaIndicadores(r: ReporteAusentismo, desde: string, hasta: string): HTMLElement {
  const kpi = (valor: string, etiqueta: string): HTMLElement =>
    el('div', { attrs: { class: 'kpi' } }, el('span', { attrs: { class: 'kpi__value' }, text: valor }), el('span', { attrs: { class: 'small muted' }, text: etiqueta }));
  const c = r.cancelados;
  return el(
    'section',
    { attrs: { class: 'card', 'aria-label': 'Indicadores' } },
    el('p', { attrs: { class: 'label-caption' }, text: `Indicadores · ${fechaCorta(desde)} a ${fechaCorta(hasta)}` }),
    el(
      'div',
      { attrs: { class: 'kpis' } },
      kpi(formatearTasa(r.tasaAusentismo), 'tasa de ausentismo'),
      kpi(String(r.atendidos), 'atendidos'),
      kpi(String(r.ausentes), 'ausentes'),
      kpi(String(r.liberados), 'horarios liberados'),
      kpi(String(r.reasignados), 'recuperados por lista de espera'),
    ),
    el('p', { attrs: { class: 'small muted' }, text: `Cancelados: paciente ${c.paciente} · consultorio ${c.consultorio} · sistema ${c.sistema}. La tasa cuenta solo turnos ya vencidos.` }),
  );
}

function tablaAuditoria(filas: FilaAuditoria[], zona: string): HTMLElement {
  if (filas.length === 0) {
    return el('div', { attrs: { class: 'empty-state' } }, el('h3', { text: 'Sin registros en este período' }), el('p', { attrs: { class: 'small muted' }, text: 'Probá con un rango de fechas más amplio.' }));
  }
  const fila = (f: FilaAuditoria): HTMLTableRowElement =>
    el(
      'tr',
      {},
      el('td', { attrs: { class: 'num', 'data-label': 'Fecha' }, text: fechaHoraEn(zona, f.fecha) }),
      el('td', { attrs: { 'data-label': 'Actor' }, text: f.usuarioEmail ?? ACTOR[f.actorTipo] ?? f.actorTipo }),
      el('td', { attrs: { 'data-label': 'Acción' }, text: f.accion }),
      el('td', { attrs: { 'data-label': 'Entidad' }, text: f.entidad }),
      el('td', { attrs: { class: 'num', 'data-label': 'IP' }, text: f.ip ?? '—' }),
    );
  return el(
    'div',
    { attrs: { class: 'table-wrap' } },
    el(
      'table',
      { attrs: { class: 'table table--cards' } },
      el('caption', { attrs: { class: 'sr-only' }, text: 'Registro de auditoría del período' }),
      el('thead', {}, el('tr', {}, ...['Fecha', 'Actor', 'Acción', 'Entidad', 'IP'].map((t) => el('th', { attrs: { scope: 'col' }, text: t })))),
      el('tbody', {}, ...filas.map(fila)),
    ),
  );
}
