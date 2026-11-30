// Evoluciones (US-062, RN-CL-01): notas de cada atención, asociables a un turno del paciente.
// No se editan: una rectificación es una nota nueva que referencia a la original.
import { api, ApiError } from '../../../../shared/api';
import { el, mount } from '../../../../shared/dom';
import { alerta, enfocarPrimerError, erroresDeApi, marcarError, mensajeDe, ocupar, type Campo } from '../../../../shared/form';
import { fechaDe, fechaHoraCorta } from '../../agenda/fechas';
import { ESTADOS as ESTADOS_TURNO, type TurnoAgenda } from '../../agenda/tipos';
import { fechaHora, MAX_EVOLUCION, type Evolucion } from './tipos';

export interface OpcionesEvoluciones {
  pacienteId: string;
  turnos: readonly TurnoAgenda[];
  hoy: string;
  zona: string;
  usuarioId: string;
  datos: Evolucion[];
}

/** Turnos a los que se puede asociar una nota: ya empezaron y no se cancelaron ni reprogramaron. Más recientes primero. */
export function turnosAsociables(turnos: readonly TurnoAgenda[], ahora: number = Date.now()): TurnoAgenda[] {
  return turnos
    .filter((t) => t.estado !== 'CANCELADO' && t.estado !== 'REPROGRAMADO' && Date.parse(t.inicio) <= ahora)
    .sort((a, b) => Date.parse(b.inicio) - Date.parse(a.inicio));
}

export function evoluciones(o: OpcionesEvoluciones): HTMLElement {
  let lista = [...o.datos];
  let rectificando: Evolucion | null = null;
  const asociables = turnosAsociables(o.turnos);
  const textoTurno = (id: string | null): string | null => {
    const t = id ? o.turnos.find((x) => x.id === id) : undefined;
    return t ? `${fechaHoraCorta(t.inicio)} · ${t.prestacionNombre}` : id ? 'Turno' : null;
  };

  const aviso = el('div', { attrs: { class: 'stack' } });
  const zonaForm = el('div');
  const zonaLista = el('div');

  const pintarLista = (): void => {
    if (lista.length === 0) {
      mount(zonaLista, el('p', { attrs: { class: 'muted small' }, text: 'Todavía no hay evoluciones.' }));
      return;
    }
    const porId = new Map(lista.map((e) => [e.id, e]));
    const ordenadas = [...lista].sort((a, b) => (a.createdAt < b.createdAt ? 1 : -1));
    mount(
      zonaLista,
      el(
        'ol',
        { attrs: { class: 'evoluciones', 'aria-label': 'Evoluciones, de la más reciente a la más antigua' } },
        ...ordenadas.map((e) => {
          const original = e.rectificaId ? porId.get(e.rectificaId) : undefined;
          const turno = textoTurno(e.turnoId);
          return el(
            'li',
            { attrs: { class: `evolucion${e.rectificada ? ' evolucion--rectificada' : ''}` } },
            el(
              'div',
              { attrs: { class: 'evolucion__head' } },
              el('span', { attrs: { class: 'small muted tabular' }, text: `${fechaHora(e.createdAt, o.zona)} · ${e.autorId === o.usuarioId ? 'por vos' : 'por otro profesional'}` }),
              e.rectificada ? el('span', { attrs: { class: 'chip chip--cancelado' }, text: 'Rectificada' }) : null,
              e.rectificaId ? el('span', { attrs: { class: 'chip chip--no' }, text: 'Rectificación' }) : null,
            ),
            turno ? el('p', { attrs: { class: 'small evolucion__turno' }, text: `Turno: ${turno}` }) : null,
            e.rectificaId ? el('p', { attrs: { class: 'small muted' }, text: `Rectifica la nota del ${original ? fechaHora(original.createdAt, o.zona) : 'registro anterior'}.` }) : null,
            el('p', { attrs: { class: 'evolucion__texto' }, text: e.texto }),
            e.rectificada
              ? null
              : el('button', {
                  attrs: { class: 'btn btn--ghost btn--sm', type: 'button', 'aria-label': `Rectificar la nota del ${fechaHora(e.createdAt, o.zona)}` },
                  text: 'Rectificar',
                  on: {
                    click: () => {
                      rectificando = e;
                      aviso.replaceChildren();
                      pintarForm();
                      zonaForm.querySelector('textarea')?.focus();
                    },
                  },
                }),
          );
        }),
      ),
    );
  };

  const pintarForm = (): void => {
    const original = rectificando;
    const id = 'evo-texto';
    const texto = el('textarea', { attrs: { class: 'input textarea', id, name: 'texto', rows: '4', maxlength: String(MAX_EVOLUCION), 'aria-describedby': `${id}-cont` } });
    texto.value = original?.texto ?? '';
    const contador = el('span', { attrs: { class: 'hint', id: `${id}-cont` } });
    const error = el('span', { attrs: { class: 'error', id: `${id}-err` } });
    error.hidden = true;
    const campoTexto: Campo = { wrap: el('div'), input: texto as unknown as HTMLInputElement, error };
    const contar = (): void => {
      contador.textContent = `${texto.value.length} / ${MAX_EVOLUCION}`;
    };
    texto.addEventListener('input', contar);
    contar();

    const deHoy = asociables.find((t) => fechaDe(t.inicio) === o.hoy);
    const elegido = original ? original.turnoId : (deHoy?.id ?? null);
    const turno = el(
      'select',
      { attrs: { class: 'input select', id: 'evo-turno', name: 'turnoId' } },
      el('option', { attrs: { value: '' }, text: 'Sin turno' }),
      // La original puede apuntar a un turno que ya no es asociable: se conserva para no soltar el vínculo.
      ...(original?.turnoId && !asociables.some((t) => t.id === original.turnoId)
        ? [el('option', { attrs: { value: original.turnoId, selected: '' }, text: textoTurno(original.turnoId) ?? 'Turno' })]
        : []),
      ...asociables.map((t) =>
        el('option', { attrs: { value: t.id, ...(t.id === elegido ? { selected: '' } : {}) }, text: `${fechaHoraCorta(t.inicio)} · ${t.prestacionNombre} · ${ESTADOS_TURNO[t.estado]}` }),
      ),
    );
    const guardar = el('button', { attrs: { class: 'btn btn--primary', type: 'submit' }, text: original ? 'Guardar rectificación' : 'Guardar evolución' });
    const cancelar = original
      ? el('button', {
          attrs: { class: 'btn btn--secondary', type: 'button' },
          text: 'Cancelar',
          on: {
            click: () => {
              rectificando = null;
              pintarForm();
            },
          },
        })
      : null;

    const form = el(
      'form',
      { attrs: { class: 'stack evolucion-form' } },
      original ? el('p', { attrs: { class: 'small' } }, el('strong', { text: `Rectificás la nota del ${fechaHora(original.createdAt, o.zona)}. ` }), 'La original queda visible y marcada como rectificada.') : null,
      el('div', { attrs: { class: 'field' } }, el('label', { attrs: { for: id }, text: original ? 'Texto corregido' : 'Nueva evolución' }), texto, contador, error),
      el('div', { attrs: { class: 'field' } }, el('label', { attrs: { for: 'evo-turno' }, text: 'Turno (opcional)' }), turno),
      el('div', { attrs: { class: 'row' } }, guardar, cancelar),
    );
    form.noValidate = true;
    let enCurso = false;
    form.addEventListener('submit', (ev) => {
      ev.preventDefault();
      if (enCurso) return;
      aviso.replaceChildren();
      const valor = texto.value.trim();
      marcarError(campoTexto, valor ? null : 'Escribí la evolución.');
      if (valor && original && valor === original.texto.trim()) marcarError(campoTexto, 'El texto es igual al de la nota original.');
      if (enfocarPrimerError([campoTexto])) return;
      enCurso = true;
      const restaurar = ocupar(guardar, 'Guardando…');
      api<Evolucion>(`/api/pacientes/${encodeURIComponent(o.pacienteId)}/evoluciones`, {
        method: 'POST',
        body: { texto: valor, turnoId: turno.value || null, rectificaId: original?.id ?? null },
      }).then(
        (nueva) => {
          lista = [...lista.map((e) => (e.id === nueva.rectificaId ? { ...e, rectificada: true } : e)), nueva];
          rectificando = null;
          pintarForm();
          pintarLista();
          aviso.replaceChildren(alerta('success', original ? 'Rectificación guardada.' : 'Evolución guardada.', 'Queda en la ficha y no se puede borrar.'));
        },
        (e: unknown) => {
          enCurso = false;
          restaurar();
          if (e instanceof ApiError && e.status === 400 && e.errors.length > 0 && erroresDeApi({ texto: campoTexto }, e)) return;
          const titulo = e instanceof ApiError && e.status === 409 ? 'Esa nota ya fue rectificada' : 'No pudimos guardar la evolución';
          aviso.replaceChildren(alerta('danger', titulo, mensajeDe(e)));
        },
      );
    });
    mount(zonaForm, form);
  };

  pintarForm();
  pintarLista();
  return el('div', { attrs: { class: 'stack' } }, zonaForm, aviso, zonaLista);
}
