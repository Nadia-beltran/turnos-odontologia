// Grilla horaria de la agenda (design-system §Panel del consultorio): una columna por día, con
// turnos, sobreturnos, pendientes de registrar, bloqueos y los horarios fuera de atención (US-020).
import { el } from '../../../shared/dom';
import type { Bloqueo } from '../configuracion/bloqueos';
import type { Franja } from '../configuracion/horarios';
import { claseEstado } from './detalle';
import { DIAS_CORTOS, diaMes, diaSemana, horaDe, minutosDe, sumarDias, tituloDia } from './fechas';
import { textoEstado, type TurnoAgenda } from './tipos';

/** Alto de una hora en la grilla (igual que .agenda__hour del design system). */
export const PX_HORA = 64;
const MIN_ALTO = 24;
const POR_DEFECTO: readonly [number, number] = [8 * 60, 20 * 60];

export type Tramo = readonly [desde: number, hasta: number];

/** Horas visibles: las del horario de atención, ampliadas para incluir turnos fuera de horario. En horas enteras. */
export function rangoHoras(turnos: readonly TurnoAgenda[], horarios: readonly Franja[]): Tramo {
  const inicios = [...horarios.map((f) => minutosDe(f.horaInicio)), ...turnos.map((t) => minutosDe(t.inicio))];
  const fines = [...horarios.map((f) => minutosDe(f.horaFin)), ...turnos.map((t) => finDelDia(t))];
  if (inicios.length === 0) return POR_DEFECTO;
  const desde = Math.floor(Math.min(...inicios) / 60) * 60;
  const hasta = Math.ceil(Math.max(...fines) / 60) * 60;
  return [Math.max(0, desde), Math.min(24 * 60, Math.max(hasta, desde + 60))];
}

/** Fin del turno en minutos del día de su inicio (un turno que pasa la medianoche termina en 24:00). */
function finDelDia(t: TurnoAgenda): number {
  return t.fin.slice(0, 10) === t.inicio.slice(0, 10) ? minutosDe(t.fin) : 24 * 60;
}

/** Parte de un bloqueo que cae en `dia`, en minutos; null si no lo toca. Las horas vienen en la zona del consultorio. */
export function tramoBloqueo(b: Pick<Bloqueo, 'inicio' | 'fin'>, dia: string): Tramo | null {
  const ini = b.inicio.slice(0, 16);
  const fin = b.fin.slice(0, 16);
  const desdeDia = `${dia}T00:00`;
  const hastaDia = `${sumarDias(dia, 1)}T00:00`;
  if (fin <= desdeDia || ini >= hastaDia) return null;
  return [ini <= desdeDia ? 0 : minutosDe(ini), fin >= hastaDia ? 24 * 60 : minutosDe(fin)];
}

/** Tramos de [desde, hasta) sin franja de atención (el día sin franjas queda todo fuera). */
export function fueraDeAtencion(franjas: readonly Franja[], [desde, hasta]: Tramo): Tramo[] {
  const ordenadas = franjas.map((f) => [minutosDe(f.horaInicio), minutosDe(f.horaFin)] as const).sort((a, b) => a[0] - b[0]);
  const huecos: Tramo[] = [];
  let cursor = desde;
  for (const [i, f] of ordenadas) {
    if (i > cursor) huecos.push([cursor, Math.min(i, hasta)]);
    cursor = Math.max(cursor, f);
  }
  if (cursor < hasta) huecos.push([cursor, hasta]);
  return huecos.filter(([a, b]) => b > a);
}

const TIPO_BLOQUEO: Record<string, string> = { FERIADO: 'Feriado', VACACIONES: 'Vacaciones', OTRO: 'Bloqueado' };

/** Oferta abierta de la lista de espera, con inicio y fin en hora local ("2026-12-04T16:00"). */
export interface OfertaGrilla {
  inicio: string;
  fin: string;
  prestacion: string;
  envios: number;
}

export interface DatosGrilla {
  dias: readonly string[];
  turnos: readonly TurnoAgenda[];
  bloqueos: readonly Bloqueo[];
  ofertas?: readonly OfertaGrilla[];
  horarios: readonly Franja[];
  hoy: string;
  alAbrir: (t: TurnoAgenda) => void;
  /** Solo en la vista semanal: la cabecera de cada día lleva a su vista diaria. */
  alElegirDia?: (dia: string) => void;
}

export function grilla(d: DatosGrilla): HTMLElement {
  const rango = rangoHoras(d.turnos, d.horarios);
  const [desde, hasta] = rango;
  const alto = ((hasta - desde) / 60) * PX_HORA;
  const posicion = (a: number, b: number): string => {
    const top = ((Math.max(a, desde) - desde) / 60) * PX_HORA;
    const h = ((Math.min(b, hasta) - Math.max(a, desde)) / 60) * PX_HORA;
    return `top:${top}px;height:${h}px`;
  };
  const conCabecera = d.alElegirDia !== undefined;

  const horas = el(
    'div',
    { attrs: { class: 'agenda__hours', 'aria-hidden': 'true' } },
    conCabecera ? el('div', { attrs: { class: 'agenda__dia-head' } }) : null,
    ...Array.from({ length: (hasta - desde) / 60 }, (_, i) => el('div', { attrs: { class: 'agenda__hour' }, text: `${String(desde / 60 + i).padStart(2, '0')}:00` })),
  );

  const columnas = d.dias.map((dia) => {
    const franjas = d.horarios.filter((f) => f.diaSemana === diaSemana(dia));
    const fuera = fueraDeAtencion(franjas, rango).map(([a, b]) => el('div', { attrs: { class: 'agenda__fuera', style: posicion(a, b), 'aria-hidden': 'true' } }));

    const bloqueos = d.bloqueos.flatMap((b) => {
      const tramo = tramoBloqueo(b, dia);
      if (!tramo || tramo[1] <= desde || tramo[0] >= hasta) return [];
      const [a, z] = tramo;
      const texto = `${hhmm(a)} a ${hhmm(z)}${b.motivo ? ` · ${b.motivo}` : ''}`;
      return [
        {
          ini: a,
          nodo: el(
            'div',
            { attrs: { class: 'evento evento--bloqueo', style: posicion(a, z), role: 'note', 'aria-label': `${TIPO_BLOQUEO[b.tipo] ?? 'Bloqueado'}: ${texto}` } },
            el('strong', { text: TIPO_BLOQUEO[b.tipo] ?? 'Bloqueado' }),
            el('span', { text: texto }),
          ),
        },
      ];
    });

    const delDia = d.turnos.filter((t) => t.inicio.slice(0, 10) === dia);
    const sobreturnos = delDia.filter((t) => t.esSobreturno);
    const turnos = delDia.map((t) => {
      const a = minutosDe(t.inicio);
      const z = Math.max(finDelDia(t), a + 1);
      const nombre = `${t.pacienteNombre} ${t.pacienteApellido}`;
      const linea = `${horaDe(t.inicio)} · ${t.prestacionNombre} · ${textoEstado(t)}`;
      const top = ((a - desde) / 60) * PX_HORA;
      const h = Math.max(((z - a) / 60) * PX_HORA - 2, MIN_ALTO);
      // Un turno corto (menos de ~40 min) no tiene alto para dos líneas: va todo en una.
      const corto = h < 44 ? 'evento--corto' : '';
      // El sobreturno va en la mitad derecha: el turno común que se le superpone se corre a la izquierda.
      const compartido = !t.esSobreturno && sobreturnos.some((s) => s.inicio < t.fin && t.inicio < s.fin);
      const clases = ['evento', `evento--${claseEstado(t)}`, t.esSobreturno ? 'evento--sobreturno' : '', compartido ? 'evento--mitad' : '', corto].filter(Boolean).join(' ');
      return {
        ini: a,
        nodo: el(
          'button',
          {
            attrs: {
              class: clases,
              type: 'button',
              style: `top:${top}px;height:${h}px`,
              'aria-label': `${nombre}, ${linea}${t.esSobreturno ? ', sobreturno' : ''}`,
              'data-turno': t.id,
            },
            on: { click: () => d.alAbrir(t) },
          },
          el('strong', { text: t.esSobreturno ? `${nombre} · ST` : nombre }),
          el('span', { text: linea }),
        ),
      };
    });

    // Horario liberado y ofrecido a la lista de espera (design system: .evento--oferta).
    const ofertas = (d.ofertas ?? [])
      .filter((o) => o.inicio.slice(0, 10) === dia)
      .map((o) => {
        const a = minutosDe(o.inicio);
        const z = o.fin.slice(0, 10) === dia ? minutosDe(o.fin) : 24 * 60;
        const h = Math.max(((z - a) / 60) * PX_HORA - 2, MIN_ALTO);
        const texto = `${horaDe(o.inicio)} · ${o.prestacion} · avisado a ${o.envios}`;
        return {
          ini: a,
          nodo: el(
            'div',
            {
              attrs: {
                class: `evento evento--oferta${h < 44 ? ' evento--corto' : ''}`,
                style: `top:${((a - desde) / 60) * PX_HORA}px;height:${h}px`,
                role: 'note',
                'aria-label': `Liberado y ofrecido a la lista de espera: ${texto}`,
              },
            },
            el('strong', { text: 'Liberado · ofrecido' }),
            el('span', { text: texto }),
          ),
        };
      });

    // Orden del DOM = orden temporal, para el teclado y los lectores de pantalla.
    const eventos = [...bloqueos, ...ofertas, ...turnos].sort((x, y) => x.ini - y.ini).map((e) => e.nodo);
    const cabecera = conCabecera
      ? el(
          'button',
          {
            attrs: { class: 'agenda__dia-head', type: 'button', 'aria-label': `Ver el día ${tituloDia(dia)}`, ...(dia === d.hoy ? { 'aria-current': 'date' } : {}) },
            on: { click: () => d.alElegirDia?.(dia) },
          },
          el('span', { text: DIAS_CORTOS[diaSemana(dia) - 1] ?? '' }),
          el('strong', { text: diaMes(dia) }),
        )
      : null;
    return el(
      'div',
      { attrs: { class: 'agenda__dia', role: 'group', 'aria-label': tituloDia(dia) } },
      cabecera,
      el('div', { attrs: { class: 'agenda__col', style: `height:${alto}px` } }, ...fuera, ...eventos),
    );
  });

  return el(
    'div',
    { attrs: { class: `agenda-scroll${conCabecera ? ' agenda-scroll--semana' : ''}` } },
    el('div', { attrs: { class: 'agenda', style: `--agenda-dias:${d.dias.length}` } }, horas, ...columnas),
  );
}

function hhmm(min: number): string {
  return min >= 24 * 60 ? '24:00' : `${String(Math.floor(min / 60)).padStart(2, '0')}:${String(min % 60).padStart(2, '0')}`;
}
