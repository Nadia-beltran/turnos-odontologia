// Fechas de la agenda (C-13). La API entrega los instantes con el desplazamiento del consultorio
// (RN-EX-02): la fecha y la hora se toman del texto tal cual, sin convertir a la zona del navegador.

export const DIAS_CORTOS = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'] as const;
const DIAS_LARGOS = ['lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado', 'domingo'] as const;
const MESES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'] as const;

/** "2026-12-02T10:30:00-03:00" → "2026-12-02". */
export function fechaDe(iso: string): string {
  return iso.slice(0, 10);
}

/** "2026-12-02T10:30:00-03:00" → "10:30". */
export function horaDe(iso: string): string {
  return iso.slice(11, 16);
}

/** "10:30" o un instante ISO → minutos desde la medianoche (630). */
export function minutosDe(horaOIso: string): number {
  const hhmm = horaOIso.length > 8 ? horaDe(horaOIso) : horaOIso.slice(0, 5);
  const [h, m] = hhmm.split(':').map(Number);
  return (h ?? 0) * 60 + (m ?? 0);
}

/** Fecha "YYYY-MM-DD" como Date a mediodía UTC: sirve para aritmética de días sin saltos de horario. */
function utc(fecha: string): Date {
  return new Date(`${fecha}T12:00:00Z`);
}

export function sumarDias(fecha: string, dias: number): string {
  const d = utc(fecha);
  d.setUTCDate(d.getUTCDate() + dias);
  return d.toISOString().slice(0, 10);
}

/** Día ISO de la semana: 1 = lunes … 7 = domingo. */
export function diaSemana(fecha: string): number {
  const d = utc(fecha).getUTCDay();
  return d === 0 ? 7 : d;
}

/** Lunes de la semana de `fecha`. */
export function lunesDe(fecha: string): string {
  return sumarDias(fecha, 1 - diaSemana(fecha));
}

/** Fecha de hoy en la zona del consultorio ("YYYY-MM-DD"). */
export function hoyEn(zona: string, ahora: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: zona, year: 'numeric', month: '2-digit', day: '2-digit' }).format(ahora);
}

/** "2026-12-02" → "Miércoles 2 de diciembre". */
export function tituloDia(fecha: string): string {
  const [, m, d] = fecha.split('-').map(Number);
  const dia = DIAS_LARGOS[diaSemana(fecha) - 1] ?? '';
  return `${dia.charAt(0).toUpperCase()}${dia.slice(1)} ${d} de ${MESES[(m ?? 1) - 1]}`;
}

/** Semana del lunes `lunes`: "30 de noviembre al 6 de diciembre". */
export function tituloSemana(lunes: string): string {
  const fin = sumarDias(lunes, 6);
  const [, m1, d1] = lunes.split('-').map(Number);
  const [, m2, d2] = fin.split('-').map(Number);
  return m1 === m2 ? `${d1} al ${d2} de ${MESES[(m2 ?? 1) - 1]}` : `${d1} de ${MESES[(m1 ?? 1) - 1]} al ${d2} de ${MESES[(m2 ?? 1) - 1]}`;
}

/** "2026-12-02" → "02/12". */
export function diaMes(fecha: string): string {
  return `${fecha.slice(8, 10)}/${fecha.slice(5, 7)}`;
}

/** "2026-12-02T10:30:00-03:00" → "Mié 02/12/2026 10:30". */
export function fechaHoraCorta(iso: string): string {
  const f = fechaDe(iso);
  return `${DIAS_CORTOS[diaSemana(f) - 1]} ${diaMes(f)}/${f.slice(0, 4)} ${horaDe(iso)}`;
}

/** Si el instante (con desplazamiento) ya empezó. */
export function yaEmpezo(iso: string, ahora: number = Date.now()): boolean {
  return Date.parse(iso) <= ahora;
}
