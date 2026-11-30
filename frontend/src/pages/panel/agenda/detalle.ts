// Detalle de un turno de la agenda con sus acciones (US-022 y US-023):
// cancelar y reprogramar antes del inicio (RN-TU-04); Atendido y Ausente desde el inicio, con corrección (RN-AS-01).
import { api, ApiError } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alerta, campo, enfocarPrimerError, mensajeDe, ocupar, validarRequeridos } from '../../../shared/form';
import { confirmar } from '../configuracion/comun';
import { abrirDialogo } from './dialogo';
import { fechaDe, fechaHoraCorta, horaDe } from './fechas';
import { HORARIO_OCUPADO } from './nuevo-turno';
import { admiteAsistencia, esModificable, nombreCompleto, textoEstado, type TurnoAgenda } from './tipos';

const ORIGEN: Record<string, string> = { ONLINE: 'Reserva online', CONSULTORIO: 'Cargado por el consultorio', LISTA_ESPERA: 'Lista de espera' };

/** Qué pasó, para el aviso de la agenda. */
export type Resultado = { titulo: string; texto: string; fecha?: string };

export function claseEstado(t: TurnoAgenda): string {
  return t.pendienteRegistrar ? 'pendiente' : t.estado.toLowerCase();
}

export function chipEstado(t: TurnoAgenda): HTMLSpanElement {
  return el('span', { attrs: { class: `chip chip--${claseEstado(t)}` }, text: textoEstado(t) });
}

export function abrirDetalle(t: TurnoAgenda, alCambiar: (r: Resultado) => void): void {
  const nombre = nombreCompleto({ nombre: t.pacienteNombre, apellido: t.pacienteApellido });
  const { cuerpo, cerrar } = abrirDialogo(nombre);
  const aviso = el('div', { attrs: { class: 'stack' } });
  const listo = (r: Resultado): void => {
    cerrar();
    alCambiar(r);
  };

  const chips = el('div', { attrs: { class: 'row' } }, chipEstado(t), t.esSobreturno ? el('span', { attrs: { class: 'chip chip--sobreturno' }, text: 'Sobreturno' }) : null);
  const datos = el(
    'dl',
    { attrs: { class: 'datos-lectura' } },
    ...(
      [
        ['Fecha y hora', `${fechaHoraCorta(t.inicio)} a ${horaDe(t.fin)}`],
        ['Prestación', t.prestacionNombre],
        ['Origen', ORIGEN[t.origen] ?? t.origen],
      ] as const
    ).map(([dt, dd]) => el('div', {}, el('dt', { text: dt }), el('dd', { attrs: { class: 'tabular' }, text: dd }))),
  );
  const ficha = el('a', { attrs: { href: `/panel/pacientes?id=${encodeURIComponent(t.pacienteId)}` }, text: 'Ver ficha del paciente', on: { click: () => cerrar() } });

  const acciones = el('div', { attrs: { class: 'stack' } });
  if (admiteAsistencia(t)) acciones.append(asistencia(t, nombre, aviso, listo));
  if (esModificable(t)) acciones.append(gestion(t, nombre, aviso, listo, acciones));
  if (!admiteAsistencia(t) && (t.estado === 'RESERVADO' || t.estado === 'CONFIRMADO')) {
    acciones.append(el('p', { attrs: { class: 'small muted' }, text: 'La asistencia se marca desde la hora de inicio del turno.' }));
  }

  mount(cuerpo, el('div', { attrs: { class: 'stack' } }, chips, datos, ficha), el('hr', { attrs: { class: 'dialog__sep' } }), acciones, aviso);
}

function asistencia(t: TurnoAgenda, nombre: string, aviso: HTMLElement, listo: (r: Resultado) => void): HTMLElement {
  const yaMarcado = t.estado === 'ATENDIDO' || t.estado === 'AUSENTE';
  const boton = (estado: 'ATENDIDO' | 'AUSENTE', texto: string): HTMLButtonElement => {
    const b: HTMLButtonElement = el('button', {
      attrs: { class: `btn ${estado === 'AUSENTE' ? 'btn--secondary' : 'btn--primary'}`, type: 'button', 'aria-pressed': String(t.estado === estado) },
      text: texto,
      on: {
        click: () => {
          if (t.estado === estado) return;
          aviso.replaceChildren();
          const restaurar = ocupar(b, 'Guardando…');
          api<TurnoAgenda>(`/api/turnos/${t.id}/estado`, { method: 'PATCH', body: { estado } }).then(
            () =>
              listo({
                titulo: yaMarcado ? 'Asistencia corregida' : 'Asistencia registrada',
                texto: `${nombre}: ${estado === 'ATENDIDO' ? 'atendido' : 'ausente'}.`,
              }),
            (e: unknown) => {
              restaurar();
              aviso.replaceChildren(alerta('danger', 'No pudimos registrar la asistencia', mensajeDe(e)));
            },
          );
        },
      },
    });
    return b;
  };
  return el(
    'div',
    { attrs: { class: 'stack' } },
    el('h3', { attrs: { class: 'dialog__sub' }, text: yaMarcado ? 'Corregir asistencia' : '¿Vino el paciente?' }),
    yaMarcado ? el('p', { attrs: { class: 'small muted' }, text: 'El cambio queda registrado en la auditoría.' }) : null,
    el('div', { attrs: { class: 'row' } }, boton('ATENDIDO', 'Atendido'), boton('AUSENTE', 'Ausente')),
  );
}

function gestion(t: TurnoAgenda, nombre: string, aviso: HTMLElement, listo: (r: Resultado) => void, zona: HTMLElement): HTMLElement {
  const cancelar: HTMLButtonElement = el('button', {
    attrs: { class: 'btn btn--ghost-danger', type: 'button' },
    text: 'Cancelar turno',
    on: {
      click: () =>
        void confirmar(
          '¿Cancelar el turno?',
          `${nombre}, ${fechaHoraCorta(t.inicio)}. Le avisamos por email y el horario queda libre para la lista de espera.`,
          'Cancelar turno',
        ).then((ok) => {
          if (!ok) return;
          aviso.replaceChildren();
          const restaurar = ocupar(cancelar, 'Cancelando…');
          api<TurnoAgenda>(`/api/turnos/${t.id}/cancelar`, { method: 'POST' }).then(
            () => listo({ titulo: 'Turno cancelado', texto: `Le enviamos un email a ${nombre} avisando la cancelación.` }),
            (e: unknown) => {
              restaurar();
              aviso.replaceChildren(alerta('danger', 'No pudimos cancelar el turno', mensajeDe(e)));
            },
          );
        }),
    },
  });
  const reprogramar = el('button', {
    attrs: { class: 'btn btn--secondary', type: 'button' },
    text: 'Reprogramar',
    on: { click: () => mount(zona, formReprogramar(t, nombre, aviso, listo)) },
  });
  return el('div', { attrs: { class: 'row' } }, reprogramar, cancelar);
}

function formReprogramar(t: TurnoAgenda, nombre: string, aviso: HTMLElement, listo: (r: Resultado) => void): HTMLElement {
  const fecha = campo({ name: 'fecha', label: 'Nueva fecha', type: 'date' });
  const hora = campo({ name: 'hora', label: 'Nueva hora', type: 'time', attrs: { step: '900' }, hint: 'Hora del consultorio.' });
  fecha.input.value = fechaDe(t.inicio);
  hora.input.value = horaDe(t.inicio);
  const guardar = el('button', { attrs: { class: 'btn btn--primary', type: 'submit' }, text: 'Reprogramar' });
  const form = el(
    'form',
    { attrs: { class: 'stack' } },
    el('h3', { attrs: { class: 'dialog__sub' }, text: 'Reprogramar' }),
    el('div', { attrs: { class: 'form-grid form-grid--2' } }, fecha.wrap, hora.wrap),
    el('div', { attrs: { class: 'row' } }, guardar),
  );
  form.noValidate = true;
  let enCurso = false;
  form.addEventListener('submit', (ev) => {
    ev.preventDefault();
    if (enCurso) return;
    aviso.replaceChildren();
    validarRequeridos([fecha, hora]);
    if (enfocarPrimerError([fecha, hora])) return;
    enCurso = true;
    const restaurar = ocupar(guardar, 'Reprogramando…');
    const inicio = `${fecha.input.value}T${hora.input.value}`;
    api<TurnoAgenda>(`/api/turnos/${t.id}/reprogramar`, { method: 'POST', body: { inicio } }).then(
      (nuevo) =>
        listo({ titulo: 'Turno reprogramado', texto: `Le enviamos un email a ${nombre} con el nuevo horario: ${fechaHoraCorta(nuevo.inicio)}.`, fecha: fechaDe(nuevo.inicio) }),
      (e: unknown) => {
        enCurso = false;
        restaurar();
        const ocupado = e instanceof ApiError && e.status === 409 && e.type === HORARIO_OCUPADO;
        aviso.replaceChildren(
          ocupado
            ? alerta('danger', 'Ese horario ya está ocupado', 'Elegí otro horario: una reprogramación no puede quedar como sobreturno.')
            : alerta('danger', 'No pudimos reprogramar el turno', mensajeDe(e)),
        );
      },
    );
  });
  setTimeout(() => fecha.input.focus());
  return form;
}
