import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../../../router';
import { arrancar, json, servidor, texto, type Llamada, type Rutas } from '../../../../test/servidor';
import { caraDe, conRegistro, denticionSugerida, filasDe } from './dientes';
import { etiquetaPieza } from './odontograma';
import type { Evolucion, Registro } from './tipos';

const usuario = (rol: 'ODONTOLOGO' | 'RECEPCION' = 'ODONTOLOGO'): Response =>
  json(200, {
    id: 'u1',
    nombre: 'Ana Pérez',
    email: 'ana@estudio.test',
    rol,
    emailVerificado: true,
    consultorio: { id: 'c1', nombre: 'Estudio Pérez', slug: 'estudio-perez', estado: 'ACTIVO' },
  });

const lucia = { id: 'pa1', dni: '30123456', nombre: 'Lucía', apellido: 'Fernández', email: 'lucia@ejemplo.test', telefono: '11 5555-0000', fechaNacimiento: '1990-05-04' };
const turnoPasado = { id: 't1', inicio: '2026-10-01T09:00:00-03:00', fin: '2026-10-01T09:30:00-03:00', estado: 'ATENDIDO', esSobreturno: false, origen: 'ONLINE', pacienteId: 'pa1', pacienteNombre: 'Lucía', pacienteApellido: 'Fernández', prestacionId: 'p1', prestacionNombre: 'Consulta', pendienteRegistrar: false };
const turnoFuturo = { ...turnoPasado, id: 't2', inicio: '2030-01-08T10:00:00-03:00', fin: '2030-01-08T10:30:00-03:00', estado: 'CONFIRMADO' };
const ficha = { paciente: lucia, ausencias: 0, turnos: [turnoFuturo, turnoPasado] };
const consultorio = { nombre: 'Estudio Pérez', slug: 'estudio-perez', emailContacto: 'turnos@estudio.test', telefono: null, direccion: null, zonaHoraria: 'America/Argentina/Buenos_Aires', estado: 'ACTIVO', anticipacionMinimaReservaMin: 60, horizonteReservaDias: 60, horasRecordatorio: 48 };

const registro = (c: Partial<Registro> = {}): Registro => ({
  id: 'r1',
  pacienteId: 'pa1',
  pieza: 16,
  cara: 'MESIAL',
  estado: 'CARIES',
  situacion: 'EXISTENTE',
  nota: null,
  registradoPor: 'u1',
  registradoAt: '2026-10-01T12:05:00Z',
  reemplazaId: null,
  ...c,
});
const evolucion = (c: Partial<Evolucion> = {}): Evolucion => ({
  id: 'e1',
  pacienteId: 'pa1',
  turnoId: 't1',
  texto: 'Control general. Caries en 16 mesial.',
  autorId: 'u1',
  createdAt: '2026-10-01T12:10:00Z',
  rectificaId: null,
  rectificada: false,
  ...c,
});

let router: Router | undefined;
let llamadas: Llamada[] = [];

function abrir(query: string, extra: Rutas = {}, rol: 'ODONTOLOGO' | 'RECEPCION' = 'ODONTOLOGO'): HTMLElement {
  llamadas = servidor({
    'GET /api/auth/me': () => usuario(rol),
    'GET /api/pacientes/pa1': json(200, ficha),
    'GET /api/consultorio': json(200, consultorio),
    'GET /api/pacientes/pa1/odontograma': json(200, { vigente: [registro()], historial: [registro()] }),
    'GET /api/pacientes/pa1/evoluciones': json(200, [evolucion()]),
    ...extra,
  });
  const r = arrancar(`/panel/pacientes${query}`);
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
const pieza = (root: ParentNode, n: number): HTMLButtonElement => {
  const b = root.querySelector<HTMLButtonElement>(`.odonto [data-pieza="${n}"]`);
  if (!b) throw new Error(`falta la pieza ${n}`);
  return b;
};
const abierta = async (root: HTMLElement): Promise<void> => {
  await vi.waitFor(() => expect(root.querySelector('.odonto')).not.toBeNull());
};

afterEach(() => {
  router?.stop();
  router = undefined;
  vi.unstubAllGlobals();
});

describe('dientes', () => {
  it('la edad sugiere la dentición', () => {
    expect(denticionSugerida('2022-12-01', '2026-11-29')).toBe('TEMPORARIA');
    expect(denticionSugerida('2018-05-04', '2026-11-29')).toBe('MIXTA');
    expect(denticionSugerida('1990-05-04', '2026-11-29')).toBe('PERMANENTE');
    expect(denticionSugerida(null, '2026-11-29')).toBe('PERMANENTE');
    // Cumple 6 mañana: todavía tiene 5.
    expect(denticionSugerida('2020-11-30', '2026-11-29')).toBe('TEMPORARIA');
  });

  it('filas FDI: lado derecho del paciente a la izquierda de la pantalla', () => {
    const [sup, inf] = filasDe('PERMANENTE');
    expect(sup?.izquierda).toEqual([18, 17, 16, 15, 14, 13, 12, 11]);
    expect(sup?.derecha).toEqual([21, 22, 23, 24, 25, 26, 27, 28]);
    expect(inf?.izquierda).toEqual([48, 47, 46, 45, 44, 43, 42, 41]);
    expect(filasDe('TEMPORARIA')[0]?.izquierda).toEqual([55, 54, 53, 52, 51]);
    expect(filasDe('MIXTA')).toHaveLength(4);
  });

  it('cada lado del dibujo es la cara que corresponde según arcada y cuadrante', () => {
    expect(caraDe(16, 'arriba')).toBe('VESTIBULAR');
    expect(caraDe(16, 'derecha')).toBe('MESIAL');
    expect(caraDe(26, 'derecha')).toBe('DISTAL');
    expect(caraDe(26, 'izquierda')).toBe('MESIAL');
    expect(caraDe(36, 'arriba')).toBe('LINGUAL_PALATINA');
    expect(caraDe(46, 'abajo')).toBe('VESTIBULAR');
    expect(caraDe(85, 'derecha')).toBe('MESIAL');
    expect(caraDe(11, 'centro')).toBe('OCLUSAL');
  });

  it('un registro nuevo pasa a ser el vigente de su pieza y cara sin perder el historial', () => {
    const nuevo = registro({ id: 'r2', estado: 'OBTURADO', reemplazaId: 'r1' });
    const o = conRegistro({ vigente: [registro(), registro({ id: 'r3', cara: 'OCLUSAL' })], historial: [registro()] }, nuevo);
    expect(o.vigente.map((r) => r.id).sort()).toEqual(['r2', 'r3']);
    expect(o.historial.map((r) => r.id)).toEqual(['r1', 'r2']);
    expect(etiquetaPieza(16, o.vigente)).toBe('Pieza 16: oclusal caries, existente; mesial obturado, existente.');
  });
});

describe('acceso', () => {
  it('recepción no ve la ficha clínica ni la pide', async () => {
    const root = abrir('?id=pa1', {}, 'RECEPCION');
    await listo(root, 'Lucía Fernández');
    expect(texto(root)).not.toContain('Ficha clínica');
    expect(llamadas.filter((l) => l.url.includes('/odontograma') || l.url.includes('/evoluciones'))).toHaveLength(0);
  });

  it('el odontólogo la abre a pedido (cada lectura se audita) y queda abierta en la URL', async () => {
    const root = abrir('?id=pa1');
    await listo(root, 'Abrir ficha clínica');
    expect(llamadasA('GET', '/api/pacientes/pa1/odontograma')).toHaveLength(0);
    boton(root, 'Abrir ficha clínica').click();
    await abierta(root);
    expect(location.search).toBe('?id=pa1&clinica=1');
    expect(llamadasA('GET', '/api/pacientes/pa1/odontograma')).toHaveLength(1);
    expect(llamadasA('GET', '/api/pacientes/pa1/evoluciones')).toHaveLength(1);
  });

  it('con ?clinica=1 se abre sola', async () => {
    const root = abrir('?id=pa1&clinica=1');
    await abierta(root);
    expect(location.search).toBe('?id=pa1&clinica=1');
  });

  it('si la ficha no carga, muestra el error con Reintentar', async () => {
    let falla = true;
    const root = abrir('?id=pa1&clinica=1', {
      'GET /api/pacientes/pa1/odontograma': () => (falla ? json(500, { status: 500, detail: 'Error interno.' }) : json(200, { vigente: [], historial: [] })),
    });
    await listo(root, 'No pudimos cargar la ficha clínica');
    falla = false;
    boton(root, 'Reintentar').click();
    await abierta(root);
  });
});

describe('odontograma', () => {
  it('adulto: 32 piezas, con el estado vigente en el nombre accesible', async () => {
    const root = abrir('?id=pa1&clinica=1');
    await abierta(root);
    expect(root.querySelectorAll('.odonto [data-pieza]')).toHaveLength(32);
    expect(pieza(root, 16).getAttribute('aria-label')).toBe('Pieza 16: mesial caries, existente.');
    expect(pieza(root, 11).getAttribute('aria-label')).toBe('Pieza 11: sin registros.');
    // La cara mesial de la 16 está a la derecha del dibujo y pintada.
    expect(pieza(root, 16).querySelector('[data-lado="derecha"]')?.getAttribute('class')).toContain('s-caries');
  });

  it('temporaria muestra 20 piezas y avisa los registros que quedan ocultos', async () => {
    const root = abrir('?id=pa1&clinica=1');
    await abierta(root);
    boton(root, 'Temporaria').click();
    expect(root.querySelectorAll('.odonto [data-pieza]')).toHaveLength(20);
    expect(texto(root)).toContain('Hay registros en piezas que esta dentición no muestra (16).');
  });

  it('teclado: una parada de Tab y flechas entre piezas', async () => {
    const root = abrir('?id=pa1&clinica=1');
    await abierta(root);
    expect([...root.querySelectorAll('.odonto [tabindex="0"]')].map((b) => b.getAttribute('data-pieza'))).toEqual(['18']);
    pieza(root, 18).focus();
    pieza(root, 18).dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }));
    expect(document.activeElement?.getAttribute('data-pieza')).toBe('17');
    pieza(root, 17).dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true }));
    expect(document.activeElement?.getAttribute('data-pieza')).toBe('47');
    pieza(root, 47).dispatchEvent(new KeyboardEvent('keydown', { key: 'End', bubbles: true }));
    expect(document.activeElement?.getAttribute('data-pieza')).toBe('38');
    expect(pieza(root, 18).getAttribute('tabindex')).toBe('-1');
  });

  it('clic en una cara elige pieza y cara; guardar agrega el registro sin volver a leer la ficha', async () => {
    const root = abrir('?id=pa1&clinica=1', {
      'POST /api/pacientes/pa1/odontograma/registros': json(201, registro({ id: 'r9', pieza: 26, cara: 'OCLUSAL', estado: 'OBTURADO', situacion: 'REALIZADO', registradoAt: '2026-11-29T15:00:00Z' })),
    });
    await abierta(root);
    pieza(root, 26).querySelector<SVGElement>('[data-lado="centro"]')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await listo(root, 'Pieza 26');
    expect(root.querySelector<HTMLInputElement>('input[name="cara-26"]:checked')?.value).toBe('OCLUSAL');
    const form = root.querySelector<HTMLFormElement>('.odonto-form') as HTMLFormElement;
    (form.querySelector('select[name="estado"]') as HTMLSelectElement).value = 'OBTURADO';
    (form.querySelector('input[value="REALIZADO"]') as HTMLInputElement).checked = true;
    form.requestSubmit();
    await listo(root, 'Registro guardado.');
    expect(llamadasA('POST', '/api/pacientes/pa1/odontograma/registros')[0]?.body).toEqual({ pieza: 26, cara: 'OCLUSAL', estado: 'OBTURADO', situacion: 'REALIZADO', nota: null, reemplazaId: null });
    expect(pieza(root, 26).getAttribute('aria-label')).toBe('Pieza 26: oclusal obturado, realizado.');
    expect(llamadasA('GET', '/api/pacientes/pa1/odontograma')).toHaveLength(1);
  });

  it('una corrección referencia al vigente y el historial marca el anterior como corregido', async () => {
    const root = abrir('?id=pa1&clinica=1', {
      'POST /api/pacientes/pa1/odontograma/registros': json(201, registro({ id: 'r2', estado: 'OBTURADO', reemplazaId: 'r1', registradoAt: '2026-11-29T15:00:00Z' })),
    });
    await abierta(root);
    pieza(root, 16).click();
    await listo(root, 'Pieza 16');
    // El clic sobre el número elige la oclusal; la corrección es de la mesial.
    const mesial = root.querySelector<HTMLInputElement>('input[name="cara-16"][value="MESIAL"]') as HTMLInputElement;
    mesial.checked = true;
    mesial.dispatchEvent(new Event('change', { bubbles: true }));
    const form = root.querySelector<HTMLFormElement>('.odonto-form') as HTMLFormElement;
    expect(texto(form)).toContain('Corrige el registro vigente (caries, existente)');
    (form.querySelector('select[name="estado"]') as HTMLSelectElement).value = 'OBTURADO';
    (form.querySelector('input[name="correccion"]') as HTMLInputElement).checked = true;
    form.requestSubmit();
    await listo(root, 'Registro guardado.');
    expect(llamadasA('POST', '/api/pacientes/pa1/odontograma/registros')[0]?.body).toEqual({ pieza: 16, cara: 'MESIAL', estado: 'OBTURADO', situacion: 'EXISTENTE', nota: null, reemplazaId: 'r1' });
    const historial = root.querySelector('.historial') as HTMLElement;
    expect(historial.querySelectorAll('li')).toHaveLength(2);
    expect(texto(historial)).toContain('Corrección');
    expect(texto(historial)).toContain('Corregido');
  });

  it('cambiar de cara conserva lo escrito en el formulario', async () => {
    const root = abrir('?id=pa1&clinica=1');
    await abierta(root);
    pieza(root, 26).querySelector<SVGElement>('[data-lado="centro"]')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await listo(root, 'Pieza 26');
    const form = (): HTMLFormElement => root.querySelector<HTMLFormElement>('.odonto-form') as HTMLFormElement;
    (form().querySelector('select[name="estado"]') as HTMLSelectElement).value = 'OBTURADO';
    (form().querySelector('input[value="REALIZADO"]') as HTMLInputElement).checked = true;
    (form().querySelector('textarea[name="nota"]') as HTMLTextAreaElement).value = 'Resina compuesta';
    const distal = form().querySelector<HTMLInputElement>('input[name="cara-26"][value="DISTAL"]') as HTMLInputElement;
    distal.checked = true;
    distal.dispatchEvent(new Event('change', { bubbles: true }));
    expect(root.querySelector<HTMLInputElement>('input[name="cara-26"]:checked')?.value).toBe('DISTAL');
    expect((form().querySelector('select[name="estado"]') as HTMLSelectElement).value).toBe('OBTURADO');
    expect(form().querySelector<HTMLInputElement>('input[name="situacion-26"]:checked')?.value).toBe('REALIZADO');
    expect((form().querySelector('textarea[name="nota"]') as HTMLTextAreaElement).value).toBe('Resina compuesta');
  });

  it('un 409 (ya corregido) se muestra sin perder lo cargado', async () => {
    const root = abrir('?id=pa1&clinica=1', {
      'POST /api/pacientes/pa1/odontograma/registros': json(409, { status: 409, detail: 'El registro ya fue corregido: corregí el último de la cadena.' }),
    });
    await abierta(root);
    pieza(root, 16).querySelector<SVGElement>('[data-lado="derecha"]')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await listo(root, 'Pieza 16');
    root.querySelector<HTMLFormElement>('.odonto-form')?.requestSubmit();
    await listo(root, 'Ese registro ya fue corregido');
    expect(root.querySelector('.odonto-form')).not.toBeNull();
  });
});

describe('evoluciones', () => {
  it('vacía no se envía', async () => {
    const root = abrir('?id=pa1&clinica=1');
    await abierta(root);
    root.querySelector<HTMLFormElement>('.evolucion-form')?.requestSubmit();
    expect(texto(root)).toContain('Escribí la evolución.');
    expect(llamadasA('POST', '/api/pacientes/pa1/evoluciones')).toHaveLength(0);
  });

  it('se asocia a un turno ya empezado y aparece primera en la lista', async () => {
    const root = abrir('?id=pa1&clinica=1', {
      'POST /api/pacientes/pa1/evoluciones': json(201, evolucion({ id: 'e2', texto: 'Obturación 16 mesial.', createdAt: '2026-11-29T15:00:00Z' })),
    });
    await abierta(root);
    const form = root.querySelector<HTMLFormElement>('.evolucion-form') as HTMLFormElement;
    // Solo turnos que ya empezaron: el del 2030 no se ofrece.
    expect([...form.querySelectorAll('option')].map((o) => o.value)).toEqual(['', 't1']);
    (form.querySelector('textarea') as HTMLTextAreaElement).value = '  Obturación 16 mesial.  ';
    (form.querySelector('select') as HTMLSelectElement).value = 't1';
    form.requestSubmit();
    await listo(root, 'Evolución guardada.');
    expect(llamadasA('POST', '/api/pacientes/pa1/evoluciones')[0]?.body).toEqual({ texto: 'Obturación 16 mesial.', turnoId: 't1', rectificaId: null });
    const items = root.querySelectorAll('.evoluciones > li');
    expect(items).toHaveLength(2);
    expect(items[0]?.textContent).toContain('Obturación 16 mesial.');
    expect(items[0]?.textContent).toContain('Turno: Jue 01/10/2026 09:00 · Consulta');
  });

  it('rectificar crea una nota nueva que referencia a la original y la marca', async () => {
    const root = abrir('?id=pa1&clinica=1', {
      'POST /api/pacientes/pa1/evoluciones': json(201, evolucion({ id: 'e2', texto: 'Control general. Caries en 16 distal.', rectificaId: 'e1', createdAt: '2026-11-29T15:00:00Z' })),
    });
    await abierta(root);
    boton(root, 'Rectificar la nota del 01/10/2026 09:10').click();
    const form = root.querySelector<HTMLFormElement>('.evolucion-form') as HTMLFormElement;
    const area = form.querySelector('textarea') as HTMLTextAreaElement;
    expect(area.value).toBe('Control general. Caries en 16 mesial.');
    form.requestSubmit();
    expect(texto(root)).toContain('El texto es igual al de la nota original.');
    area.value = 'Control general. Caries en 16 distal.';
    form.requestSubmit();
    await listo(root, 'Rectificación guardada.');
    expect(llamadasA('POST', '/api/pacientes/pa1/evoluciones')[0]?.body).toEqual({ texto: 'Control general. Caries en 16 distal.', turnoId: 't1', rectificaId: 'e1' });
    expect(root.querySelector('.evolucion--rectificada')?.textContent).toContain('Rectificada');
    expect(texto(root)).toContain('Rectifica la nota del 01/10/2026 09:10.');
    expect(root.querySelectorAll('.evoluciones button')).toHaveLength(1);
  });

  it('rectificar una nota con un turno no asociable conserva el turno', async () => {
    const root = abrir('?id=pa1&clinica=1', { 'GET /api/pacientes/pa1/evoluciones': json(200, [evolucion({ turnoId: 'otro' })]) });
    await abierta(root);
    boton(root, 'Rectificar la nota del 01/10/2026 09:10').click();
    expect((root.querySelector('select[name="turnoId"]') as HTMLSelectElement).value).toBe('otro');
  });

  it('un 400 con error de campo se marca en el texto', async () => {
    const root = abrir('?id=pa1&clinica=1', {
      'POST /api/pacientes/pa1/evoluciones': json(400, { status: 400, detail: 'Datos inválidos.', errors: [{ field: 'texto', message: 'Máximo 5000 caracteres.' }] }),
    });
    await abierta(root);
    const form = root.querySelector<HTMLFormElement>('.evolucion-form') as HTMLFormElement;
    (form.querySelector('textarea') as HTMLTextAreaElement).value = 'x';
    form.requestSubmit();
    await listo(root, 'Máximo 5000 caracteres.');
    expect(form.querySelector('textarea')?.getAttribute('aria-invalid')).toBe('true');
  });
});
