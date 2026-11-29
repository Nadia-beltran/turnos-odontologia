import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../router';
import { arrancar, enviar, json, servidor, sinSesion, texto } from '../../test/servidor';

const USUARIO = {
  id: 'u1',
  nombre: 'Ana Pérez',
  email: 'ana@estudio.test',
  rol: 'ODONTOLOGO',
  emailVerificado: true,
  consultorio: { id: 'c1', nombre: 'Estudio Pérez', slug: 'estudio-perez', estado: 'ACTIVO' },
};

/** me responde 401 hasta que el login tiene éxito, como el servidor real. */
function conLogin(): { 'GET /api/auth/me': () => Response; 'POST /api/auth/login': () => Response } {
  let logueado = false;
  return {
    'GET /api/auth/me': () => (logueado ? json(200, USUARIO) : sinSesion()),
    'POST /api/auth/login': () => {
      logueado = true;
      return json(200, USUARIO);
    },
  };
}

let router: Router | undefined;
function abrir(path: string): HTMLElement {
  const r = arrancar(path);
  router = r.router;
  return r.root;
}

afterEach(() => {
  router?.stop();
  router = undefined;
  vi.unstubAllGlobals();
});

describe('/login', () => {
  it('login exitoso navega al destino de volver', async () => {
    const llamadas = servidor(conLogin());
    const root = abrir('/login?volver=%2Fpanel%2Fpacientes');
    await vi.waitFor(() => expect(root.querySelector('form')).not.toBeNull());
    enviar(root, { email: ' ana@estudio.test ', password: 'secreta-123' });
    await vi.waitFor(() => expect(location.pathname).toBe('/panel/pacientes'));
    expect(llamadas.find((l) => l.url === '/api/auth/login')?.body).toEqual({ email: 'ana@estudio.test', password: 'secreta-123' });
  });

  it.each(['https://otro.example', '//otro.example'])('descarta el destino externo %s', async (volver) => {
    servidor(conLogin());
    const root = abrir(`/login?volver=${encodeURIComponent(volver)}`);
    await vi.waitFor(() => expect(root.querySelector('form')).not.toBeNull());
    enviar(root, { email: 'a@b.test', password: 'secreta-123' });
    // /panel redirige luego a /panel/agenda.
    await vi.waitFor(() => expect(location.pathname.startsWith('/panel')).toBe(true));
  });

  it('401: muestra el error, vacía la contraseña y no navega', async () => {
    servidor({ 'GET /api/auth/me': sinSesion, 'POST /api/auth/login': json(401, { status: 401, detail: 'Email o contraseña incorrectos.' }) });
    const root = abrir('/login');
    await vi.waitFor(() => expect(root.querySelector('form')).not.toBeNull());
    enviar(root, { email: 'a@b.test', password: 'mala-clave-1' });
    await vi.waitFor(() => expect(root.querySelector('[role="alert"]')?.textContent).toContain('Email o contraseña incorrectos.'));
    const pass = root.querySelector<HTMLInputElement>('input[name="password"]');
    expect(pass?.value).toBe('');
    expect(root.querySelector('label[for="' + (pass?.id ?? '') + '"]')?.textContent).toBe('Contraseña');
    expect(pass?.getAttribute('autocomplete')).toBe('current-password');
    expect(location.pathname).toBe('/login');
  });

  it('429: muestra el detail y el formulario vuelve a estar disponible', async () => {
    servidor({ 'GET /api/auth/me': sinSesion, 'POST /api/auth/login': json(429, { status: 429, detail: 'Demasiados intentos. Esperá un minuto.' }) });
    const root = abrir('/login');
    await vi.waitFor(() => expect(root.querySelector('form')).not.toBeNull());
    enviar(root, { email: 'a@b.test', password: 'secreta-123' });
    await vi.waitFor(() => expect(texto(root)).toContain('Demasiados intentos. Esperá un minuto.'));
    await vi.waitFor(() => expect(root.querySelector<HTMLButtonElement>('button[type="submit"]')?.disabled).toBe(false));
  });

  it('con sesión abierta navega a /panel sin mostrar el formulario', async () => {
    servidor({ 'GET /api/auth/me': json(200, USUARIO) });
    const root = abrir('/login');
    await vi.waitFor(() => expect(location.pathname.startsWith('/panel')).toBe(true));
    expect(root.querySelector('input[name="password"]')).toBeNull();
  });

  it('vencida=1 muestra el aviso de sesión vencida', async () => {
    servidor({ 'GET /api/auth/me': sinSesion });
    const root = abrir('/login?volver=%2Fpanel%2Fagenda&vencida=1');
    await vi.waitFor(() => expect(texto(root)).toContain('Tu sesión venció'));
  });
});

describe('/registro', () => {
  it('registro aceptado muestra "Revisá tu email" con enlace al login', async () => {
    const llamadas = servidor({ 'GET /api/auth/me': sinSesion, 'POST /api/auth/registro': json(202, { mensaje: 'ok' }) });
    const root = abrir('/registro');
    await vi.waitFor(() => expect(root.querySelector('form')).not.toBeNull());
    enviar(root, { nombreConsultorio: 'Estudio Pérez', nombre: 'Ana Pérez', email: 'ana@estudio.test', password: 'secreta-123' });
    await vi.waitFor(() => expect(texto(root)).toContain('Revisá tu email'));
    expect(root.querySelector('form')).toBeNull();
    expect(root.querySelector('a[href="/login"]')).not.toBeNull();
    expect(llamadas.find((l) => l.url === '/api/auth/registro')?.body).toEqual({
      nombreConsultorio: 'Estudio Pérez',
      nombre: 'Ana Pérez',
      email: 'ana@estudio.test',
      password: 'secreta-123',
    });
  });

  it('contraseña de 9 caracteres: no envía y marca el campo', async () => {
    const llamadas = servidor({ 'GET /api/auth/me': sinSesion });
    const root = abrir('/registro');
    await vi.waitFor(() => expect(root.querySelector('form')).not.toBeNull());
    enviar(root, { nombreConsultorio: 'E', nombre: 'A', email: 'a@b.test', password: '123456789' });
    await vi.waitFor(() => expect(texto(root)).toContain('Usá al menos 10 caracteres.'));
    expect(llamadas.some((l) => l.url === '/api/auth/registro')).toBe(false);
    expect(document.activeElement?.getAttribute('name')).toBe('password');
  });

  it('400 con error en email: lo muestra junto al campo, aria-invalid y foco', async () => {
    servidor({
      'GET /api/auth/me': sinSesion,
      'POST /api/auth/registro': json(400, { status: 400, detail: 'Datos inválidos.', errors: [{ field: 'email', message: 'Formato de email inválido' }] }),
    });
    const root = abrir('/registro');
    await vi.waitFor(() => expect(root.querySelector('form')).not.toBeNull());
    enviar(root, { nombreConsultorio: 'E', nombre: 'A', email: 'a@b', password: 'secreta-123' });
    const email = root.querySelector<HTMLInputElement>('input[name="email"]');
    await vi.waitFor(() => expect(email?.getAttribute('aria-invalid')).toBe('true'));
    expect(texto(root)).toContain('Formato de email inválido');
    expect(document.activeElement).toBe(email);
    expect(email?.value).toBe('a@b');
  });
});

describe('/verificar-email', () => {
  it('token válido: verifica, muestra el resultado y quita el token de la URL', async () => {
    const llamadas = servidor({ 'POST /api/auth/verificar-email': json(200, { mensaje: 'Tu email quedó verificado.' }) });
    const largo = history.length;
    const root = abrir('/verificar-email?token=abc123');
    expect(location.search).toBe('');
    expect(location.pathname).toBe('/verificar-email');
    expect(history.length).toBe(largo);
    await vi.waitFor(() => expect(texto(root)).toContain('Tu email quedó verificado'));
    expect(root.querySelector('a[href="/panel"]')).not.toBeNull();
    expect(llamadas.find((l) => l.url === '/api/auth/verificar-email')?.body).toEqual({ token: 'abc123' });
  });

  it('token vencido: explica y ofrece pedir uno nuevo', async () => {
    servidor({ 'POST /api/auth/verificar-email': json(400, { status: 400, type: 'urn:turnos:error:token-vencido', detail: 'x' }) });
    const root = abrir('/verificar-email?token=viejo');
    await vi.waitFor(() => expect(texto(root)).toContain('Este link venció'));
  });

  it('token inválido o ausente: link no válido con enlace al login', async () => {
    servidor({ 'POST /api/auth/verificar-email': json(400, { status: 400, type: 'urn:turnos:error:token-invalido', detail: 'x' }) });
    const root = abrir('/verificar-email?token=malo');
    await vi.waitFor(() => expect(texto(root)).toContain('Este link no es válido'));
    router?.stop();
    const sinToken = abrir('/verificar-email');
    expect(texto(sinToken)).toContain('Este link no es válido');
    expect(sinToken.querySelector('a[href="/login"]')).not.toBeNull();
  });
});

describe('/recuperar', () => {
  it('pedido: muestra siempre el mismo mensaje', async () => {
    servidor({ 'POST /api/auth/recuperar': json(202, { mensaje: 'ok' }) });
    const root = abrir('/recuperar');
    enviar(root, { email: 'ana@estudio.test' });
    await vi.waitFor(() => expect(texto(root)).toContain('Si existe una cuenta con ese email'));
  });

  it('restablecimiento exitoso con el token fuera de la URL', async () => {
    const llamadas = servidor({ 'POST /api/auth/restablecer': json(200, { mensaje: 'ok' }) });
    const root = abrir('/recuperar?token=tok');
    expect(location.search).toBe('');
    enviar(root, { password: 'nueva-clave-1', confirmacion: 'nueva-clave-1' });
    await vi.waitFor(() => expect(texto(root)).toContain('Listo, cambiaste tu contraseña'));
    expect(llamadas[0]?.body).toEqual({ token: 'tok', password: 'nueva-clave-1' });
  });

  it('confirmación distinta: no envía', async () => {
    const llamadas = servidor({});
    const root = abrir('/recuperar?token=tok');
    enviar(root, { password: 'nueva-clave-1', confirmacion: 'otra-clave-12' });
    await vi.waitFor(() => expect(texto(root)).toContain('Las contraseñas no coinciden.'));
    expect(llamadas).toHaveLength(0);
  });

  it('link vencido: ofrece pedir otro', async () => {
    servidor({ 'POST /api/auth/restablecer': json(400, { status: 400, type: 'urn:turnos:error:token-vencido', detail: 'x' }) });
    const root = abrir('/recuperar?token=tok');
    enviar(root, { password: 'nueva-clave-1', confirmacion: 'nueva-clave-1' });
    await vi.waitFor(() => expect(texto(root)).toContain('Este link ya no sirve'));
    expect(root.querySelector('a[href="/recuperar"]')).not.toBeNull();
  });
});
