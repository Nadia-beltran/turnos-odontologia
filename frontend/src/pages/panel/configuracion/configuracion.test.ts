import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../../router';
import { arrancar, json, servidor, texto, type Llamada, type Rutas } from '../../../test/servidor';
import { instanteEnZona, fechaLocal } from './bloqueos';
import { confirmar } from './comun';
import { ERROR_INVERTIDA, ERROR_SUPERPUESTA, franjasInvalidas } from './horarios';
import { duracionValida } from './prestaciones';

const usuario = (rol: 'ODONTOLOGO' | 'RECEPCION' = 'ODONTOLOGO'): Response =>
  json(200, {
    id: 'u1',
    nombre: 'Ana Pérez',
    email: 'ana@estudio.test',
    rol,
    emailVerificado: true,
    consultorio: { id: 'c1', nombre: 'Estudio Pérez', slug: 'estudio-perez', estado: 'ACTIVO' },
  });

const consultorio = {
  nombre: 'Estudio Pérez',
  slug: 'estudio-perez',
  emailContacto: 'turnos@estudio.test',
  telefono: '011 4555-1234',
  direccion: null,
  zonaHoraria: 'America/Argentina/Buenos_Aires',
  estado: 'ACTIVO',
  anticipacionMinimaReservaMin: 60,
  horizonteReservaDias: 60,
  horasRecordatorio: 48,
};

const semana = [1, 2, 3, 4, 5].map((d) => ({ diaSemana: d, horaInicio: '09:00:00', horaFin: '18:00:00' }));

const prestaciones = [
  { id: 'p1', nombre: 'Consulta', duracionMin: 30, reservableOnline: true, activa: true },
  { id: 'p2', nombre: 'Control', duracionMin: 20, reservableOnline: true, activa: false },
];

const navidad = { id: 'b1', inicio: '2026-12-25T00:00:00-03:00', fin: '2026-12-26T00:00:00-03:00', tipo: 'FERIADO', motivo: 'Navidad' };

let router: Router | undefined;
let llamadas: Llamada[] = [];

function abrir(hash = '', rol: 'ODONTOLOGO' | 'RECEPCION' = 'ODONTOLOGO', extra: Rutas = {}): HTMLElement {
  llamadas = servidor({
    'GET /api/auth/me': () => usuario(rol),
    'GET /api/consultorio': json(200, consultorio),
    'GET /api/consultorio/horarios': json(200, semana),
    'GET /api/prestaciones': json(200, prestaciones),
    'GET /api/bloqueos': json(200, [navidad]),
    ...extra,
  });
  const r = arrancar(`/panel/configuracion${hash}`);
  router = r.router;
  return r.root;
}

const listo = (root: HTMLElement, que: string): Promise<void> => vi.waitFor(() => expect(texto(root)).toContain(que));
const llamadasA = (m: string, url: string): Llamada[] => llamadas.filter((l) => l.metodo === m && l.url === url);
const boton = (root: ParentNode, nombre: string): HTMLButtonElement => {
  const b = [...root.querySelectorAll<HTMLButtonElement>('button')].find((x) => x.textContent === nombre || x.getAttribute('aria-label') === nombre);
  if (!b) throw new Error(`falta el botón ${nombre}`);
  return b;
};
const panelVisible = (root: HTMLElement): HTMLElement => {
  const p = [...root.querySelectorAll<HTMLElement>('[role=tabpanel]')].find((x) => !x.hidden);
  if (!p) throw new Error('sin panel visible');
  return p;
};
const input = (root: ParentNode, name: string): HTMLInputElement => {
  const i = root.querySelector<HTMLInputElement>(`[name="${name}"]`);
  if (!i) throw new Error(`falta ${name}`);
  return i;
};
const enviarForm = (root: ParentNode): void => root.querySelector('form')?.requestSubmit();
/** Elige la acción del <dialog> de confirmación abierto. */
const responderDialogo = async (accion: string): Promise<void> => {
  await vi.waitFor(() => expect(document.querySelector('dialog')).not.toBeNull());
  boton(document.querySelector('dialog') as HTMLDialogElement, accion).click();
};

afterEach(() => {
  router?.stop();
  router = undefined;
  vi.unstubAllGlobals();
  document.querySelectorAll('dialog').forEach((d) => d.remove());
});

describe('pestañas', () => {
  it('abre Datos y link por defecto y ya no muestra "Disponible pronto"', async () => {
    const root = abrir();
    await listo(root, 'Tu link de reservas');
    expect(root.querySelector('#tab-datos')?.getAttribute('aria-selected')).toBe('true');
    expect(location.hash).toBe('#datos');
    expect(texto(root)).not.toContain('Disponible pronto');
  });

  it('abre la pestaña del fragmento', async () => {
    const root = abrir('#bloqueos');
    await listo(root, 'Nuevo bloqueo');
    expect(root.querySelector('#tab-bloqueos')?.getAttribute('aria-selected')).toBe('true');
  });

  it('cambiar de pestaña no vuelve a consultar la sesión y las flechas mueven el foco', async () => {
    const root = abrir();
    await listo(root, 'Tu link de reservas');
    (root.querySelector('#tab-horarios') as HTMLButtonElement).click();
    await listo(root, 'Horario de atención');
    expect(location.hash).toBe('#horarios');
    root.querySelector('#tab-horarios')?.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }));
    expect(document.activeElement?.id).toBe('tab-prestaciones');
    expect(llamadasA('GET', '/api/auth/me')).toHaveLength(1);
  });

  it('error de red al cargar y "Reintentar"', async () => {
    let falla = true;
    const root = abrir('#prestaciones', 'ODONTOLOGO', {
      'GET /api/prestaciones': () => {
        if (falla) throw new TypeError('sin red');
        return json(200, prestaciones);
      },
    });
    await listo(root, 'No pudimos cargar las prestaciones');
    falla = false;
    boton(root, 'Reintentar').click();
    await listo(root, 'Consulta');
  });
});

describe('confirmar', () => {
  it('resuelve true con la acción y false con Cancelar', async () => {
    const si = confirmar('¿Seguro?', 'Texto', 'Eliminar');
    await responderDialogo('Eliminar');
    await expect(si).resolves.toBe(true);
    const no = confirmar('¿Seguro?', 'Texto', 'Eliminar');
    await responderDialogo('Cancelar');
    await expect(no).resolves.toBe(false);
    expect(document.querySelector('dialog')).toBeNull();
  });
});

describe('datos y link', () => {
  it('guarda y envía las reglas vigentes sin cambios', async () => {
    let responder: (r: Response) => void = () => {};
    const root = abrir('', 'ODONTOLOGO', {
      'PUT /api/consultorio': () => new Promise<Response>((r) => (responder = r)) as unknown as Response,
    });
    await listo(root, 'Datos del consultorio');
    input(root, 'nombre').value = 'Estudio Sur';
    enviarForm(root);
    await vi.waitFor(() => expect(llamadasA('PUT', '/api/consultorio')).toHaveLength(1));
    expect(boton(root, 'Guardando…').disabled).toBe(true);
    expect(llamadasA('PUT', '/api/consultorio')[0]?.body).toMatchObject({ nombre: 'Estudio Sur', horasRecordatorio: 48, anticipacionMinimaReservaMin: 60 });
    responder(json(200, { ...consultorio, nombre: 'Estudio Sur' }));
    await listo(root, 'Cambios guardados.');
  });

  it('409 marca el slug', async () => {
    const root = abrir('', 'ODONTOLOGO', { 'PUT /api/consultorio': json(409, { status: 409, detail: 'slug en uso' }) });
    await listo(root, 'Datos del consultorio');
    input(root, 'slug').value = 'consultorio-sur';
    enviarForm(root);
    await listo(root, 'Ese link ya lo usa otro consultorio.');
    expect(input(root, 'slug').getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(input(root, 'slug'));
  });

  it('un slug con formato inválido no se envía', async () => {
    const root = abrir();
    await listo(root, 'Datos del consultorio');
    input(root, 'slug').value = 'Mi Consultorio';
    enviarForm(root);
    await vi.waitFor(() => expect(input(root, 'slug').getAttribute('aria-invalid')).toBe('true'));
    expect(llamadasA('PUT', '/api/consultorio')).toHaveLength(0);
  });

  it('copia el link del slug guardado aunque el campo esté editado', async () => {
    const writeText = vi.fn(() => Promise.resolve());
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    const root = abrir();
    await listo(root, 'Tu link de reservas');
    input(root, 'slug').value = 'otro-slug';
    boton(root, 'Copiar link').click();
    await listo(root, 'Link copiado.');
    expect(writeText).toHaveBeenCalledWith(`${location.origin}/c/estudio-perez`);
  });

  it('sin portapapeles deja el link seleccionado', async () => {
    Object.defineProperty(navigator, 'clipboard', { value: { writeText: () => Promise.reject(new Error('no')) }, configurable: true });
    const root = abrir();
    await listo(root, 'Tu link de reservas');
    boton(root, 'Copiar link').click();
    await listo(root, 'Seleccionamos el link');
  });

  it('recepción ve los datos sin formulario', async () => {
    const root = abrir('', 'RECEPCION');
    await listo(root, 'Solo la odontóloga o el odontólogo puede cambiarlos.');
    expect(root.querySelector('form')).toBeNull();
    expect(texto(root)).toContain('turnos@estudio.test');
  });
});

describe('reglas', () => {
  it('24 h no se envía y 25 h se guarda', async () => {
    const root = abrir('#reglas', 'ODONTOLOGO', { 'PUT /api/consultorio': json(200, { ...consultorio, horasRecordatorio: 25 }) });
    await listo(root, 'Reglas de reserva y recordatorio');
    input(root, 'horasRecordatorio').value = '24';
    enviarForm(panelVisible(root));
    await listo(root, 'Usá un valor de 25 a 168 horas.');
    expect(llamadasA('PUT', '/api/consultorio')).toHaveLength(0);
    input(root, 'horasRecordatorio').value = '25';
    enviarForm(panelVisible(root));
    await listo(root, 'Reglas guardadas.');
    expect(llamadasA('PUT', '/api/consultorio')[0]?.body).toMatchObject({ horasRecordatorio: 25, nombre: 'Estudio Pérez' });
  });

  it('guardar reglas no pisa un nombre recién guardado en Datos', async () => {
    let actual = { ...consultorio };
    const root = abrir('', 'ODONTOLOGO', {
      'PUT /api/consultorio': () => json(200, (actual = { ...actual, ...(llamadas.at(-1)?.body as object) })),
    });
    await listo(root, 'Datos del consultorio');
    input(root, 'nombre').value = 'Estudio Sur';
    enviarForm(panelVisible(root));
    await listo(root, 'Cambios guardados.');
    (root.querySelector('#tab-reglas') as HTMLButtonElement).click();
    await listo(root, 'Reglas de reserva y recordatorio');
    enviarForm(panelVisible(root));
    await listo(root, 'Reglas guardadas.');
    expect(llamadasA('PUT', '/api/consultorio')[1]?.body).toMatchObject({ nombre: 'Estudio Sur' });
  });
});

describe('horarios', () => {
  it('franjasInvalidas', () => {
    const f = (d: number, i: string, fin: string) => ({ diaSemana: d, horaInicio: i, horaFin: fin });
    expect(franjasInvalidas([f(2, '09:00', '13:00'), f(2, '12:00', '16:00')])).toEqual([ERROR_SUPERPUESTA, ERROR_SUPERPUESTA]);
    expect(franjasInvalidas([f(2, '09:00', '13:00'), f(2, '13:00', '17:00')])).toEqual([null, null]);
    expect(franjasInvalidas([f(2, '09:00', '13:00'), f(3, '12:00', '16:00')])).toEqual([null, null]);
    expect(franjasInvalidas([f(1, '18:00', '09:00')])).toEqual([ERROR_INVERTIDA]);
    expect(franjasInvalidas([f(1, '09:00', '09:00')])).toEqual([ERROR_INVERTIDA]);
  });

  it('agrega una segunda franja al lunes y guarda la semana', async () => {
    const root = abrir('#horarios', 'ODONTOLOGO', { 'PUT /api/consultorio/horarios': json(200, []) });
    await listo(root, 'Horario de atención');
    expect(texto(root)).toContain('Cerrado');
    boton(root, 'Agregar franja el lunes').click();
    const lunes = root.querySelectorAll<HTMLInputElement>('[aria-label="Inicio de la franja del lunes"]');
    expect(lunes).toHaveLength(2);
    const [ini, fin] = [lunes[1], root.querySelectorAll<HTMLInputElement>('[aria-label="Fin de la franja del lunes"]')[1]];
    if (!ini || !fin) throw new Error('falta la franja');
    ini.value = '18:00';
    ini.dispatchEvent(new Event('input'));
    fin.value = '20:00';
    fin.dispatchEvent(new Event('input'));
    enviarForm(panelVisible(root));
    await listo(root, 'Horario guardado.');
    const body = llamadasA('PUT', '/api/consultorio/horarios')[0]?.body as { diaSemana: number }[];
    expect(body).toHaveLength(6);
    expect(body.filter((x) => x.diaSemana === 1)).toEqual([
      { diaSemana: 1, horaInicio: '09:00', horaFin: '18:00' },
      { diaSemana: 1, horaInicio: '18:00', horaFin: '20:00' },
    ]);
  });

  it('franjas superpuestas no se envían', async () => {
    const root = abrir('#horarios');
    await listo(root, 'Horario de atención');
    boton(root, 'Agregar franja el martes').click();
    const ini = root.querySelectorAll<HTMLInputElement>('[aria-label="Inicio de la franja del martes"]')[1];
    if (!ini) throw new Error('falta la franja');
    ini.value = '12:00';
    ini.dispatchEvent(new Event('input'));
    enviarForm(panelVisible(root));
    await listo(root, ERROR_SUPERPUESTA);
    expect(texto(root)).toContain('Revisá las franjas marcadas');
    expect(llamadasA('PUT', '/api/consultorio/horarios')).toHaveLength(0);
  });

  it('recepción ve el horario sin controles', async () => {
    const root = abrir('#horarios', 'RECEPCION');
    await listo(root, '09:00 a 18:00');
    expect(panelVisible(root).querySelectorAll('button, input')).toHaveLength(0);
  });
});

describe('prestaciones', () => {
  it('valida la duración', () => {
    expect(['5', '480', '45'].every(duracionValida)).toBe(true);
    expect(['32', '0', '485', '', '4.5'].some(duracionValida)).toBe(false);
  });

  it('muestra las inactivas y crea una prestación', async () => {
    let lista = prestaciones;
    const root = abrir('#prestaciones', 'ODONTOLOGO', {
      'GET /api/prestaciones': () => json(200, lista),
      'POST /api/prestaciones': () => {
        lista = [...lista, { id: 'p3', nombre: 'Blanqueamiento', duracionMin: 90, reservableOnline: false, activa: true }];
        return json(201, lista.at(-1));
      },
    });
    await listo(root, 'Inactiva');
    boton(root, '+ Nueva prestación').click();
    input(root, 'nombre').value = 'Blanqueamiento';
    input(root, 'duracionMin').value = '90';
    input(root, 'reservableOnline').checked = false;
    enviarForm(panelVisible(root));
    await listo(root, 'Blanqueamiento');
    expect(llamadasA('POST', '/api/prestaciones')[0]?.body).toEqual({ nombre: 'Blanqueamiento', duracionMin: 90, reservableOnline: false, activa: null });
  });

  it('duración inválida y nombre repetido', async () => {
    const root = abrir('#prestaciones', 'ODONTOLOGO', { 'POST /api/prestaciones': json(409, { status: 409, detail: 'nombre repetido' }) });
    await listo(root, 'Consulta');
    boton(root, '+ Nueva prestación').click();
    input(root, 'nombre').value = 'Consulta';
    input(root, 'duracionMin').value = '32';
    enviarForm(panelVisible(root));
    await listo(root, 'Usá un valor de 5 a 480, en múltiplos de 5.');
    expect(llamadasA('POST', '/api/prestaciones')).toHaveLength(0);
    input(root, 'duracionMin').value = '30';
    enviarForm(panelVisible(root));
    await listo(root, 'Ya tenés una prestación con ese nombre.');
  });

  it('desactiva con confirmación y reactiva', async () => {
    const root = abrir('#prestaciones', 'ODONTOLOGO', {
      'DELETE /api/prestaciones/p1': new Response(null, { status: 204 }),
      'PUT /api/prestaciones/p2': json(200, { ...prestaciones[1], activa: true }),
    });
    await listo(root, 'Consulta');
    boton(root, 'Desactivar Consulta').click();
    await responderDialogo('Desactivar');
    await vi.waitFor(() => expect(llamadasA('DELETE', '/api/prestaciones/p1')).toHaveLength(1));
    await vi.waitFor(() => expect(llamadasA('GET', '/api/prestaciones')).toHaveLength(2));
    boton(root, 'Reactivar Control').click();
    await vi.waitFor(() => expect(llamadasA('PUT', '/api/prestaciones/p2')[0]?.body).toMatchObject({ activa: true, nombre: 'Control' }));
  });

  it('recepción no ve acciones', async () => {
    const root = abrir('#prestaciones', 'RECEPCION');
    await listo(root, 'Consulta');
    expect(panelVisible(root).querySelectorAll('button')).toHaveLength(0);
  });
});

describe('bloqueos', () => {
  it('formatea fechas sin convertir a la zona del navegador', () => {
    expect(fechaLocal('2026-12-25T00:00:00-03:00')).toBe('25/12/2026 00:00');
    expect(instanteEnZona('2026-12-31T13:30:00Z', 'America/Argentina/Buenos_Aires')).toBe('Jue 31/12/2026 10:30');
  });

  it('lista el feriado de Navidad', async () => {
    const root = abrir('#bloqueos');
    await listo(root, 'Navidad');
    expect(texto(root)).toContain('Feriado');
    expect(texto(root)).toContain('25/12/2026 00:00');
    expect(texto(root)).toContain('26/12/2026 00:00');
  });

  it('crea un bloqueo con turnos afectados y lo envía sin desplazamiento', async () => {
    const root = abrir('#bloqueos', 'RECEPCION', {
      'POST /api/bloqueos': json(201, {
        bloqueo: { ...navidad, id: 'b2' },
        turnosAfectados: [
          { id: 't1', inicio: '2026-12-31T13:30:00Z', paciente: 'Lucía Fernández', prestacion: 'Limpieza' },
          { id: 't2', inicio: '2026-12-31T15:00:00Z', paciente: 'Marta Ríos', prestacion: 'Consulta' },
        ],
      }),
    });
    await listo(root, 'Navidad');
    input(root, 'inicio').value = '2026-12-31T00:00';
    input(root, 'fin').value = '2027-01-01T00:00';
    enviarForm(panelVisible(root));
    await listo(root, 'Estos turnos siguen activos: no se cancelaron.');
    expect(texto(root)).toContain('Jue 31/12/2026 10:30 · Lucía Fernández · Limpieza');
    expect(llamadasA('POST', '/api/bloqueos')[0]?.body).toEqual({ tipo: 'FERIADO', inicio: '2026-12-31T00:00', fin: '2027-01-01T00:00', motivo: null });
  });

  it('sin turnos afectados confirma "Bloqueo creado."', async () => {
    const root = abrir('#bloqueos', 'ODONTOLOGO', { 'POST /api/bloqueos': json(201, { bloqueo: navidad, turnosAfectados: [] }) });
    await listo(root, 'Navidad');
    input(root, 'inicio').value = '2026-12-31T00:00';
    input(root, 'fin').value = '2027-01-01T00:00';
    enviarForm(panelVisible(root));
    await listo(root, 'Bloqueo creado.');
  });

  it('fin anterior al inicio no se envía', async () => {
    const root = abrir('#bloqueos');
    await listo(root, 'Navidad');
    input(root, 'inicio').value = '2026-12-10T18:00';
    input(root, 'fin').value = '2026-12-10T14:00';
    enviarForm(panelVisible(root));
    await listo(root, 'El fin tiene que ser posterior al inicio.');
    expect(llamadasA('POST', '/api/bloqueos')).toHaveLength(0);
  });

  it('recepción elimina con confirmación', async () => {
    const root = abrir('#bloqueos', 'RECEPCION', { 'DELETE /api/bloqueos/b1': new Response(null, { status: 204 }) });
    await listo(root, 'Navidad');
    boton(root, 'Eliminar bloqueo del 25/12/2026 00:00').click();
    await responderDialogo('Eliminar');
    await vi.waitFor(() => expect(llamadasA('DELETE', '/api/bloqueos/b1')).toHaveLength(1));
  });
});
