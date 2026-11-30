// /c/:slug/lista-espera (C-18, US-050, RN-LE-01): el paciente se anota con sus datos, un rango de fechas
// y, si quiere, una prestación. Si se libera un turno compatible le llega un email (C-17).
// Usa el marco y las piezas de las páginas del paciente de C-16.
import { navegar, type Params } from '../../../router';
import { api, ApiError } from '../../../shared/api';
import { el } from '../../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, marcarError, mensajeDe, validarRequeridos, type Campo } from '../../../shared/form';
import { hoyEn, sumarDias } from '../../panel/agenda/fechas';
import {
  accionesContacto,
  aContacto,
  cambiarEncabezado,
  cargando,
  contactoDe,
  encabezadoConsultorio,
  encabezadoMarca,
  enlaceBoton,
  errorConReintento,
  marco,
  montar,
  pila,
  volver,
} from '../comun';
import { diaLargo } from './comun';

interface Consultorio {
  nombre: string;
  direccion: string | null;
  telefono: string | null;
  emailContacto: string | null;
  zonaHoraria: string;
  aceptaReservas: boolean;
}

interface Prestacion {
  id: string;
  nombre: string;
  duracionMin: number;
}

interface Inscripcion {
  id: string;
  fechaDesde: string;
  fechaHasta: string;
  prestacionId: string | null;
}

export const INSCRIPCION_ACTIVA = '/problems/inscripcion-activa';
/** Rango inicial sugerido: las próximas dos semanas. */
const DIAS_SUGERIDOS = 14;
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function paginaInscripcion(params: Params): Node {
  const slug = params['slug'] ?? '';
  const base: `/api/${string}` = `/api/public/c/${encodeURIComponent(slug)}`;
  const p = marco(encabezadoMarca());

  async function iniciar(): Promise<void> {
    montar(p, cargando('Buscando el consultorio…'));
    try {
      const c = await api<Consultorio>(base);
      cambiarEncabezado(p, encabezadoConsultorio('Lista de espera', c.nombre, c.nombre));
      const prestaciones = await api<Prestacion[]>(`${base}/prestaciones`);
      formulario(c, prestaciones);
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) {
        return montar(
          p,
          el('h1', { text: 'No encontramos ese consultorio' }),
          el('p', { attrs: { class: 'muted' }, text: 'Revisá que el link esté completo o pedile al consultorio que te lo envíe de nuevo.' }),
        );
      }
      montar(p, ...errorConReintento(e, () => void iniciar()));
    }
  }

  function formulario(c: Consultorio, prestaciones: Prestacion[]): void {
    const hoy = hoyEn(c.zonaHoraria);
    const desde = campo({ name: 'fechaDesde', label: 'Desde', type: 'date', attrs: { min: hoy } });
    const hasta = campo({ name: 'fechaHasta', label: 'Hasta', type: 'date', attrs: { min: hoy } });
    desde.input.value = hoy;
    hasta.input.value = sumarDias(hoy, DIAS_SUGERIDOS - 1);
    desde.input.addEventListener('change', () => {
      if (desde.input.value) hasta.input.min = desde.input.value;
    });
    const prestacion = el(
      'select',
      { attrs: { class: 'input select', id: 'le-prestacion', name: 'prestacionId' } },
      el('option', { attrs: { value: '' }, text: 'Cualquiera' }),
      ...prestaciones.map((x) => el('option', { attrs: { value: x.id }, text: x.nombre })),
    );
    const datos = {
      nombre: campo({ name: 'nombre', label: 'Nombre', autocomplete: 'given-name', maxlength: 80 }),
      apellido: campo({ name: 'apellido', label: 'Apellido', autocomplete: 'family-name', maxlength: 80 }),
      dni: campo({ name: 'dni', label: 'DNI', autocomplete: 'off', maxlength: 20, hint: 'Solo números, sin puntos.', attrs: { inputmode: 'numeric' } }),
      email: campo({ name: 'email', label: 'Email', type: 'email', autocomplete: 'email', maxlength: 254, hint: 'Ahí te avisamos si se libera un turno.' }),
      telefono: campo({ name: 'telefono', label: 'Teléfono', type: 'tel', autocomplete: 'tel', maxlength: 30 }),
    };
    const campos: Record<string, Campo> = { fechaDesde: desde, fechaHasta: hasta, ...datos };
    const requeridos = Object.values(campos);

    const avisos = el('div', { attrs: { class: 'stack', 'aria-live': 'polite' } });
    const enviar = el('button', { attrs: { class: 'btn btn--primary btn--block', type: 'submit' }, text: 'Anotarme en la lista' });
    const form = el(
      'form',
      { attrs: { class: 'stack' } },
      el(
        'fieldset',
        { attrs: { class: 'stack pub__grupo' } },
        el('legend', { text: '¿Entre qué fechas podés ir?' }),
        el('div', { attrs: { class: 'form-grid form-grid--2' } }, desde.wrap, hasta.wrap),
        el('div', { attrs: { class: 'field' } }, el('label', { attrs: { for: 'le-prestacion' }, text: '¿Para qué?' }), prestacion),
      ),
      el('fieldset', { attrs: { class: 'stack pub__grupo' } }, el('legend', { text: 'Tus datos' }), ...Object.values(datos).map((x) => x.wrap)),
      avisos,
      enviar,
    );

    alEnviar(form, enviar, 'Anotándote…', async () => {
      avisos.replaceChildren();
      validarRequeridos(requeridos);
      if (desde.input.value && desde.input.value < hoy) marcarError(desde, 'Elegí una fecha desde hoy.');
      if (desde.input.value && hasta.input.value && hasta.input.value < desde.input.value) marcarError(hasta, 'Tiene que ser igual o posterior a "Desde".');
      const email = datos.email.input.value.trim();
      if (email && !EMAIL.test(email)) marcarError(datos.email, 'Revisá el email: falta la @ o el dominio.');
      if (enfocarPrimerError(requeridos)) return;
      try {
        const r = await api<Inscripcion>(`${base}/lista-espera`, {
          method: 'POST',
          body: {
            prestacionId: prestacion.value || null,
            fechaDesde: desde.input.value,
            fechaHasta: hasta.input.value,
            nombre: datos.nombre.input.value.trim(),
            apellido: datos.apellido.input.value.trim(),
            dni: datos.dni.input.value.trim(),
            email,
            telefono: datos.telefono.input.value.trim(),
          },
        });
        listo(r, email, prestaciones.find((x) => x.id === r.prestacionId)?.nombre ?? null);
      } catch (e) {
        if (e instanceof ApiError && e.status === 400 && e.errors.length > 0 && erroresDeApi(campos, e)) return;
        if (e instanceof ApiError && e.status === 409 && e.type === INSCRIPCION_ACTIVA) {
          avisos.append(alerta('info', 'Ya estás en la lista de espera', 'Tenés una inscripción activa en este consultorio. Si se libera un turno, te avisamos por email.'));
          return;
        }
        if (e instanceof ApiError && e.status === 422) {
          const contacto = contactoDe(e) ?? aContacto({ telefono: c.telefono, email: c.emailContacto });
          avisos.append(alerta('warning', 'Comunicate con el consultorio', e.detail), ...accionesContacto(contacto, 'secondary'));
          return;
        }
        avisos.append(alerta('danger', 'No pudimos anotarte', mensajeDe(e)));
      }
    });

    montar(
      p,
      volver('Volver a los horarios', () => navegar(`/c/${encodeURIComponent(slug)}`)),
      el('h1', { text: 'Anotate en la lista de espera' }),
      el('p', { attrs: { class: 'muted' }, text: 'Si se libera un turno entre las fechas que elijas, te avisamos por email. Se lo queda quien acepte primero.' }),
      form,
    );
  }

  function listo(r: Inscripcion, email: string, prestacion: string | null): void {
    montar(
      p,
      alerta('success', 'Ya estás en la lista de espera', `Te avisamos a ${email} si se libera un turno.`),
      el(
        'dl',
        { attrs: { class: 'datos-lectura' } },
        el('div', {}, el('dt', { text: 'Fechas' }), el('dd', { text: `Del ${diaLargo(r.fechaDesde)} al ${diaLargo(r.fechaHasta)}` })),
        el('div', {}, el('dt', { text: 'Para' }), el('dd', { text: prestacion ?? 'Cualquier prestación' })),
      ),
      el('p', { attrs: { class: 'small muted' }, text: 'En el email de inscripción tenés un link para salir de la lista cuando quieras.' }),
      pila(enlaceBoton(`/c/${encodeURIComponent(slug)}`, 'Volver a los horarios', 'secondary')),
    );
  }

  void iniciar();
  return p.raiz;
}
