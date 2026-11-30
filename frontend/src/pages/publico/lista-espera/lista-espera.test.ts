import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../../router';
import { arrancar, json, servidor, texto, type Llamada, type Rutas } from '../../../test/servidor';
import { hoyEn, sumarDias } from '../../panel/agenda/fechas';
import { diaLargo } from './comun';

const CONSULTORIO = {
  nombre: 'Consultorio Dra. Pérez',
  direccion: 'Av. Colón 1234, Córdoba',
  telefono: '351 555-0101',
  emailContacto: 'turnos@perez.test',
  zonaHoraria: 'America/Argentina/Cordoba',
  aceptaReservas: true,
};
const PRESTACIONES = [
  { id: 'p1', nombre: 'Consulta', duracionMin: 30 },
  { id: 'p2', nombre: 'Limpieza', duracionMin: 45 },
];
const OFERTA = {
  estado: 'ABIERTA',
  inicio: '2030-12-04T16:00:00-03:00',
  fin: '2030-12-04T16:30:00-03:00',
  prestacion: 'Consulta',
  consultorio: { nombre: 'Consultorio Dra. Pérez', direccion: 'Av. Colón 1234, Córdoba', telefono: '351 555-0101', emailContacto: null },
};
const problema = (status: number, type: string, extra: Record<string, unknown> = {}): Response =>
  json(status, { type, title: 'x', status, detail: 'Detalle del servidor.', ...extra });

let router: Router | undefined;
let llamadas: Llamada[] = [];
function abrir(ruta: string, rutas: Rutas): HTMLElement {
  llamadas = servidor(rutas);
  const r = arrancar(ruta);
  router = r.router;
  return r.root;
}
const esperar = (root: HTMLElement, parte: string): Promise<void> => vi.waitFor(() => expect(texto(root)).toContain(parte));
function clic(root: HTMLElement, parte: string): void {
  const b = [...root.querySelectorAll<HTMLElement>('button, a')].find((e) => (e.textContent ?? '').includes(parte));
  if (!b) throw new Error(`no hay botón con "${parte}"`);
  b.click();
}
const input = (root: HTMLElement, name: string): HTMLInputElement => {
  const i = root.querySelector<HTMLInputElement>(`[name="${name}"]`);
  if (!i) throw new Error(`falta ${name}`);
  return i;
};
const llamadasA = (m: string, url: string): Llamada[] => llamadas.filter((l) => l.metodo === m && l.url === url);

afterEach(() => {
  router?.stop();
  router = undefined;
  vi.unstubAllGlobals();
});

describe('/c/:slug/lista-espera: inscripción', () => {
  const rutas = (extra: Rutas = {}): Rutas => ({
    'GET /api/public/c/estudio-perez': json(200, CONSULTORIO),
    'GET /api/public/c/estudio-perez/prestaciones': json(200, PRESTACIONES),
    ...extra,
  });
  const completar = (root: HTMLElement): void => {
    for (const [k, v] of Object.entries({ nombre: 'Lucía', apellido: 'Fernández', dni: '30123456', email: 'lucia@ejemplo.test', telefono: '351 555-0000' })) input(root, k).value = v;
  };
  const enviar = (root: HTMLElement): void => root.querySelector<HTMLFormElement>('form')?.requestSubmit();

  it('propone de hoy a dos semanas en la zona del consultorio y "Cualquiera" como prestación', async () => {
    const root = abrir('/c/estudio-perez/lista-espera', rutas());
    await esperar(root, 'Anotate en la lista de espera');
    const hoy = hoyEn('America/Argentina/Cordoba');
    expect(input(root, 'fechaDesde').value).toBe(hoy);
    expect(input(root, 'fechaHasta').value).toBe(sumarDias(hoy, 13));
    expect(input(root, 'fechaDesde').min).toBe(hoy);
    expect([...root.querySelectorAll('option')].map((o) => o.textContent)).toEqual(['Cualquiera', 'Consulta', 'Limpieza']);
    expect(root.querySelector('.pub__top')?.textContent).toContain('Consultorio Dra. Pérez');
  });

  it('valida campos y rango antes de enviar', async () => {
    const root = abrir('/c/estudio-perez/lista-espera', rutas());
    await esperar(root, 'Anotate en la lista de espera');
    input(root, 'fechaHasta').value = sumarDias(input(root, 'fechaDesde').value, -1);
    input(root, 'email').value = 'sin-arroba';
    enviar(root);
    expect(texto(root)).toContain('Tiene que ser igual o posterior a "Desde".');
    expect(texto(root)).toContain('Revisá el email');
    expect(texto(root)).toContain('Completá este campo.');
    expect(llamadasA('POST', '/api/public/c/estudio-perez/lista-espera')).toHaveLength(0);
  });

  it('se anota con prestación y muestra la confirmación', async () => {
    const root = abrir('/c/estudio-perez/lista-espera', rutas({
      'POST /api/public/c/estudio-perez/lista-espera': json(201, { id: 'i1', fechaDesde: '2030-12-01', fechaHasta: '2030-12-14', prestacionId: 'p2' }),
    }));
    await esperar(root, 'Anotate en la lista de espera');
    completar(root);
    input(root, 'fechaDesde').value = '2030-12-01';
    input(root, 'fechaHasta').value = '2030-12-14';
    (root.querySelector('select') as HTMLSelectElement).value = 'p2';
    enviar(root);
    await esperar(root, 'Ya estás en la lista de espera');
    expect(llamadasA('POST', '/api/public/c/estudio-perez/lista-espera')[0]?.body).toEqual({
      prestacionId: 'p2',
      fechaDesde: '2030-12-01',
      fechaHasta: '2030-12-14',
      nombre: 'Lucía',
      apellido: 'Fernández',
      dni: '30123456',
      email: 'lucia@ejemplo.test',
      telefono: '351 555-0000',
    });
    expect(texto(root)).toContain('Te avisamos a lucia@ejemplo.test');
    expect(texto(root)).toContain('Del domingo 1 de diciembre al sábado 14 de diciembre');
    expect(texto(root)).toContain('Limpieza');
  });

  it('sin prestación envía null', async () => {
    const root = abrir('/c/estudio-perez/lista-espera', rutas({
      'POST /api/public/c/estudio-perez/lista-espera': json(201, { id: 'i1', fechaDesde: '2030-12-01', fechaHasta: '2030-12-14', prestacionId: null }),
    }));
    await esperar(root, 'Anotate en la lista de espera');
    completar(root);
    enviar(root);
    await esperar(root, 'Cualquier prestación');
    expect((llamadasA('POST', '/api/public/c/estudio-perez/lista-espera')[0]?.body as Record<string, unknown>)['prestacionId']).toBeNull();
  });

  it('409 inscripción activa: lo avisa sin error', async () => {
    const root = abrir('/c/estudio-perez/lista-espera', rutas({ 'POST /api/public/c/estudio-perez/lista-espera': problema(409, '/problems/inscripcion-activa') }));
    await esperar(root, 'Anotate en la lista de espera');
    completar(root);
    enviar(root);
    await esperar(root, 'Tenés una inscripción activa en este consultorio.');
  });

  it('422: pide comunicarse con el consultorio con su contacto', async () => {
    const root = abrir('/c/estudio-perez/lista-espera', rutas({
      'POST /api/public/c/estudio-perez/lista-espera': problema(422, '/problems/contactar-consultorio', { detail: 'Comunicate con el consultorio para anotarte.', contacto: { telefono: '351 555-0101', email: null } }),
    }));
    await esperar(root, 'Anotate en la lista de espera');
    completar(root);
    enviar(root);
    await esperar(root, 'Comunicate con el consultorio para anotarte.');
    expect(root.querySelector('a[href="tel:3515550101"]')?.textContent).toBe('Llamar al 351 555-0101');
  });

  it('400 del rango se marca en el campo', async () => {
    const root = abrir('/c/estudio-perez/lista-espera', rutas({
      'POST /api/public/c/estudio-perez/lista-espera': json(400, { status: 400, detail: 'Datos inválidos.', errors: [{ field: 'fechaHasta', message: 'El rango de fechas no es válido para este consultorio.' }] }),
    }));
    await esperar(root, 'Anotate en la lista de espera');
    completar(root);
    enviar(root);
    await vi.waitFor(() => expect(input(root, 'fechaHasta').getAttribute('aria-invalid')).toBe('true'));
    expect(texto(root)).toContain('El rango de fechas no es válido para este consultorio.');
  });

  it('consultorio inexistente', async () => {
    const root = abrir('/c/nada/lista-espera', { 'GET /api/public/c/nada': problema(404, 'about:blank') });
    await esperar(root, 'No encontramos ese consultorio');
  });
});

describe('/o/:token: oferta', () => {
  const BASE = '/api/public/ofertas/tk9';

  it('abierta: muestra el turno y "Quiero este turno" lo toma', async () => {
    const root = abrir('/o/tk9', {
      [`GET ${BASE}`]: json(200, OFERTA),
      [`POST ${BASE}/aceptar`]: json(200, { turnoId: 't1', inicio: OFERTA.inicio, fin: OFERTA.fin, prestacion: 'Consulta' }),
    });
    await esperar(root, '¡Se liberó un turno!');
    expect(texto(root)).toContain('Miércoles 4 de diciembre');
    expect(texto(root)).toContain('16:00 a 16:30 · Consulta');
    expect(root.querySelector('a[href="/lista-espera/baja/tk9"]')).not.toBeNull();
    clic(root, 'Quiero este turno');
    await esperar(root, '¡El turno es tuyo!');
    expect(llamadasA('POST', `${BASE}/aceptar`)).toHaveLength(1);
    expect(root.querySelector('.chip--confirmado')?.textContent).toBe('Confirmado');
  });

  it('si otro lo tomó antes (409) lo dice y ofrece salir de la lista', async () => {
    const root = abrir('/o/tk9', { [`GET ${BASE}`]: json(200, OFERTA), [`POST ${BASE}/aceptar`]: problema(409, '/problems/oferta-tomada') });
    await esperar(root, '¡Se liberó un turno!');
    clic(root, 'Quiero este turno');
    await esperar(root, 'Este turno ya fue tomado');
    expect(texto(root)).toContain('Salir de la lista de espera');
    expect(root.querySelector('a[href="tel:3515550101"]')).not.toBeNull();
  });

  it('expirada (410) al aceptar', async () => {
    const root = abrir('/o/tk9', { [`GET ${BASE}`]: json(200, OFERTA), [`POST ${BASE}/aceptar`]: problema(410, '/problems/oferta-expirada') });
    await esperar(root, '¡Se liberó un turno!');
    clic(root, 'Quiero este turno');
    await esperar(root, 'Esta oferta expiró');
  });

  it('ya tomada al abrir: no ofrece "Quiero este turno"', async () => {
    const root = abrir('/o/tk9', { [`GET ${BASE}`]: json(200, { ...OFERTA, estado: 'TOMADA' }) });
    await esperar(root, 'Este turno ya fue tomado');
    expect(texto(root)).not.toContain('Quiero este turno');
  });

  it('expirada al abrir', async () => {
    const root = abrir('/o/tk9', { [`GET ${BASE}`]: json(200, { ...OFERTA, estado: 'EXPIRADA' }) });
    await esperar(root, 'Esta oferta expiró');
  });

  it('token desconocido: link no válido', async () => {
    const root = abrir('/o/tk9', { [`GET ${BASE}`]: problema(404, 'about:blank') });
    await esperar(root, 'Este link no es válido');
  });

  it('error de red al aceptar: deja reintentar', async () => {
    let n = 0;
    const root = abrir('/o/tk9', {
      [`GET ${BASE}`]: json(200, OFERTA),
      [`POST ${BASE}/aceptar`]: () => (++n === 1 ? problema(500, 'about:blank') : json(200, { turnoId: 't1', inicio: OFERTA.inicio, fin: OFERTA.fin, prestacion: 'Consulta' })),
    });
    await esperar(root, '¡Se liberó un turno!');
    clic(root, 'Quiero este turno');
    await esperar(root, 'No pudimos reservar el turno');
    clic(root, 'Quiero este turno');
    await esperar(root, '¡El turno es tuyo!');
  });
});

describe('/lista-espera/baja/:token', () => {
  const URL_BAJA = '/api/public/lista-espera/baja/tk1';

  it('abrir el link no da de baja: pide confirmar', async () => {
    const root = abrir('/lista-espera/baja/tk1', { [`POST ${URL_BAJA}`]: new Response(null, { status: 204 }) });
    await esperar(root, '¿Salir de la lista de espera?');
    expect(llamadasA('POST', URL_BAJA)).toHaveLength(0);
    clic(root, 'Salir de la lista de espera');
    await esperar(root, 'Listo, saliste de la lista');
    expect(llamadasA('POST', URL_BAJA)).toHaveLength(1);
  });

  it('token desconocido', async () => {
    const root = abrir('/lista-espera/baja/tk1', { [`POST ${URL_BAJA}`]: problema(404, 'about:blank') });
    await esperar(root, '¿Salir de la lista de espera?');
    clic(root, 'Salir de la lista de espera');
    await esperar(root, 'Este link no es válido');
  });
});

describe('helpers', () => {
  it('diaLargo toma la fecha del texto', () => {
    expect(diaLargo('2030-12-04T23:30:00-03:00')).toBe('miércoles 4 de diciembre');
    expect(diaLargo('2030-12-01')).toBe('domingo 1 de diciembre');
  });
});
