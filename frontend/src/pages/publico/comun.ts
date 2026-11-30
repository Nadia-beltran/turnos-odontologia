// Piezas comunes de las páginas del paciente (mockups aprobados de C-16).
import logoUrl from '../../../../design-system/assets/logo.svg?url';
import { api, ApiError } from '../../shared/api';
import { el, mount } from '../../shared/dom';
import { alerta, ocupar } from '../../shared/form';
import { DIAS_CORTOS, diaSemana, fechaDe, horaDe, hoyEn, minutosDe, sumarDias, tituloDia } from '../panel/agenda/fechas';

// ── Funciones puras ────────────────────────────────────────────────────────

export interface Horario {
  iso: string;
  hora: string;
}
export interface GrupoDia {
  fecha: string;
  horarios: Horario[];
}

/** Agrupa instantes (con el desplazamiento del consultorio) por día, en orden. */
export function agruparPorDia(isos: readonly string[]): GrupoDia[] {
  const grupos = new Map<string, Horario[]>();
  for (const iso of [...isos].sort((a, b) => Date.parse(a) - Date.parse(b))) {
    const fecha = fechaDe(iso);
    const lista = grupos.get(fecha) ?? [];
    lista.push({ iso, hora: horaDe(iso) });
    grupos.set(fecha, lista);
  }
  return [...grupos].map(([fecha, horarios]) => ({ fecha, horarios }));
}

const dos = (n: number): string => String(n).padStart(2, '0');

/** "2026-12-02T10:30:00-03:00" + 45 → "11:15". */
export function horaFin(iso: string, duracionMin: number): string {
  const m = minutosDe(iso) + duracionMin;
  return `${dos(Math.floor(m / 60) % 24)}:${dos(m % 60)}`;
}

export const enlaceTelefono = (telefono: string): string => `tel:${telefono.replace(/[^\d+]/g, '')}`;

const DIAS_POR_VENTANA = 14;
const MAX_VENTANAS = 4;

/** Ventana n de 14 días desde `hoy` (la API admite hasta 31). */
export function ventana(hoy: string, n: number): { desde: string; hasta: string } {
  return { desde: sumarDias(hoy, n * DIAS_POR_VENTANA), hasta: sumarDias(hoy, n * DIAS_POR_VENTANA + DIAS_POR_VENTANA - 1) };
}

/** "2026-12-02" → "miércoles 2". */
export function diaCorto(fecha: string): string {
  const [dia, numero] = tituloDia(fecha).split(' ');
  return `${(dia ?? '').toLowerCase()} ${numero}`;
}

/** "Mañana, miércoles 2", "Hoy, miércoles 2" o "Miércoles 2 de diciembre". */
export function tituloFecha(fecha: string, hoy: string): string {
  const prefijo = fecha === hoy ? 'Hoy' : fecha === sumarDias(hoy, 1) ? 'Mañana' : null;
  return prefijo === null ? tituloDia(fecha) : `${prefijo}, ${diaCorto(fecha)}`;
}

export interface Contacto {
  telefono: string | null;
  email: string | null;
}

const textoONulo = (v: unknown): string | null => (typeof v === 'string' && v.trim() !== '' ? v : null);

/** Convierte el `contacto` de la API (o el consultorio de la gestión) en un contacto usable, o null si no trae datos. */
export function aContacto(valor: unknown): Contacto | null {
  if (typeof valor !== 'object' || valor === null) return null;
  const r = valor as Record<string, unknown>;
  const telefono = textoONulo(r['telefono']);
  const email = textoONulo(r['email']);
  return telefono !== null || email !== null ? { telefono, email } : null;
}

export const contactoDe = (e: ApiError): Contacto | null => aContacto(e.propiedades['contacto']);

// ── Marco de la página ─────────────────────────────────────────────────────

export interface Pagina {
  raiz: HTMLElement;
  /** Contenido: recibe el foco del router al navegar y al cambiar de vista. */
  main: HTMLElement;
}

/** Primera y última palabra: "Consultorio Dra. Pérez" → "CP". */
export function iniciales(nombre: string): string {
  const palabras = nombre.split(/\s+/).filter((p) => /^\p{L}/u.test(p));
  const ultima = palabras.length > 1 ? palabras[palabras.length - 1] : undefined;
  return [palabras[0], ultima].map((p) => p?.charAt(0).toUpperCase() ?? '').join('');
}

/** Encabezado con el avatar del consultorio, un título y una línea de apoyo. */
export function encabezadoConsultorio(titulo: string, apoyo: string | null, nombreConsultorio: string): HTMLElement {
  return el(
    'header',
    { attrs: { class: 'pub__top' } },
    el('div', { attrs: { class: 'avatar', 'aria-hidden': 'true' }, text: iniciales(nombreConsultorio) || '…' }),
    el('div', {}, el('strong', { text: titulo }), apoyo ? el('div', { attrs: { class: 'small muted' }, text: apoyo }) : null),
  );
}

/** Encabezado neutro con la marca, para cuando no hay consultorio que mostrar. */
export function encabezadoMarca(): HTMLElement {
  return el(
    'header',
    { attrs: { class: 'pub__top' } },
    el('img', { attrs: { src: logoUrl, alt: '' } }),
    el('div', {}, el('strong', { text: window.BRAND.name })),
  );
}

export function marco(encabezado: Node): Pagina {
  const main = el('main', { attrs: { class: 'pub__main', tabindex: '-1' } });
  return { raiz: el('div', { attrs: { class: 'pub' } }, encabezado, main), main };
}

/** Reemplaza el contenido solo si la vista sigue en pantalla (design D2). */
export function montar(p: Pagina, ...contenido: Node[]): void {
  if (!p.main.isConnected) return;
  mount(p.main, ...contenido);
  p.main.focus();
}

/** Cambia también el encabezado (cuando el consultorio ya se conoce). */
export function cambiarEncabezado(p: Pagina, encabezado: Node): void {
  p.raiz.firstElementChild?.replaceWith(encabezado);
}

export function cargando(texto: string): HTMLElement {
  return el(
    'div',
    { attrs: { class: 'cargando', role: 'status', 'aria-live': 'polite' } },
    el('span', { attrs: { class: 'spinner spinner--lg', 'aria-hidden': 'true' } }),
    texto,
  );
}

export function enlaceBoton(href: string, texto: string, variante: 'primary' | 'secondary' = 'primary'): HTMLAnchorElement {
  return el('a', { attrs: { class: `btn btn--${variante} btn--block`, href }, text: texto });
}

export function boton(texto: string, variante: 'primary' | 'secondary' | 'ghost' | 'danger' | 'ghost-danger', alClick: () => void): HTMLButtonElement {
  return el('button', { attrs: { class: `btn btn--${variante} btn--block`, type: 'button' }, text: texto, on: { click: alClick } });
}

export function volver(texto: string, alClick: () => void): HTMLButtonElement {
  return el('button', { attrs: { class: 'back', type: 'button' }, text: `← ${texto}`, on: { click: alClick } });
}

export function pila(...hijos: Node[]): HTMLElement {
  return el('div', { attrs: { class: 'stack' } }, ...hijos);
}

/** Botones para llamar o escribir al consultorio; vacío si no hay datos de contacto. */
export function accionesContacto(c: Contacto | null, variante: 'primary' | 'secondary' = 'primary'): HTMLElement[] {
  const acciones: HTMLElement[] = [];
  if (c?.telefono) acciones.push(el('a', { attrs: { class: `btn btn--${variante} btn--block`, href: enlaceTelefono(c.telefono) }, text: `Llamar al ${c.telefono}` }));
  if (c?.email) acciones.push(el('a', { attrs: { class: 'btn btn--secondary btn--block', href: `mailto:${c.email}` }, text: `Escribir a ${c.email}` }));
  return acciones;
}

/** Error de conexión o del servidor, con reintento. */
export function errorConReintento(e: unknown, reintentar: () => void, aclaracion = '', entre?: Node): Node[] {
  const sinRed = e instanceof ApiError && e.status === 0;
  const detalle = e instanceof ApiError ? e.detail : 'Probá de nuevo en unos minutos.';
  return [
    alerta('danger', sinRed ? 'No pudimos conectar' : 'No pudimos completar la operación', `${detalle} ${aclaracion}`.trim()),
    ...(entre ? [entre] : []),
    boton('Reintentar', 'primary', reintentar),
  ];
}

const CHIPS: Record<string, [string, string]> = {
  RESERVADO: ['chip--reservado', 'Reservado'],
  CONFIRMADO: ['chip--confirmado', 'Confirmado'],
  ATENDIDO: ['chip--atendido', 'Atendido'],
  AUSENTE: ['chip--ausente', 'Ausente'],
  CANCELADO: ['chip--cancelado', 'Cancelado'],
  REPROGRAMADO: ['chip--reprogramado', 'Reprogramado'],
};

export interface DatosResumen {
  estado?: string;
  titulo: string;
  linea: string;
  direccion?: string | null;
  tachado?: boolean;
}

/** Tarjeta gris con el estado, la fecha y la hora del turno. */
export function resumenTurno(d: DatosResumen): HTMLElement {
  const [clase, texto] = (d.estado && CHIPS[d.estado]) || ['chip--no', d.estado ?? ''];
  return el(
    'div',
    { attrs: { class: `turno-resumen${d.tachado ? ' turno-resumen--tachado' : ''}` } },
    d.estado ? el('span', { attrs: { class: `chip ${clase}` }, text: texto }) : null,
    el('span', { attrs: { class: 'turno-resumen__fecha' }, text: d.titulo }),
    el('span', { attrs: { class: 'turno-resumen__linea' }, text: d.linea }),
    d.direccion ? el('span', { attrs: { class: 'small muted' }, text: d.direccion }) : null,
  );
}

// ── Selector de día y horario (reserva y reprogramación) ───────────────────

export interface SelectorOpciones {
  slug: string;
  prestacionId: string;
  zona: string;
  /** Texto del botón con el horario elegido. */
  etiqueta: (hora: string, fecha: string) => string;
  textoOcupado: string;
  /** Se llama con el instante elegido; si devuelve una promesa, el botón queda ocupado hasta que termine. */
  alElegir: (iso: string) => void | Promise<void>;
  /** Nodos extra para cuando no hay horarios (enlace a la lista de espera). */
  sinHorarios?: () => Node[];
  /** Nodos extra bajo el botón principal (enlace a la lista de espera). */
  pie?: () => Node[];
}

export function selectorHorarios(o: SelectorOpciones): HTMLElement {
  const raiz = el('div', {});
  const hoy = hoyEn(o.zona);
  let grupos: GrupoDia[] = [];
  let siguiente = 0;
  let dia: string | null = null;
  let elegido: string | null = null;

  function pintar(...contenido: Node[]): void {
    mount(raiz, ...contenido);
  }

  async function cargar(): Promise<void> {
    pintar(cargando('Buscando horarios…'));
    const { desde, hasta } = ventana(hoy, siguiente);
    try {
      const isos = await api<string[]>(
        `/api/public/c/${encodeURIComponent(o.slug)}/disponibilidad?prestacion=${encodeURIComponent(o.prestacionId)}&desde=${desde}&hasta=${hasta}`,
      );
      siguiente += 1;
      grupos = agruparPorDia([...grupos.flatMap((g) => g.horarios.map((h) => h.iso)), ...isos]);
      dia ??= grupos[0]?.fecha ?? null;
      vista();
    } catch (e) {
      pintar(...errorConReintento(e, () => void cargar()));
    }
  }

  const hayMas = (): boolean => siguiente < MAX_VENTANAS;
  const verMas = (): HTMLButtonElement => boton('Ver más días', 'ghost', () => void cargar());

  /** `enfocar`: selector del botón que debe conservar el foco tras volver a pintar. */
  function vista(enfocar?: string): void {
    if (grupos.length === 0) {
      pintar(
        alerta('info', 'No hay horarios en los próximos días', 'Anotate en la lista de espera y te avisamos por email apenas se libere uno.'),
        pila(...(o.sinHorarios?.() ?? []), ...(hayMas() ? [verMas()] : [])),
      );
      return;
    }
    const actual = grupos.find((g) => g.fecha === dia) ?? grupos[0];
    if (!actual) return;
    const dias = el(
      'div',
      { attrs: { class: 'days', role: 'group', 'aria-label': 'Días' } },
      ...grupos.map((g) =>
        el(
          'button',
          {
            attrs: { class: 'day', type: 'button', 'aria-pressed': String(g.fecha === actual.fecha) },
            on: {
              click: () => {
                dia = g.fecha;
                elegido = null;
                vista('.day[aria-pressed="true"]');
              },
            },
          },
          el('small', { text: (DIAS_CORTOS[diaSemana(g.fecha) - 1] ?? '').toLowerCase() }),
          el('strong', { text: String(Number(g.fecha.slice(8, 10))) }),
        ),
      ),
    );
    const horarios = el(
      'div',
      { attrs: { class: 'slots', role: 'group', 'aria-label': 'Horarios disponibles' } },
      ...actual.horarios.map((h) =>
        el('button', {
          attrs: { class: 'slot', type: 'button', 'aria-pressed': String(h.iso === elegido) },
          text: h.hora,
          on: {
            click: () => {
              elegido = h.iso;
              vista('.slot[aria-pressed="true"]');
            },
          },
        }),
      ),
    );
    const principal = el('button', {
      attrs: { class: 'btn btn--primary btn--block', type: 'button' },
      text: elegido ? o.etiqueta(horaDe(elegido), fechaDe(elegido)) : 'Elegí un horario',
    });
    principal.disabled = elegido === null;
    principal.addEventListener('click', () => {
      if (elegido === null) return;
      const iso = elegido;
      const restaurar = ocupar(principal, o.textoOcupado);
      void Promise.resolve(o.alElegir(iso)).finally(restaurar);
    });
    pintar(dias, horarios, principal, ...(hayMas() ? [el('div', { attrs: { class: 'center' } }, verMas())] : []), ...(o.pie?.() ?? []));
    if (enfocar) raiz.querySelector<HTMLElement>(enfocar)?.focus();
  }

  void cargar();
  return raiz;
}
