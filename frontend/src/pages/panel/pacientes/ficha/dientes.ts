// Geometría del odontograma (FDI, RN-CL-03): qué piezas se ven en cada dentición, en qué orden,
// y qué cara corresponde a cada lado del dibujo de 5 caras del design system.
import type { Cara, Registro } from './tipos';

export type Denticion = 'PERMANENTE' | 'TEMPORARIA' | 'MIXTA';

export const DENTICIONES: Record<Denticion, string> = { PERMANENTE: 'Permanente', TEMPORARIA: 'Temporaria', MIXTA: 'Mixta' };

const rango = (cuadrante: number, n: number, desdeMedio: boolean): number[] =>
  Array.from({ length: n }, (_, i) => cuadrante * 10 + (desdeMedio ? i + 1 : n - i));

/** Una fila del odontograma tal como se ve: lado derecho del paciente a la izquierda de la pantalla. */
export interface Fila {
  nombre: string;
  izquierda: number[];
  derecha: number[];
}

const PERM_SUP: Fila = { nombre: 'Arcada superior permanente', izquierda: rango(1, 8, false), derecha: rango(2, 8, true) };
const PERM_INF: Fila = { nombre: 'Arcada inferior permanente', izquierda: rango(4, 8, false), derecha: rango(3, 8, true) };
const TEMP_SUP: Fila = { nombre: 'Arcada superior temporaria', izquierda: rango(5, 5, false), derecha: rango(6, 5, true) };
const TEMP_INF: Fila = { nombre: 'Arcada inferior temporaria', izquierda: rango(8, 5, false), derecha: rango(7, 5, true) };

export function filasDe(d: Denticion): Fila[] {
  if (d === 'PERMANENTE') return [PERM_SUP, PERM_INF];
  if (d === 'TEMPORARIA') return [TEMP_SUP, TEMP_INF];
  return [PERM_SUP, TEMP_SUP, TEMP_INF, PERM_INF];
}

/** La edad solo sugiere la dentición (RN-CL-03): menos de 6 años temporaria, de 6 a 12 mixta. */
export function denticionSugerida(fechaNacimiento: string | null, hoy: string): Denticion {
  if (!fechaNacimiento) return 'PERMANENTE';
  const [a1, m1, d1] = fechaNacimiento.split('-').map(Number);
  const [a2, m2, d2] = hoy.split('-').map(Number);
  let edad = (a2 ?? 0) - (a1 ?? 0);
  if ((m2 ?? 0) < (m1 ?? 0) || ((m2 ?? 0) === (m1 ?? 0) && (d2 ?? 0) < (d1 ?? 0))) edad--;
  if (edad < 6) return 'TEMPORARIA';
  if (edad <= 12) return 'MIXTA';
  return 'PERMANENTE';
}

/** Si la dentición elegida oculta piezas con registros, conviene avisarlo. */
export function piezasDe(d: Denticion): Set<number> {
  return new Set(filasDe(d).flatMap((f) => [...f.izquierda, ...f.derecha]));
}

export type Lado = 'arriba' | 'abajo' | 'izquierda' | 'derecha' | 'centro';

/**
 * Cara de cada lado del dibujo. Arriba es vestibular en la arcada superior y lingual en la inferior;
 * mesial es el lado que mira a la línea media (a la derecha en los cuadrantes 1, 4, 5 y 8).
 */
export function caraDe(pieza: number, lado: Lado): Exclude<Cara, 'PIEZA_COMPLETA'> {
  const cuadrante = Math.floor(pieza / 10);
  const superior = [1, 2, 5, 6].includes(cuadrante);
  const mesialDerecha = [1, 4, 5, 8].includes(cuadrante);
  switch (lado) {
    case 'centro':
      return 'OCLUSAL';
    case 'arriba':
      return superior ? 'VESTIBULAR' : 'LINGUAL_PALATINA';
    case 'abajo':
      return superior ? 'LINGUAL_PALATINA' : 'VESTIBULAR';
    case 'derecha':
      return mesialDerecha ? 'MESIAL' : 'DISTAL';
    case 'izquierda':
      return mesialDerecha ? 'DISTAL' : 'MESIAL';
  }
}

/** Las incisivas y caninas (posición 1 a 3) no tienen oclusal sino borde incisal. */
export function nombreCentro(pieza: number): string {
  return pieza % 10 <= 3 ? 'Incisal' : 'Oclusal';
}

/** Vigentes de una pieza, por cara. */
export function vigentesDe(vigente: readonly Registro[], pieza: number): Map<Cara, Registro> {
  return new Map(vigente.filter((r) => r.pieza === pieza).map((r) => [r.cara, r]));
}

/**
 * Agrega un registro recién creado sin volver a leer la ficha (cada lectura se audita, RN-CL-02):
 * pasa a ser el vigente de su pieza y cara.
 */
export function conRegistro(o: { vigente: Registro[]; historial: Registro[] }, r: Registro): { vigente: Registro[]; historial: Registro[] } {
  return {
    vigente: [...o.vigente.filter((v) => !(v.pieza === r.pieza && v.cara === r.cara)), r],
    historial: [...o.historial, r],
  };
}
