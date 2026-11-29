import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../router';
import { alSesionVencida } from '../../shared/api';
import { arrancar, json, servidor, sinSesion, texto, type Rutas } from '../../test/servidor';
import { proximoReinicio } from './admin';

// Todo ficticio: consultorios de ejemplo, emails @ejemplo.test.
const admin = { id: 'u0', nombre: 'Admin Ficticio', email: 'admin@ejemplo.test', rol: 'ADMIN_SAAS', emailVerificado: true, consultorio: null };
const odontologo = { ...admin, rol: 'ODONTOLOGO', consultorio: { id: 'c1', nombre: 'Estudio', slug: 'estudio', estado: 'ACTIVO' } };

const A = { id: 'a', nombre: 'Consultorio A', slug: 'consultorio-a', emailContacto: 'a@ejemplo.test', plan: 'GRATUITO', estado: 'ACTIVO', creadoEn: '2026-11-27T01:30:00Z' };
const C = { id: 'c', nombre: 'Consultorio C', slug: 'consultorio-c', emailContacto: 'c@ejemplo.test', plan: 'PAGO', estado: 'SUSPENDIDO', creadoEn: '2026-09-02T15:00:00Z' };
const B = { id: 'b', nombre: 'Consultorio B', slug: 'consultorio-b', emailContacto: 'b@ejemplo.test', plan: 'GRATUITO', estado: 'PENDIENTE_VERIFICACION', creadoEn: '2026-11-25T15:00:00Z' };

function metricas(enviados = 120, pendientesVencidos = 0): Response {
  return json(200, {
    consultorios: { activos: 6, pendientesVerificacion: 1, suspendidos: 1 },
    meses: ['2026-06', '2026-07', '2026-08', '2026-09', '2026-10', '2026-11'].map((mes, i) => ({ mes, turnos: i * 10, emailsEnviados: i * 100, emailsFallidos: i })),
    cuotaHoy: { enviados, cuotaDiaria: 300, porcentaje: Math.floor((enviados * 100) / 300), pendientesVencidos },
  });
}

const base = (extra: Rutas = {}): Rutas => ({
  'GET /api/auth/me': json(200, admin),
  'GET /api/admin/metricas': metricas(),
  'GET /api/admin/consultorios': json(200, [A, C]),
  ...extra,
});

let router: Router | undefined;
function abrir(path = '/admin'): HTMLElement {
  const r = arrancar(path);
  router = r.router;
  return r.root;
}
const listo = (root: HTMLElement): Promise<void> => vi.waitFor(() => expect(root.querySelector('.admin')).not.toBeNull());
const boton = (root: ParentNode, nombre: string): HTMLButtonElement => {
  const b = [...root.querySelectorAll('button')].find((x) => x.textContent === nombre);
  if (!b) throw new Error(`falta el botón ${nombre}`);
  return b;
};
const filaDe = (root: HTMLElement, nombre: string): HTMLTableRowElement =>
  [...root.querySelectorAll('tbody tr')].find((tr) => tr.textContent?.includes(nombre)) as HTMLTableRowElement;

afterEach(() => {
  router?.stop();
  router = undefined;
  alSesionVencida(null);
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('guard', () => {
  it('el administrador ve las métricas y la tabla de consultorios', async () => {
    servidor(base());
    const root = abrir();
    expect(texto(root)).toContain('Cargando la administración');
    await listo(root);
    expect(root.querySelector('h1')?.textContent).toBe('Administración');
    expect(texto(root)).toContain('consultorios activos · 1 sin verificar · 1 suspendidos');
    expect(root.querySelectorAll('tbody tr').length).toBeGreaterThan(2);
  });

  it('un odontólogo termina en /panel sin pedir la API de administración', async () => {
    const llamadas = servidor(base({ 'GET /api/auth/me': json(200, odontologo) }));
    abrir();
    await vi.waitFor(() => expect(location.pathname).toMatch(/^\/panel/));
    expect(llamadas.some((l) => l.url.startsWith('/api/admin/'))).toBe(false);
  });

  it('sin sesión termina en /login con volver=/admin', async () => {
    servidor(base({ 'GET /api/auth/me': sinSesion }));
    abrir();
    await vi.waitFor(() => expect(location.pathname).toBe('/login'));
    expect(new URLSearchParams(location.search).get('volver')).toBe('/admin');
  });
});

describe('métricas', () => {
  it('por debajo del umbral muestra "120 de 300 (40 %)" y ningún aviso', async () => {
    servidor(base());
    const root = abrir();
    await listo(root);
    expect(texto(root)).toContain('120 de 300 (40 %)');
    expect(root.querySelector('.alert')).toBeNull();
  });

  it('al 80 % avisa que solo salen los emails prioritarios', async () => {
    servidor(base({ 'GET /api/admin/metricas': metricas(250) }));
    const root = abrir();
    await listo(root);
    expect(root.querySelector('.alert--warning')?.textContent).toContain('solo salen los emails prioritarios');
  });

  it('agotada de día: los 12 pendientes salen hoy desde las 21:00', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2026-11-30T15:00:00Z')); // 12:00 en Buenos Aires
    servidor(base({ 'GET /api/admin/metricas': metricas(300, 12) }));
    const root = abrir();
    await listo(root);
    const aviso = root.querySelector('.alert--danger')?.textContent ?? '';
    expect(aviso).toContain('Cuota de email agotada (300 de 300)');
    expect(aviso).toContain('12 emails pendientes salen hoy desde las 21:00');
  });

  it('agotada de noche: salen mañana desde las 21:00, sin horas en UTC', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2026-12-01T01:00:00Z')); // 22:00 en Buenos Aires
    servidor(base({ 'GET /api/admin/metricas': metricas(300, 12) }));
    const root = abrir();
    await listo(root);
    expect(root.querySelector('.alert--danger')?.textContent).toContain('salen mañana desde las 21:00');
    expect(texto(root)).not.toContain('UTC');
  });

  it('proximoReinicio usa la zona de Buenos Aires', () => {
    expect(proximoReinicio(new Date('2026-11-30T15:00:00Z'))).toEqual({ hora: '21:00', dia: 'hoy' });
    expect(proximoReinicio(new Date('2026-12-01T01:00:00Z'))).toEqual({ hora: '21:00', dia: 'mañana' });
  });
});

describe('tabla de consultorios', () => {
  it('lista los consultorios con plan y etiqueta de estado, y la fecha de alta en hora de Buenos Aires', async () => {
    servidor(base({ 'GET /api/admin/consultorios': json(200, [A, C, B]) }));
    const root = abrir();
    await listo(root);
    const a = filaDe(root, 'Consultorio A');
    expect(a.querySelector<HTMLSelectElement>('select')?.value).toBe('GRATUITO');
    expect(a.querySelector('.chip')?.textContent).toBe('Activo');
    expect(a.textContent).toContain('26/11/2026'); // 2026-11-27T01:30Z es todavía el 26 en Buenos Aires
    expect(filaDe(root, 'Consultorio C').querySelector('.chip')?.textContent).toBe('Suspendido');
    expect(filaDe(root, 'Consultorio C').querySelector('select')?.value).toBe('PAGO');
    const b = filaDe(root, 'Consultorio B');
    expect(b.querySelector('.chip')?.textContent).toBe('Sin verificar');
    expect(b.querySelector('button')).toBeNull();
  });

  it('sin consultorios muestra el estado vacío', async () => {
    servidor(base({ 'GET /api/admin/consultorios': json(200, []) }));
    const root = abrir();
    await listo(root);
    expect(texto(root)).toContain('Todavía no hay consultorios registrados');
  });
});

describe('plan', () => {
  it('al elegir otro plan envía el PATCH, bloquea el control y actualiza la fila', async () => {
    const llamadas = servidor(base({ 'PATCH /api/admin/consultorios/a': json(200, { ...A, plan: 'PAGO' }) }));
    const root = abrir();
    await listo(root);
    const select = filaDe(root, 'Consultorio A').querySelector('select') as HTMLSelectElement;
    select.value = 'PAGO';
    select.dispatchEvent(new Event('change'));
    expect(select.disabled).toBe(true);
    await vi.waitFor(() => expect(root.querySelector('.alert--success')?.textContent ?? '').toContain('Consultorio A pasó a plan Pago'));
    expect(llamadas.find((l) => l.metodo === 'PATCH')?.body).toEqual({ plan: 'PAGO' });
    const nuevo = filaDe(root, 'Consultorio A').querySelector('select') as HTMLSelectElement;
    expect(nuevo).not.toBe(select);
    expect(nuevo.value).toBe('PAGO');
    expect(nuevo.disabled).toBe(false);
  });

  it('si la API falla el selector vuelve al plan anterior y muestra el error', async () => {
    servidor(base({ 'PATCH /api/admin/consultorios/a': json(500, { status: 500, detail: 'Ocurrió un error inesperado.' }) }));
    const root = abrir();
    await listo(root);
    const select = filaDe(root, 'Consultorio A').querySelector('select') as HTMLSelectElement;
    select.value = 'PAGO';
    select.dispatchEvent(new Event('change'));
    await vi.waitFor(() => expect(root.querySelector('.alert--danger')?.textContent).toContain('Ocurrió un error inesperado.'));
    expect(select.value).toBe('GRATUITO');
    expect(select.disabled).toBe(false);
  });
});

describe('suspender y reactivar', () => {
  it('suspender pide confirmación con el nombre y, al confirmar, envía el PATCH', async () => {
    const llamadas = servidor(base({ 'PATCH /api/admin/consultorios/a': json(200, { ...A, estado: 'SUSPENDIDO' }) }));
    const root = abrir();
    await listo(root);
    boton(filaDe(root, 'Consultorio A'), 'Suspender').click();
    const dialogo = document.querySelector('dialog') as HTMLDialogElement;
    expect(dialogo.textContent).toContain('¿Suspender Consultorio A?');
    expect(llamadas.some((l) => l.metodo === 'PATCH')).toBe(false);
    boton(dialogo, 'Suspender').click();
    await vi.waitFor(() => expect(filaDe(root, 'Consultorio A').querySelector('.chip')?.textContent).toBe('Suspendido'));
    expect(llamadas.find((l) => l.metodo === 'PATCH')?.body).toEqual({ estado: 'SUSPENDIDO' });
    expect(boton(filaDe(root, 'Consultorio A'), 'Reactivar')).toBeTruthy();
    expect(document.querySelector('dialog')).toBeNull();
  });

  it('Cancelar y Escape no envían nada y devuelven el foco a "Suspender"', async () => {
    const llamadas = servidor(base());
    const root = abrir();
    await listo(root);
    const suspender = boton(filaDe(root, 'Consultorio A'), 'Suspender');

    suspender.click();
    boton(document.querySelector('dialog') as HTMLDialogElement, 'Cancelar').click();
    expect(document.activeElement).toBe(suspender);

    suspender.click();
    (document.querySelector('dialog') as HTMLDialogElement).close(); // lo que hace el navegador con Escape
    expect(document.activeElement).toBe(suspender);

    expect(document.querySelector('dialog')).toBeNull();
    expect(llamadas.some((l) => l.metodo === 'PATCH')).toBe(false);
  });

  it('reactivar va directo, sin confirmación', async () => {
    const llamadas = servidor(base({ 'PATCH /api/admin/consultorios/c': json(200, { ...C, estado: 'ACTIVO' }) }));
    const root = abrir();
    await listo(root);
    boton(filaDe(root, 'Consultorio C'), 'Reactivar').click();
    expect(document.querySelector('dialog')).toBeNull();
    await vi.waitFor(() => expect(filaDe(root, 'Consultorio C').querySelector('.chip')?.textContent).toBe('Activo'));
    expect(llamadas.find((l) => l.metodo === 'PATCH')?.body).toEqual({ estado: 'ACTIVO' });
  });

  it('un 409 al reactivar deja la fila como estaba y muestra el mensaje', async () => {
    servidor(base({ 'PATCH /api/admin/consultorios/c': json(409, { status: 409, detail: 'El consultorio está ACTIVO y no puede pasar a ACTIVO.' }) }));
    const root = abrir();
    await listo(root);
    boton(filaDe(root, 'Consultorio C'), 'Reactivar').click();
    await vi.waitFor(() => expect(root.querySelector('.alert--danger')?.textContent).toContain('no puede pasar a ACTIVO'));
    expect(filaDe(root, 'Consultorio C').querySelector('.chip')?.textContent).toBe('Suspendido');
    expect(boton(filaDe(root, 'Consultorio C'), 'Reactivar').disabled).toBe(false);
  });
});

describe('errores y sesión', () => {
  it('si falla la carga muestra el aviso con "Probar de nuevo", que reintenta', async () => {
    let falla = true;
    servidor(base({ 'GET /api/admin/metricas': () => (falla ? json(500, { status: 500, detail: 'Ocurrió un error inesperado.' }) : metricas()) }));
    const root = abrir();
    await vi.waitFor(() => expect(texto(root)).toContain('No pudimos cargar la administración'));
    falla = false;
    boton(root, 'Probar de nuevo').click();
    await listo(root);
    expect(texto(root)).toContain('120 de 300');
  });

  it('muestra el email del administrador y "Cerrar sesión" lleva a /login', async () => {
    let abierta = true;
    const llamadas = servidor(base({
      'GET /api/auth/me': () => (abierta ? json(200, admin) : sinSesion()),
      'POST /api/auth/logout': () => {
        abierta = false;
        return new Response(null, { status: 204 });
      },
    }));
    const root = abrir();
    await listo(root);
    expect(root.querySelector('.admin__user')?.textContent).toContain('admin@ejemplo.test');
    boton(root, 'Cerrar sesión').click();
    await vi.waitFor(() => expect(location.pathname).toBe('/login'));
    expect(llamadas.some((l) => l.metodo === 'POST' && l.url === '/api/auth/logout')).toBe(true);
  });
});
