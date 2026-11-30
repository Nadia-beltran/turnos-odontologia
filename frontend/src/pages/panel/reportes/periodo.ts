// Período del reporte (C-22): mes en curso, validación y formato de la tasa.
import { sumarDias } from '../agenda/fechas';

/** Tope de la auditoría en C-21 (92 días); el de ausentismo es mayor, así que un solo filtro sirve a ambos. */
export const MAX_DIAS = 92;

export interface Periodo {
  desde: string;
  hasta: string;
}

/** Del primer al último día del mes de `hoy` ("YYYY-MM-DD"). */
export function mesEnCurso(hoy: string): Periodo {
  const desde = `${hoy.slice(0, 7)}-01`;
  const primeroSiguiente = new Date(Date.UTC(Number(hoy.slice(0, 4)), Number(hoy.slice(5, 7)), 1));
  return { desde, hasta: sumarDias(primeroSiguiente.toISOString().slice(0, 10), -1) };
}

/** Mensaje de error del período, o null si es válido. */
export function validarPeriodo(desde: string, hasta: string): string | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(desde) || !/^\d{4}-\d{2}-\d{2}$/.test(hasta)) return 'Elegí las dos fechas.';
  if (hasta < desde) return 'La fecha «desde» no puede ser posterior a «hasta».';
  const dias = (Date.parse(`${hasta}T00:00:00Z`) - Date.parse(`${desde}T00:00:00Z`)) / 86_400_000;
  return dias >= MAX_DIAS ? `El período puede abarcar hasta ${MAX_DIAS} días.` : null;
}

export function formatearTasa(tasa: number | null): string {
  return tasa === null ? 'Sin datos' : `${Math.round(tasa * 100)} %`;
}
