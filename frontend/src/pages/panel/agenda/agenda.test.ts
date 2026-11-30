import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../../router';
import { arrancar, json, servidor, texto, type Llamada, type Rutas } from '../../../test/servidor';
import { diaSemana, hoyEn, lunesDe, sumarDias, tituloDia, tituloSemana } from './fechas';
import { fueraDeAtencion, rangoHoras, tramoBloqueo } from './grilla';
import { diasDe } from './index';
import type { TurnoAgenda } from './tipos';

const usuario = (rol: 'ODONTOLOGO' | 'RECEPCION' = 'RECEPCION'): Response =>
  json(200, {
    id: 'u1',
    nombre: 'Ana Pérez',
    email: 'ana@estudio.test',
    rol,
    emailVerificado: true,
    consultorio: { id: 'c1', nombre: 'Estudio Pérez', slug: 'estudio-perez', estado: 'ACTIVO' },
  });

const consultorio = { nombre: 'Estudio Pérez', slug: 'estudio-perez', emailContacto: 'turnos@estudio.test', telefono: null, direccion: null, zonaHoraria: 'America/Argentina/Buenos_Aires', estado: 'ACTIVO', anticipacionMinimaReservaMin: 60, horizonteReservaDias: 60, horasRecordatorio: 48 };
const horarios = [1, 2, 3, 4, 5].flatMap((d) => [
  { diaSemana: d, horaInicio: '09:00:00', horaFin: '13:00:00' },
  { diaSemana: d, horaInicio: '14:00:00', horaFin: '18:00:00' },
]);
const prestaciones = [
  { id: 'p1', nombre: 'Consulta', duracionMin: 30, reservableOnline: true, activa: true },
  { id: 'p2', nombre: 'Control', duracionMin: 20, reservableOnline: true, activa: false },
];
const bloqueo = { id: 'b1', inicio: '2030-01-08T13:00:00-03:00', fin: '2030-01-08T14:00:00-03:00', tipo: 'OTRO', motivo: 'Almuerzo' };

// 2030-01-08 es martes y futuro; 2020-03-03 es martes y pasado.
const turno = (cambios: Partial<TurnoAgenda> = {}): TurnoAgenda => ({
  id: 't1',
  inicio: '2030-01-08T10:00:00-03:00',
  fin: '2030-01-08T10:30:00-03:00',
  estado: 'CONFIRMADO',
  esSobreturno: false,
  origen: 'ONLINE',
  pacienteId: 'pa1',
  pacienteNombre: 'Lucía',
  pacienteApellido: 'Fernández',
  prestacionId: 'p1',
  prestacionNombre: 'Consulta',
  pendienteRegistrar: false,
  ...cambios,
});
const paciente = { id: 'pa1', dni: '30123456', nombre: 'Lucía', apellido: 'Fernández', email: 'lucia@ejemplo.test', telefono: '11 5555-0000', fechaNacimiento: null };

let router: Router | undefined;
let llamadas: Llamada[] = [];

function abrir(query: string, extra: Rutas = {}): HTMLElement {
  llamadas = servidor({
    'GET /api/auth/me': () => usuario(),
    'GET /api/consultorio': json(200, consultorio),
    'GET /api/consultorio/horarios': json(200, horarios),
    'GET /api/prestaciones': json(200, prestaciones),
    'GET /api/bloqueos': json(200, [bloqueo]),
    'GET /api/agenda?desde=2030-01-08&hasta=2030-01-08': json(200, [turno(), turno({ id: 't2', esSobreturno: true, estado: 'RESERVADO', pacienteNombre: 'Juan', pacienteApellido: 'Gómez' })]),
    ...extra,
  });
  const r = arrancar(`/panel/agenda${query}`);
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
const dialogo = async (): Promise<HTMLDialogElement> => {
  await vi.waitFor(() => expect(document.querySelector('dialog.dialog--ancho')).not.toBeNull());
  return document.querySelector('dialog.dialog--ancho') as HTMLDialogElement;
};
const escribir = (root: ParentNode, name: string, valor: string): void => {
  const i = root.querySelector<HTMLInputElement>(`[name="${name}"]`);
  if (!i) throw new Error(`falta ${name}`);
  i.value = valor;
};

afterEach(() => {
  router?.stop();
  router = undefined;
  document.querySelectorAll('dialog').forEach((d) => d.remove());
  vi.unstubAllGlobals();
});

describe('fechas', () => {
  it('semana de lunes a domingo, con cambio de mes', () => {
    expect(diaSemana('2030-01-08')).toBe(2);
    expect(lunesDe('2026-12-02')).toBe('2026-11-30');
    expect(lunesDe('2026-12-06')).toBe('2026-11-30');
    expect(sumarDias('2026-12-31', 1)).toBe('2027-01-01');
    expect(diasDe('semana', '2026-12-02')).toEqual(['2026-11-30', '2026-12-01', '2026-12-02', '2026-12-03', '2026-12-04', '2026-12-05', '2026-12-06']);
    expect(tituloDia('2026-12-02')).toBe('Miércoles 2 de diciembre');
    expect(tituloSemana('2026-11-30')).toBe('30 de noviembre al 6 de diciembre');
  });

  it('hoy se calcula en la zona del consultorio, no en la del navegador', () => {
    // 02:30 UTC del 3 de diciembre son las 23:30 del 2 en Buenos Aires.
    expect(hoyEn('America/Argentina/Buenos_Aires', new Date('2026-12-03T02:30:00Z'))).toBe('2026-12-02');
  });
});

describe('grilla', () => {
  it('rango: horario de atención ampliado por un turno fuera de horario', () => {
    expect(rangoHoras([], horarios)).toEqual([540, 1080]);
    expect(rangoHoras([turno({ inicio: '2030-01-08T19:00:00-03:00', fin: '2030-01-08T19:30:00-03:00' })], horarios)).toEqual([540, 1200]);
    expect(rangoHoras([], [])).toEqual([480, 1200]);
  });

  it('bloqueo de varios días recortado a cada día', () => {
    const vacaciones = { inicio: '2030-01-07T15:00:00-03:00', fin: '2030-01-09T10:00:00-03:00' };
    expect(tramoBloqueo(vacaciones, '2030-01-06')).toBeNull();
    expect(tramoBloqueo(vacaciones, '2030-01-07')).toEqual([900, 1440]);
    expect(tramoBloqueo(vacaciones, '2030-01-08')).toEqual([0, 1440]);
    expect(tramoBloqueo(vacaciones, '2030-01-09')).toEqual([0, 600]);
  });

  it('fuera de atención: el corte del mediodía y el día cerrado', () => {
    const martes = horarios.filter((f) => f.diaSemana === 2);
    expect(fueraDeAtencion(martes, [480, 1200])).toEqual([[480, 540], [780, 840], [1080, 1200]]);
    expect(fueraDeAtencion([], [540, 1080])).toEqual([[540, 1080]]);
  });
});

describe('vista Día', () => {
  it('pide el día de la URL y muestra paciente, prestación, estado, sobreturno y bloqueo', async () => {
    const root = abrir('?vista=dia&fecha=2030-01-08');
    await listo(root, 'Lucía Fernández');
    expect(llamadasA('GET', '/api/agenda?desde=2030-01-08&hasta=2030-01-08')).toHaveLength(1);
    expect(root.querySelector('h2')?.textContent).toBe('Martes 8 de enero');
    expect(texto(root)).toContain('10:00 · Consulta · Confirmado');
    expect(texto(root)).toContain('2 turnos');
    expect(root.querySelectorAll('.evento--sobreturno')).toHaveLength(1);
    expect(root.querySelector('.evento--sobreturno')?.getAttribute('aria-label')).toContain('sobreturno');
    // El turno común que comparte horario con el sobreturno queda en la mitad izquierda, sin taparse.
    expect(root.querySelector('[data-turno="t1"]')?.classList.contains('evento--mitad')).toBe(true);
    expect(root.querySelector('.evento--bloqueo')?.textContent).toContain('13:00 a 14:00 · Almuerzo');
    // La grilla va de 9 a 18: el único hueco fuera de atención es el mediodía.
    expect(root.querySelectorAll('.agenda__fuera')).toHaveLength(1);
    expect(root.querySelector('[aria-pressed="true"]')?.textContent).toBe('Día');
  });

  it('‹ y › cambian de día y lo dejan en la URL', async () => {
    const root = abrir('?vista=dia&fecha=2030-01-08', { 'GET /api/agenda?desde=2030-01-09&hasta=2030-01-09': json(200, []) });
    await listo(root, 'Lucía Fernández');
    boton(root, 'Siguiente').click();
    await listo(root, 'Sin turnos');
    expect(location.search).toBe('?vista=dia&fecha=2030-01-09');
    expect(root.querySelector('h2')?.textContent).toBe('Miércoles 9 de enero');
  });

  it('avisa los turnos pendientes de registrar y los marca', async () => {
    const root = abrir('?vista=dia&fecha=2020-03-03', {
      'GET /api/agenda?desde=2020-03-03&hasta=2020-03-03': json(200, [turno({ inicio: '2020-03-03T10:00:00-03:00', fin: '2020-03-03T10:30:00-03:00', estado: 'RESERVADO', pendienteRegistrar: true })]),
    });
    await listo(root, '1 turno pendiente de registrar');
    expect(root.querySelector('.evento--pendiente')?.textContent).toContain('Pendiente de registrar');
  });

  it('si la agenda no carga, muestra el error y "Reintentar" vuelve a pedirla', async () => {
    let falla = true;
    const root = abrir('?vista=dia&fecha=2030-01-08', {
      'GET /api/agenda?desde=2030-01-08&hasta=2030-01-08': () => (falla ? json(500, { status: 500, detail: 'Error interno.' }) : json(200, [turno()])),
    });
    await listo(root, 'No pudimos cargar el día');
    falla = false;
    boton(root, 'Reintentar').click();
    await listo(root, 'Lucía Fernández');
  });
});

describe('vista Semana', () => {
  it('pide de lunes a domingo y la cabecera de un día abre su vista diaria', async () => {
    const root = abrir('?vista=semana&fecha=2030-01-10', {
      'GET /api/agenda?desde=2030-01-07&hasta=2030-01-13': json(200, [turno()]),
    });
    await listo(root, 'Lucía Fernández');
    expect(root.querySelector('h2')?.textContent).toBe('Semana del 7 al 13 de enero');
    expect(root.querySelectorAll('.agenda__dia')).toHaveLength(7);
    boton(root, 'Ver el día Martes 8 de enero').click();
    await vi.waitFor(() => expect(location.search).toBe('?vista=dia&fecha=2030-01-08'));
    await listo(root, 'Juan Gómez');
  });
});

describe('nuevo turno', () => {
  const conBusqueda: Rutas = {
    'GET /api/pacientes?q=Fern': json(200, [paciente]),
    'GET /api/agenda?desde=2030-01-08&hasta=2030-01-08': json(200, []),
  };

  it('busca por apellido, elige al paciente y carga con la hora local', async () => {
    const root = abrir('?vista=dia&fecha=2030-01-08', { ...conBusqueda, 'POST /api/turnos': json(201, turno()) });
    await listo(root, 'Sin turnos');
    boton(root, '+ Nuevo turno').click();
    const d = await dialogo();
    // Solo las prestaciones activas.
    expect([...d.querySelectorAll('option')].map((o) => o.textContent)).toEqual(['Consulta (30 min)']);
    escribir(d, 'q', 'Fern');
    boton(d, 'Buscar').click();
    await vi.waitFor(() => expect(d.textContent).toContain('Fernández, Lucía'));
    boton(d, 'Fernández, LucíaDNI 30123456').click();
    expect(d.textContent).toContain('Lucía Fernández');
    escribir(d, 'hora', '10:00');
    d.querySelector<HTMLFormElement>('form')?.requestSubmit();
    await listo(root, 'Turno cargado');
    expect(llamadasA('POST', '/api/turnos')[0]?.body).toEqual({ pacienteId: 'pa1', prestacionId: 'p1', inicio: '2030-01-08T10:00', esSobreturno: false });
    expect(document.querySelector('dialog.dialog--ancho')).toBeNull();
  });

  it('sin paciente no envía', async () => {
    const root = abrir('?vista=dia&fecha=2030-01-08', conBusqueda);
    await listo(root, 'Sin turnos');
    boton(root, '+ Nuevo turno').click();
    const d = await dialogo();
    escribir(d, 'hora', '10:00');
    d.querySelector<HTMLFormElement>('form:not(.form-paciente)')?.requestSubmit();
    expect(d.textContent).toContain('Elegí o cargá un paciente.');
    expect(llamadasA('POST', '/api/turnos')).toHaveLength(0);
  });

  it('ante un 409 de horario ocupado ofrece cargarlo como sobreturno', async () => {
    let n = 0;
    const root = abrir('?vista=dia&fecha=2030-01-08', {
      ...conBusqueda,
      'POST /api/turnos': () =>
        ++n === 1
          ? json(409, { type: '/problems/horario-ocupado', status: 409, detail: 'El horario ya está ocupado por otro turno del sillón.', sobreturnoPosible: true })
          : json(201, turno({ esSobreturno: true })),
    });
    await listo(root, 'Sin turnos');
    boton(root, '+ Nuevo turno').click();
    const d = await dialogo();
    escribir(d, 'q', 'Fern');
    boton(d, 'Buscar').click();
    await vi.waitFor(() => expect(d.textContent).toContain('Fernández, Lucía'));
    boton(d, 'Fernández, LucíaDNI 30123456').click();
    escribir(d, 'hora', '10:00');
    d.querySelector<HTMLFormElement>('form')?.requestSubmit();
    await vi.waitFor(() => expect(d.textContent).toContain('Ese horario ya está ocupado'));
    boton(d, 'Cargar como sobreturno').click();
    await listo(root, 'Sobreturno cargado');
    const posts = llamadasA('POST', '/api/turnos');
    expect(posts).toHaveLength(2);
    expect(posts[1]?.body).toEqual({ pacienteId: 'pa1', prestacionId: 'p1', inicio: '2030-01-08T10:00', esSobreturno: true });
  });

  it('da de alta un paciente nuevo y lo deja elegido', async () => {
    const root = abrir('?vista=dia&fecha=2030-01-08', { ...conBusqueda, 'POST /api/pacientes': json(201, { ...paciente, id: 'pa9' }) });
    await listo(root, 'Sin turnos');
    boton(root, '+ Nuevo turno').click();
    const d = await dialogo();
    boton(d, '+ Paciente nuevo').click();
    for (const [k, v] of Object.entries({ dni: '30.123.456', nombre: 'Lucía', apellido: 'Fernández', email: 'lucia@ejemplo.test', telefono: '11 5555-0000' })) escribir(d, k, v);
    d.querySelector<HTMLFormElement>('form.form-paciente')?.requestSubmit();
    await vi.waitFor(() => expect(d.querySelector('.paciente-elegido')?.textContent).toContain('Lucía Fernández'));
    expect(llamadasA('POST', '/api/pacientes')[0]?.body).toEqual({ dni: '30.123.456', nombre: 'Lucía', apellido: 'Fernández', email: 'lucia@ejemplo.test', telefono: '11 5555-0000', fechaNacimiento: null });
  });
});

describe('acciones sobre un turno', () => {
  it('un turno futuro se cancela con confirmación y la agenda se recarga', async () => {
    const root = abrir('?vista=dia&fecha=2030-01-08', { 'POST /api/turnos/t1/cancelar': json(200, turno({ estado: 'CANCELADO' })) });
    await listo(root, 'Lucía Fernández');
    root.querySelector<HTMLButtonElement>('[data-turno="t1"]')?.click();
    const d = await dialogo();
    // Antes del inicio no se registra asistencia.
    expect([...d.querySelectorAll('button')].some((b) => b.textContent === 'Atendido')).toBe(false);
    boton(d, 'Cancelar turno').click();
    await vi.waitFor(() => expect(document.querySelectorAll('dialog')).toHaveLength(2));
    const confirmacion = [...document.querySelectorAll('dialog')].find((x) => !x.classList.contains('dialog--ancho')) as HTMLDialogElement;
    boton(confirmacion, 'Cancelar turno').click();
    await listo(root, 'Turno cancelado');
    expect(llamadasA('POST', '/api/turnos/t1/cancelar')).toHaveLength(1);
    expect(llamadasA('GET', '/api/agenda?desde=2030-01-08&hasta=2030-01-08')).toHaveLength(2);
  });

  it('reprogramar envía la nueva hora local y muestra el 409 sin ofrecer sobreturno', async () => {
    let n = 0;
    const root = abrir('?vista=dia&fecha=2030-01-08', {
      'POST /api/turnos/t1/reprogramar': () =>
        ++n === 1
          ? json(409, { type: '/problems/horario-ocupado', status: 409, detail: 'El horario ya está ocupado por otro turno del sillón.', sobreturnoPosible: false })
          : json(200, turno({ id: 't3', inicio: '2030-01-08T15:00:00-03:00', fin: '2030-01-08T15:30:00-03:00', estado: 'RESERVADO' })),
    });
    await listo(root, 'Lucía Fernández');
    root.querySelector<HTMLButtonElement>('[data-turno="t1"]')?.click();
    const d = await dialogo();
    boton(d, 'Reprogramar').click();
    escribir(d, 'hora', '15:00');
    d.querySelector<HTMLFormElement>('form')?.requestSubmit();
    await vi.waitFor(() => expect(d.textContent).toContain('una reprogramación no puede quedar como sobreturno'));
    expect([...d.querySelectorAll('button')].some((b) => b.textContent === 'Cargar como sobreturno')).toBe(false);
    d.querySelector<HTMLFormElement>('form')?.requestSubmit();
    await listo(root, 'Turno reprogramado');
    expect(llamadasA('POST', '/api/turnos/t1/reprogramar')[1]?.body).toEqual({ inicio: '2030-01-08T15:00' });
  });

  it('un turno pendiente se marca Ausente', async () => {
    const pendiente = turno({ inicio: '2020-03-03T10:00:00-03:00', fin: '2020-03-03T10:30:00-03:00', estado: 'RESERVADO', pendienteRegistrar: true });
    const root = abrir('?vista=dia&fecha=2020-03-03', {
      'GET /api/agenda?desde=2020-03-03&hasta=2020-03-03': json(200, [pendiente]),
      'PATCH /api/turnos/t1/estado': json(200, { ...pendiente, estado: 'AUSENTE', pendienteRegistrar: false }),
    });
    await listo(root, 'Lucía Fernández');
    root.querySelector<HTMLButtonElement>('[data-turno="t1"]')?.click();
    const d = await dialogo();
    expect(d.textContent).toContain('¿Vino el paciente?');
    // Ya empezó: no se puede cancelar ni reprogramar.
    expect([...d.querySelectorAll('button')].some((b) => b.textContent === 'Reprogramar')).toBe(false);
    boton(d, 'Ausente').click();
    await listo(root, 'Asistencia registrada');
    expect(llamadasA('PATCH', '/api/turnos/t1/estado')[0]?.body).toEqual({ estado: 'AUSENTE' });
  });

  it('un turno Atendido ofrece corregir la asistencia', async () => {
    const atendido = turno({ inicio: '2020-03-03T10:00:00-03:00', fin: '2020-03-03T10:30:00-03:00', estado: 'ATENDIDO' });
    const root = abrir('?vista=dia&fecha=2020-03-03', {
      'GET /api/agenda?desde=2020-03-03&hasta=2020-03-03': json(200, [atendido]),
      'PATCH /api/turnos/t1/estado': json(200, { ...atendido, estado: 'AUSENTE' }),
    });
    await listo(root, 'Lucía Fernández');
    root.querySelector<HTMLButtonElement>('[data-turno="t1"]')?.click();
    const d = await dialogo();
    expect(d.textContent).toContain('Corregir asistencia');
    expect(boton(d, 'Atendido').getAttribute('aria-pressed')).toBe('true');
    boton(d, 'Ausente').click();
    await listo(root, 'Asistencia corregida');
  });
});
