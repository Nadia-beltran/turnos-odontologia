import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../../router';
import { arrancar, json, servidor, texto, type Llamada, type Rutas } from '../../../test/servidor';

const usuario = (): Response =>
  json(200, {
    id: 'u1',
    nombre: 'Ana Pérez',
    email: 'ana@estudio.test',
    rol: 'RECEPCION',
    emailVerificado: true,
    consultorio: { id: 'c1', nombre: 'Estudio Pérez', slug: 'estudio-perez', estado: 'ACTIVO' },
  });

const lucia = { id: 'pa1', dni: '30123456', nombre: 'Lucía', apellido: 'Fernández', email: 'lucia@ejemplo.test', telefono: '11 5555-0000', fechaNacimiento: '1990-05-04' };
const ficha = {
  paciente: lucia,
  ausencias: 2,
  turnos: [
    { id: 't2', inicio: '2030-01-08T10:00:00-03:00', fin: '2030-01-08T10:30:00-03:00', estado: 'CONFIRMADO', esSobreturno: false, origen: 'ONLINE', pacienteId: 'pa1', pacienteNombre: 'Lucía', pacienteApellido: 'Fernández', prestacionId: 'p1', prestacionNombre: 'Consulta', pendienteRegistrar: false },
    { id: 't1', inicio: '2026-10-01T09:00:00-03:00', fin: '2026-10-01T09:30:00-03:00', estado: 'AUSENTE', esSobreturno: false, origen: 'CONSULTORIO', pacienteId: 'pa1', pacienteNombre: 'Lucía', pacienteApellido: 'Fernández', prestacionId: 'p1', prestacionNombre: 'Consulta', pendienteRegistrar: false },
  ],
};

let router: Router | undefined;
let llamadas: Llamada[] = [];

function abrir(query = '', extra: Rutas = {}): HTMLElement {
  llamadas = servidor({
    'GET /api/auth/me': () => usuario(),
    'GET /api/pacientes?q=Fern': json(200, [lucia]),
    'GET /api/pacientes/pa1': json(200, ficha),
    ...extra,
  });
  const r = arrancar(`/panel/pacientes${query}`);
  router = r.router;
  return r.root;
}

const listo = (root: HTMLElement, que: string): Promise<void> => vi.waitFor(() => expect(texto(root)).toContain(que));
const llamadasA = (m: string, url: string): Llamada[] => llamadas.filter((l) => l.metodo === m && l.url === url);
const boton = (root: ParentNode, nombre: string): HTMLButtonElement => {
  const b = [...root.querySelectorAll<HTMLButtonElement>('button')].find((x) => x.textContent === nombre);
  if (!b) throw new Error(`falta el botón ${nombre}`);
  return b;
};
const input = (root: ParentNode, name: string): HTMLInputElement => {
  const i = root.querySelector<HTMLInputElement>(`[name="${name}"]`);
  if (!i) throw new Error(`falta ${name}`);
  return i;
};

afterEach(() => {
  router?.stop();
  router = undefined;
  vi.unstubAllGlobals();
});

describe('búsqueda', () => {
  it('con menos de 2 caracteres no consulta la API', async () => {
    const root = abrir();
    await listo(root, 'Buscá un paciente');
    input(root, 'q').value = 'F';
    root.querySelector<HTMLFormElement>('form')?.requestSubmit();
    expect(texto(root)).toContain('Escribí al menos 2 caracteres.');
    expect(llamadas.filter((l) => l.url.startsWith('/api/pacientes'))).toHaveLength(0);
  });

  it('lista los resultados, deja la búsqueda en la URL y abre la ficha', async () => {
    const root = abrir();
    await listo(root, 'Buscá un paciente');
    input(root, 'q').value = 'Fern';
    root.querySelector<HTMLFormElement>('form')?.requestSubmit();
    await listo(root, 'Fernández, Lucía');
    expect(location.search).toBe('?q=Fern');
    expect(texto(root)).toContain('30123456');
    root.querySelector<HTMLAnchorElement>('td a')?.click();
    await listo(root, '2 ausencias');
    expect(location.search).toBe('?id=pa1');
  });

  it('sin resultados lo dice', async () => {
    const root = abrir('?q=Zz', { 'GET /api/pacientes?q=Zz': json(200, []) });
    await listo(root, 'No encontramos pacientes con "Zz"');
  });
});

describe('ficha', () => {
  it('muestra contacto, ausencias y turnos con su estado', async () => {
    const root = abrir('?id=pa1');
    await listo(root, '2 ausencias');
    expect(texto(root)).toContain('04/05/1990');
    expect(texto(root)).toContain('Mar 08/01/2030 10:00');
    expect(root.querySelector('.chip--confirmado')?.textContent).toBe('Confirmado');
    expect(root.querySelector('td .chip--ausente')?.textContent).toBe('Ausente');
    expect(root.querySelector('td a')?.getAttribute('href')).toBe('/panel/agenda?vista=dia&fecha=2030-01-08');
  });

  it('edita el contacto sin cambiar el DNI', async () => {
    const root = abrir('?id=pa1', { 'PUT /api/pacientes/pa1': json(200, { ...lucia, telefono: '11 4444-1111' }) });
    await listo(root, '2 ausencias');
    boton(root, 'Editar contacto').click();
    expect(input(root, 'dni').readOnly).toBe(true);
    input(root, 'telefono').value = '11 4444-1111';
    root.querySelector<HTMLFormElement>('form.form-paciente')?.requestSubmit();
    await listo(root, 'Datos guardados.');
    expect(llamadasA('PUT', '/api/pacientes/pa1')[0]?.body).toEqual({ nombre: 'Lucía', apellido: 'Fernández', email: 'lucia@ejemplo.test', telefono: '11 4444-1111', fechaNacimiento: '1990-05-04' });
    expect(llamadasA('GET', '/api/pacientes/pa1')).toHaveLength(2);
  });

  it('un id inexistente muestra el error con Reintentar', async () => {
    const root = abrir('?id=nada', { 'GET /api/pacientes/nada': json(404, { status: 404, detail: 'El paciente no existe.' }) });
    await listo(root, 'El paciente no existe.');
    expect(boton(root, 'Reintentar')).toBeTruthy();
  });
});

describe('alta', () => {
  it('un DNI repetido (409) se marca en el campo', async () => {
    const root = abrir('', { 'POST /api/pacientes': json(409, { status: 409, detail: 'Ya existe un paciente con ese DNI en el consultorio.' }) });
    await listo(root, 'Buscá un paciente');
    boton(root, '+ Paciente nuevo').click();
    for (const [k, v] of Object.entries({ dni: '30123456', nombre: 'Lucía', apellido: 'Fernández', email: 'lucia@ejemplo.test', telefono: '11 5555-0000' })) input(root, k).value = v;
    root.querySelector<HTMLFormElement>('form.form-paciente')?.requestSubmit();
    await vi.waitFor(() => expect(input(root, 'dni').getAttribute('aria-invalid')).toBe('true'));
    expect(texto(root)).toContain('Ya existe un paciente con ese DNI en el consultorio.');
  });

  it('valida los campos obligatorios y el email antes de enviar', async () => {
    const root = abrir();
    await listo(root, 'Buscá un paciente');
    boton(root, '+ Paciente nuevo').click();
    input(root, 'email').value = 'sin-arroba';
    root.querySelector<HTMLFormElement>('form.form-paciente')?.requestSubmit();
    expect(texto(root)).toContain('Completá este campo.');
    expect(texto(root)).toContain('Revisá el email');
    expect(llamadasA('POST', '/api/pacientes')).toHaveLength(0);
  });

  it('al guardar abre la ficha del paciente nuevo', async () => {
    const root = abrir('', { 'POST /api/pacientes': json(201, lucia) });
    await listo(root, 'Buscá un paciente');
    boton(root, '+ Paciente nuevo').click();
    for (const [k, v] of Object.entries({ dni: '30123456', nombre: 'Lucía', apellido: 'Fernández', email: 'lucia@ejemplo.test', telefono: '11 5555-0000' })) input(root, k).value = v;
    root.querySelector<HTMLFormElement>('form.form-paciente')?.requestSubmit();
    await listo(root, 'Paciente guardado.');
    expect(texto(root)).toContain('2 ausencias');
  });
});
