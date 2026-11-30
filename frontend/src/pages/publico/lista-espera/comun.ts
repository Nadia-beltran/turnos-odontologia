// Helpers de las páginas públicas de la lista de espera (C-18).
import { tituloDia } from '../../panel/agenda/fechas';

/** "2026-12-04" o "2026-12-04T16:00:00-03:00" → "jueves 4 de diciembre" (la fecha se toma del texto, en hora del consultorio). */
export function diaLargo(fechaOIso: string): string {
  const t = tituloDia(fechaOIso.slice(0, 10));
  return t.charAt(0).toLowerCase() + t.slice(1);
}
