// Ficha clínica del paciente (C-20): odontograma y evoluciones, solo para ODONTOLOGO (RN-CL-02).
// Se abre a pedido: cada lectura queda en la auditoría como FICHA_LEIDA, así que mirar el teléfono
// de un paciente no lee su historia clínica. Abierta, queda en la URL (?id=…&clinica=1).
import { api } from '../../../../shared/api';
import { el, mount } from '../../../../shared/dom';
import type { UsuarioActual } from '../../../../shared/sesion';
import type { Consultorio } from '../../configuracion/comun';
import { hoyEn } from '../../agenda/fechas';
import { cargando, errorAlCargar } from '../../agenda/index';
import type { FichaPaciente } from '../../agenda/tipos';
import { evoluciones } from './evoluciones';
import { odontograma } from './odontograma';
import type { Evolucion, Odontograma } from './tipos';

const ZONA_POR_DEFECTO = 'America/Argentina/Buenos_Aires';

export function fichaClinica(f: FichaPaciente, usuario: UsuarioActual): HTMLElement {
  const cuerpo = el('div', { attrs: { class: 'stack' } });
  const pacienteId = f.paciente.id;

  const abrir = (): void => {
    const url = new URL(location.href);
    url.searchParams.set('clinica', '1');
    history.replaceState(history.state, '', url.pathname + url.search);
    mount(cuerpo, cargando('la ficha clínica'));
    const id = encodeURIComponent(pacienteId);
    Promise.all([
      api<Consultorio>('/api/consultorio').then((c) => c.zonaHoraria, () => ZONA_POR_DEFECTO),
      // shortcut: sin paginación, como la API v1 de C-19; una ficha muy larga se dibuja completa.
      api<Odontograma>(`/api/pacientes/${id}/odontograma`),
      api<Evolucion[]>(`/api/pacientes/${id}/evoluciones`),
    ]).then(
      ([zona, odonto, evos]) => {
        const hoy = hoyEn(zona);
        mount(
          cuerpo,
          el(
            'section',
            { attrs: { class: 'card', 'aria-labelledby': 'odonto-titulo' } },
            el('div', { attrs: { class: 'card__head' } }, el('h3', { attrs: { id: 'odonto-titulo' }, text: 'Odontograma' })),
            odontograma({ pacienteId, fechaNacimiento: f.paciente.fechaNacimiento, hoy, zona, usuarioId: usuario.id, datos: odonto }),
          ),
          el(
            'section',
            { attrs: { class: 'card', 'aria-labelledby': 'evo-titulo' } },
            el('div', { attrs: { class: 'card__head' } }, el('h3', { attrs: { id: 'evo-titulo' }, text: 'Evoluciones' })),
            evoluciones({ pacienteId, turnos: f.turnos, hoy, zona, usuarioId: usuario.id, datos: evos }),
          ),
        );
      },
      (e: unknown) => mount(cuerpo, errorAlCargar('la ficha clínica', e, abrir)),
    );
  };

  const raiz = el(
    'section',
    { attrs: { class: 'stack ficha-clinica', 'aria-labelledby': 'clinica-titulo' } },
    el('div', { attrs: { class: 'ficha-clinica__head' } }, el('h2', { attrs: { id: 'clinica-titulo' }, text: 'Ficha clínica' }), el('span', { attrs: { class: 'small muted' }, text: 'Solo la ve el odontólogo. Cada apertura queda registrada.' })),
    cuerpo,
  );

  if (new URLSearchParams(location.search).get('clinica') === '1') abrir();
  else
    mount(
      cuerpo,
      el(
        'div',
        { attrs: { class: 'card ficha-clinica__cerrada' } },
        el('p', { attrs: { class: 'muted' }, text: 'Odontograma, historial por pieza y evoluciones.' }),
        el('button', { attrs: { class: 'btn btn--primary', type: 'button' }, text: 'Abrir ficha clínica', on: { click: abrir } }),
      ),
    );
  return raiz;
}
