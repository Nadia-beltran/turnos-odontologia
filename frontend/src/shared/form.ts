// Piezas de formulario compartidas por las páginas de auth (design D9 de C-07).
import { ApiError } from './api';
import { el } from './dom';

export interface CampoOpciones {
  name: string;
  label: string;
  type?: 'text' | 'email' | 'password' | 'tel' | 'number' | 'datetime-local' | 'date' | 'time' | 'search';
  autocomplete?: string;
  hint?: string;
  maxlength?: number;
  /** Atributos extra del input (min, max, step, inputmode…). */
  attrs?: Record<string, string>;
}

export interface Campo {
  wrap: HTMLDivElement;
  input: HTMLInputElement;
  error: HTMLSpanElement;
}

let secuencia = 0;

export function campo(o: CampoOpciones): Campo {
  const id = `f-${o.name}-${++secuencia}`;
  const attrs: Record<string, string> = { class: 'input', id, name: o.name, type: o.type ?? 'text' };
  if (o.autocomplete) attrs['autocomplete'] = o.autocomplete;
  if (o.type === 'email') attrs['inputmode'] = 'email';
  if (o.maxlength) attrs['maxlength'] = String(o.maxlength);
  Object.assign(attrs, o.attrs);
  const input = el('input', { attrs });
  const hint = o.hint ? el('span', { attrs: { class: 'hint', id: `${id}-hint` }, text: o.hint }) : null;
  const error = el('span', { attrs: { class: 'error', id: `${id}-err` } });
  error.hidden = true;
  const c: Campo = { wrap: el('div', { attrs: { class: 'field' } }, el('label', { attrs: { for: id }, text: o.label }), input, hint, error), input, error };
  marcarError(c, null);
  return c;
}

/** Muestra (o limpia con null) el error de un campo y lo marca para tecnologías de asistencia. */
export function marcarError(c: Campo, mensaje: string | null): void {
  const hintId = c.error.id.replace(/-err$/, '-hint');
  const describe = [c.wrap.querySelector(`#${hintId}`) ? hintId : null, mensaje ? c.error.id : null].filter(Boolean).join(' ');
  if (describe) c.input.setAttribute('aria-describedby', describe);
  else c.input.removeAttribute('aria-describedby');
  c.error.textContent = mensaje ?? '';
  c.error.hidden = mensaje === null;
  if (mensaje) c.input.setAttribute('aria-invalid', 'true');
  else c.input.removeAttribute('aria-invalid');
}

/** Limpia los errores y marca "Completá este campo." en los vacíos. Devuelve si están todos completos. */
export function validarRequeridos(campos: readonly Campo[]): boolean {
  let ok = true;
  for (const c of campos) {
    const vacio = c.input.value.trim() === '';
    marcarError(c, vacio ? 'Completá este campo.' : null);
    if (vacio) ok = false;
  }
  return ok;
}

/** Enfoca el primer campo con error (en orden de aparición). Devuelve si había alguno. */
export function enfocarPrimerError(campos: readonly Campo[]): boolean {
  const primero = campos.find((c) => c.input.getAttribute('aria-invalid') === 'true');
  primero?.input.focus();
  return primero !== undefined;
}

/** Vuelca los `errors` por campo de un 400 en sus campos. Devuelve si mostró alguno. */
export function erroresDeApi(campos: Record<string, Campo>, e: ApiError): boolean {
  const lista = Object.values(campos);
  lista.forEach((c) => marcarError(c, null));
  for (const { field, message } of e.errors) {
    const c = campos[field];
    if (c?.error.hidden) marcarError(c, message); // primer mensaje por campo
  }
  return enfocarPrimerError(lista);
}

export type TipoAlerta = 'danger' | 'info' | 'success' | 'warning';
const ICONO: Record<TipoAlerta, string> = { danger: '!', info: 'i', success: '✓', warning: '!' };

export function alerta(tipo: TipoAlerta, titulo: string, texto: string, ...extra: Node[]): HTMLDivElement {
  const parrafo = el('p', {}, el('strong', { text: titulo }), texto);
  return el(
    'div',
    { attrs: { class: `alert alert--${tipo}`, role: tipo === 'danger' || tipo === 'warning' ? 'alert' : 'status' } },
    el('span', { attrs: { class: 'alert__icon', 'aria-hidden': 'true' }, text: ICONO[tipo] }),
    extra.length > 0 ? el('div', {}, parrafo, ...extra) : parrafo,
  );
}

/** Pone el botón en estado de carga; devuelve la función que lo restaura. */
export function ocupar(boton: HTMLButtonElement, textoCarga: string): () => void {
  const hijos = [...boton.childNodes];
  boton.disabled = true;
  boton.setAttribute('aria-busy', 'true');
  boton.replaceChildren(el('span', { attrs: { class: 'spinner', 'aria-hidden': 'true' } }), textoCarga);
  return () => {
    boton.disabled = false;
    boton.removeAttribute('aria-busy');
    boton.replaceChildren(...hijos);
  };
}

/**
 * Conecta el submit: ignora envíos mientras hay uno en curso, pone el botón ocupado y los
 * campos de solo lectura, y restaura todo al terminar (con éxito o error).
 */
export function alEnviar(form: HTMLFormElement, boton: HTMLButtonElement, textoCarga: string, enviar: () => Promise<void>): void {
  let enCurso = false;
  form.noValidate = true;
  form.addEventListener('submit', (event) => {
    event.preventDefault();
    if (enCurso) return;
    enCurso = true;
    const inputs = [...form.querySelectorAll('input')];
    inputs.forEach((i) => (i.readOnly = true));
    const restaurar = ocupar(boton, textoCarga);
    void enviar().finally(() => {
      enCurso = false;
      inputs.forEach((i) => (i.readOnly = false));
      restaurar();
    });
  });
}

/** Mensaje para un error que no es por campo (401, 403, 429, 5xx, red). */
export function mensajeDe(e: unknown): string {
  if (e instanceof ApiError) return e.status === 403 && !e.detail ? 'No tenés permiso para esta acción.' : e.detail;
  return 'Algo salió mal. Probá de nuevo en unos minutos.';
}
