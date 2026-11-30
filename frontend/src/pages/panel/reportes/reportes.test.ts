import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Router } from '../../../router';
import { arrancar, json, servidor, texto, type Llamada, type Rutas } from '../../../test/servidor';

const usuario = (rol = 'ODONTOLOGO'): Response =>
  json(200, {
    id: 'u1',
    nombre: 'Ana Pérez',
    email: 'ana@estudio.test',
    rol,
    emailVerificado: true,
    consultorio: { id: 'c1', nombre: 'Estudio Pérez', slug: 'estudio-perez', estado: 'ACTIVO' },
  });

const Q = '?desde=2030-11-01&hasta=2030-11-30';
const reporte = {
  desde: '2030-11-01',
  hasta: '2030-11-30',
  atendidos: 46,
  ausentes: 4,
  tasaAusentismo: 0.08,
  cancelados: { paciente: 9, consultorio: 2, sistema: 1 },
  liberados: 11,
  reasignados: 7,
};
const fila = (o: object): object => ({ fecha: '2030-11-27T13:42:00Z', actorTipo: 'USUARIO', usuarioEmail: 'ana@estudio.test', accion: 'TURNO_ASISTENCIA', entidad: 'turno', entidadId: 'e1', datos: null, ip: '190.12.4.8', ...o });

let router: Router | undefined;
let llamadas: Llamada[] = [];

function abrir(query = Q, extra: Rutas = {}, rol = 'ODONTOLOGO'): HTMLElement {
  llamadas = servidor({
    'GET /api/auth/me': () => usuario(rol),
    'GET /api/consultorio': json(200, { zonaHoraria: 'America/Argentina/Buenos_Aires' }),
    [`GET /api/reportes/ausentismo${Q}`]: json(200, reporte),
    [`GET /api/auditoria${Q}`]: json(200, [fila({}), fila({ actorTipo: 'SISTEMA', usuarioEmail: null, accion: 'OFERTA_EXPIRADA', ip: null })]),
    ...extra,
  });
  const r = arrancar(`/panel/reportes${query}`);
  router = r.router;
  return r.root;
}
const listo = (root: HTMLElement, que: string): Promise<void> => vi.waitFor(() => expect(texto(root)).toContain(que));

afterEach(() => {
  router?.stop();
  router = undefined;
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('indicadores', () => {
  it('muestra tasa, atendidos, ausentes, liberados, recuperados y cancelados', async () => {
    const root = abrir();
    await listo(root, '8 %');
    const t = texto(root);
    expect(t).toContain('recuperados por lista de espera');
    expect(root.querySelectorAll('.kpi__value')).toHaveLength(5);
    expect([...root.querySelectorAll('.kpi__value')].map((k) => k.textContent)).toEqual(['8 %', '46', '4', '11', '7']);
    expect(t).toContain('paciente 9');
    expect(t).toContain('consultorio 2');
  });

  it('con tasa nula dice "Sin datos"', async () => {
    const root = abrir(Q, { [`GET /api/reportes/ausentismo${Q}`]: json(200, { ...reporte, tasaAusentismo: null, atendidos: 0, ausentes: 0 }) });
    await listo(root, 'Sin datos');
  });

  it('sin período en la URL usa el mes en curso del consultorio', async () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2030-11-15T15:00:00Z') });
    const root = abrir('');
    await vi.waitFor(() => expect(llamadas.some((l) => l.url === `/api/reportes/ausentismo${Q}`)).toBe(true));
    await vi.waitFor(() => expect(llamadas.some((l) => l.url === `/api/auditoria${Q}`)).toBe(true));
    expect((root.querySelector('input[name="desde"]') as HTMLInputElement).value).toBe('2030-11-01');
  });
});

describe('auditoría', () => {
  it('lista actor, acción, fecha en la zona del consultorio e IP; sin usuario muestra el tipo', async () => {
    const root = abrir();
    await listo(root, 'TURNO_ASISTENCIA');
    const filas = [...root.querySelectorAll('tbody tr')].map((tr) => tr.textContent);
    expect(filas).toHaveLength(2);
    expect(filas[0]).toContain('27/11/2030 10:42');
    expect(filas[0]).toContain('ana@estudio.test');
    expect(filas[0]).toContain('190.12.4.8');
    expect(filas[1]).toContain('Sistema');
    expect(filas[1]).toContain('—');
  });

  it('sin registros muestra el estado vacío', async () => {
    const root = abrir(Q, { [`GET /api/auditoria${Q}`]: json(200, []) });
    await listo(root, 'Sin registros en este período');
  });
});

describe('errores, filtro y exportación', () => {
  it('si falla un indicador muestra el error con Reintentar', async () => {
    const root = abrir(Q, { [`GET /api/reportes/ausentismo${Q}`]: json(500, { status: 500, detail: 'Falló' }) });
    await listo(root, 'No pudimos cargar los indicadores');
    expect(texto(root)).toContain('Reintentar');
  });

  it('un período invertido no consulta la API y avisa', async () => {
    const root = abrir();
    await listo(root, '8 %');
    const antes = llamadas.length;
    (root.querySelector('input[name="desde"]') as HTMLInputElement).value = '2030-12-10';
    (root.querySelector('input[name="hasta"]') as HTMLInputElement).value = '2030-12-01';
    root.querySelector('form')?.requestSubmit();
    await listo(root, 'Revisá el período');
    expect(llamadas).toHaveLength(antes);
  });

  it('aplicar un período nuevo consulta ese rango y lo refleja en la URL', async () => {
    const Q2 = '?desde=2030-10-01&hasta=2030-10-31';
    const root = abrir(Q, {
      [`GET /api/reportes/ausentismo${Q2}`]: json(200, { ...reporte, tasaAusentismo: 0.5 }),
      [`GET /api/auditoria${Q2}`]: json(200, []),
    });
    await listo(root, '8 %');
    (root.querySelector('input[name="desde"]') as HTMLInputElement).value = '2030-10-01';
    (root.querySelector('input[name="hasta"]') as HTMLInputElement).value = '2030-10-31';
    root.querySelector('form')?.requestSubmit();
    await listo(root, '50 %');
    expect(location.search).toBe(Q2);
  });

  it('el botón de exportar descarga /api/exportacion', async () => {
    const root = abrir();
    await listo(root, '8 %');
    const a = [...root.querySelectorAll('a')].find((x) => x.textContent?.includes('Descargar exportación'));
    expect(a?.getAttribute('href')).toBe('/api/exportacion');
    expect(a?.hasAttribute('download')).toBe(true);
  });

  it('la recepción no ve la sección', async () => {
    const root = abrir(Q, {}, 'RECEPCION');
    await listo(root, 'No tenés permiso');
    expect(llamadas.some((l) => l.url.startsWith('/api/reportes'))).toBe(false);
  });
});
