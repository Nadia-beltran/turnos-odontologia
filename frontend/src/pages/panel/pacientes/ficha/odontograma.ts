// Odontograma interactivo (US-061, RN-CL-01 y RN-CL-03): dentición permanente, temporaria o mixta,
// selección por pieza y cara, registro nuevo (o corrección que referencia al anterior) e historial por pieza.
// Teclado: una sola parada de Tab en la grilla y flechas para moverse entre piezas (roving tabindex).
import { api, ApiError } from '../../../../shared/api';
import { el, mount } from '../../../../shared/dom';
import { alerta, erroresDeApi, mensajeDe, ocupar, type Campo } from '../../../../shared/form';
import { caraDe, conRegistro, DENTICIONES, denticionSugerida, filasDe, nombreCentro, piezasDe, vigentesDe, type Denticion, type Lado } from './dientes';
import { CARAS, ESTADOS, fechaHora, MAX_NOTA, ORDEN_CARAS, SITUACIONES, type Cara, type Estado, type Odontograma, type Registro, type Situacion } from './tipos';

export interface OpcionesOdontograma {
  pacienteId: string;
  fechaNacimiento: string | null;
  hoy: string;
  zona: string;
  usuarioId: string;
  datos: Odontograma;
}

const NS = 'http://www.w3.org/2000/svg';
const CARAS_DIBUJO: readonly [Lado, string, string][] = [
  ['arriba', 'polygon', '0,0 40,0 30,10 10,10'],
  ['izquierda', 'polygon', '0,0 10,10 10,30 0,40'],
  ['centro', 'rect', ''],
  ['derecha', 'polygon', '40,0 40,40 30,30 30,10'],
  ['abajo', 'polygon', '0,40 10,30 30,30 40,40'],
];

/** Clase de color de un registro (design system: .s-caries, .s-obturado, .s-realizar…). */
export function claseDe(r: Registro): string {
  return r.situacion === 'A_REALIZAR' ? 's-realizar' : `s-${r.estado.toLowerCase().replace(/_/g, '-')}`;
}

function descripcion(r: Registro): string {
  return `${ESTADOS[r.estado].toLowerCase()}, ${SITUACIONES[r.situacion].toLowerCase()}`;
}

/** Texto para lectores de pantalla: "Pieza 16: mesial caries, existente." */
export function etiquetaPieza(pieza: number, vigente: readonly Registro[]): string {
  const v = vigentesDe(vigente, pieza);
  if (v.size === 0) return `Pieza ${pieza}: sin registros.`;
  const partes = ORDEN_CARAS.filter((c) => v.has(c)).map((c) => `${nombreCara(pieza, c).toLowerCase()} ${descripcion(v.get(c) as Registro)}`);
  return `Pieza ${pieza}: ${partes.join('; ')}.`;
}

function nombreCara(pieza: number, c: Cara): string {
  return c === 'OCLUSAL' ? nombreCentro(pieza) : CARAS[c];
}

/** Dibujo de 5 caras. Con `pieza` sin vigentes queda en blanco. */
function dibujo(pieza: number, vigente: readonly Registro[], marcada?: Cara): SVGSVGElement {
  const v = vigentesDe(vigente, pieza);
  const completa = v.get('PIEZA_COMPLETA');
  const svg = document.createElementNS(NS, 'svg');
  svg.setAttribute('viewBox', '0 0 40 40');
  svg.setAttribute('aria-hidden', 'true');
  for (const [lado, tag, puntos] of CARAS_DIBUJO) {
    const forma = document.createElementNS(NS, tag);
    if (tag === 'rect') {
      for (const [k, val] of Object.entries({ x: '10', y: '10', width: '20', height: '20' })) forma.setAttribute(k, val);
    } else forma.setAttribute('points', puntos);
    const cara = caraDe(pieza, lado);
    const r = v.get(cara) ?? completa;
    const clases = [r ? claseDe(r) : '', marcada === cara || marcada === 'PIEZA_COMPLETA' ? 'is-marcada' : ''].filter(Boolean);
    if (clases.length) forma.setAttribute('class', clases.join(' '));
    forma.setAttribute('data-lado', lado);
    svg.append(forma);
  }
  if (completa?.estado === 'EXTRACCION_INDICADA') {
    const x = document.createElementNS(NS, 'path');
    x.setAttribute('d', 'M3 3L37 37M37 3L3 37');
    x.setAttribute('class', 'x-extraccion');
    svg.append(x);
  }
  return svg;
}

export function odontograma(o: OpcionesOdontograma): HTMLElement {
  let datos: Odontograma = { vigente: [...o.datos.vigente], historial: [...o.datos.historial] };
  let denticion: Denticion = denticionSugerida(o.fechaNacimiento, o.hoy);
  let seleccion: { pieza: number; cara: Cara } | null = null;
  let foco = filasDe(denticion)[0]?.izquierda[0] ?? 18;
  // Lo escrito en el formulario se conserva al cambiar de cara dentro de la misma pieza.
  let borrador: { pieza: number; estado: string; situacion: string; nota: string } | null = null;
  const aviso = el('div', { attrs: { class: 'stack' } });

  const zonaGrilla = el('div');
  const zonaPanel = el('div', { attrs: { class: 'odonto-panel', 'aria-live': 'polite' } });
  const ocultas = el('p', { attrs: { class: 'small muted' } });

  const botonesDenticion = (Object.keys(DENTICIONES) as Denticion[]).map((d) =>
    el('button', {
      attrs: { type: 'button', 'aria-pressed': String(d === denticion), 'data-denticion': d },
      text: DENTICIONES[d],
      on: {
        click: () => {
          denticion = d;
          botonesDenticion.forEach((b) => b.setAttribute('aria-pressed', String(b.dataset['denticion'] === d)));
          const visibles = piezasDe(d);
          if (!visibles.has(foco)) foco = filasDe(d)[0]?.izquierda[0] ?? foco;
          if (seleccion && !visibles.has(seleccion.pieza)) seleccion = null;
          pintar();
        },
      },
    }),
  );

  const pintar = (): void => {
    const visibles = piezasDe(denticion);
    const fuera = new Set(datos.vigente.filter((r) => !visibles.has(r.pieza)).map((r) => r.pieza));
    ocultas.textContent = fuera.size > 0 ? `Hay registros en piezas que esta dentición no muestra (${[...fuera].sort((a, b) => a - b).join(', ')}).` : '';
    ocultas.hidden = fuera.size === 0;
    mount(zonaGrilla, grilla());
    mount(zonaPanel, seleccion ? panel(seleccion.pieza, seleccion.cara) : el('p', { attrs: { class: 'muted small' }, text: 'Elegí una pieza para ver su historial y registrar un estado.' }));
  };

  const elegir = (pieza: number, cara: Cara): void => {
    seleccion = { pieza, cara };
    foco = pieza;
    aviso.replaceChildren();
    pintar();
  };

  const grilla = (): HTMLElement => {
    const filas = filasDe(denticion);
    const contenedor = el(
      'div',
      { attrs: { class: 'odonto', role: 'group', 'aria-label': `Odontograma, dentición ${DENTICIONES[denticion].toLowerCase()}. Usá las flechas para moverte entre piezas.` } },
      ...filas.map((f) =>
        el(
          'div',
          { attrs: { class: 'odonto__fila', role: 'group', 'aria-label': f.nombre } },
          el('div', { attrs: { class: 'odonto__cuadrante' } }, ...f.izquierda.map(pieza)),
          el('div', { attrs: { class: 'odonto__cuadrante' } }, ...f.derecha.map(pieza)),
        ),
      ),
    );
    contenedor.addEventListener('keydown', (e) => mover(e, filas.map((f) => [...f.izquierda, ...f.derecha]), contenedor));
    return contenedor;
  };

  const pieza = (n: number): HTMLButtonElement => {
    const v = vigentesDe(datos.vigente, n);
    const completa = v.get('PIEZA_COMPLETA');
    const clases = ['pieza', completa?.estado === 'AUSENTE' ? 'is-ausente' : '', seleccion?.pieza === n ? 'is-elegida' : ''].filter(Boolean).join(' ');
    const b: HTMLButtonElement = el(
      'button',
      {
        attrs: {
          class: clases,
          type: 'button',
          tabindex: n === foco ? '0' : '-1',
          'data-pieza': String(n),
          'aria-label': etiquetaPieza(n, datos.vigente),
          'aria-pressed': String(seleccion?.pieza === n),
        },
        on: {
          click: (e) => {
            // Clic sobre una cara: la deja elegida. Clic sobre el número: la cara elegida o la oclusal.
            const lado = (e.target as Element).closest('[data-lado]')?.getAttribute('data-lado') as Lado | null;
            elegir(n, lado ? caraDe(n, lado) : seleccion?.pieza === n ? seleccion.cara : 'OCLUSAL');
            document.querySelector<HTMLButtonElement>(`.odonto [data-pieza="${n}"]`)?.focus();
          },
        },
      },
      dibujo(n, datos.vigente),
      el('span', { attrs: { 'aria-hidden': 'true' }, text: String(n) }),
    );
    return b;
  };

  const mover = (e: KeyboardEvent, filas: number[][], contenedor: HTMLElement): void => {
    const f = filas.findIndex((fila) => fila.includes(foco));
    const fila = filas[f];
    if (!fila) return;
    const i = fila.indexOf(foco);
    let destino: number | undefined;
    if (e.key === 'ArrowRight') destino = fila[Math.min(i + 1, fila.length - 1)];
    else if (e.key === 'ArrowLeft') destino = fila[Math.max(i - 1, 0)];
    else if (e.key === 'Home') destino = fila[0];
    else if (e.key === 'End') destino = fila[fila.length - 1];
    else if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      const otra = filas[f + (e.key === 'ArrowDown' ? 1 : -1)];
      // Filas de distinto largo (permanente y temporaria): posición proporcional.
      if (otra) destino = otra[Math.round((i / Math.max(fila.length - 1, 1)) * (otra.length - 1))];
    } else return;
    e.preventDefault();
    if (destino === undefined) return;
    contenedor.querySelector(`[data-pieza="${foco}"]`)?.setAttribute('tabindex', '-1');
    foco = destino;
    const b = contenedor.querySelector<HTMLButtonElement>(`[data-pieza="${destino}"]`);
    b?.setAttribute('tabindex', '0');
    b?.focus();
  };

  const panel = (n: number, cara: Cara): HTMLElement => {
    const v = vigentesDe(datos.vigente, n);
    const historial = datos.historial.filter((r) => r.pieza === n).sort((a, b) => (a.registradoAt < b.registradoAt ? 1 : -1));
    const corregidos = new Set(datos.historial.map((r) => r.reemplazaId).filter(Boolean));

    const vigentes = v.size
      ? el(
          'ul',
          { attrs: { class: 'odonto-vigentes' } },
          ...ORDEN_CARAS.filter((c) => v.has(c)).map((c) => {
            const r = v.get(c) as Registro;
            return el('li', {}, el('i', { attrs: { class: claseDe(r), 'aria-hidden': 'true' } }), el('strong', { text: `${nombreCara(n, c)}: ` }), descripcion(r));
          }),
        )
      : el('p', { attrs: { class: 'small muted' }, text: 'Sin registros en esta pieza.' });

    return el(
      'div',
      { attrs: { class: 'stack' } },
      el(
        'div',
        { attrs: { class: 'odonto-panel__head' } },
        el('div', { attrs: { class: 'pieza pieza--grande' } }, dibujo(n, datos.vigente, cara)),
        el('div', { attrs: { class: 'stack' } }, el('h3', { text: `Pieza ${n}` }), vigentes),
      ),
      aviso,
      formulario(n, cara, v),
      el('h4', { attrs: { class: 'odonto-panel__sub' }, text: 'Historial de la pieza' }),
      historial.length
        ? el(
            'ol',
            { attrs: { class: 'historial' } },
            ...historial.map((r) =>
              el(
                'li',
                {},
                el('span', { attrs: { class: 'small muted tabular' }, text: `${fechaHora(r.registradoAt, o.zona)} · ${r.registradoPor === o.usuarioId ? 'por vos' : 'por otro profesional'}` }),
                el(
                  'span',
                  {},
                  el('i', { attrs: { class: claseDe(r), 'aria-hidden': 'true' } }),
                  el('strong', { text: `${nombreCara(n, r.cara)}: ` }),
                  descripcion(r),
                  r.reemplazaId ? el('span', { attrs: { class: 'chip chip--no' }, text: 'Corrección' }) : null,
                  corregidos.has(r.id) ? el('span', { attrs: { class: 'chip chip--cancelado' }, text: 'Corregido' }) : null,
                ),
                r.nota ? el('span', { attrs: { class: 'small historial__nota' }, text: r.nota }) : null,
              ),
            ),
          )
        : el('p', { attrs: { class: 'small muted' }, text: 'Todavía no hay registros.' }),
    );
  };

  const formulario = (n: number, cara: Cara, v: Map<Cara, Registro>): HTMLFormElement => {
    const nombreGrupo = `cara-${n}`;
    const radiosCara = el(
      'fieldset',
      { attrs: { class: 'opciones' } },
      el('legend', { text: 'Cara' }),
      ...ORDEN_CARAS.map((c) =>
        el(
          'label',
          { attrs: { class: 'opcion' } },
          el('input', {
            attrs: { type: 'radio', name: nombreGrupo, value: c, ...(c === cara ? { checked: '' } : {}) },
            on: {
              change: (e) => {
                const f = (e.target as HTMLElement).closest('form');
                if (f) {
                  borrador = {
                    pieza: n,
                    estado: f.querySelector<HTMLSelectElement>('select[name="estado"]')?.value ?? '',
                    situacion: f.querySelector<HTMLInputElement>(`input[name="situacion-${n}"]:checked`)?.value ?? 'EXISTENTE',
                    nota: f.querySelector<HTMLTextAreaElement>('textarea[name="nota"]')?.value ?? '',
                  };
                }
                elegir(n, c);
                zonaPanel.querySelector<HTMLInputElement>(`input[name="${nombreGrupo}"][value="${c}"]`)?.focus();
              },
            },
          }),
          nombreCara(n, c),
        ),
      ),
    );
    const actual = v.get(cara);
    const previo = borrador?.pieza === n ? borrador : null;
    borrador = null;
    const estado = el(
      'select',
      { attrs: { class: 'input select', id: `estado-${n}`, name: 'estado' } },
      ...(Object.keys(ESTADOS) as Estado[]).map((e) => el('option', { attrs: { value: e, ...((previo?.estado ?? actual?.estado) === e ? { selected: '' } : {}) }, text: ESTADOS[e] })),
    );
    if (previo?.estado) estado.value = previo.estado;
    const situaciones = el(
      'fieldset',
      { attrs: { class: 'opciones' } },
      el('legend', { text: 'Situación' }),
      ...(Object.keys(SITUACIONES) as Situacion[]).map((s) =>
        el(
          'label',
          { attrs: { class: 'opcion' } },
          el('input', { attrs: { type: 'radio', name: `situacion-${n}`, value: s, ...((previo?.situacion ?? actual?.situacion ?? 'EXISTENTE') === s ? { checked: '' } : {}) } }),
          SITUACIONES[s],
        ),
      ),
    );
    const nota = el('textarea', { attrs: { class: 'input textarea', id: `nota-${n}`, name: 'nota', maxlength: String(MAX_NOTA), rows: '2' } });
    nota.value = previo?.nota ?? '';
    const notaError = el('span', { attrs: { class: 'error', id: `nota-${n}-err` } });
    notaError.hidden = true;
    const campoNota: Campo = {
      wrap: el('div', { attrs: { class: 'field' } }, el('label', { attrs: { for: `nota-${n}` }, text: 'Nota (opcional)' }), nota, notaError),
      input: nota as unknown as HTMLInputElement,
      error: notaError,
    };
    const correccion = el('input', { attrs: { type: 'checkbox', name: 'correccion' } });
    const zonaCorreccion = actual
      ? el(
          'label',
          { attrs: { class: 'opcion opcion--check' } },
          correccion,
          el('span', {}, `Corrige el registro vigente (${descripcion(actual)}) por un error de carga. `, el('span', { attrs: { class: 'muted' }, text: 'El anterior queda en el historial.' })),
        )
      : null;

    const guardar = el('button', { attrs: { class: 'btn btn--primary', type: 'submit' }, text: 'Guardar registro' });
    const form = el(
      'form',
      { attrs: { class: 'stack odonto-form', 'aria-label': `Nuevo registro de la pieza ${n}` } },
      radiosCara,
      el('div', { attrs: { class: 'field' } }, el('label', { attrs: { for: `estado-${n}` }, text: 'Estado' }), estado),
      situaciones,
      campoNota.wrap,
      zonaCorreccion,
      el('div', {}, guardar),
    );
    form.noValidate = true;
    let enCurso = false;
    form.addEventListener('submit', (ev) => {
      ev.preventDefault();
      if (enCurso) return;
      aviso.replaceChildren();
      const situacion = form.querySelector<HTMLInputElement>(`input[name="situacion-${n}"]:checked`)?.value ?? 'EXISTENTE';
      enCurso = true;
      const restaurar = ocupar(guardar, 'Guardando…');
      api<Registro>(`/api/pacientes/${encodeURIComponent(o.pacienteId)}/odontograma/registros`, {
        method: 'POST',
        body: {
          pieza: n,
          cara,
          estado: estado.value,
          situacion,
          nota: nota.value.trim() || null,
          reemplazaId: actual && correccion.checked ? actual.id : null,
        },
      }).then(
        (r) => {
          datos = conRegistro(datos, r);
          pintar();
          aviso.replaceChildren(alerta('success', 'Registro guardado.', `Pieza ${n}, ${nombreCara(n, cara).toLowerCase()}: ${descripcion(r)}. Queda en el historial y no se puede borrar.`));
          document.querySelector<HTMLButtonElement>(`.odonto [data-pieza="${n}"]`)?.focus();
        },
        (e: unknown) => {
          enCurso = false;
          restaurar();
          if (e instanceof ApiError && e.status === 400 && e.errors.length > 0 && erroresDeApi({ nota: campoNota }, e)) return;
          const titulo = e instanceof ApiError && e.status === 409 ? 'Ese registro ya fue corregido' : 'No pudimos guardar el registro';
          aviso.replaceChildren(alerta('danger', titulo, mensajeDe(e)));
        },
      );
    });
    return form;
  };

  pintar();
  return el(
    'div',
    { attrs: { class: 'stack' } },
    el(
      'div',
      { attrs: { class: 'odonto-toolbar' } },
      el('div', { attrs: { class: 'segmented', role: 'group', 'aria-label': 'Dentición' } }, ...botonesDenticion),
      el('span', { attrs: { class: 'provisional' }, text: 'Catálogo de estados provisorio (PA-05)' }),
    ),
    ocultas,
    el('div', { attrs: { class: 'odonto-layout' } }, el('div', { attrs: { class: 'stack' } }, zonaGrilla, leyenda()), zonaPanel),
  );
}

function leyenda(): HTMLElement {
  const items: readonly [string, string][] = [
    ['s-sano', 'Sano'],
    ['s-caries', 'Caries'],
    ['s-obturado', 'Obturado'],
    ['s-sellador', 'Sellador'],
    ['s-corona', 'Corona'],
    ['s-endodoncia', 'Endodoncia'],
    ['s-implante', 'Implante'],
    ['s-extraccion-indicada', 'Extracción indicada'],
    ['s-realizar', 'A realizar'],
    ['is-ausente', 'Ausente'],
  ];
  return el(
    'ul',
    { attrs: { class: 'legend', 'aria-label': 'Referencias del odontograma' } },
    ...items.map(([clase, texto]) => el('li', {}, el('i', { attrs: { class: clase, 'aria-hidden': 'true' } }), texto)),
  );
}
