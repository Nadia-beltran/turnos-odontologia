// Pestaña "Datos y link" (spec clinic-settings-pages: datos del consultorio y link público).
import { ApiError } from '../../../shared/api';
import { el } from '../../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, marcarError, mensajeDe, validarRequeridos, type Campo } from '../../../shared/form';
import { botonEnviar, cargable, datosLectura, tarjeta, zonaAviso, type Consultorio, type Contexto } from './comun';

// Misma regla que el backend (RN-AU-07): 3 a 60, minúsculas, números y guiones, sin guion en los bordes.
const SLUG = /^[a-z0-9]+(-[a-z0-9]+)*$/;

export function linkPublico(slug: string): string {
  return `${location.origin}/c/${slug}`;
}

export function pestañaDatos(ctx: Contexto): HTMLElement {
  return cargable('los datos del consultorio', () => ctx.consultorio(), (c) => {
    const link = tarjetaLink(c.slug);
    const datos = ctx.puedeEditar ? formulario(ctx, c, link.actualizar) : lectura(c);
    return el('div', { attrs: { class: 'panel-tab' } }, link.raiz, datos);
  });
}

function tarjetaLink(slug: string): { raiz: HTMLElement; actualizar: (slug: string) => void } {
  const input = el('input', { attrs: { class: 'input', type: 'text', readonly: '', 'aria-label': 'Link público' } });
  input.value = linkPublico(slug);
  const estado = el('p', { attrs: { class: 'link-publico__estado', role: 'status', 'aria-live': 'polite' } });
  const copiar = el('button', {
    attrs: { class: 'btn btn--primary', type: 'button' },
    text: 'Copiar link',
    on: {
      click: () => {
        const seleccionar = (): void => {
          input.focus();
          input.select();
          estado.textContent = 'Seleccionamos el link: copialo con Ctrl+C.';
        };
        // navigator.clipboard falta en contextos no seguros (design D7).
        const portapapeles = navigator.clipboard as Clipboard | undefined;
        if (!portapapeles) return seleccionar();
        portapapeles.writeText(input.value).then(() => (estado.textContent = 'Link copiado.'), seleccionar);
      },
    },
  });
  const raiz = tarjeta(
    'div',
    'Tu link de reservas',
    'Compartilo con tus pacientes: reservan desde ahí, sin crear una cuenta.',
    el('div', { attrs: { class: 'link-publico' } }, input, copiar),
    estado,
  );
  return { raiz, actualizar: (s) => (input.value = linkPublico(s)) };
}

function formulario(ctx: Contexto, c: Consultorio, alGuardarSlug: (slug: string) => void): HTMLElement {
  const campos: Record<'nombre' | 'emailContacto' | 'telefono' | 'direccion' | 'slug', Campo> = {
    nombre: campo({ name: 'nombre', label: 'Nombre del consultorio', autocomplete: 'organization', maxlength: 120 }),
    emailContacto: campo({ name: 'emailContacto', label: 'Email de contacto', type: 'email', autocomplete: 'email', hint: 'Aparece en los emails que reciben tus pacientes.', maxlength: 254 }),
    telefono: campo({ name: 'telefono', label: 'Teléfono (opcional)', type: 'tel', autocomplete: 'tel', maxlength: 30 }),
    direccion: campo({ name: 'direccion', label: 'Dirección (opcional)', autocomplete: 'street-address', maxlength: 200 }),
    slug: campo({
      name: 'slug',
      label: 'Link',
      hint: 'Minúsculas, números y guiones. Si lo cambiás, el link anterior deja de funcionar.',
      maxlength: 60,
      attrs: { autocapitalize: 'none', spellcheck: 'false' },
    }),
  };
  const cargar = (v: Consultorio): void => {
    campos.nombre.input.value = v.nombre;
    campos.emailContacto.input.value = v.emailContacto;
    campos.telefono.input.value = v.telefono ?? '';
    campos.direccion.input.value = v.direccion ?? '';
    campos.slug.input.value = v.slug;
  };
  cargar(c);
  campos.nombre.wrap.classList.add('field--wide');
  campos.direccion.wrap.classList.add('field--wide');
  campos.slug.wrap.classList.add('field--wide');
  // Prefijo visual del slug, como en el mockup.
  const grupo = el('div', { attrs: { class: 'input-group' } }, el('span', { attrs: { class: 'input-group__prefix', 'aria-hidden': 'true' }, text: '…/c/' }));
  campos.slug.input.replaceWith(grupo);
  grupo.append(campos.slug.input);

  const aviso = zonaAviso();
  const boton = botonEnviar('Guardar cambios');
  const form = tarjeta(
    'form',
    'Datos del consultorio',
    null,
    el('div', { attrs: { class: 'form-grid form-grid--2' } }, ...Object.values(campos).map((x) => x.wrap)),
    el('div', { attrs: { class: 'form-actions' } }, boton),
    aviso,
  ) as HTMLFormElement;

  alEnviar(form, boton, 'Guardando…', async () => {
    aviso.replaceChildren();
    if (!validar(campos)) return;
    const opcional = (x: Campo): string | null => x.input.value.trim() || null;
    try {
      const nuevo = await ctx.guardar({
        nombre: campos.nombre.input.value.trim(),
        emailContacto: campos.emailContacto.input.value.trim(),
        telefono: opcional(campos.telefono),
        direccion: opcional(campos.direccion),
        slug: campos.slug.input.value.trim(),
      });
      cargar(nuevo);
      alGuardarSlug(nuevo.slug);
      aviso.append(alerta('success', 'Cambios guardados.', 'Tus pacientes ya ven los datos nuevos.'));
    } catch (e) {
      if (e instanceof ApiError && e.status === 409) {
        marcarError(campos.slug, 'Ese link ya lo usa otro consultorio.');
        campos.slug.input.focus();
      } else if (!(e instanceof ApiError && e.status === 400 && erroresDeApi(campos, e))) {
        aviso.append(alerta('danger', 'No pudimos guardar los cambios', mensajeDe(e)));
      }
    }
  });
  return form;
}

function validar(campos: Record<'nombre' | 'emailContacto' | 'telefono' | 'direccion' | 'slug', Campo>): boolean {
  marcarError(campos.telefono, null);
  marcarError(campos.direccion, null);
  validarRequeridos([campos.nombre, campos.emailContacto, campos.slug]);
  const slug = campos.slug.input.value.trim();
  if (slug !== '' && (slug.length < 3 || !SLUG.test(slug))) {
    marcarError(campos.slug, 'Usá de 3 a 60 minúsculas, números o guiones, sin guion al principio ni al final.');
  }
  return !enfocarPrimerError(Object.values(campos));
}

function lectura(c: Consultorio): HTMLElement {
  return tarjeta(
    'div',
    'Datos del consultorio',
    'Solo la odontóloga o el odontólogo puede cambiarlos.',
    datosLectura([
      ['Nombre', c.nombre],
      ['Email de contacto', c.emailContacto],
      ['Teléfono', c.telefono ?? '—'],
      ['Dirección', c.direccion ?? '—'],
    ]),
  );
}
