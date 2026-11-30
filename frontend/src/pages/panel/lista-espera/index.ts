// Sección /panel/lista-espera (C-18, US-053): inscriptos activos, con baja, y ofertas desde hoy con su estado.
import { api, ApiError } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alerta, mensajeDe, ocupar } from '../../../shared/form';
import type { UsuarioActual } from '../../../shared/sesion';
import { cargando, errorAlCargar } from '../agenda/index';
import { diaMes, fechaHoraCorta, horaDe, tituloDia } from '../agenda/fechas';
import { confirmar, type Consultorio } from '../configuracion/comun';
import { aLocal, ESTADOS_OFERTA, type InscripcionPanel, type ListaEspera, type OfertaPanel } from './tipos';

const ZONA_POR_DEFECTO = 'America/Argentina/Buenos_Aires';

export function pantallaListaEspera(_usuario: UsuarioActual): HTMLElement {
  const contenido = el('div');
  const raiz = el('section', { attrs: { class: 'lista-espera-panel' } }, el('div', { attrs: { class: 'page-head' } }, el('h1', { text: 'Lista de espera' })), contenido);

  const cargar = (aviso?: HTMLElement): void => {
    mount(contenido, cargando('la lista de espera'));
    Promise.all([api<Consultorio>('/api/consultorio').then((c) => c.zonaHoraria, () => ZONA_POR_DEFECTO), api<ListaEspera>('/api/lista-espera')]).then(
      ([zona, datos]) => mount(contenido, vista(datos, zona, cargar, aviso)),
      (e: unknown) => mount(contenido, errorAlCargar('la lista de espera', e, () => cargar())),
    );
  };
  cargar();
  return raiz;
}

function vista(d: ListaEspera, zona: string, recargar: (aviso?: HTMLElement) => void, aviso?: HTMLElement): HTMLElement {
  const n = d.inscripciones.length;
  const abiertas = d.ofertas.filter((o) => o.estado === 'ABIERTA').length;
  const tomadas = d.ofertas.filter((o) => o.estado === 'TOMADA').length;
  return el(
    'div',
    { attrs: { class: 'stack' } },
    aviso ?? null,
    el(
      'p',
      { attrs: { class: 'lista-espera-resumen' } },
      el('strong', { text: `${n} ${n === 1 ? 'persona espera' : 'personas esperan'}` }),
      ` un turno. Desde hoy: ${abiertas} ${abiertas === 1 ? 'oferta abierta' : 'ofertas abiertas'} y ${tomadas} ${tomadas === 1 ? 'turno recuperado' : 'turnos recuperados'}.`,
    ),
    el(
      'div',
      { attrs: { class: 'lista-espera-grid' } },
      el('section', { attrs: { class: 'card', 'aria-labelledby': 'le-inscriptos' } }, el('div', { attrs: { class: 'card__head' } }, el('h2', { attrs: { id: 'le-inscriptos' }, text: 'Inscriptos' })), inscriptos(d.inscripciones, zona, recargar)),
      el('section', { attrs: { class: 'card', 'aria-labelledby': 'le-ofertas' } }, el('div', { attrs: { class: 'card__head' } }, el('h2', { attrs: { id: 'le-ofertas' }, text: 'Ofertas desde hoy' })), ofertas(d.ofertas, zona)),
    ),
  );
}

function inscriptos(lista: InscripcionPanel[], zona: string, recargar: (aviso?: HTMLElement) => void): HTMLElement {
  if (lista.length === 0) {
    return el(
      'div',
      { attrs: { class: 'empty-state' } },
      el('h3', { text: 'Nadie en lista de espera' }),
      el('p', { attrs: { class: 'muted' }, text: 'Cuando un paciente se anote desde tu página, aparece acá. Si se cancela un turno, le avisamos automáticamente.' }),
    );
  }
  const aviso = el('div');
  const fila = (i: InscripcionPanel): HTMLTableRowElement => {
    const nombre = `${i.apellido}, ${i.nombre}`;
    const baja: HTMLButtonElement = el('button', {
      attrs: { class: 'btn btn--ghost-danger btn--sm', type: 'button', 'aria-label': `Dar de baja a ${i.nombre} ${i.apellido}` },
      text: 'Dar de baja',
      on: {
        click: () =>
          void confirmar(
            '¿Dar de baja de la lista?',
            `${i.nombre} ${i.apellido} deja de recibir avisos de turnos liberados. No se le envía email.`,
            'Dar de baja',
          ).then((ok) => {
            if (!ok) return;
            aviso.replaceChildren();
            const restaurar = ocupar(baja, 'Dando de baja…');
            api(`/api/lista-espera/${encodeURIComponent(i.id)}`, { method: 'DELETE' }).then(
              () => recargar(alerta('success', 'Inscripción dada de baja.', `${i.nombre} ${i.apellido} ya no está en la lista.`)),
              (e: unknown) => {
                restaurar();
                const titulo = e instanceof ApiError && e.status === 409 ? 'Esa inscripción ya no está activa' : 'No pudimos dar de baja la inscripción';
                aviso.replaceChildren(alerta('danger', titulo, mensajeDe(e)));
              },
            );
          }),
      },
    });
    return el(
      'tr',
      {},
      el('td', {}, el('a', { attrs: { href: `/panel/pacientes?id=${encodeURIComponent(i.pacienteId)}` }, text: nombre })),
      el('td', { attrs: { 'data-label': 'Prestación' }, text: i.prestacion ?? 'Cualquiera' }),
      el('td', { attrs: { class: 'num', 'data-label': 'Fechas' }, text: `${diaMes(i.fechaDesde)} al ${diaMes(i.fechaHasta)}` }),
      el('td', { attrs: { class: 'num', 'data-label': 'Anotado' }, text: diaMes(aLocal(i.creadaAt, zona)) }),
      el('td', { attrs: { class: 'acciones' } }, baja),
    );
  };
  return el(
    'div',
    { attrs: { class: 'stack' } },
    aviso,
    el(
      'div',
      { attrs: { class: 'table-wrap' } },
      el(
        'table',
        { attrs: { class: 'table table--cards' } },
        el('caption', { attrs: { class: 'sr-only' }, text: 'Inscriptos activos, del más antiguo al más nuevo' }),
        el('thead', {}, el('tr', {}, ...['Paciente', 'Prestación', 'Fechas', 'Anotado', ''].map((t) => el('th', { attrs: { scope: 'col' }, text: t })))),
        el('tbody', {}, ...lista.map(fila)),
      ),
    ),
    el('p', { attrs: { class: 'small muted' }, text: 'Por orden de inscripción: es el orden en que reciben los avisos.' }),
  );
}

function ofertas(lista: OfertaPanel[], zona: string): HTMLElement {
  if (lista.length === 0) {
    return el('div', { attrs: { class: 'empty-state' } }, el('h3', { text: 'Sin ofertas desde hoy' }), el('p', { attrs: { class: 'muted' }, text: 'Cuando se libere un turno, vas a ver acá a cuántas personas les avisamos y si alguien lo tomó.' }));
  }
  const ordenadas = [...lista].sort((a, b) => (a.inicio < b.inicio ? -1 : 1));
  return el(
    'div',
    { attrs: { class: 'table-wrap' } },
    el(
      'table',
      { attrs: { class: 'table table--cards' } },
      el('caption', { attrs: { class: 'sr-only' }, text: 'Ofertas de turnos liberados desde hoy' }),
      el('thead', {}, el('tr', {}, ...['Horario', 'Prestación', 'Avisados', 'Estado'].map((t) => el('th', { attrs: { scope: 'col' }, text: t })))),
      el(
        'tbody',
        {},
        ...ordenadas.map((o) => {
          const ini = aLocal(o.inicio, zona);
          const dia = ini.slice(0, 10);
          return el(
            'tr',
            {},
            el('td', { attrs: { class: 'num' } }, el('a', { attrs: { href: `/panel/agenda?vista=dia&fecha=${dia}`, 'aria-label': `${tituloDia(dia)} ${horaDe(ini)}, ver en la agenda` }, text: fechaHoraCorta(ini) })),
            el('td', { attrs: { 'data-label': 'Prestación' }, text: o.prestacion }),
            el('td', { attrs: { class: 'num', 'data-label': 'Avisados' }, text: String(o.envios) }),
            el('td', { attrs: { 'data-label': 'Estado' } }, el('span', { attrs: { class: `chip chip--oferta-${o.estado.toLowerCase()}` }, text: ESTADOS_OFERTA[o.estado] })),
          );
        }),
      ),
    ),
  );
}
