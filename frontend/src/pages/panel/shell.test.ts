import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../router';
import { alSesionVencida, api } from '../../shared/api';
import { SECCIONES, type Seccion } from './shell';
import { arrancar, json, servidor, sinSesion, texto } from '../../test/servidor';

const base = {
  id: 'u1',
  nombre: 'Ana Pérez',
  email: 'ana@estudio.test',
  rol: 'ODONTOLOGO',
  emailVerificado: true,
  consultorio: { id: 'c1', nombre: 'Estudio Pérez', slug: 'estudio-perez', estado: 'ACTIVO' },
};
const usuario = (cambios: Record<string, unknown> = {}): Response => json(200, { ...base, ...cambios });

/** me responde 200 hasta que la ruta indicada cierra la sesión (logout o vencimiento). */
function sesionQueTermina(ruta: string, respuesta: Response): Record<string, () => Response> {
  let abierta = true;
  return {
    'GET /api/auth/me': () => (abierta ? usuario() : sinSesion()),
    [ruta]: () => {
      abierta = false;
      return respuesta.clone();
    },
  };
}

let router: Router | undefined;
function abrir(path: string): HTMLElement {
  const r = arrancar(path);
  router = r.router;
  return r.root;
}
const shellListo = (root: HTMLElement): Promise<void> => vi.waitFor(() => expect(root.querySelector('.shell')).not.toBeNull());
const navTextos = (root: HTMLElement): string[] => [...root.querySelectorAll('.nav-list a')].map((a) => a.textContent ?? '');

afterEach(() => {
  router?.stop();
  router = undefined;
  alSesionVencida(null);
  vi.unstubAllGlobals();
});

describe('guard', () => {
  it('sin sesión redirige al login con volver y reemplaza el historial', async () => {
    servidor({ 'GET /api/auth/me': sinSesion });
    const largo = history.length;
    abrir('/panel/pacientes');
    await vi.waitFor(() => expect(location.pathname).toBe('/login'));
    expect(location.search).toBe('?volver=%2Fpanel%2Fpacientes');
    expect(history.length).toBe(largo);
  });

  it('muestra el estado de carga mientras consulta la sesión', () => {
    servidor({ 'GET /api/auth/me': () => new Promise<Response>(() => {}) as unknown as Response });
    const root = abrir('/panel/agenda');
    expect(texto(root)).toContain('Cargando tu panel');
  });

  it('/panel lleva a /panel/agenda sin sumar historial', async () => {
    servidor({ 'GET /api/auth/me': usuario() });
    const largo = history.length;
    const root = abrir('/panel');
    await vi.waitFor(() => expect(location.pathname).toBe('/panel/agenda'));
    await shellListo(root);
    expect(history.length).toBe(largo);
    expect(root.querySelector('[aria-current="page"]')?.textContent).toBe('Agenda');
  });

  it('un slug desconocido muestra "no encontrada" dentro del shell', async () => {
    servidor({ 'GET /api/auth/me': usuario() });
    const root = abrir('/panel/no-existe');
    await shellListo(root);
    expect(root.querySelector('main h1')?.textContent).toBe('Página no encontrada');
  });
});

describe('navegación por rol y datos', () => {
  it('ODONTOLOGO ve las cinco secciones, su nombre, rol y consultorio', async () => {
    servidor({ 'GET /api/auth/me': usuario() });
    const root = abrir('/panel/pacientes');
    await shellListo(root);
    expect(navTextos(root)).toEqual(['Agenda', 'Pacientes', 'Lista de espera', 'Reportes', 'Configuración']);
    expect(root.querySelector('[aria-current="page"]')?.textContent).toBe('Pacientes');
    expect(texto(root)).toContain('Ana Pérez');
    expect(texto(root)).toContain('Odontóloga/o');
    expect(texto(root)).toContain('Estudio Pérez');
  });

  it('RECEPCION no ve Reportes y en /panel/reportes recibe el aviso de permiso', async () => {
    servidor({ 'GET /api/auth/me': usuario({ rol: 'RECEPCION' }) });
    const root = abrir('/panel/reportes');
    await shellListo(root);
    expect(navTextos(root)).not.toContain('Reportes');
    expect(texto(root)).toContain('No tenés permiso para ver esta sección');
  });

  it('una sección sin pantalla muestra "Disponible pronto" con su título', async () => {
    servidor({ 'GET /api/auth/me': usuario() });
    // Todas las secciones reales ya tienen pantalla: se define una de prueba sin render.
    const prueba: Seccion = { slug: 'sin-pantalla', titulo: 'Sección de prueba', roles: ['ODONTOLOGO'], icono: [] };
    SECCIONES.push(prueba);
    try {
      const root = abrir('/panel/sin-pantalla');
      await shellListo(root);
      expect(root.querySelector('main h1')?.textContent).toBe('Sección de prueba');
      expect(texto(root)).toContain('Disponible pronto');
    } finally {
      SECCIONES.splice(SECCIONES.indexOf(prueba), 1);
    }
  });

  it('ADMIN_SAAS en /panel termina en /admin sin navegación del consultorio', async () => {
    const llamadas = servidor({ 'GET /api/auth/me': usuario({ rol: 'ADMIN_SAAS', consultorio: null }) });
    const largo = history.length;
    const root = abrir('/panel');
    await vi.waitFor(() => expect(location.pathname).toBe('/admin'));
    expect(root.querySelector('.nav-list')).toBeNull();
    expect(history.length).toBe(largo);
    expect(llamadas.filter((l) => l.url.startsWith('/api/') && l.url !== '/api/auth/me' && !l.url.startsWith('/api/admin/'))).toEqual([]);
  });

  it('ADMIN_SAAS en una sección del consultorio termina en /admin sin pedir APIs del consultorio', async () => {
    const llamadas = servidor({ 'GET /api/auth/me': usuario({ rol: 'ADMIN_SAAS', consultorio: null }) });
    abrir('/panel/agenda');
    await vi.waitFor(() => expect(location.pathname).toBe('/admin'));
    expect(llamadas.filter((l) => l.url.startsWith('/api/') && l.url !== '/api/auth/me' && !l.url.startsWith('/api/admin/'))).toEqual([]);
  });
});

describe('cierre de sesión', () => {
  it('cierra en la API y va a /login', async () => {
    const llamadas = servidor(sesionQueTermina('POST /api/auth/logout', new Response(null, { status: 204 })));
    const root = abrir('/panel/agenda');
    await shellListo(root);
    [...root.querySelectorAll('button')].find((b) => b.textContent === 'Cerrar sesión')?.click();
    await vi.waitFor(() => expect(location.pathname).toBe('/login'));
    expect(llamadas.some((l) => l.metodo === 'POST' && l.url === '/api/auth/logout')).toBe(true);
  });

  it('si la API falla, igual va a /login', async () => {
    servidor(sesionQueTermina('POST /api/auth/logout', json(500, { status: 500 })));
    const root = abrir('/panel/agenda');
    await shellListo(root);
    [...root.querySelectorAll('button')].find((b) => b.textContent === 'Cerrar sesión')?.click();
    await vi.waitFor(() => expect(location.pathname).toBe('/login'));
  });
});

describe('aviso de email sin verificar', () => {
  it('reenviar: deshabilita el botón durante la request y confirma', async () => {
    let responder: (r: Response) => void = () => {};
    servidor({
      'GET /api/auth/me': usuario({ emailVerificado: false }),
      'POST /api/auth/verificar-email/reenviar': () => new Promise<Response>((r) => (responder = r)) as unknown as Response,
    });
    const root = abrir('/panel/agenda');
    await shellListo(root);
    expect(texto(root)).toContain('Verificá tu email para activar las reservas online');
    const boton = [...root.querySelectorAll('button')].find((b) => b.textContent === 'Reenviar link');
    boton?.click();
    expect(boton?.disabled).toBe(true);
    responder(json(202, { mensaje: 'Te enviamos un link nuevo.' }));
    await vi.waitFor(() => expect(texto(root)).toContain('Te enviamos un link nuevo.'));
  });

  it('409: el aviso desaparece y se vuelve a consultar el usuario', async () => {
    let verificado = false;
    const llamadas = servidor({
      'GET /api/auth/me': () => usuario({ emailVerificado: verificado }),
      'POST /api/auth/verificar-email/reenviar': () => {
        verificado = true;
        return json(409, { status: 409, detail: 'Ya está verificado.' });
      },
    });
    const root = abrir('/panel/agenda');
    await shellListo(root);
    [...root.querySelectorAll('button')].find((b) => b.textContent === 'Reenviar link')?.click();
    await vi.waitFor(() => expect(llamadas.filter((l) => l.url === '/api/auth/me')).toHaveLength(2));
    await shellListo(root);
    await vi.waitFor(() => expect(texto(root)).not.toContain('Verificá tu email'));
  });

  it('RECEPCION ve el aviso sin el botón de reenvío', async () => {
    servidor({ 'GET /api/auth/me': usuario({ rol: 'RECEPCION', emailVerificado: false }) });
    const root = abrir('/panel/agenda');
    await shellListo(root);
    expect(texto(root)).toContain('Verificá tu email');
    expect(texto(root)).not.toContain('Reenviar link');
  });
});

describe('sesión vencida y permisos durante el uso', () => {
  it('un 401 de una pantalla del panel lleva al login con volver y vencida=1', async () => {
    servidor(sesionQueTermina('GET /api/turnos', sinSesion()));
    // Mismo hook que registra main.ts.
    alSesionVencida(() => router?.navigate(`/login?volver=${encodeURIComponent(location.pathname)}&vencida=1`));
    const root = abrir('/panel/agenda');
    await shellListo(root);
    await api('/api/turnos').catch(() => undefined);
    await vi.waitFor(() => expect(location.pathname).toBe('/login'));
    expect(location.search).toBe('?volver=%2Fpanel%2Fagenda&vencida=1');
  });

  it('un 403 no cierra la sesión ni navega', async () => {
    servidor({ 'GET /api/auth/me': usuario(), 'POST /api/algo': json(403, { status: 403, detail: 'No tenés permiso para esta acción.' }) });
    const root = abrir('/panel/agenda');
    await shellListo(root);
    await expect(api('/api/algo', { method: 'POST' })).rejects.toMatchObject({ status: 403 });
    expect(location.pathname).toBe('/panel/agenda');
    expect(root.querySelector('.shell')).not.toBeNull();
  });
});

describe('menú móvil', () => {
  it('abre con aria-expanded, cierra al elegir una sección y con Escape', async () => {
    servidor({ 'GET /api/auth/me': usuario() });
    const root = abrir('/panel/agenda');
    await shellListo(root);
    const menu = () => root.querySelector<HTMLButtonElement>('.shell__menu-btn');
    menu()?.click();
    expect(menu()?.getAttribute('aria-expanded')).toBe('true');
    expect(root.querySelector('.shell__nav')?.classList.contains('is-open')).toBe(true);
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(menu()?.getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(menu());

    menu()?.click();
    root.querySelector<HTMLAnchorElement>('.nav-list a[href="/panel/pacientes"]')?.click();
    await vi.waitFor(() => expect(root.querySelector('[aria-current="page"]')?.textContent).toBe('Pacientes'));
    expect(location.pathname).toBe('/panel/pacientes');
    expect(root.querySelector('.shell__nav')?.classList.contains('is-open')).toBe(false);
  });
});
