import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../router';
import { arrancar, enviar, json, servidor, texto, type Llamada, type Rutas } from '../../test/servidor';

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
const BASE = '/api/public/c/estudio-perez';
const DISPO = `GET ${BASE}/disponibilidad?prestacion=p2&desde=2026-11-30&hasta=2026-12-13`;
const SLOTS = ['2026-12-02T09:00:00-03:00', '2026-12-02T10:30:00-03:00', '2026-12-03T09:00:00-03:00'];
const DATOS = { nombre: 'Lucía', apellido: 'Fernández', dni: '34567890', email: 'lucia@correo.com', telefono: '351 555-0199' };
const CUERPO = { prestacionId: 'p2', inicio: '2026-12-02T10:30:00-03:00', ...DATOS };
const RESERVA_OK = { id: 't1', inicio: '2026-12-02T10:30:00-03:00', fin: '2026-12-02T11:15:00-03:00', prestacion: 'Limpieza' };

const problema = (status: number, type: string, extra: Record<string, unknown> = {}): Response =>
  json(status, { type, title: 'x', status, detail: 'Detalle del servidor.', ...extra });

function base(extra: Rutas = {}): Rutas {
  return {
    [`GET ${BASE}`]: json(200, CONSULTORIO),
    [`GET ${BASE}/prestaciones`]: json(200, PRESTACIONES),
    [DISPO]: json(200, SLOTS),
    ...extra,
  };
}

let router: Router | undefined;
function abrir(path = '/c/estudio-perez'): HTMLElement {
  const r = arrancar(path);
  router = r.router;
  return r.root;
}

/** Click en el primer botón o enlace cuyo texto contiene `parte`. */
function clic(root: HTMLElement, parte: string): void {
  const el = [...root.querySelectorAll<HTMLElement>('button, a')].find((e) => (e.textContent ?? '').includes(parte));
  if (!el) throw new Error(`no hay botón con "${parte}": ${texto(root).slice(0, 200)}`);
  el.click();
}
const hay = (root: HTMLElement, parte: string): boolean => texto(root).includes(parte);
const esperar = (root: HTMLElement, parte: string): Promise<void> => vi.waitFor(() => expect(hay(root, parte)).toBe(true));

/** Llega hasta el formulario de datos con Limpieza a las 10:30. */
async function hastaDatos(root: HTMLElement): Promise<void> {
  await esperar(root, '¿Qué necesitás?');
  clic(root, 'Limpieza');
  clic(root, 'Continuar');
  await esperar(root, 'Elegí día y horario');
  await vi.waitFor(() => expect(root.querySelectorAll('.slot').length).toBe(2));
  clic(root, '10:30');
  clic(root, 'Continuar con 10:30');
  await esperar(root, 'Tus datos');
}

const reservas = (llamadas: Llamada[]): Llamada[] => llamadas.filter((l) => l.metodo === 'POST');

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

describe('/c/:slug: carga', () => {
  it('slug inexistente: mensaje sin datos de contacto', async () => {
    servidor({ [`GET ${BASE}`]: problema(404, 'about:blank') });
    const root = abrir();
    await esperar(root, 'No encontramos ese consultorio');
    expect(root.querySelector('a[href^="tel:"]')).toBeNull();
  });

  it('consultorio sin reservas online: contacto y sin pasos', async () => {
    const llamadas = servidor({ [`GET ${BASE}`]: json(200, { ...CONSULTORIO, aceptaReservas: false }) });
    const root = abrir();
    await esperar(root, 'Por ahora no se puede reservar online');
    expect(root.querySelector('a[href="tel:3515550101"]')).not.toBeNull();
    expect(root.querySelector('.steps')).toBeNull();
    expect(llamadas.some((l) => l.url.endsWith('/prestaciones'))).toBe(false);
  });

  it('muestra el consultorio y las prestaciones del paso 1', async () => {
    servidor(base());
    const root = abrir();
    await esperar(root, '¿Qué necesitás?');
    expect(hay(root, 'Consultorio Dra. Pérez')).toBe(true);
    expect([...root.querySelectorAll('.opcion')].map((o) => o.textContent)).toEqual(['Consulta30 min', 'Limpieza45 min']);
    expect(root.querySelector('.steps')?.getAttribute('aria-label')).toBe('Paso 1 de 3');
  });

  it('error del servidor al cargar: reintento', async () => {
    let falla = true;
    servidor(base({ [`GET ${BASE}`]: () => (falla ? problema(500, 'about:blank') : json(200, CONSULTORIO)) }));
    const root = abrir();
    await esperar(root, 'No pudimos completar la operación');
    falla = false;
    clic(root, 'Reintentar');
    await esperar(root, '¿Qué necesitás?');
  });
});

describe('/c/:slug: reserva en tres pasos', () => {
  it('flujo completo: pide la disponibilidad de la prestación y reserva con los datos', async () => {
    const llamadas = servidor(base({ [`POST ${BASE}/reservas`]: json(201, RESERVA_OK) }));
    const root = abrir();
    await hastaDatos(root);
    expect(hay(root, '10:30 a 11:15 · Limpieza')).toBe(true);
    enviar(root, DATOS);
    await esperar(root, '¡Listo, Lucía!');
    expect(reservas(llamadas).map((l) => l.body)).toEqual([CUERPO]);
    expect(root.querySelector('form')).toBeNull();
    expect(hay(root, 'Av. Colón 1234, Córdoba')).toBe(true);
    expect(hay(root, 'email')).toBe(true);
  });

  it('el botón de continuar del paso 1 espera una prestación', async () => {
    servidor(base());
    const root = abrir();
    await esperar(root, '¿Qué necesitás?');
    const continuar = [...root.querySelectorAll('button')].find((b) => b.textContent === 'Continuar');
    expect(continuar?.disabled).toBe(true);
    clic(root, 'Limpieza');
    expect([...root.querySelectorAll('button')].find((b) => b.textContent === 'Continuar')?.disabled).toBe(false);
  });

  it('cambiar de día muestra los horarios de ese día', async () => {
    servidor(base());
    const root = abrir();
    await esperar(root, '¿Qué necesitás?');
    clic(root, 'Limpieza');
    clic(root, 'Continuar');
    await vi.waitFor(() => expect(root.querySelectorAll('.day').length).toBe(2));
    expect([...root.querySelectorAll('.slot')].map((s) => s.textContent)).toEqual(['09:00', '10:30']);
    (root.querySelectorAll('.day')[1] as HTMLElement).click();
    expect([...root.querySelectorAll('.slot')].map((s) => s.textContent)).toEqual(['09:00']);
  });

  it('volver desde los datos conserva el horario y lo escrito', async () => {
    servidor(base());
    const root = abrir();
    await hastaDatos(root);
    enviar(root, { nombre: 'Lucía' });
    clic(root, 'Cambiar horario');
    await esperar(root, 'Elegí día y horario');
    expect(hay(root, 'Continuar con 10:30')).toBe(true);
    clic(root, 'Continuar con 10:30');
    await esperar(root, 'Tus datos');
    expect(root.querySelector<HTMLInputElement>('input[name="nombre"]')?.value).toBe('Lucía');
  });

  it('un campo vacío no envía y marca "Completá este campo."', async () => {
    const llamadas = servidor(base());
    const root = abrir();
    await hastaDatos(root);
    enviar(root, { ...DATOS, dni: '' });
    await vi.waitFor(() => expect(hay(root, 'Completá este campo.')).toBe(true));
    expect(reservas(llamadas)).toEqual([]);
    expect(document.activeElement?.getAttribute('name')).toBe('dni');
  });

  it('400 con error por campo: lo muestra junto al campo, con foco, y conserva los valores', async () => {
    servidor(
      base({ [`POST ${BASE}/reservas`]: json(400, { status: 400, detail: 'x', errors: [{ field: 'dni', message: 'Revisá el DNI.' }] }) }),
    );
    const root = abrir();
    await hastaDatos(root);
    enviar(root, DATOS);
    await esperar(root, 'Revisá el DNI.');
    const dni = root.querySelector<HTMLInputElement>('input[name="dni"]');
    expect(dni?.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(dni);
    expect(root.querySelector<HTMLInputElement>('input[name="email"]')?.value).toBe(DATOS.email);
  });
});

describe('/c/:slug: sin horarios', () => {
  it('rango vacío: aviso, enlace a la lista de espera y ventana siguiente', async () => {
    const llamadas = servidor(
      base({
        [DISPO]: json(200, []),
        [`GET ${BASE}/disponibilidad?prestacion=p2&desde=2026-12-14&hasta=2026-12-27`]: json(200, SLOTS),
      }),
    );
    const root = abrir();
    await esperar(root, '¿Qué necesitás?');
    clic(root, 'Limpieza');
    clic(root, 'Continuar');
    await esperar(root, 'No hay horarios en los próximos días');
    expect(root.querySelector('a[href="/c/estudio-perez/lista-espera"]')).not.toBeNull();
    clic(root, 'Ver más días');
    await vi.waitFor(() => expect(root.querySelectorAll('.slot').length).toBe(2));
    expect(llamadas.some((l) => l.url.includes('desde=2026-12-14'))).toBe(true);
  });
});

describe('/c/:slug: conflictos y rechazos', () => {
  const ALTERNATIVAS = ['2026-12-02T09:00:00-03:00', '2026-12-02T15:45:00-03:00', '2026-12-03T10:30:00-03:00'];

  it('409 con alternativas: las ofrece y reserva con los mismos datos', async () => {
    let intento = 0;
    const llamadas = servidor(
      base({
        [`POST ${BASE}/reservas`]: () =>
          ++intento === 1 ? problema(409, '/problems/horario-ocupado', { alternativas: ALTERNATIVAS }) : json(201, { ...RESERVA_OK, inicio: ALTERNATIVAS[1] }),
      }),
    );
    const root = abrir();
    await hastaDatos(root);
    enviar(root, DATOS);
    await esperar(root, 'Ese horario ya no está disponible');
    expect(root.querySelectorAll('.slot').length).toBe(3);
    clic(root, '15:45');
    clic(root, 'Reservar');
    await esperar(root, '¡Listo, Lucía!');
    expect(reservas(llamadas).map((l) => l.body)).toEqual([CUERPO, { ...CUERPO, inicio: ALTERNATIVAS[1] }]);
  });

  it('409 sin alternativas: enlace a la lista de espera y ver otros días', async () => {
    servidor(base({ [`POST ${BASE}/reservas`]: problema(409, '/problems/horario-ocupado', { alternativas: [] }) }));
    const root = abrir();
    await hastaDatos(root);
    enviar(root, DATOS);
    await esperar(root, 'Ese horario ya no está disponible');
    expect(root.querySelector('a[href="/c/estudio-perez/lista-espera"]')).not.toBeNull();
    clic(root, 'Ver otros días');
    await esperar(root, 'Elegí día y horario');
  });

  it('422 apellido: contacto y volver a los datos sin perderlos', async () => {
    servidor(base({ [`POST ${BASE}/reservas`]: problema(422, '/problems/contactar-consultorio', { contacto: { telefono: '351 555-0101', email: null } }) }));
    const root = abrir();
    await hastaDatos(root);
    enviar(root, DATOS);
    await esperar(root, 'No pudimos reservar online');
    expect(root.querySelector('a[href="tel:3515550101"]')).not.toBeNull();
    expect(hay(root, DATOS.dni)).toBe(false);
    clic(root, 'Revisar mis datos');
    await esperar(root, 'Tus datos');
    expect(root.querySelector<HTMLInputElement>('input[name="dni"]')?.value).toBe(DATOS.dni);
  });

  it('422 tope de turnos activos', async () => {
    servidor(base({ [`POST ${BASE}/reservas`]: problema(422, '/problems/limite-turnos-dni') }));
    const root = abrir();
    await hastaDatos(root);
    enviar(root, DATOS);
    await esperar(root, 'Ya tenés turnos reservados');
    expect(root.querySelector('a[href="tel:3515550101"]')).not.toBeNull();
  });

  it('409 reservas no disponibles: mensaje del consultorio con su contacto', async () => {
    servidor(base({ [`POST ${BASE}/reservas`]: problema(409, '/problems/reservas-no-disponibles', { contacto: { telefono: '351 555-0101', email: null } }) }));
    const root = abrir();
    await hastaDatos(root);
    enviar(root, DATOS);
    await esperar(root, 'Por ahora no se puede reservar online');
  });

  it('429: pide esperar y permite reintentar', async () => {
    servidor(base({ [`POST ${BASE}/reservas`]: problema(429, 'about:blank') }));
    const root = abrir();
    await hastaDatos(root);
    enviar(root, DATOS);
    await esperar(root, 'Hiciste muchos intentos seguidos');
    clic(root, 'Reintentar');
    await esperar(root, 'Tus datos');
  });

  it('falla de red al reservar: alerta en el formulario y los datos se conservan', async () => {
    servidor(base({ [`POST ${BASE}/reservas`]: () => { throw new TypeError('network'); } }));
    const root = abrir();
    await hastaDatos(root);
    enviar(root, DATOS);
    await esperar(root, 'No pudimos conectarnos');
    expect(root.querySelector<HTMLInputElement>('input[name="apellido"]')?.value).toBe(DATOS.apellido);
  });
});
