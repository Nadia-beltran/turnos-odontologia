// Pestaña "Horarios" (spec clinic-settings-pages: horario semanal y franjas validadas).
import { api } from '../../../shared/api';
import { el } from '../../../shared/dom';
import { alerta, mensajeDe, ocupar } from '../../../shared/form';
import { cargable, tarjeta, zonaAviso, type Contexto } from './comun';

/** Franja de la API (spec opening-hours): día ISO 1 a 7 y horas locales del consultorio. */
export interface Franja {
  diaSemana: number;
  horaInicio: string;
  horaFin: string;
}

export const DIAS = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'] as const;

export const ERROR_SUPERPUESTA = 'Se superpone con otra franja del día.';
export const ERROR_INVERTIDA = 'El fin tiene que ser posterior al inicio.';

/**
 * Error de cada franja (mismo índice), o null si está bien (design D4). Las horas "HH:MM" se comparan
 * como texto porque tienen ancho fijo. Dos franjas contiguas no se superponen.
 */
export function franjasInvalidas(franjas: readonly Franja[]): (string | null)[] {
  return franjas.map((f, i) => {
    if (f.horaFin <= f.horaInicio) return ERROR_INVERTIDA;
    const pisa = franjas.some(
      (o, j) => j !== i && o.diaSemana === f.diaSemana && o.horaFin > o.horaInicio && o.horaInicio < f.horaFin && f.horaInicio < o.horaFin,
    );
    return pisa ? ERROR_SUPERPUESTA : null;
  });
}

/** La API puede devolver "09:00:00"; los inputs usan "09:00". */
const hhmm = (h: string): string => h.slice(0, 5);

export function pestañaHorarios(ctx: Contexto): HTMLElement {
  return cargable('el horario', () => api<Franja[]>('/api/consultorio/horarios'), (franjas) =>
    ctx.puedeEditar ? editor(franjas.map((f) => ({ ...f, horaInicio: hhmm(f.horaInicio), horaFin: hhmm(f.horaFin) }))) : lectura(franjas),
  );
}

const TITULO = 'Horario de atención';
const BAJADA = 'Solo se ofrecen turnos online dentro de estas franjas. Los cambios valen para los turnos nuevos: los ya reservados no se tocan.';

interface Fila {
  franja: Franja;
  raiz: HTMLElement;
  inicio: HTMLInputElement;
  fin: HTMLInputElement;
  error: HTMLSpanElement;
}

function editor(iniciales: Franja[]): HTMLElement {
  const filas: Fila[] = [];
  const contenedores = DIAS.map(() => el('div', { attrs: { class: 'dia__franjas', role: 'group' } }));
  const aviso = zonaAviso();

  const pintarDia = (dia: number): void => {
    const cont = contenedores[dia - 1];
    if (!cont) return;
    const nombre = DIAS[dia - 1] ?? '';
    const propias = filas.filter((f) => f.franja.diaSemana === dia);
    const agregar = el('button', {
      attrs: { class: 'btn btn--ghost btn--sm', type: 'button', 'aria-label': `Agregar franja el ${nombre.toLowerCase()}` },
      text: '+ Agregar franja',
      on: {
        click: () => {
          // Sugerencia: después de la última franja del día, o 09:00 a 13:00.
          const ultima = propias.at(-1)?.franja.horaFin;
          const inicio = ultima && ultima < '23:00' ? ultima : '09:00';
          const fin = ultima && ultima < '23:00' ? `${String(Number(ultima.slice(0, 2)) + 1).padStart(2, '0')}${ultima.slice(2)}` : '13:00';
          const f = nuevaFila({ diaSemana: dia, horaInicio: inicio, horaFin: fin });
          pintarDia(dia);
          f.inicio.focus();
        },
      },
    });
    if (propias.length === 0) {
      cont.className = 'dia__cerrado';
      cont.replaceChildren(el('span', { text: 'Cerrado' }), agregar);
    } else {
      cont.className = 'dia__franjas';
      cont.replaceChildren(...propias.map((f) => f.raiz), agregar);
    }
  };

  const nuevaFila = (franja: Franja): Fila => {
    const nombreDia = (DIAS[franja.diaSemana - 1] ?? '').toLowerCase();
    const inicio = el('input', { attrs: { class: 'input', type: 'time', 'aria-label': `Inicio de la franja del ${nombreDia}` } });
    const fin = el('input', { attrs: { class: 'input', type: 'time', 'aria-label': `Fin de la franja del ${nombreDia}` } });
    inicio.value = franja.horaInicio;
    fin.value = franja.horaFin;
    const error = el('span', { attrs: { class: 'error' } });
    error.hidden = true;
    const quitar = el('button', {
      attrs: { class: 'icon-btn', type: 'button', 'aria-label': `Quitar franja del ${nombreDia}` },
      on: {
        click: () => {
          filas.splice(filas.indexOf(fila), 1);
          pintarDia(franja.diaSemana);
        },
      },
    });
    const NS = 'http://www.w3.org/2000/svg';
    const icono = document.createElementNS(NS, 'svg');
    icono.setAttribute('viewBox', '0 0 24 24');
    icono.setAttribute('aria-hidden', 'true');
    const trazo = document.createElementNS(NS, 'path');
    trazo.setAttribute('d', 'M6 6l12 12M18 6L6 18');
    icono.append(trazo);
    quitar.append(icono);
    const fila: Fila = {
      franja,
      inicio,
      fin,
      error,
      raiz: el('div', { attrs: { class: 'franja' } }, inicio, el('span', { attrs: { class: 'franja__sep' }, text: 'a' }), fin, quitar, error),
    };
    inicio.addEventListener('input', () => (franja.horaInicio = inicio.value));
    fin.addEventListener('input', () => (franja.horaFin = fin.value));
    filas.push(fila);
    return fila;
  };

  iniciales.forEach(nuevaFila);
  DIAS.forEach((_, i) => pintarDia(i + 1));

  const boton = el('button', { attrs: { class: 'btn btn--primary', type: 'submit' }, text: 'Guardar horario' });
  const estado = el('span', { attrs: { class: 'status', role: 'status' } });
  const form = tarjeta(
    'form',
    TITULO,
    BAJADA,
    aviso,
    el(
      'ul',
      { attrs: { class: 'semana' } },
      ...DIAS.map((nombre, i) => {
        const id = `dia-${i + 1}`;
        contenedores[i]?.setAttribute('aria-labelledby', id);
        return el('li', { attrs: { class: 'dia' } }, el('span', { attrs: { class: 'dia__nombre', id }, text: nombre }), contenedores[i]);
      }),
    ),
    el('div', { attrs: { class: 'form-actions' } }, boton, estado),
  ) as HTMLFormElement;

  let enCurso = false;
  form.noValidate = true;
  form.addEventListener('submit', (event) => {
    event.preventDefault();
    if (enCurso) return;
    aviso.replaceChildren();
    estado.textContent = '';
    const franjas = filas.map((f) => f.franja);
    const errores = franjasInvalidas(franjas);
    filas.forEach((f, i) => marcarFila(f, errores[i] ?? null));
    const primera = filas.find((_, i) => errores[i]);
    if (primera) {
      aviso.append(alerta('danger', 'Revisá las franjas marcadas', 'No guardamos nada todavía.'));
      primera.inicio.focus();
      return;
    }
    enCurso = true;
    const restaurar = ocupar(boton, 'Guardando…');
    const ordenadas = [...franjas].sort((a, b) => a.diaSemana - b.diaSemana || a.horaInicio.localeCompare(b.horaInicio));
    api<Franja[]>('/api/consultorio/horarios', { method: 'PUT', body: ordenadas })
      .then(
        () => (estado.textContent = '✓ Horario guardado.'),
        (e: unknown) => aviso.append(alerta('danger', 'No pudimos guardar el horario', mensajeDe(e))),
      )
      .finally(() => {
        enCurso = false;
        restaurar();
      });
  });
  return form;
}

function marcarFila(f: Fila, mensaje: string | null): void {
  for (const input of [f.inicio, f.fin]) {
    if (mensaje) input.setAttribute('aria-invalid', 'true');
    else input.removeAttribute('aria-invalid');
  }
  f.error.textContent = mensaje ?? '';
  f.error.hidden = mensaje === null;
  if (mensaje) {
    f.error.id ||= `franja-err-${Math.random().toString(36).slice(2)}`;
    f.inicio.setAttribute('aria-describedby', f.error.id);
    f.fin.setAttribute('aria-describedby', f.error.id);
  } else {
    f.inicio.removeAttribute('aria-describedby');
    f.fin.removeAttribute('aria-describedby');
  }
}

function lectura(franjas: Franja[]): HTMLElement {
  return tarjeta(
    'div',
    TITULO,
    BAJADA,
    el(
      'ul',
      { attrs: { class: 'semana' } },
      ...DIAS.map((nombre, i) => {
        const delDia = franjas.filter((f) => f.diaSemana === i + 1).map((f) => `${hhmm(f.horaInicio)} a ${hhmm(f.horaFin)}`);
        return el(
          'li',
          { attrs: { class: 'dia' } },
          el('span', { attrs: { class: 'dia__nombre' }, text: nombre }),
          delDia.length === 0 ? el('span', { attrs: { class: 'dia__cerrado' }, text: 'Cerrado' }) : el('span', { attrs: { class: 'franja-texto' }, text: delDia.join(' · ') }),
        );
      }),
    ),
  );
}
