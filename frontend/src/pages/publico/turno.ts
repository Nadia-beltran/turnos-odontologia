// /t/:token: gestión del turno por link (spec appointment-management-page, mockups aprobados de C-16).
import type { Params } from '../../router';
import { api, ApiError } from '../../shared/api';
import { el, mount } from '../../shared/dom';
import { alerta, ocupar } from '../../shared/form';
import { fechaDe, horaDe, hoyEn, tituloDia } from '../panel/agenda/fechas';
import {
  accionesContacto,
  aContacto,
  boton,
  cambiarEncabezado,
  cargando,
  contactoDe,
  diaCorto,
  encabezadoConsultorio,
  encabezadoMarca,
  enlaceBoton,
  errorConReintento,
  marco,
  montar,
  pila,
  resumenTurno,
  selectorHorarios,
  tituloFecha,
  volver,
  type Contacto,
} from './comun';

interface Gestion {
  estado: string;
  inicio: string;
  fin: string;
  prestacionId: string;
  prestacion: string;
  limiteCancelacion: string | null;
  consultorio: { nombre: string; direccion: string | null; telefono: string | null; email: string | null; zonaHoraria: string; slug: string };
  acciones: { confirmar: boolean; cancelar: boolean; reprogramar: boolean };
}
interface Reprogramado {
  estado: string;
  inicio: string;
  fin: string;
  prestacion: string;
}

const esTipo = (e: unknown, sufijo: string): e is ApiError => e instanceof ApiError && e.type.endsWith(sufijo);
const CERRADOS: ReadonlySet<string> = new Set(['CANCELADO', 'REPROGRAMADO']);

/** "2026-12-01T10:30:00-03:00" → "martes 1/12 a las 10:30". */
function diaYHora(iso: string): string {
  const f = fechaDe(iso);
  return `${diaCorto(f)}/${Number(f.slice(5, 7))} a las ${horaDe(iso)}`;
}

export function paginaTurno(params: Params): Node {
  const base: `/api/${string}` = `/api/public/turnos/${encodeURIComponent(params['token'] ?? '')}`;
  const p = marco(encabezadoConsultorio('Tu turno', null, ''));

  async function iniciar(): Promise<void> {
    montar(p, cargando('Buscando tu turno…'));
    try {
      vistaTurno(await api<Gestion>(base));
    } catch (e) {
      if (esTipo(e, '/link-no-valido')) return vistaLinkInvalido(e);
      montar(p, ...errorConReintento(e, () => void iniciar()));
    }
  }

  const encabezado = (g: Gestion, titulo: string): void =>
    cambiarEncabezado(p, encabezadoConsultorio(titulo, g.consultorio.nombre, g.consultorio.nombre));

  const contactoDeConsultorio = (g: Gestion): Contacto | null => aContacto({ telefono: g.consultorio.telefono, email: g.consultorio.email });

  function resumen(g: Pick<Gestion, 'estado' | 'inicio' | 'fin' | 'prestacion' | 'consultorio'>): HTMLElement {
    return resumenTurno({
      estado: g.estado,
      titulo: tituloFecha(fechaDe(g.inicio), hoyEn(g.consultorio.zonaHoraria)),
      linea: `${horaDe(g.inicio)} a ${horaDe(g.fin)} · ${g.prestacion}`,
      direccion: g.consultorio.direccion,
      tachado: CERRADOS.has(g.estado),
    });
  }

  function vistaTurno(g: Gestion, aviso?: Node): void {
    encabezado(g, 'Tu turno');
    const a = g.acciones;
    const r = resumen(g);
    if (!a.confirmar && !a.cancelar && !a.reprogramar) {
      return montar(
        p,
        ...(aviso ? [aviso] : []),
        r,
        el('p', { attrs: { class: 'muted' }, text: 'Este turno ya no se puede modificar. Si querés otro, reservalo de nuevo.' }),
        enlaceBoton(`/c/${encodeURIComponent(g.consultorio.slug)}`, 'Reservar un turno'),
      );
    }
    const confirmado = g.estado === 'CONFIRMADO';
    const botones: HTMLButtonElement[] = [];
    if (a.confirmar && !confirmado) botones.push(boton('Confirmar asistencia', 'primary', () => void accionar(g, botones, 0, 'Confirmando…', confirmar)));
    if (a.reprogramar) botones.push(boton('Cambiar día u horario', 'secondary', () => vistaReprogramar(g)));
    if (a.cancelar) botones.push(boton('Cancelar turno', confirmado ? 'ghost-danger' : 'danger', () => vistaConfirmarCancelacion(g)));
    const dentroDelPlazo = a.cancelar || a.reprogramar;
    montar(
      p,
      ...(aviso ? [aviso] : []),
      r,
      ...(dentroDelPlazo
        ? []
        : [alerta('info', 'Faltan menos de 24 h', 'Para cancelar o cambiar el turno, comunicate con el consultorio.')]),
      pila(...botones, ...(dentroDelPlazo ? [] : accionesContacto(contactoDeConsultorio(g), 'secondary'))),
      ...(dentroDelPlazo && g.limiteCancelacion
        ? [
            el('p', {
              attrs: { class: 'small muted', style: 'margin-top:var(--space-4)' },
              text: `Podés cancelar o cambiar el turno hasta el ${diaYHora(g.limiteCancelacion)} (24 h antes). Si cancelás, el horario se le ofrece a otro paciente.`,
            }),
          ]
        : []),
    );
  }

  /** Corre una acción con los botones deshabilitados y el principal ocupado; ante un error, delega en `fallo`. */
  async function accionar(
    g: Gestion,
    botones: readonly HTMLButtonElement[],
    cual: number,
    textoOcupado: string,
    accion: () => Promise<void>,
  ): Promise<void> {
    botones.forEach((b) => (b.disabled = true));
    const principal = botones[cual];
    if (principal) ocupar(principal, textoOcupado);
    try {
      await accion();
    } catch (e) {
      fallo(e, g, () => void accionar(g, botones, cual, textoOcupado, accion), 'cancelar');
    }
  }

  async function confirmar(): Promise<void> {
    const n = await api<Gestion>(`${base}/confirmar`, { method: 'POST' });
    vistaTurno(n, alerta('success', '¡Gracias por confirmar!', `Te esperamos el ${tituloDia(fechaDe(n.inicio)).toLowerCase()} a las ${horaDe(n.inicio)}.`));
  }

  function fallo(e: unknown, g: Gestion, reintentar: () => void, deQue: 'cancelar' | 'cambiar'): void {
    if (esTipo(e, '/link-no-valido')) return vistaLinkInvalido(e);
    if (esTipo(e, '/fuera-de-plazo')) return vistaFueraDePlazo(g, e, deQue);
    montar(p, ...errorConReintento(e, reintentar, 'Tu turno no cambió.', resumen(g)));
  }

  function vistaFueraDePlazo(g: Gestion, e: ApiError, deQue: 'cancelar' | 'cambiar'): void {
    encabezado(g, 'Tu turno');
    montar(
      p,
      alerta('warning', `Ya no se puede ${deQue} online`, 'Faltan menos de 24 h para tu turno. Comunicate con el consultorio.'),
      resumen(g),
      pila(...accionesContacto(contactoDe(e) ?? contactoDeConsultorio(g), 'secondary')),
    );
  }

  function vistaConfirmarCancelacion(g: Gestion): void {
    encabezado(g, 'Cancelar turno');
    const mantener = boton('No, mantener el turno', 'secondary', () => vistaTurno(g));
    const cancelar = boton('Sí, cancelar turno', 'danger', () =>
      void (async () => {
        mantener.disabled = true;
        ocupar(cancelar, 'Cancelando…');
        try {
          const n = await api<Gestion>(`${base}/cancelar`, { method: 'POST' });
          vistaCancelado(g, n);
        } catch (e) {
          fallo(e, g, () => vistaConfirmarCancelacion(g), 'cancelar');
        }
      })(),
    );
    montar(
      p,
      el('h1', { text: '¿Cancelamos tu turno?' }),
      resumen({ ...g, estado: '' }),
      el('p', { attrs: { class: 'muted' }, text: 'Si cancelás, el horario se le ofrece a otro paciente. Después podés reservar uno nuevo.' }),
      pila(mantener, cancelar),
    );
    mantener.focus();
  }

  function vistaCancelado(g: Gestion, n: Gestion): void {
    encabezado(g, 'Tu turno');
    montar(
      p,
      alerta('success', 'Cancelamos tu turno', 'Gracias por avisar: así podemos darle el horario a otra persona.'),
      resumen(n),
      enlaceBoton(`/c/${encodeURIComponent(g.consultorio.slug)}`, 'Reservar otro turno'),
    );
  }

  function vistaReprogramar(g: Gestion): void {
    encabezado(g, 'Cambiar turno');
    const avisos = el('div', {});
    const selector = selectorHorarios({
      slug: g.consultorio.slug,
      prestacionId: g.prestacionId,
      zona: g.consultorio.zonaHoraria,
      etiqueta: (hora, fecha) => `Cambiar al ${diaCorto(fecha)} a las ${hora}`,
      textoOcupado: 'Cambiando…',
      alElegir: async (iso) => {
        try {
          vistaReprogramado(g, await api<Reprogramado>(`${base}/reprogramar`, { method: 'POST', body: { nuevoInicio: iso } }));
        } catch (e) {
          if (esTipo(e, '/horario-ocupado')) {
            mount(avisos, alerta('warning', 'Ese horario ya no está disponible', `Elegí otro. Tu turno del ${diaYHora(g.inicio)} sigue reservado.`));
            return;
          }
          fallo(e, g, () => vistaReprogramar(g), 'cambiar');
        }
      },
    });
    montar(
      p,
      volver('Volver a mi turno', () => vistaTurno(g)),
      avisos,
      el('h1', { text: 'Elegí otro día y horario' }),
      el('p', { attrs: { class: 'muted' }, text: `${g.prestacion} · Ahora: ${diaYHora(g.inicio)}` }),
      selector,
    );
  }

  function vistaReprogramado(g: Gestion, n: Reprogramado): void {
    encabezado(g, 'Tu turno');
    montar(
      p,
      alerta(
        'success',
        'Cambiamos tu turno',
        `Te esperamos el ${tituloDia(fechaDe(n.inicio)).toLowerCase()} a las ${horaDe(n.inicio)}. Te mandamos un email con el link nuevo para gestionarlo.`,
      ),
      resumenTurno({
        estado: n.estado,
        titulo: tituloDia(fechaDe(n.inicio)),
        linea: `${horaDe(n.inicio)} a ${horaDe(n.fin)} · ${n.prestacion}`,
        direccion: g.consultorio.direccion,
      }),
      el('p', { attrs: { class: 'small muted' }, text: 'Desde este momento, usá el link del email nuevo; el anterior ya no funciona.' }),
    );
  }

  function vistaLinkInvalido(e: ApiError): void {
    const contacto = contactoDe(e);
    cambiarEncabezado(p, encabezadoMarca());
    montar(
      p,
      el('h1', { text: 'Este link no es válido' }),
      el('p', {
        attrs: { class: 'muted' },
        text: contacto
          ? 'Puede que haya vencido o que lo hayas reemplazado al cambiar tu turno. Revisá el último email que te mandamos o comunicate con el consultorio.'
          : 'Puede que haya vencido o que esté incompleto. Revisá el último email que te mandó tu consultorio.',
      }),
      ...(contacto ? [pila(...accionesContacto(contacto))] : []),
    );
  }

  void iniciar();
  return p.raiz;
}
