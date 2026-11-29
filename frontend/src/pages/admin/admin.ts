// Página /admin del ADMIN_SAAS (spec admin-page, mockup de referencia en openspec/changes/c-23-admin-saas/mockups).
import './admin.css';
import logoUrl from '../../../../design-system/assets/logo.svg?url';
import { api } from '../../shared/api';
import { el, mount } from '../../shared/dom';
import { alerta, mensajeDe, ocupar } from '../../shared/form';
import { consultarSesion, type UsuarioActual } from '../../shared/sesion';
import { navegar, type Route } from '../../router';
import { sinLayout } from '../auth/comun';

type Plan = 'GRATUITO' | 'PAGO';
type Estado = 'PENDIENTE_VERIFICACION' | 'ACTIVO' | 'SUSPENDIDO';

interface Consultorio {
  id: string;
  nombre: string;
  slug: string;
  emailContacto: string;
  plan: Plan;
  estado: Estado;
  creadoEn: string;
}

interface Metricas {
  consultorios: { activos: number; pendientesVerificacion: number; suspendidos: number };
  meses: { mes: string; turnos: number; emailsEnviados: number; emailsFallidos: number }[];
  cuotaHoy: { enviados: number; cuotaDiaria: number; porcentaje: number; pendientesVencidos: number };
}

// Toda hora se muestra en esta zona, nunca en UTC (spec admin-page "Horas en la zona horaria de Buenos Aires").
const ZONA = 'America/Argentina/Buenos_Aires';
const numero = new Intl.NumberFormat('es-AR');
const fechaAlta = new Intl.DateTimeFormat('es-AR', { timeZone: ZONA, day: '2-digit', month: '2-digit', year: 'numeric' });
const horaDeBuenosAires = new Intl.DateTimeFormat('es-AR', { timeZone: ZONA, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });
const diaDeBuenosAires = new Intl.DateTimeFormat('en-CA', { timeZone: ZONA });
// Un mes de calendario no es una hora: se arma y se formatea en la misma zona (UTC) para que no corra de mes.
const nombreMes = new Intl.DateTimeFormat('es-AR', { timeZone: 'UTC', month: 'long', year: 'numeric' });

const ESTADOS: Record<Estado, { texto: string; clase: string }> = {
  ACTIVO: { texto: 'Activo', clase: 'chip chip--activo' },
  SUSPENDIDO: { texto: 'Suspendido', clase: 'chip chip--suspendido' },
  PENDIENTE_VERIFICACION: { texto: 'Sin verificar', clase: 'chip chip--pendiente' },
};
const PLANES: Record<Plan, string> = { GRATUITO: 'Gratuito', PAGO: 'Pago' };

export const rutasAdmin: Route[] = [{ path: '/admin', layout: sinLayout, render: () => pagina() }];

/**
 * La cuota se reinicia a las 00:00 UTC (C-05 D5). Devuelve esa hora en Buenos Aires y si cae hoy o mañana según
 * el calendario de Buenos Aires: casi siempre es hoy a las 21:00; después de esa hora, mañana.
 */
export function proximoReinicio(ahora: Date): { hora: string; dia: 'hoy' | 'mañana' } {
  const reinicio = new Date(Date.UTC(ahora.getUTCFullYear(), ahora.getUTCMonth(), ahora.getUTCDate() + 1));
  const mismoDia = diaDeBuenosAires.format(reinicio) === diaDeBuenosAires.format(ahora);
  return { hora: horaDeBuenosAires.format(reinicio), dia: mismoDia ? 'hoy' : 'mañana' };
}

function pagina(): Node {
  const raiz = el('div', {}, cargando());
  const montar = (contenido: Node): void => {
    if (!raiz.isConnected) return;
    mount(raiz, contenido);
    if (document.activeElement === document.body || document.activeElement === null) {
      raiz.querySelector<HTMLElement>('main')?.focus();
    }
  };
  const iniciar = (): void => {
    mount(raiz, cargando());
    void arrancar(montar, iniciar, raiz);
  };
  iniciar();
  return raiz;
}

function cargando(): HTMLElement {
  return el(
    'div',
    { attrs: { class: 'loading', role: 'status', 'aria-live': 'polite' } },
    el('span', { attrs: { class: 'spinner spinner--lg', 'aria-hidden': 'true' } }),
    el('span', { text: 'Cargando la administración…' }),
  );
}

/** Guard (spec "Guard de la página de administración") y carga en paralelo de métricas y consultorios. */
async function arrancar(montar: (n: Node) => void, reintentar: () => void, raiz: HTMLElement): Promise<void> {
  try {
    const usuario = await consultarSesion();
    if (!raiz.isConnected) return;
    if (!usuario) return navegar(`/login?volver=${encodeURIComponent('/admin')}`, { reemplazar: true });
    if (usuario.rol !== 'ADMIN_SAAS') return navegar('/panel', { reemplazar: true });
    const [metricas, consultorios] = await Promise.all([
      api<Metricas>('/api/admin/metricas'),
      api<Consultorio[]>('/api/admin/consultorios'),
    ]);
    montar(vista(usuario, metricas, consultorios));
  } catch (e: unknown) {
    const boton = el('button', {
      attrs: { class: 'btn btn--secondary btn--sm', type: 'button' },
      text: 'Probar de nuevo',
      on: { click: reintentar },
    });
    montar(el('main', { attrs: { class: 'shell__main', tabindex: '-1' } }, alerta('danger', 'No pudimos cargar la administración', mensajeDe(e), boton)));
  }
}

function vista(usuario: UsuarioActual, metricas: Metricas, consultorios: Consultorio[]): HTMLElement {
  const logout: HTMLButtonElement = el('button', {
    attrs: { class: 'btn btn--ghost btn--sm', type: 'button' },
    text: 'Cerrar sesión',
    on: { click: () => void cerrarSesion(logout) },
  });
  return el(
    'div',
    { attrs: { class: 'admin' } },
    el(
      'header',
      { attrs: { class: 'shell__top' } },
      el('a', { attrs: { class: 'shell__brand', href: '/admin' } }, el('img', { attrs: { src: logoUrl, alt: '' } }), el('span', { text: window.BRAND.name })),
      el('div', { attrs: { class: 'admin__user' } }, el('span', { text: usuario.email }), logout),
    ),
    el(
      'main',
      { attrs: { class: 'shell__main', tabindex: '-1' } },
      el('div', { attrs: { class: 'page-head' } }, el('h1', { text: 'Administración' })),
      ...avisosDeCuota(metricas.cuotaHoy),
      seccionMetricas(metricas),
      seccionConsultorios(consultorios),
    ),
  );
}

async function cerrarSesion(boton: HTMLButtonElement): Promise<void> {
  ocupar(boton, 'Cerrando…');
  try {
    await api('/api/auth/logout', { method: 'POST' });
  } catch {
    // Igual que en el panel: si la API falla, igual se va al login.
  }
  navegar('/login');
}

// ───────── Métricas ─────────

function avisosDeCuota(c: Metricas['cuotaHoy']): Node[] {
  if (c.porcentaje < 80) return [];
  const { hora, dia } = proximoReinicio(new Date());
  const reinicio = `desde las ${hora} (hora de Buenos Aires)`;
  if (c.porcentaje >= 100) {
    return [
      alerta(
        'danger',
        `Cuota de email agotada (${numero.format(c.enviados)} de ${numero.format(c.cuotaDiaria)})`,
        `${numero.format(c.pendientesVencidos)} emails pendientes salen ${dia} ${reinicio}.`,
      ),
    ];
  }
  return [
    alerta(
      'warning',
      `Cuota de email al ${c.porcentaje} %`,
      `Hasta las ${hora} (hora de Buenos Aires) solo salen los emails prioritarios (verificación, ofertas, confirmaciones y cancelaciones). Los recordatorios esperan.`,
    ),
  ];
}

function kpi(valor: string, etiqueta: string, extra?: Node): HTMLElement {
  return el(
    'div',
    { attrs: { class: 'kpi' } },
    el('span', { attrs: { class: 'kpi__value tabular' }, text: valor }),
    el('span', { attrs: { class: 'kpi__label' }, text: etiqueta }),
    extra,
  );
}

function etiquetaMes(mes: string): string {
  const [anio, m] = mes.split('-').map(Number);
  const texto = nombreMes.format(new Date(Date.UTC(anio ?? 1970, (m ?? 1) - 1, 1)));
  return texto.charAt(0).toUpperCase() + texto.slice(1);
}

function seccionMetricas(m: Metricas): HTMLElement {
  const actual = m.meses[m.meses.length - 1];
  const c = m.cuotaHoy;
  const barra = el('span', { attrs: { class: `kpi__bar${c.porcentaje >= 80 ? ' kpi__bar--warn' : ''}`, role: 'img', 'aria-label': `${c.porcentaje} % de la cuota diaria` } }, el('span'));
  barra.firstElementChild?.setAttribute('style', `width:${Math.min(c.porcentaje, 100)}%`);
  // Igual que el mockup: el número grande y "de 300 (83 %)" chico, pero el texto sigue leyéndose "250 de 300 (83 %)".
  const cuota = kpi('', 'cuota de email de hoy', barra);
  cuota.firstElementChild?.append(numero.format(c.enviados), el('span', { attrs: { class: 'kpi__label' }, text: ` de ${numero.format(c.cuotaDiaria)} (${c.porcentaje} %)` }));
  const mesActual = actual ? etiquetaMes(actual.mes).split(' ')[0]?.toLowerCase() : '';

  const filas = m.meses.map((x) =>
    el(
      'tr',
      {},
      el('td', { text: etiquetaMes(x.mes) }),
      el('td', { attrs: { class: 'tabular' }, text: numero.format(x.turnos) }),
      el('td', { attrs: { class: 'tabular' }, text: numero.format(x.emailsEnviados) }),
      el('td', { attrs: { class: 'tabular' }, text: numero.format(x.emailsFallidos) }),
    ),
  );
  return el(
    'section',
    { attrs: { 'aria-labelledby': 'h-metricas' } },
    el('h2', { attrs: { id: 'h-metricas' }, text: 'Plataforma' }),
    el(
      'div',
      { attrs: { class: 'kpis' } },
      kpi(
        numero.format(m.consultorios.activos),
        `consultorios activos · ${numero.format(m.consultorios.pendientesVerificacion)} sin verificar · ${numero.format(m.consultorios.suspendidos)} suspendidos`,
      ),
      kpi(numero.format(actual?.turnos ?? 0), `turnos en ${mesActual}`),
      kpi(numero.format(actual?.emailsEnviados ?? 0), `emails enviados en ${mesActual} · ${numero.format(actual?.emailsFallidos ?? 0)} fallidos`),
      cuota,
    ),
    el(
      'div',
      { attrs: { class: 'table-wrap' } },
      el(
        'table',
        {},
        el('caption', { attrs: { class: 'sr-only' }, text: 'Últimos 6 meses' }),
        el(
          'thead',
          {},
          el('tr', {}, ...['Mes', 'Turnos', 'Emails enviados', 'Fallidos'].map((t) => el('th', { attrs: { scope: 'col' }, text: t }))),
        ),
        el('tbody', {}, ...filas),
      ),
    ),
  );
}

// ───────── Consultorios ─────────

function seccionConsultorios(lista: Consultorio[]): HTMLElement {
  const avisos = el('div', { attrs: { class: 'stack' } });
  const seccion = el('section', { attrs: { 'aria-labelledby': 'h-consultorios' } }, el('h2', { attrs: { id: 'h-consultorios' }, text: 'Consultorios' }), avisos);
  if (lista.length === 0) {
    seccion.append(
      el(
        'div',
        { attrs: { class: 'empty-state' } },
        el('h2', { text: 'Todavía no hay consultorios registrados' }),
        el('p', { attrs: { class: 'muted' }, text: 'Cuando un odontólogo se registre, aparece acá.' }),
      ),
    );
    return seccion;
  }

  const cuerpo = el('tbody');
  const mostrar = (aviso: Node | null): void => (aviso ? mount(avisos, aviso) : mount(avisos));
  for (const c of lista) cuerpo.append(fila(c, cuerpo, mostrar));
  seccion.append(
    el(
      'div',
      { attrs: { class: 'table-wrap' } },
      el(
        'table',
        {},
        el('caption', { attrs: { class: 'sr-only' }, text: 'Consultorios de la plataforma' }),
        el(
          'thead',
          {},
          el(
            'tr',
            {},
            ...['Consultorio', 'Email de contacto', 'Alta', 'Plan', 'Estado'].map((t) => el('th', { attrs: { scope: 'col' }, text: t })),
            el('th', { attrs: { scope: 'col' } }, el('span', { attrs: { class: 'sr-only' }, text: 'Acciones' })),
          ),
        ),
        cuerpo,
      ),
    ),
  );
  return seccion;
}

type Mostrar = (aviso: Node | null) => void;

function fila(c: Consultorio, cuerpo: HTMLElement, mostrar: Mostrar): HTMLTableRowElement {
  const reemplazar = (nuevo: Consultorio): HTMLTableRowElement => {
    const tr = fila(nuevo, cuerpo, mostrar);
    actual.replaceWith(tr);
    return tr;
  };
  const idSelect = `plan-${c.id}`;
  const selector = el(
    'select',
    { attrs: { id: idSelect } },
    ...(Object.keys(PLANES) as Plan[]).map((p) => el('option', { attrs: { value: p }, text: PLANES[p] })),
  );
  selector.value = c.plan;
  selector.addEventListener('change', () => {
    const elegido = selector.value as Plan;
    selector.disabled = true;
    mostrar(null);
    api<Consultorio>(`/api/admin/consultorios/${c.id}`, { method: 'PATCH', body: { plan: elegido } }).then(
      (nuevo) => {
        reemplazar(nuevo);
        mostrar(alerta('success', 'Plan actualizado', `${nuevo.nombre} pasó a plan ${PLANES[nuevo.plan]}.`));
      },
      (e: unknown) => {
        selector.value = c.plan;
        selector.disabled = false;
        mostrar(alerta('danger', 'No pudimos cambiar el plan', mensajeDe(e)));
      },
    );
  });

  const estado = ESTADOS[c.estado];
  const actual = el(
    'tr',
    {},
    el('td', {}, el('strong', { text: c.nombre }), el('br'), el('span', { attrs: { class: 'muted small' }, text: `/c/${c.slug}` })),
    el('td', { text: c.emailContacto }),
    el('td', { attrs: { class: 'tabular' }, text: fechaAlta.format(new Date(c.creadoEn)) }),
    el('td', {}, el('label', { attrs: { class: 'sr-only', for: idSelect }, text: `Plan de ${c.nombre}` }), selector),
    el('td', {}, el('span', { attrs: { class: estado.clase }, text: estado.texto })),
    el('td', {}, accion(c, reemplazar, mostrar)),
  );
  return actual;
}

function accion(c: Consultorio, reemplazar: (nuevo: Consultorio) => HTMLTableRowElement, mostrar: Mostrar): Node | null {
  if (c.estado === 'PENDIENTE_VERIFICACION') return null;
  const suspender = c.estado === 'ACTIVO';
  const boton: HTMLButtonElement = el('button', {
    attrs: { class: 'btn btn--secondary btn--sm', type: 'button' },
    text: suspender ? 'Suspender' : 'Reactivar',
  });
  const enviar = async (): Promise<void> => {
    const restaurar = ocupar(boton, suspender ? 'Suspendiendo…' : 'Reactivando…');
    mostrar(null);
    try {
      const nuevo = await api<Consultorio>(`/api/admin/consultorios/${c.id}`, {
        method: 'PATCH',
        body: { estado: suspender ? 'SUSPENDIDO' : 'ACTIVO' },
      });
      reemplazar(nuevo).querySelector<HTMLElement>('button')?.focus();
      mostrar(alerta('success', suspender ? 'Consultorio suspendido' : 'Consultorio reactivado', `${nuevo.nombre} está ${ESTADOS[nuevo.estado].texto.toLowerCase()}.`));
    } catch (e: unknown) {
      restaurar();
      mostrar(alerta('danger', suspender ? 'No pudimos suspender el consultorio' : 'No pudimos reactivar el consultorio', mensajeDe(e)));
    }
  };
  boton.addEventListener('click', () => (suspender ? confirmarSuspension(c, boton, enviar) : void enviar()));
  return boton;
}

/** Confirmación con `<dialog>` nativo: Escape y "Cancelar" cierran sin enviar y el foco vuelve al botón. */
function confirmarSuspension(c: Consultorio, origen: HTMLButtonElement, enviar: () => Promise<void>): void {
  let confirmado = false;
  const cancelar = el('button', { attrs: { class: 'btn btn--secondary', type: 'button' }, text: 'Cancelar' });
  const aceptar = el('button', { attrs: { class: 'btn btn--danger', type: 'button' }, text: 'Suspender' });
  const dialogo = el(
    'dialog',
    { attrs: { class: 'confirm', 'aria-labelledby': 'h-confirm' } },
    el('h2', { attrs: { id: 'h-confirm' }, text: `¿Suspender ${c.nombre}?` }),
    el(
      'ul',
      {},
      el('li', { text: 'Su página pública deja de aceptar reservas.' }),
      el('li', { text: 'Sus emails quedan en espera hasta que lo reactives.' }),
      el('li', { text: 'El cambio queda en la auditoría.' }),
    ),
    el('div', { attrs: { class: 'confirm__actions' } }, cancelar, aceptar),
  );
  cancelar.addEventListener('click', () => dialogo.close());
  aceptar.addEventListener('click', () => {
    confirmado = true;
    dialogo.close();
  });
  dialogo.addEventListener('close', () => {
    dialogo.remove();
    if (confirmado) void enviar();
    else origen.focus();
  });
  document.body.append(dialogo);
  dialogo.showModal();
  cancelar.focus();
}
