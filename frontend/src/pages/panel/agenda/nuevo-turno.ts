// Modal "Nuevo turno" (US-021): paciente por DNI o apellido (o alta), prestación, fecha y hora.
// Ante un 409 de horario ocupado ofrece reenviar la misma carga como sobreturno (RN-AG-02).
import { api, ApiError } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alerta, campo, enfocarPrimerError, marcarError, mensajeDe, ocupar, validarRequeridos } from '../../../shared/form';
import type { Prestacion } from '../configuracion/prestaciones';
import { formularioPaciente } from '../pacientes/formulario';
import { abrirDialogo } from './dialogo';
import { diaMes, horaDe } from './fechas';
import { nombreCompleto, type Paciente, type TurnoAgenda } from './tipos';

export const HORARIO_OCUPADO = '/problems/horario-ocupado';

export interface OpcionesNuevoTurno {
  prestaciones: readonly Prestacion[];
  fecha: string;
  hora?: string;
  alCrear: (t: TurnoAgenda, paciente: Paciente) => void;
}

export function abrirNuevoTurno(o: OpcionesNuevoTurno): void {
  const { cuerpo, cerrar } = abrirDialogo('Nuevo turno');
  let paciente: Paciente | null = null;

  // ── Paciente ──
  const zonaPaciente = el('div', { attrs: { class: 'stack' } });
  const pintarElegido = (): void => {
    if (!paciente) return pintarBusqueda();
    const elegido = paciente;
    mount(
      zonaPaciente,
      el(
        'div',
        { attrs: { class: 'paciente-elegido' } },
        el('div', {}, el('strong', { text: nombreCompleto(elegido) }), el('span', { attrs: { class: 'small muted' }, text: `DNI ${elegido.dni} · ${elegido.telefono}` })),
        el('button', {
          attrs: { class: 'btn btn--ghost btn--sm', type: 'button' },
          text: 'Cambiar',
          on: {
            click: () => {
              paciente = null;
              pintarBusqueda();
            },
          },
        }),
      ),
    );
  };

  const pintarBusqueda = (): void => {
    const q = campo({ name: 'q', label: 'Buscar paciente', type: 'search', hint: 'DNI o apellido, al menos 2 caracteres.', autocomplete: 'off' });
    const resultados = el('div', { attrs: { 'aria-live': 'polite' } });
    const buscar: HTMLButtonElement = el('button', { attrs: { class: 'btn btn--secondary', type: 'button' }, text: 'Buscar' });
    const nuevo = el('button', {
      attrs: { class: 'btn btn--ghost btn--sm', type: 'button' },
      text: '+ Paciente nuevo',
      on: { click: () => pintarAlta() },
    });
    const ejecutar = (): void => {
      const texto = q.input.value.trim();
      if (texto.length < 2) {
        marcarError(q, 'Escribí al menos 2 caracteres.');
        q.input.focus();
        return;
      }
      marcarError(q, null);
      const restaurar = ocupar(buscar, 'Buscando…');
      api<Paciente[]>(`/api/pacientes?q=${encodeURIComponent(texto)}`).then(
        (lista) => {
          restaurar();
          mount(resultados, listaResultados(lista, texto));
        },
        (e: unknown) => {
          restaurar();
          mount(resultados, alerta('danger', 'No pudimos buscar', mensajeDe(e)));
        },
      );
    };
    buscar.addEventListener('click', ejecutar);
    q.input.addEventListener('keydown', (e) => {
      if (e.key === 'Enter') {
        e.preventDefault();
        ejecutar();
      }
    });
    mount(zonaPaciente, el('div', { attrs: { class: 'buscador' } }, q.wrap, buscar), resultados, nuevo);
    q.input.focus();
  };

  const listaResultados = (lista: Paciente[], texto: string): Node => {
    if (lista.length === 0) {
      return el('p', { attrs: { class: 'muted small' }, text: `No encontramos pacientes con "${texto}". Podés cargarlo como paciente nuevo.` });
    }
    return el(
      'ul',
      { attrs: { class: 'resultados', 'aria-label': 'Pacientes encontrados' } },
      ...lista.map((p) =>
        el(
          'li',
          {},
          el(
            'button',
            {
              attrs: { class: 'resultado', type: 'button' },
              on: {
                click: () => {
                  paciente = p;
                  pintarElegido();
                  prestacion.focus();
                },
              },
            },
            el('strong', { text: `${p.apellido}, ${p.nombre}` }),
            el('span', { attrs: { class: 'small muted' }, text: `DNI ${p.dni}` }),
          ),
        ),
      ),
    );
  };

  const pintarAlta = (): void => {
    mount(
      zonaPaciente,
      el('h3', { attrs: { class: 'dialog__sub' }, text: 'Paciente nuevo' }),
      formularioPaciente({
        textoBoton: 'Guardar paciente',
        alGuardar: (p) => {
          paciente = p;
          pintarElegido();
          prestacion.focus();
        },
        alCancelar: pintarBusqueda,
      }),
    );
  };

  // ── Turno ──
  const activas = o.prestaciones.filter((p) => p.activa);
  const prestacion = el(
    'select',
    { attrs: { class: 'input select', id: 'nt-prestacion', name: 'prestacionId' } },
    ...activas.map((p) => el('option', { attrs: { value: p.id }, text: `${p.nombre} (${p.duracionMin} min)` })),
  );
  const fecha = campo({ name: 'fecha', label: 'Fecha', type: 'date' });
  const hora = campo({ name: 'hora', label: 'Hora', type: 'time', attrs: { step: '900' }, hint: 'Hora del consultorio.' });
  fecha.input.value = o.fecha;
  hora.input.value = o.hora ?? '';

  const aviso = el('div', { attrs: { class: 'stack' } });
  const guardar: HTMLButtonElement = el('button', { attrs: { class: 'btn btn--primary', type: 'submit' }, text: 'Cargar turno' });
  const errorPaciente = el('p', { attrs: { class: 'error small', role: 'alert' } });
  errorPaciente.hidden = true;

  const form = el(
    'form',
    { attrs: { class: 'stack' } },
    el('div', { attrs: { class: 'field' } }, el('label', { attrs: { for: 'nt-prestacion' }, text: 'Prestación' }), prestacion),
    el('div', { attrs: { class: 'form-grid form-grid--2' } }, fecha.wrap, hora.wrap),
    aviso,
    el('div', { attrs: { class: 'dialog__acciones' } }, el('button', { attrs: { class: 'btn btn--secondary', type: 'button' }, text: 'Cancelar', on: { click: cerrar } }), guardar),
  );
  form.noValidate = true;

  let enCurso = false;
  const enviar = async (esSobreturno: boolean, boton: HTMLButtonElement): Promise<void> => {
    if (enCurso || !paciente) return;
    enCurso = true;
    const restaurar = ocupar(boton, esSobreturno ? 'Cargando sobreturno…' : 'Cargando…');
    const elegido = paciente;
    try {
      const t = await api<TurnoAgenda>('/api/turnos', {
        method: 'POST',
        body: { pacienteId: elegido.id, prestacionId: prestacion.value, inicio: `${fecha.input.value}T${hora.input.value}`, esSobreturno },
      });
      cerrar();
      o.alCrear(t, elegido);
    } catch (e) {
      restaurar();
      aviso.replaceChildren(errorCarga(e));
    } finally {
      enCurso = false;
    }
  };

  const errorCarga = (e: unknown): HTMLElement => {
    if (e instanceof ApiError && e.status === 409 && e.type === HORARIO_OCUPADO) {
      const sobreturno: HTMLButtonElement = el('button', {
        attrs: { class: 'btn btn--secondary btn--sm', type: 'button' },
        text: 'Cargar como sobreturno',
        on: { click: () => void enviar(true, sobreturno) },
      });
      return alerta(
        'danger',
        'Ese horario ya está ocupado',
        `Hay otro turno el ${diaMes(fecha.input.value)} a las ${horaDe(`${fecha.input.value}T${hora.input.value}`)}. ¿Querés cargarlo como sobreturno?`,
        el('div', { attrs: { class: 'alert__actions' } }, sobreturno),
      );
    }
    return alerta('danger', 'No pudimos cargar el turno', mensajeDe(e));
  };

  form.addEventListener('submit', (ev) => {
    ev.preventDefault();
    aviso.replaceChildren();
    errorPaciente.hidden = !!paciente;
    errorPaciente.textContent = paciente ? '' : 'Elegí o cargá un paciente.';
    validarRequeridos([fecha, hora]);
    if (!paciente || enfocarPrimerError([fecha, hora])) return;
    if (activas.length === 0) {
      aviso.append(alerta('warning', 'No hay prestaciones activas', 'Cargá o reactivá una en Configuración › Prestaciones.'));
      return;
    }
    void enviar(false, guardar);
  });

  mount(
    cuerpo,
    el('section', { attrs: { class: 'stack', 'aria-label': 'Paciente' } }, el('h3', { attrs: { class: 'dialog__sub' }, text: 'Paciente' }), zonaPaciente, errorPaciente),
    el('hr', { attrs: { class: 'dialog__sep' } }),
    form,
  );
  pintarBusqueda();
}
