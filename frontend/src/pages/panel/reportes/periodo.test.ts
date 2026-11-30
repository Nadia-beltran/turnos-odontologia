import { describe, expect, it } from 'vitest';
import { formatearTasa, mesEnCurso, validarPeriodo } from './periodo';

describe('mesEnCurso', () => {
  it('va del primer al último día del mes de hoy', () => {
    expect(mesEnCurso('2030-11-15')).toEqual({ desde: '2030-11-01', hasta: '2030-11-30' });
  });
  it('respeta febrero bisiesto y diciembre', () => {
    expect(mesEnCurso('2028-02-10')).toEqual({ desde: '2028-02-01', hasta: '2028-02-29' });
    expect(mesEnCurso('2030-12-31')).toEqual({ desde: '2030-12-01', hasta: '2030-12-31' });
  });
});

describe('validarPeriodo', () => {
  it('acepta un rango válido, incluso de un solo día y de 92 días', () => {
    expect(validarPeriodo('2030-11-01', '2030-11-01')).toBeNull();
    expect(validarPeriodo('2030-01-01', '2030-04-02')).toBeNull();
  });
  it('rechaza "hasta" anterior a "desde"', () => {
    expect(validarPeriodo('2030-11-10', '2030-11-09')).not.toBeNull();
  });
  it('rechaza más de 92 días y fechas vacías', () => {
    expect(validarPeriodo('2030-01-01', '2030-04-03')).not.toBeNull();
    expect(validarPeriodo('', '2030-11-09')).not.toBeNull();
  });
});

describe('formatearTasa', () => {
  it('muestra el porcentaje redondeado', () => {
    expect(formatearTasa(0.08)).toBe('8 %');
    expect(formatearTasa(0.3333)).toBe('33 %');
    expect(formatearTasa(0)).toBe('0 %');
  });
  it('sin turnos vencidos dice "Sin datos"', () => {
    expect(formatearTasa(null)).toBe('Sin datos');
  });
});
