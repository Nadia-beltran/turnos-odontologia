// Contratos de GET /api/lista-espera (C-17). Los instantes de las ofertas vienen en UTC.

export type EstadoOferta = 'ABIERTA' | 'TOMADA' | 'EXPIRADA' | 'ANULADA';

export interface InscripcionPanel {
  id: string;
  pacienteId: string;
  nombre: string;
  apellido: string;
  /** Nombre de la prestación, o null si acepta cualquiera. */
  prestacion: string | null;
  fechaDesde: string;
  fechaHasta: string;
  creadaAt: string;
}

export interface OfertaPanel {
  id: string;
  inicio: string;
  fin: string;
  prestacion: string;
  estado: EstadoOferta;
  turnoAsignadoId: string | null;
  /** Cuántas personas recibieron el aviso. */
  envios: number;
}

export interface ListaEspera {
  inscripciones: InscripcionPanel[];
  ofertas: OfertaPanel[];
}

export const ESTADOS_OFERTA: Record<EstadoOferta, string> = {
  ABIERTA: 'Abierta',
  TOMADA: 'Tomada',
  EXPIRADA: 'Expirada',
  ANULADA: 'Anulada',
};

/** Instante UTC → "2026-12-04T16:00" en la zona del consultorio (mismo formato que usa la agenda). */
export function aLocal(instante: string, zona: string): string {
  const partes = new Intl.DateTimeFormat('en-CA', {
    timeZone: zona,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(new Date(instante));
  const p = (t: string): string => partes.find((x) => x.type === t)?.value ?? '';
  return `${p('year')}-${p('month')}-${p('day')}T${p('hour')}:${p('minute')}`;
}
