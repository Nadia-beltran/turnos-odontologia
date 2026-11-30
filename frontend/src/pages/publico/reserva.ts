// /c/:slug: reserva online en tres pasos (spec public-booking-page, mockups aprobados de C-16).
import type { Params } from '../../router';
import { api, ApiError } from '../../shared/api';
import { el } from '../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, mensajeDe, ocupar, validarRequeridos, type Campo } from '../../shared/form';
import { fechaDe, horaDe, tituloDia } from '../panel/agenda/fechas';
import {
  accionesContacto,
  agruparPorDia,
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
  horaFin,
  marco,
  montar,
  pila,
  resumenTurno,
  selectorHorarios,
  volver,
  type Contacto,
} from './comun';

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
interface Reserva {
  inicio: string;
  fin: string;
  prestacion: string;
}
interface Formulario {
  nodo: HTMLElement;
  avisos: HTMLElement;
  campos: Record<'nombre' | 'apellido' | 'dni' | 'email' | 'telefono', Campo>;
}

const esTipo = (e: ApiError, sufijo: string): boolean => e.type.endsWith(sufijo);

function pasos(actual: 1 | 2 | 3): HTMLElement {
  return el(
    'div',
    { attrs: { class: 'steps', 'aria-label': `Paso ${actual} de 3` } },
    ...[1, 2, 3].map((n) => el('span', { attrs: { class: n <= actual ? 'is-done' : '' } })),
  );
}

export function paginaReserva(params: Params): Node {
  const slug = params['slug'] ?? '';
  const api0: `/api/${string}` = `/api/public/c/${encodeURIComponent(slug)}`;
  const hrefEspera = `/c/${encodeURIComponent(slug)}/lista-espera`;
  const p = marco(encabezadoMarca());

  let consultorio: Consultorio | null = null;
  let prestaciones: Prestacion[] = [];
  let prestacion: Prestacion | null = null;
  let inicio: string | null = null;
  let selector: HTMLElement | null = null;
  let selectorDe: string | null = null;
  let formulario: Formulario | null = null;

  const contactoConsultorio = (): Contacto | null =>
    aContacto({ telefono: consultorio?.telefono, email: consultorio?.emailContacto });

  async function iniciar(): Promise<void> {
    montar(p, cargando('Buscando horarios…'));
    try {
      consultorio = await api<Consultorio>(api0);
      cambiarEncabezado(p, encabezadoConsultorio(consultorio.nombre, consultorio.direccion, consultorio.nombre));
      if (!consultorio.aceptaReservas) return vistaSinReservas(contactoConsultorio());
      prestaciones = await api<Prestacion[]>(`${api0}/prestaciones`);
      paso1();
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) return vistaNoExiste();
      montar(p, ...errorConReintento(e, () => void iniciar()));
    }
  }

  function vistaNoExiste(): void {
    montar(
      p,
      el('h1', { text: 'No encontramos ese consultorio' }),
      el('p', { attrs: { class: 'muted' }, text: 'Revisá que el link esté completo o pedile al consultorio que te lo envíe de nuevo.' }),
    );
  }

  function vistaSinReservas(contacto: Contacto | null): void {
    montar(
      p,
      el('h1', { text: 'Por ahora no se puede reservar online' }),
      el('p', { attrs: { class: 'muted' }, text: 'Para pedir un turno, comunicate con el consultorio.' }),
      pila(...accionesContacto(contacto)),
    );
  }

  function paso1(): void {
    if (prestaciones.length === 0) {
      return montar(
        p,
        el('h1', { text: 'Todavía no hay prestaciones para reservar' }),
        el('p', { attrs: { class: 'muted' }, text: 'Comunicate con el consultorio para pedir tu turno.' }),
        pila(...accionesContacto(contactoConsultorio())),
      );
    }
    let elegida = prestacion;
    const continuar = boton('Continuar', 'primary', () => {
      if (!elegida) return;
      if (elegida.id !== prestacion?.id) inicio = null;
      prestacion = elegida;
      paso2();
    });
    continuar.disabled = elegida === null;
    const opciones = prestaciones.map((pr) =>
      el(
        'button',
        {
          attrs: { class: 'opcion', type: 'button', 'aria-pressed': String(pr.id === elegida?.id) },
          on: {
            click: () => {
              elegida = pr;
              opciones.forEach((o, i) => o.setAttribute('aria-pressed', String(prestaciones[i]?.id === pr.id)));
              continuar.disabled = false;
            },
          },
        },
        el('strong', { text: pr.nombre }),
        el('span', { text: `${pr.duracionMin} min` }),
      ),
    );
    montar(
      p,
      pasos(1),
      el('h1', { text: '¿Qué necesitás?' }),
      el('p', { attrs: { class: 'muted' }, text: 'Elegí la prestación y después el día y horario.' }),
      el('div', { attrs: { class: 'opciones', role: 'group', 'aria-label': 'Prestaciones' } }, ...opciones),
      continuar,
    );
  }

  function paso2(): void {
    if (!prestacion || !consultorio) return paso1();
    if (!selector || selectorDe !== prestacion.id) {
      selectorDe = prestacion.id;
      selector = selectorHorarios({
        slug,
        prestacionId: prestacion.id,
        zona: consultorio.zonaHoraria,
        etiqueta: (hora) => `Continuar con ${hora}`,
        textoOcupado: 'Continuando…',
        alElegir: (iso) => {
          inicio = iso;
          paso3();
        },
        sinHorarios: () => [enlaceBoton(hrefEspera, 'Anotarme en la lista de espera')],
        pie: () => [
          el(
            'p',
            { attrs: { class: 'small center', style: 'margin-top:var(--space-3)' } },
            '¿No encontrás horario? ',
            el('a', { attrs: { href: hrefEspera }, text: 'Anotate en la lista de espera' }),
          ),
        ],
      });
    }
    montar(
      p,
      volver('Cambiar prestación', paso1),
      pasos(2),
      el('h1', { text: 'Elegí día y horario' }),
      el('p', { attrs: { class: 'muted' }, text: `${prestacion.nombre} · ${prestacion.duracionMin} min` }),
      selector,
    );
  }

  function crearFormulario(): Formulario {
    const campos = {
      nombre: campo({ name: 'nombre', label: 'Nombre', autocomplete: 'given-name', maxlength: 80 }),
      apellido: campo({ name: 'apellido', label: 'Apellido', autocomplete: 'family-name', maxlength: 80 }),
      dni: campo({ name: 'dni', label: 'DNI', autocomplete: 'off', maxlength: 20, hint: 'Solo números, sin puntos.', attrs: { inputmode: 'numeric' } }),
      email: campo({ name: 'email', label: 'Email', type: 'email', autocomplete: 'email', maxlength: 254, hint: 'Ahí te mandamos el link para gestionar el turno.' }),
      telefono: campo({ name: 'telefono', label: 'Teléfono', type: 'tel', autocomplete: 'tel', maxlength: 30 }),
    };
    const lista = Object.values(campos);
    const avisos = el('div', {});
    const enviar = el('button', { attrs: { class: 'btn btn--primary btn--block', type: 'submit' }, text: 'Reservar turno' });
    const nodo = el(
      'form',
      {},
      avisos,
      ...lista.map((c) => c.wrap),
      enviar,
      el('p', { attrs: { class: 'small muted center', style: 'margin-top:var(--space-3)' }, text: 'Usamos tus datos solo para gestionar este turno.' }),
    );
    alEnviar(nodo, enviar, 'Reservando…', async () => {
      avisos.replaceChildren();
      if (!validarRequeridos(lista)) {
        enfocarPrimerError(lista);
        return;
      }
      if (inicio) await reservar(inicio);
    });
    return { nodo, avisos, campos };
  }

  function paso3(): void {
    if (!prestacion || !inicio) return paso2();
    formulario ??= crearFormulario();
    montar(
      p,
      volver('Cambiar horario', paso2),
      pasos(3),
      el('h1', { text: 'Tus datos' }),
      resumenTurno({ titulo: tituloDia(fechaDe(inicio)), linea: `${horaDe(inicio)} a ${horaFin(inicio, prestacion.duracionMin)} · ${prestacion.nombre}` }),
      formulario.nodo,
    );
  }

  async function reservar(iso: string): Promise<void> {
    if (!prestacion || !formulario) return;
    const c = formulario.campos;
    try {
      const reserva = await api<Reserva>(`${api0}/reservas`, {
        method: 'POST',
        body: {
          prestacionId: prestacion.id,
          inicio: iso,
          nombre: c.nombre.input.value.trim(),
          apellido: c.apellido.input.value.trim(),
          dni: c.dni.input.value.trim(),
          email: c.email.input.value.trim(),
          telefono: c.telefono.input.value.trim(),
        },
      });
      confirmada(reserva);
    } catch (e) {
      rechazo(e);
    }
  }

  function confirmada(r: Reserva): void {
    if (!formulario || !consultorio) return;
    cambiarEncabezado(p, encabezadoConsultorio('Reserva lista', consultorio.nombre, consultorio.nombre));
    montar(
      p,
      alerta(
        'success',
        `¡Listo, ${formulario.campos.nombre.input.value.trim()}!`,
        `Te esperamos el ${tituloDia(fechaDe(r.inicio)).toLowerCase()} a las ${horaDe(r.inicio)}. Te mandamos un email con el link para gestionarlo.`,
      ),
      resumenTurno({
        estado: 'RESERVADO',
        titulo: tituloDia(fechaDe(r.inicio)),
        linea: `${horaDe(r.inicio)} a ${horaDe(r.fin)} · ${r.prestacion}`,
        direccion: consultorio.direccion,
      }),
      el('p', { attrs: { class: 'small muted' }, text: '¿No te llegó? Revisá la carpeta de spam. Llega en pocos minutos.' }),
    );
  }

  function rechazo(e: unknown): void {
    if (e instanceof ApiError) {
      if (e.status === 409 && esTipo(e, '/horario-ocupado')) {
        const alternativas = e.propiedades['alternativas'];
        return vistaAlternativas(Array.isArray(alternativas) ? alternativas.filter((a): a is string => typeof a === 'string') : []);
      }
      if (e.status === 409 && esTipo(e, '/reservas-no-disponibles')) return vistaSinReservas(contactoDe(e) ?? contactoConsultorio());
      if (e.status === 422 && esTipo(e, '/contactar-consultorio')) return vistaContactar(contactoDe(e) ?? contactoConsultorio());
      if (e.status === 422 && esTipo(e, '/limite-turnos-dni')) return vistaTope();
      if (e.status === 429) return vistaMuchosIntentos();
    }
    // Errores de campo, de red o del servidor: se vuelve a los datos, sin perder lo escrito.
    paso3();
    if (!formulario) return;
    if (e instanceof ApiError && e.status === 400 && erroresDeApi(formulario.campos, e)) return;
    formulario.avisos.replaceChildren(alerta('danger', 'No pudimos reservar', mensajeDe(e)));
  }

  function vistaAlternativas(alternativas: string[]): void {
    if (!prestacion) return;
    const grupos = agruparPorDia(alternativas);
    const aviso = alerta(
      'warning',
      'Ese horario ya no está disponible',
      grupos.length > 0
        ? 'Alguien lo reservó mientras completabas tus datos. Elegí otro.'
        : 'Y no quedan otros horarios cerca. Podés anotarte en la lista de espera y te avisamos si se libera uno.',
    );
    if (grupos.length === 0) {
      return montar(p, aviso, pila(enlaceBoton(hrefEspera, 'Anotarme en la lista de espera'), boton('Ver otros días', 'secondary', paso2)));
    }
    let elegido: string | null = null;
    const principal = el('button', { attrs: { class: 'btn btn--primary btn--block', type: 'button' }, text: 'Elegí un horario' });
    principal.disabled = true;
    const botones: HTMLButtonElement[] = [];
    const secciones = grupos.flatMap((g) => [
      el('p', { attrs: { class: 'small', style: 'margin-bottom:var(--space-2)' } }, el('strong', { text: tituloDia(g.fecha) })),
      el(
        'div',
        { attrs: { class: 'slots', style: 'margin-top:0', role: 'group', 'aria-label': `Alternativas del ${diaCorto(g.fecha)}` } },
        ...g.horarios.map((h) => {
          const b = el('button', {
            attrs: { class: 'slot', type: 'button', 'aria-pressed': 'false' },
            text: h.hora,
            on: {
              click: () => {
                elegido = h.iso;
                botones.forEach((o) => o.setAttribute('aria-pressed', String(o === b)));
                principal.textContent = `Reservar ${diaCorto(g.fecha)} a las ${h.hora}`;
                principal.disabled = false;
              },
            },
          });
          botones.push(b);
          return b;
        }),
      ),
    ]);
    principal.addEventListener('click', () => {
      if (!elegido) return;
      const iso = elegido;
      inicio = iso;
      const restaurar = ocupar(principal, 'Reservando…');
      void reservar(iso).finally(restaurar);
    });
    montar(
      p,
      pasos(2),
      aviso,
      el('h2', { text: 'Horarios cercanos' }),
      el('p', { attrs: { class: 'muted' }, text: `${prestacion.nombre} · ${prestacion.duracionMin} min` }),
      ...secciones,
      principal,
      el('p', { attrs: { class: 'small center', style: 'margin-top:var(--space-3)' } }, el('a', { attrs: { href: '#' }, text: 'Ver todos los días', on: { click: (ev) => { ev.preventDefault(); paso2(); } } })),
    );
  }

  function vistaContactar(contacto: Contacto | null): void {
    montar(
      p,
      alerta('danger', 'No pudimos reservar online', 'Con esos datos no podemos completar la reserva. Comunicate con el consultorio y te ayudan.'),
      pila(...accionesContacto(contacto), boton('Revisar mis datos', 'secondary', paso3)),
    );
  }

  function vistaTope(): void {
    montar(
      p,
      alerta('warning', 'Ya tenés turnos reservados', 'Llegaste al máximo de turnos activos. Cancelá uno desde el link del email o comunicate con el consultorio.'),
      pila(...accionesContacto(contactoConsultorio(), 'secondary')),
    );
  }

  function vistaMuchosIntentos(): void {
    montar(
      p,
      alerta('info', 'Hiciste muchos intentos seguidos', 'Esperá unos minutos y volvé a probar. Si es urgente, llamá al consultorio.'),
      boton('Reintentar', 'primary', paso3),
    );
  }

  void iniciar();
  return p.raiz;
}
