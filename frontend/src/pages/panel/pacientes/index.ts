// Sección /panel/pacientes (C-13, US-060): búsqueda por DNI o apellido, alta, ficha con turnos
// y contador de ausencias (RN-AS-03), y edición de contacto. Estado en la URL: ?q= o ?id=.
import { api } from '../../../shared/api';
import { el, mount } from '../../../shared/dom';
import { alerta, campo, marcarError, ocupar } from '../../../shared/form';
import type { UsuarioActual } from '../../../shared/sesion';
import { chipEstado } from '../agenda/detalle';
import { fechaDe, fechaHoraCorta } from '../agenda/fechas';
import { cargando, errorAlCargar } from '../agenda/index';
import { nombreCompleto, type FichaPaciente, type Paciente } from '../agenda/tipos';
import { fichaClinica } from './ficha';
import { formularioPaciente } from './formulario';

export function pantallaPacientes(usuario: UsuarioActual): HTMLElement {
  const contenido = el('div');
  const nuevo = el('button', { attrs: { class: 'btn btn--primary', type: 'button' }, text: '+ Paciente nuevo' });
  const raiz = el('section', {}, el('div', { attrs: { class: 'page-head' } }, el('h1', { text: 'Pacientes' }), nuevo), contenido);

  const ponerUrl = (clave: 'q' | 'id' | null, valor = ''): void => {
    const url = new URL(location.href);
    // La ficha clínica abierta (C-20) sigue abierta si se vuelve a mostrar el mismo paciente.
    const clinica = clave === 'id' && url.searchParams.get('id') === valor && url.searchParams.get('clinica') === '1';
    url.search = clave ? `?${clave}=${encodeURIComponent(valor)}${clinica ? '&clinica=1' : ''}` : '';
    history.replaceState(history.state, '', url.pathname + url.search);
  };

  const verBusqueda = (q = '', aviso?: HTMLElement): void => {
    ponerUrl(q ? 'q' : null, q);
    nuevo.hidden = false;
    mount(contenido, busqueda(q, verFicha, aviso));
  };

  const verFicha = (id: string, aviso?: HTMLElement): void => {
    ponerUrl('id', id);
    nuevo.hidden = true;
    mount(contenido, ficha(id, usuario, () => verBusqueda(), aviso));
  };

  nuevo.addEventListener('click', () => {
    nuevo.hidden = true;
    mount(
      contenido,
      el(
        'div',
        { attrs: { class: 'card pacientes-alta' } },
        el('div', { attrs: { class: 'card__head' } }, el('h2', { text: 'Paciente nuevo' })),
        formularioPaciente({
          textoBoton: 'Guardar paciente',
          alGuardar: (p) => verFicha(p.id, alerta('success', 'Paciente guardado.', `${nombreCompleto(p)} ya está en tu lista.`)),
          alCancelar: () => verBusqueda(),
        }),
      ),
    );
    contenido.querySelector<HTMLInputElement>('input[name="dni"]')?.focus();
  });

  const params = new URLSearchParams(location.search);
  const id = params.get('id');
  if (id) verFicha(id);
  else verBusqueda(params.get('q') ?? '');
  return raiz;
}

function busqueda(inicial: string, abrir: (id: string) => void, aviso?: HTMLElement): HTMLElement {
  const q = campo({ name: 'q', label: 'Buscar por DNI o apellido', type: 'search', hint: 'Al menos 2 caracteres. El DNI puede ir con puntos.', autocomplete: 'off' });
  q.input.value = inicial;
  const boton = el('button', { attrs: { class: 'btn btn--primary', type: 'submit' }, text: 'Buscar' });
  const resultados = el('div', { attrs: { 'aria-live': 'polite' } });
  const form = el('form', { attrs: { class: 'buscador', role: 'search' } }, q.wrap, boton);
  form.noValidate = true;

  const buscar = (): void => {
    const texto = q.input.value.trim();
    if (texto.length < 2) {
      marcarError(q, 'Escribí al menos 2 caracteres.');
      q.input.focus();
      return;
    }
    marcarError(q, null);
    const url = new URL(location.href);
    url.search = `?q=${encodeURIComponent(texto)}`;
    history.replaceState(history.state, '', url.pathname + url.search);
    const restaurar = ocupar(boton, 'Buscando…');
    mount(resultados, cargando('los pacientes'));
    api<Paciente[]>(`/api/pacientes?q=${encodeURIComponent(texto)}`).then(
      (lista) => {
        restaurar();
        mount(resultados, tabla(lista, texto, abrir));
      },
      (e: unknown) => {
        restaurar();
        mount(resultados, errorAlCargar('los pacientes', e, buscar));
      },
    );
  };
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    buscar();
  });
  if (inicial.trim().length >= 2) buscar();
  else
    mount(
      resultados,
      el('div', { attrs: { class: 'empty-state' } }, el('h2', { text: 'Buscá un paciente' }), el('p', { attrs: { class: 'muted' }, text: 'Escribí su DNI o su apellido para ver sus datos, sus turnos y sus ausencias.' })),
    );
  return el('div', { attrs: { class: 'stack pacientes' } }, aviso ?? null, el('div', { attrs: { class: 'card' } }, form), resultados);
}

function tabla(lista: Paciente[], texto: string, abrir: (id: string) => void): HTMLElement {
  if (lista.length === 0) {
    return el(
      'div',
      { attrs: { class: 'empty-state' } },
      el('h2', { text: 'Sin resultados' }),
      el('p', { attrs: { class: 'muted' }, text: `No encontramos pacientes con "${texto}". Revisá el DNI o cargalo con "Paciente nuevo".` }),
    );
  }
  const fila = (p: Paciente): HTMLTableRowElement =>
    el(
      'tr',
      {},
      el('td', {}, el('a', { attrs: { href: `/panel/pacientes?id=${encodeURIComponent(p.id)}` }, text: `${p.apellido}, ${p.nombre}`, on: { click: (e) => { e.preventDefault(); abrir(p.id); } } })),
      el('td', { attrs: { class: 'num', 'data-label': 'DNI' }, text: p.dni }),
      el('td', { attrs: { class: 'num', 'data-label': 'Teléfono' }, text: p.telefono }),
      el('td', { attrs: { 'data-label': 'Email' }, text: p.email }),
    );
  return el(
    'div',
    { attrs: { class: 'stack' } },
    lista.length === 20 ? el('p', { attrs: { class: 'small muted' }, text: 'Se muestran los primeros 20. Afiná la búsqueda para ver otros.' }) : null,
    el(
      'div',
      { attrs: { class: 'table-wrap' } },
      el(
        'table',
        { attrs: { class: 'table table--cards' } },
        el('caption', { attrs: { class: 'sr-only' }, text: 'Pacientes encontrados' }),
        el('thead', {}, el('tr', {}, ...['Paciente', 'DNI', 'Teléfono', 'Email'].map((t) => el('th', { attrs: { scope: 'col' }, text: t })))),
        el('tbody', {}, ...lista.map(fila)),
      ),
    ),
  );
}

function ficha(id: string, usuario: UsuarioActual, volver: () => void, aviso?: HTMLElement): HTMLElement {
  const raiz = el('div', { attrs: { class: 'stack pacientes' } });
  const atras = el('button', { attrs: { class: 'btn btn--ghost btn--sm volver', type: 'button' }, text: '‹ Volver a la búsqueda', on: { click: volver } });
  const cargar = (avisoNuevo?: HTMLElement): void => {
    mount(raiz, atras, cargando('la ficha'));
    api<FichaPaciente>(`/api/pacientes/${encodeURIComponent(id)}`).then(
      (f) =>
        mount(
          raiz,
          atras,
          ...(avisoNuevo ? [avisoNuevo] : []),
          vistaFicha(f, cargar),
          // Ficha clínica (C-20): solo ODONTOLOGO (RN-CL-02).
          ...(usuario.rol === 'ODONTOLOGO' ? [fichaClinica(f, usuario)] : []),
        ),
      (e: unknown) => mount(raiz, atras, errorAlCargar('la ficha del paciente', e, () => cargar())),
    );
  };
  cargar(aviso);
  return raiz;
}

function vistaFicha(f: FichaPaciente, recargar: (aviso?: HTMLElement) => void): HTMLElement {
  const p = f.paciente;
  const contacto = el('div');
  const verContacto = (): void => {
    mount(
      contacto,
      el(
        'dl',
        { attrs: { class: 'datos-lectura' } },
        ...(
          [
            ['DNI', p.dni],
            ['Teléfono', p.telefono],
            ['Email', p.email],
            ['Fecha de nacimiento', p.fechaNacimiento ? `${p.fechaNacimiento.slice(8, 10)}/${p.fechaNacimiento.slice(5, 7)}/${p.fechaNacimiento.slice(0, 4)}` : '—'],
          ] as const
        ).map(([dt, dd]) => el('div', {}, el('dt', { text: dt }), el('dd', { text: dd }))),
      ),
    );
    editar.hidden = false;
  };
  const editar = el('button', {
    attrs: { class: 'btn btn--secondary btn--sm', type: 'button' },
    text: 'Editar contacto',
    on: {
      click: () => {
        editar.hidden = true;
        mount(
          contacto,
          formularioPaciente({
            paciente: p,
            textoBoton: 'Guardar cambios',
            alGuardar: () => recargar(alerta('success', 'Datos guardados.', 'Los próximos emails van al contacto actualizado.')),
            alCancelar: verContacto,
          }),
        );
        contacto.querySelector<HTMLInputElement>('input[name="nombre"]')?.focus();
      },
    },
  });
  verContacto();

  const ausencias = f.ausencias;
  const cabecera = el(
    'div',
    { attrs: { class: 'ficha__head' } },
    el('h2', { text: nombreCompleto(p) }),
    el('span', { attrs: { class: `chip ${ausencias > 0 ? 'chip--ausente' : 'chip--no'}` }, text: `${ausencias} ${ausencias === 1 ? 'ausencia' : 'ausencias'}` }),
  );

  return el(
    'div',
    { attrs: { class: 'ficha' } },
    el('div', { attrs: { class: 'card' } }, cabecera, el('div', { attrs: { class: 'card__head' } }, el('h3', { text: 'Contacto' }), editar), contacto),
    el('div', { attrs: { class: 'card' } }, el('div', { attrs: { class: 'card__head' } }, el('h3', { text: 'Turnos' })), turnos(f)),
  );
}

function turnos(f: FichaPaciente): HTMLElement {
  if (f.turnos.length === 0) return el('p', { attrs: { class: 'muted' }, text: 'Todavía no tiene turnos.' });
  return el(
    'div',
    { attrs: { class: 'table-wrap' } },
    el(
      'table',
      { attrs: { class: 'table table--cards' } },
      el('caption', { attrs: { class: 'sr-only' }, text: 'Turnos del paciente, del más reciente al más antiguo' }),
      el('thead', {}, el('tr', {}, ...['Fecha y hora', 'Prestación', 'Estado'].map((t) => el('th', { attrs: { scope: 'col' }, text: t })))),
      el(
        'tbody',
        {},
        ...f.turnos.map((t) =>
          el(
            'tr',
            {},
            el('td', { attrs: { class: 'num' } }, el('a', { attrs: { href: `/panel/agenda?vista=dia&fecha=${fechaDe(t.inicio)}` }, text: fechaHoraCorta(t.inicio) })),
            el('td', { attrs: { 'data-label': 'Prestación' }, text: t.prestacionNombre }),
            el('td', {}, chipEstado(t), t.esSobreturno ? el('span', { attrs: { class: 'chip chip--sobreturno' }, text: 'Sobreturno' }) : null),
          ),
        ),
      ),
    ),
  );
}
