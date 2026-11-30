import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../../router';
import { arrancar, json, servidor, texto, type Llamada, type Rutas } from '../../../test/servidor';
import { aLocal } from './tipos';

const usuario = (): Response =>
  json(200, {
    id: 'u1',
    nombre: 'Ana Pérez',
    email: 'ana@estudio.test',
    rol: 'RECEPCION',
    emailVerificado: true,
    consultorio: { id: 'c1', nombre: 'Estudio Pérez', slug: 'estudio-perez', estado: 'ACTIVO' },
  });
const consultorio = { nombre: 'Estudio Pérez', slug: 'estudio-perez', emailContacto: 'turnos@estudio.test', telefono: null, direccion: null, zonaHoraria: 'America/Argentina/Buenos_Aires', estado: 'ACTIVO', anticipacionMinimaReservaMin: 60, horizonteReservaDias: 60, horasRecordatorio: 48 };
const inscripcion = (c: Record<string, unknown> = {}): Record<string, unknown> => ({
  id: 'i1',
  pacienteId: 'pa1',
  nombre: 'Lucía',
  apellido: 'Fernández',
  prestacion: null,
  fechaDesde: '2030-01-07',
  fechaHasta: '2030-01-20',
  creadaAt: '2030-01-05T13:00:00Z',
  ...c,
});
// 19:00Z son las 16:00 en Buenos Aires.
const oferta = (c: Record<string, unknown> = {}): Record<string, unknown> => ({
  id: 'o1',
  inicio: '2030-01-08T19:00:00Z',
  fin: '2030-01-08T19:30:00Z',
  prestacion: 'Consulta',
  estado: 'ABIERTA',
  turnoAsignadoId: null,
  envios: 3,
  ...c,
});

let router: Router | undefined;
let llamadas: Llamada[] = [];
function abrir(ruta: string, extra: Rutas = {}): HTMLElement {
  llamadas = servidor({
    'GET /api/auth/me': () => usuario(),
    'GET /api/consultorio': json(200, consultorio),
    'GET /api/lista-espera': json(200, { inscripciones: [inscripcion(), inscripcion({ id: 'i2', pacienteId: 'pa2', nombre: 'Juan', apellido: 'Gómez', prestacion: 'Limpieza' })], ofertas: [oferta(), oferta({ id: 'o2', inicio: '2030-01-09T13:00:00Z', fin: '2030-01-09T13:30:00Z', estado: 'TOMADA', turnoAsignadoId: 't9', envios: 2 })] }),
    ...extra,
  });
  const r = arrancar(ruta);
  router = r.router;
  return r.root;
}
const esperar = (root: HTMLElement, parte: string): Promise<void> => vi.waitFor(() => expect(texto(root)).toContain(parte));
const llamadasA = (m: string, url: string): Llamada[] => llamadas.filter((l) => l.metodo === m && l.url === url);
const boton = (root: ParentNode, nombre: string): HTMLButtonElement => {
  const b = [...root.querySelectorAll<HTMLButtonElement>('button')].find((x) => x.textContent === nombre || x.getAttribute('aria-label') === nombre);
  if (!b) throw new Error(`falta el botón ${nombre}`);
  return b;
};

afterEach(() => {
  router?.stop();
  router = undefined;
  document.querySelectorAll('dialog').forEach((d) => d.remove());
  vi.unstubAllGlobals();
});

describe('aLocal', () => {
  it('pasa el instante UTC a la hora del consultorio', () => {
    expect(aLocal('2030-01-08T19:00:00Z', 'America/Argentina/Buenos_Aires')).toBe('2030-01-08T16:00');
    expect(aLocal('2030-01-09T02:30:00Z', 'America/Argentina/Buenos_Aires')).toBe('2030-01-08T23:30');
  });
});

describe('/panel/lista-espera', () => {
  it('muestra resumen, inscriptos y ofertas con su estado', async () => {
    const root = abrir('/panel/lista-espera');
    await esperar(root, 'Fernández, Lucía');
    expect(texto(root)).toContain('2 personas esperan');
    expect(texto(root)).toContain('1 oferta abierta y 1 turno recuperado');
    expect(texto(root)).toContain('Cualquiera');
    expect(texto(root)).toContain('Limpieza');
    expect(texto(root)).toContain('07/01 al 20/01');
    expect(root.querySelector('a[href="/panel/pacientes?id=pa1"]')).not.toBeNull();
    const filas = [...root.querySelectorAll('section[aria-labelledby="le-ofertas"] tbody tr')];
    expect(filas[0]?.textContent).toContain('Mar 08/01/2030 16:00');
    expect(filas[0]?.textContent).toContain('Abierta');
    expect(filas[1]?.textContent).toContain('Tomada');
    expect(root.querySelector('a[href="/panel/agenda?vista=dia&fecha=2030-01-08"]')).not.toBeNull();
  });

  it('da de baja con confirmación y recarga', async () => {
    let bajas = 0;
    const root = abrir('/panel/lista-espera', {
      'DELETE /api/lista-espera/i1': () => {
        bajas++;
        return new Response(null, { status: 204 });
      },
    });
    await esperar(root, 'Fernández, Lucía');
    boton(root, 'Dar de baja a Lucía Fernández').click();
    await vi.waitFor(() => expect(document.querySelector('dialog')).not.toBeNull());
    boton(document.querySelector('dialog') as HTMLDialogElement, 'Dar de baja').click();
    await esperar(root, 'Inscripción dada de baja.');
    expect(bajas).toBe(1);
    expect(llamadasA('GET', '/api/lista-espera')).toHaveLength(2);
  });

  it('vacía: explica cómo se llena', async () => {
    const root = abrir('/panel/lista-espera', { 'GET /api/lista-espera': json(200, { inscripciones: [], ofertas: [] }) });
    await esperar(root, 'Nadie en lista de espera');
    expect(texto(root)).toContain('Sin ofertas desde hoy');
  });

  it('error al cargar con Reintentar', async () => {
    let falla = true;
    const root = abrir('/panel/lista-espera', {
      'GET /api/lista-espera': () => (falla ? json(500, { status: 500, detail: 'Error interno.' }) : json(200, { inscripciones: [], ofertas: [] })),
    });
    await esperar(root, 'No pudimos cargar la lista de espera');
    falla = false;
    boton(root, 'Reintentar').click();
    await esperar(root, 'Nadie en lista de espera');
  });
});

describe('agenda', () => {
  it('marca el horario liberado y ofrecido en su día', async () => {
    const root = abrir('/panel/agenda?vista=dia&fecha=2030-01-08', {
      'GET /api/consultorio/horarios': json(200, [{ diaSemana: 2, horaInicio: '09:00:00', horaFin: '18:00:00' }]),
      'GET /api/prestaciones': json(200, []),
      'GET /api/bloqueos': json(200, []),
      'GET /api/agenda?desde=2030-01-08&hasta=2030-01-08': json(200, []),
    });
    await vi.waitFor(() => expect(root.querySelector('.evento--oferta')).not.toBeNull());
    const ev = root.querySelector('.evento--oferta') as HTMLElement;
    expect(ev.textContent).toContain('Liberado · ofrecido');
    expect(ev.getAttribute('aria-label')).toBe('Liberado y ofrecido a la lista de espera: 16:00 · Consulta · avisado a 3');
    // La tomada no se dibuja como oferta.
    expect(root.querySelectorAll('.evento--oferta')).toHaveLength(1);
  });

  it('si la lista de espera falla, la agenda carga igual', async () => {
    const root = abrir('/panel/agenda?vista=dia&fecha=2030-01-08', {
      'GET /api/lista-espera': json(500, { status: 500, detail: 'Error interno.' }),
      'GET /api/consultorio/horarios': json(200, []),
      'GET /api/prestaciones': json(200, []),
      'GET /api/bloqueos': json(200, []),
      'GET /api/agenda?desde=2030-01-08&hasta=2030-01-08': json(200, []),
    });
    await esperar(root, 'Sin turnos');
  });
});
