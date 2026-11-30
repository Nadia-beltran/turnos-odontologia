// /o/:token (C-18, US-051): la oferta de un turno liberado. "Quiero este turno" lo toma si nadie lo tomó antes;
// si no, se ve "ya fue tomado" (409) o "expiró" (410). El token llega por email (C-17).
import type { Params } from '../../../router';
import { api, ApiError } from '../../../shared/api';
import { el } from '../../../shared/dom';
import { alerta, mensajeDe, ocupar } from '../../../shared/form';
import { fechaDe, horaDe, hoyEn } from '../../panel/agenda/fechas';
import {
  accionesContacto,
  aContacto,
  cambiarEncabezado,
  cargando,
  encabezadoConsultorio,
  encabezadoMarca,
  errorConReintento,
  marco,
  montar,
  pila,
  resumenTurno,
  tituloFecha,
  type Contacto,
} from '../comun';

export type EstadoOferta = 'ABIERTA' | 'TOMADA' | 'EXPIRADA' | 'ANULADA';

interface ConsultorioOferta {
  nombre: string;
  direccion: string | null;
  telefono: string | null;
  emailContacto: string | null;
}

export interface OfertaPublica {
  estado: EstadoOferta;
  inicio: string;
  fin: string;
  prestacion: string;
  consultorio: ConsultorioOferta;
}

interface Aceptacion {
  turnoId: string;
  inicio: string;
  fin: string;
  prestacion: string;
}

export const OFERTA_TOMADA = '/problems/oferta-tomada';
export const OFERTA_EXPIRADA = '/problems/oferta-expirada';
const ZONA_POR_DEFECTO = 'America/Argentina/Buenos_Aires';

export function paginaOferta(params: Params): Node {
  const token = params['token'] ?? '';
  const base: `/api/${string}` = `/api/public/ofertas/${encodeURIComponent(token)}`;
  const hrefBaja = `/lista-espera/baja/${encodeURIComponent(token)}`;
  const p = marco(encabezadoMarca());

  // La oferta no trae la zona del consultorio; "Hoy" y "Mañana" se calculan con la fecha del propio turno,
  // que ya viene en hora del consultorio. La zona por defecto solo decide si es hoy o mañana.
  const titulo = (iso: string): string => tituloFecha(fechaDe(iso), hoyEn(ZONA_POR_DEFECTO));
  const contacto = (c: ConsultorioOferta): Contacto | null => aContacto({ telefono: c.telefono, email: c.emailContacto });

  async function iniciar(): Promise<void> {
    montar(p, cargando('Buscando la oferta…'));
    try {
      const o = await api<OfertaPublica>(base);
      cambiarEncabezado(p, encabezadoConsultorio('Lista de espera', o.consultorio.nombre, o.consultorio.nombre));
      if (o.estado === 'ABIERTA') abierta(o);
      else cerrada(o.estado, o.consultorio);
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) return linkNoValido();
      montar(p, ...errorConReintento(e, () => void iniciar()));
    }
  }

  function abierta(o: OfertaPublica): void {
    const avisos = el('div', { attrs: { class: 'stack', 'aria-live': 'polite' } });
    const quiero: HTMLButtonElement = el('button', { attrs: { class: 'btn btn--primary btn--block', type: 'button' }, text: 'Quiero este turno' });
    quiero.addEventListener('click', () => {
      avisos.replaceChildren();
      const restaurar = ocupar(quiero, 'Reservando…');
      api<Aceptacion>(`${base}/aceptar`, { method: 'POST' }).then(
        (a) => aceptada(a, o.consultorio),
        (e: unknown) => {
          if (e instanceof ApiError && e.status === 409 && e.type === OFERTA_TOMADA) return cerrada('TOMADA', o.consultorio);
          if (e instanceof ApiError && e.status === 410) return cerrada('EXPIRADA', o.consultorio);
          if (e instanceof ApiError && e.status === 404) return linkNoValido();
          restaurar();
          avisos.append(alerta('danger', 'No pudimos reservar el turno', mensajeDe(e)));
        },
      );
    });
    montar(
      p,
      el('h1', { text: '¡Se liberó un turno!' }),
      el(
        'div',
        { attrs: { class: 'oferta', role: 'group', 'aria-label': 'Turno ofrecido' } },
        resumenTurno({ titulo: titulo(o.inicio), linea: `${horaDe(o.inicio)} a ${horaDe(o.fin)} · ${o.prestacion}`, direccion: o.consultorio.direccion }),
      ),
      avisos,
      pila(quiero),
      el('p', { attrs: { class: 'small muted' }, text: 'Le avisamos a varias personas de la lista: se lo queda quien acepte primero.' }),
      el('a', { attrs: { class: 'small', href: hrefBaja }, text: 'No me interesa más: salir de la lista de espera' }),
    );
  }

  function aceptada(a: Aceptacion, c: ConsultorioOferta): void {
    montar(
      p,
      alerta('success', '¡El turno es tuyo!', 'Te mandamos un email con el link para ver, confirmar, cambiar o cancelar el turno.'),
      resumenTurno({ estado: 'CONFIRMADO', titulo: titulo(a.inicio), linea: `${horaDe(a.inicio)} a ${horaDe(a.fin)} · ${a.prestacion}`, direccion: c.direccion }),
      el('p', { attrs: { class: 'small muted' }, text: 'Ya no estás en la lista de espera de este consultorio.' }),
    );
  }

  function cerrada(estado: Exclude<EstadoOferta, 'ABIERTA'>, c: ConsultorioOferta): void {
    const tomada = estado === 'TOMADA' || estado === 'ANULADA';
    montar(
      p,
      el('h1', { text: tomada ? 'Este turno ya fue tomado' : 'Esta oferta expiró' }),
      el('p', {
        attrs: { class: 'muted' },
        text: tomada
          ? 'Otra persona lo aceptó antes. Si seguís en la lista, te avisamos cuando se libere otro. Si lo aceptaste vos, revisá el email de confirmación.'
          : 'Ya pasó el plazo para tomar este horario. Si seguís en la lista, te avisamos cuando se libere otro.',
      }),
      pila(...accionesContacto(contacto(c), 'secondary'), el('a', { attrs: { class: 'btn btn--ghost btn--block', href: hrefBaja }, text: 'Salir de la lista de espera' })),
    );
  }

  function linkNoValido(): void {
    cambiarEncabezado(p, encabezadoMarca());
    montar(
      p,
      el('h1', { text: 'Este link no es válido' }),
      el('p', { attrs: { class: 'muted' }, text: 'Puede que esté incompleto o que sea de un email viejo. Revisá el último email que te mandamos.' }),
    );
  }

  void iniciar();
  return p.raiz;
}
