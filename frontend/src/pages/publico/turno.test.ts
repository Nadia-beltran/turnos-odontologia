import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../router';
import { arrancar, json, servidor, texto, type Llamada, type Rutas } from '../../test/servidor';

const CONSULTORIO = {
  nombre: 'Consultorio Dra. Pérez',
  direccion: 'Av. Colón 1234, Córdoba',
  telefono: '351 555-0101',
  email: 'turnos@perez.test',
  zonaHoraria: 'America/Argentina/Cordoba',
  slug: 'estudio-perez',
};
const TODAS = { confirmar: true, cancelar: true, reprogramar: true };
const turno = (extra: Record<string, unknown> = {}): Record<string, unknown> => ({
  estado: 'RESERVADO',
  inicio: '2026-12-02T10:30:00-03:00',
  fin: '2026-12-02T11:15:00-03:00',
  prestacionId: 'p2',
  prestacion: 'Limpieza',
  limiteCancelacion: '2026-12-01T10:30:00-03:00',
  consultorio: CONSULTORIO,
  acciones: TODAS,
  ...extra,
});
const BASE = '/api/public/turnos/tk1';
const problema = (status: number, type: string, extra: Record<string, unknown> = {}): Response =>
  json(status, { type, title: 'x', status, detail: 'Detalle del servidor.', ...extra });
const CONTACTO = { telefono: '351 555-0101', email: null };

let router: Router | undefined;
function abrir(rutas: Rutas): { root: HTMLElement; llamadas: Llamada[] } {
  const llamadas = servidor(rutas);
  const r = arrancar('/t/tk1');
  router = r.router;
  return { root: r.root, llamadas };
}
function clic(root: HTMLElement, parte: string): void {
  const el = [...root.querySelectorAll<HTMLElement>('button, a')].find((e) => (e.textContent ?? '').includes(parte));
  if (!el) throw new Error(`no hay botón con "${parte}": ${texto(root).slice(0, 200)}`);
  el.click();
}
const hay = (root: HTMLElement, parte: string): boolean => texto(root).includes(parte);
const esperar = (root: HTMLElement, parte: string): Promise<void> => vi.waitFor(() => expect(hay(root, parte)).toBe(true));
const acciones = (root: HTMLElement): string[] => [...root.querySelectorAll('button, a')].map((e) => e.textContent ?? '');

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-11-30T15:00:00Z'));
});
afterEach(() => {
  router?.stop();
  router = undefined;
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

describe('/t/:token: resumen y acciones', () => {
  it('reservado con margen: tres acciones y la fecha límite', async () => {
    const { root } = abrir({ [`GET ${BASE}`]: json(200, turno()) });
    await esperar(root, 'Confirmar asistencia');
    expect(acciones(root)).toEqual(expect.arrayContaining(['Confirmar asistencia', 'Cambiar día u horario', 'Cancelar turno']));
    expect(hay(root, 'Reservado')).toBe(true);
    expect(hay(root, 'Miércoles 2 de diciembre')).toBe(true);
    expect(hay(root, '10:30 a 11:15 · Limpieza')).toBe(true);
    expect(hay(root, 'hasta el martes 1/12 a las 10:30')).toBe(true);
    expect(hay(root, 'Av. Colón 1234, Córdoba')).toBe(true);
  });

  it('menos de 24 h: confirmar sigue disponible y cancelar y cambiar pasan al contacto', async () => {
    const { root } = abrir({
      [`GET ${BASE}`]: json(200, turno({ inicio: '2026-12-01T10:30:00-03:00', fin: '2026-12-01T11:15:00-03:00', acciones: { confirmar: true, cancelar: false, reprogramar: false } })),
    });
    await esperar(root, 'Faltan menos de 24 h');
    expect(acciones(root)).toContain('Confirmar asistencia');
    expect(acciones(root)).not.toContain('Cancelar turno');
    expect(acciones(root)).not.toContain('Cambiar día u horario');
    expect(root.querySelector('a[href="tel:3515550101"]')).not.toBeNull();
    expect(hay(root, 'Mañana, martes 1')).toBe(true);
  });

  it('turno cerrado: solo lectura y enlace a reservar otro', async () => {
    const { root } = abrir({
      [`GET ${BASE}`]: json(200, turno({ estado: 'CANCELADO', acciones: { confirmar: false, cancelar: false, reprogramar: false } })),
    });
    await esperar(root, 'Este turno ya no se puede modificar');
    expect(root.querySelectorAll('button').length).toBe(0);
    expect(root.querySelector('a[href="/c/estudio-perez"]')).not.toBeNull();
    expect(root.querySelector('.turno-resumen--tachado')).not.toBeNull();
  });

  it('error del servidor: reintentar vuelve a cargar', async () => {
    let falla = true;
    const { root } = abrir({ [`GET ${BASE}`]: () => (falla ? problema(500, 'about:blank') : json(200, turno())) });
    await esperar(root, 'No pudimos completar la operación');
    falla = false;
    clic(root, 'Reintentar');
    await esperar(root, 'Confirmar asistencia');
  });
});

describe('/t/:token: link no válido', () => {
  it('con contacto: lo muestra sin distinguir el motivo', async () => {
    const { root } = abrir({ [`GET ${BASE}`]: problema(404, '/problems/link-no-valido', { motivo: 'REVOCADO', contacto: CONTACTO }) });
    await esperar(root, 'Este link no es válido');
    expect(root.querySelector('a[href="tel:3515550101"]')).not.toBeNull();
    expect(hay(root, 'REVOCADO')).toBe(false);
  });

  it('sin contacto: solo la marca y el texto', async () => {
    const { root } = abrir({ [`GET ${BASE}`]: problema(404, '/problems/link-no-valido', { motivo: 'INEXISTENTE' }) });
    await esperar(root, 'Este link no es válido');
    expect(root.querySelector('a[href^="tel:"]')).toBeNull();
    expect(hay(root, window.BRAND.name)).toBe(true);
  });

  it('un 404 al accionar también muestra el link no válido', async () => {
    const { root } = abrir({ [`GET ${BASE}`]: json(200, turno()), [`POST ${BASE}/confirmar`]: problema(404, '/problems/link-no-valido', { motivo: 'VENCIDO', contacto: CONTACTO }) });
    await esperar(root, 'Confirmar asistencia');
    clic(root, 'Confirmar asistencia');
    await esperar(root, 'Este link no es válido');
  });
});

describe('/t/:token: confirmar', () => {
  it('confirma y agradece', async () => {
    const { root, llamadas } = abrir({
      [`GET ${BASE}`]: json(200, turno()),
      [`POST ${BASE}/confirmar`]: json(200, turno({ estado: 'CONFIRMADO' })),
    });
    await esperar(root, 'Confirmar asistencia');
    clic(root, 'Confirmar asistencia');
    await esperar(root, '¡Gracias por confirmar!');
    expect(hay(root, 'Confirmado')).toBe(true);
    expect(llamadas.filter((l) => l.metodo === 'POST').length).toBe(1);
  });

  it('un turno ya confirmado se muestra sin error ni agradecimiento', async () => {
    const { root } = abrir({ [`GET ${BASE}`]: json(200, turno({ estado: 'CONFIRMADO' })) });
    await esperar(root, 'Confirmado');
    expect(hay(root, 'Gracias')).toBe(false);
    expect(hay(root, 'error')).toBe(false);
  });

  it('falla de red: avisa que el turno no cambió y deja reintentar', async () => {
    const { root } = abrir({
      [`GET ${BASE}`]: json(200, turno()),
      [`POST ${BASE}/confirmar`]: () => {
        throw new TypeError('network');
      },
    });
    await esperar(root, 'Confirmar asistencia');
    clic(root, 'Confirmar asistencia');
    await esperar(root, 'No pudimos conectar');
    expect(hay(root, 'Tu turno no cambió.')).toBe(true);
    expect(hay(root, 'Miércoles 2 de diciembre')).toBe(true);
    expect(acciones(root)).toContain('Reintentar');
  });
});

describe('/t/:token: cancelar', () => {
  const rutas = (): Rutas => ({
    [`GET ${BASE}`]: json(200, turno()),
    [`POST ${BASE}/cancelar`]: json(200, turno({ estado: 'CANCELADO', acciones: { confirmar: false, cancelar: false, reprogramar: false } })),
  });

  it('pide confirmación y mantener no hace ninguna request', async () => {
    const { root, llamadas } = abrir(rutas());
    await esperar(root, 'Cancelar turno');
    clic(root, 'Cancelar turno');
    await esperar(root, '¿Cancelamos tu turno?');
    expect(document.activeElement?.textContent).toBe('No, mantener el turno');
    clic(root, 'No, mantener el turno');
    await esperar(root, 'Confirmar asistencia');
    expect(llamadas.filter((l) => l.metodo === 'POST')).toEqual([]);
  });

  it('cancelar confirmado: muestra el turno tachado y el enlace para reservar otro', async () => {
    const { root, llamadas } = abrir(rutas());
    await esperar(root, 'Cancelar turno');
    clic(root, 'Cancelar turno');
    await esperar(root, '¿Cancelamos tu turno?');
    clic(root, 'Sí, cancelar turno');
    await esperar(root, 'Gracias por avisar');
    expect(root.querySelector('.turno-resumen--tachado')).not.toBeNull();
    expect(root.querySelector('a[href="/c/estudio-perez"]')?.textContent).toBe('Reservar otro turno');
    expect(llamadas.filter((l) => l.metodo === 'POST').map((l) => l.url)).toEqual([`${BASE}/cancelar`]);
  });

  it('409 fuera de plazo con la página abierta: pasa a la variante de menos de 24 h', async () => {
    const { root } = abrir({
      [`GET ${BASE}`]: json(200, turno()),
      [`POST ${BASE}/cancelar`]: problema(409, '/problems/fuera-de-plazo', { contacto: CONTACTO }),
    });
    await esperar(root, 'Cancelar turno');
    clic(root, 'Cancelar turno');
    clic(root, 'Sí, cancelar turno');
    await esperar(root, 'Ya no se puede cancelar online');
    expect(root.querySelector('a[href="tel:3515550101"]')).not.toBeNull();
    expect(acciones(root)).not.toContain('Cancelar turno');
  });
});

describe('/t/:token: reprogramar', () => {
  const DISPO = '/api/public/c/estudio-perez/disponibilidad?prestacion=p2&desde=2026-11-30&hasta=2026-12-13';
  const SLOTS = ['2026-12-03T09:00:00-03:00', '2026-12-04T10:30:00-03:00'];
  const NUEVO = { estado: 'RESERVADO', inicio: '2026-12-04T10:30:00-03:00', fin: '2026-12-04T11:15:00-03:00', prestacionId: 'p2', prestacion: 'Limpieza' };

  async function hastaSelector(rutas: Rutas): Promise<{ root: HTMLElement; llamadas: Llamada[] }> {
    const a = abrir({ [`GET ${BASE}`]: json(200, turno()), [`GET ${DISPO}`]: json(200, SLOTS), ...rutas });
    await esperar(a.root, 'Cambiar día u horario');
    clic(a.root, 'Cambiar día u horario');
    await vi.waitFor(() => expect(a.root.querySelectorAll('.day').length).toBe(2));
    return a;
  }

  it('elige otro horario de la misma prestación y reprograma', async () => {
    const { root, llamadas } = await hastaSelector({ [`POST ${BASE}/reprogramar`]: json(200, NUEVO) });
    (root.querySelectorAll('.day')[1] as HTMLElement).click();
    clic(root, '10:30');
    clic(root, 'Cambiar al');
    await esperar(root, 'Cambiamos tu turno');
    expect(llamadas.find((l) => l.url === `${BASE}/reprogramar`)?.body).toEqual({ nuevoInicio: '2026-12-04T10:30:00-03:00' });
    expect(hay(root, 'Viernes 4 de diciembre')).toBe(true);
    expect(hay(root, 'link nuevo')).toBe(true);
    expect(acciones(root)).not.toContain('Cancelar turno');
  });

  it('409 de horario ocupado: avisa que el turno original sigue reservado y deja elegir otro', async () => {
    const { root } = await hastaSelector({ [`POST ${BASE}/reprogramar`]: problema(409, '/problems/horario-ocupado') });
    clic(root, '09:00');
    clic(root, 'Cambiar al');
    await esperar(root, 'Ese horario ya no está disponible');
    expect(hay(root, 'sigue reservado')).toBe(true);
    expect(root.querySelectorAll('.day').length).toBeGreaterThan(0);
  });

  it('volver desde la reprogramación regresa al resumen', async () => {
    const { root } = await hastaSelector({});
    clic(root, 'Volver a mi turno');
    await esperar(root, 'Confirmar asistencia');
  });

  it('409 fuera de plazo al reprogramar: variante de menos de 24 h', async () => {
    const { root } = await hastaSelector({ [`POST ${BASE}/reprogramar`]: problema(409, '/problems/fuera-de-plazo', { contacto: CONTACTO }) });
    clic(root, '09:00');
    clic(root, 'Cambiar al');
    await esperar(root, 'Ya no se puede cambiar online');
  });
});
