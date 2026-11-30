// Contratos de la API de C-19 (ficha clínica) y textos del catálogo provisorio (PA-05).

export type Cara = 'OCLUSAL' | 'MESIAL' | 'DISTAL' | 'VESTIBULAR' | 'LINGUAL_PALATINA' | 'PIEZA_COMPLETA';
export type Estado = 'SANO' | 'CARIES' | 'OBTURADO' | 'AUSENTE' | 'EXTRACCION_INDICADA' | 'CORONA' | 'ENDODONCIA' | 'IMPLANTE' | 'SELLADOR';
export type Situacion = 'EXISTENTE' | 'A_REALIZAR' | 'REALIZADO';

export interface Registro {
  id: string;
  pacienteId: string;
  pieza: number;
  cara: Cara;
  estado: Estado;
  situacion: Situacion;
  nota: string | null;
  registradoPor: string;
  /** Instante UTC ("2026-11-29T13:10:05Z"). */
  registradoAt: string;
  reemplazaId: string | null;
}

export interface Odontograma {
  vigente: Registro[];
  historial: Registro[];
}

export interface Evolucion {
  id: string;
  pacienteId: string;
  turnoId: string | null;
  texto: string;
  autorId: string;
  /** Instante UTC. */
  createdAt: string;
  rectificaId: string | null;
  rectificada: boolean;
}

export const CARAS: Record<Cara, string> = {
  OCLUSAL: 'Oclusal',
  MESIAL: 'Mesial',
  DISTAL: 'Distal',
  VESTIBULAR: 'Vestibular',
  LINGUAL_PALATINA: 'Lingual o palatina',
  PIEZA_COMPLETA: 'Pieza completa',
};

/** Orden en que se listan las caras (formulario e historial). */
export const ORDEN_CARAS: readonly Cara[] = ['PIEZA_COMPLETA', 'OCLUSAL', 'MESIAL', 'DISTAL', 'VESTIBULAR', 'LINGUAL_PALATINA'];

export const ESTADOS: Record<Estado, string> = {
  SANO: 'Sano',
  CARIES: 'Caries',
  OBTURADO: 'Obturado',
  SELLADOR: 'Sellador',
  CORONA: 'Corona',
  ENDODONCIA: 'Endodoncia',
  IMPLANTE: 'Implante',
  EXTRACCION_INDICADA: 'Extracción indicada',
  AUSENTE: 'Ausente',
};

export const SITUACIONES: Record<Situacion, string> = {
  EXISTENTE: 'Existente',
  A_REALIZAR: 'A realizar',
  REALIZADO: 'Realizado',
};

export const MAX_NOTA = 500;
export const MAX_EVOLUCION = 5000;

/** Instante UTC → "02/12/2026 10:31" en la zona del consultorio. */
export function fechaHora(instante: string, zona: string): string {
  const partes = new Intl.DateTimeFormat('es-AR', {
    timeZone: zona,
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(new Date(instante));
  const p = (t: string): string => partes.find((x) => x.type === t)?.value ?? '';
  return `${p('day')}/${p('month')}/${p('year')} ${p('hour')}:${p('minute')}`;
}
