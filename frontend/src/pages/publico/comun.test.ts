import { describe, expect, it } from 'vitest';
import { agruparPorDia, aContacto, diaCorto, enlaceTelefono, iniciales, horaFin, tituloFecha, ventana } from './comun';

describe('tituloFecha', () => {
  it('dice Hoy y Mañana respecto de la fecha del consultorio', () => {
    expect(tituloFecha('2026-12-02', '2026-12-01')).toBe('Mañana, miércoles 2');
    expect(tituloFecha('2026-12-02', '2026-12-02')).toBe('Hoy, miércoles 2');
  });
  it('si no es ni hoy ni mañana, el título completo', () => {
    expect(tituloFecha('2026-12-02', '2026-11-30')).toBe('Miércoles 2 de diciembre');
  });
});

describe('iniciales', () => {
  it('primera y última palabra del nombre', () => {
    expect(iniciales('Consultorio Dra. Pérez')).toBe('CP');
    expect(iniciales('Estudio Sonrisa')).toBe('ES');
  });
  it('una sola palabra o vacío', () => {
    expect(iniciales('Sonrisa')).toBe('S');
    expect(iniciales('')).toBe('');
  });
});

describe('diaCorto', () => {
  it('día de la semana en minúscula y número', () => {
    expect(diaCorto('2026-12-02')).toBe('miércoles 2');
    expect(diaCorto('2026-12-12')).toBe('sábado 12');
  });
});

describe('aContacto', () => {
  it('toma teléfono y email, y descarta vacíos', () => {
    expect(aContacto({ telefono: '351 555-0101', email: 'a@b.test' })).toEqual({ telefono: '351 555-0101', email: 'a@b.test' });
    expect(aContacto({ telefono: ' ', email: 'a@b.test' })).toEqual({ telefono: null, email: 'a@b.test' });
  });
  it('sin ningún dato o con un valor que no es objeto, null', () => {
    expect(aContacto({ telefono: null, email: '' })).toBeNull();
    expect(aContacto('x')).toBeNull();
    expect(aContacto(undefined)).toBeNull();
  });
});

describe('agruparPorDia', () => {
  it('agrupa por la fecha del consultorio, en orden, sin convertir de zona', () => {
    const grupos = agruparPorDia([
      '2026-12-02T09:00:00-03:00',
      '2026-12-02T10:30:00-03:00',
      '2026-12-03T09:00:00-03:00',
    ]);
    expect(grupos.map((g) => g.fecha)).toEqual(['2026-12-02', '2026-12-03']);
    expect(grupos[0]?.horarios.map((h) => h.hora)).toEqual(['09:00', '10:30']);
    expect(grupos[0]?.horarios[1]?.iso).toBe('2026-12-02T10:30:00-03:00');
  });

  it('ordena aunque lleguen desordenados y devuelve vacío sin horarios', () => {
    const grupos = agruparPorDia(['2026-12-03T09:00:00-03:00', '2026-12-02T15:45:00-03:00']);
    expect(grupos.map((g) => g.fecha)).toEqual(['2026-12-02', '2026-12-03']);
    expect(agruparPorDia([])).toEqual([]);
  });
});

describe('horaFin', () => {
  it('suma la duración a la hora de inicio', () => {
    expect(horaFin('2026-12-02T10:30:00-03:00', 45)).toBe('11:15');
    expect(horaFin('2026-12-02T09:00:00-03:00', 30)).toBe('09:30');
  });
  it('pasa de hora correctamente', () => {
    expect(horaFin('2026-12-02T15:45:00-03:00', 60)).toBe('16:45');
  });
});

describe('enlaceTelefono', () => {
  it('arma un tel: con dígitos y el + inicial', () => {
    expect(enlaceTelefono('351 555-0101')).toBe('tel:3515550101');
    expect(enlaceTelefono('+54 351 555-0101')).toBe('tel:+543515550101');
  });
});

describe('ventana', () => {
  it('devuelve 14 días desde la fecha, y la siguiente continúa sin superponerse', () => {
    expect(ventana('2026-11-30', 0)).toEqual({ desde: '2026-11-30', hasta: '2026-12-13' });
    expect(ventana('2026-11-30', 1)).toEqual({ desde: '2026-12-14', hasta: '2026-12-27' });
  });
});
