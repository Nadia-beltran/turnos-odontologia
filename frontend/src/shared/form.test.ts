import { describe, expect, it } from 'vitest';
import { ApiError } from './api';
import { el } from './dom';
import { alEnviar, campo, erroresDeApi, marcarError } from './form';

describe('campo y errores', () => {
  it('asocia etiqueta, hint y error con aria', () => {
    const c = campo({ name: 'password', label: 'Contraseña', type: 'password', hint: 'Al menos 10 caracteres.' });
    document.body.replaceChildren(c.wrap);
    expect(c.wrap.querySelector('label')?.getAttribute('for')).toBe(c.input.id);
    expect(c.input.getAttribute('aria-describedby')).toBe(`${c.input.id}-hint`);
    marcarError(c, 'Usá al menos 10 caracteres.');
    expect(c.input.getAttribute('aria-invalid')).toBe('true');
    expect(c.input.getAttribute('aria-describedby')).toBe(`${c.input.id}-hint ${c.input.id}-err`);
    expect(c.error.textContent).toBe('Usá al menos 10 caracteres.');
    marcarError(c, null);
    expect(c.input.hasAttribute('aria-invalid')).toBe(false);
    expect(c.error.hidden).toBe(true);
  });

  it('vuelca los errors del 400 en su campo y enfoca el primero', () => {
    const email = campo({ name: 'email', label: 'Email' });
    const pass = campo({ name: 'password', label: 'Contraseña' });
    document.body.replaceChildren(email.wrap, pass.wrap);
    const e = new ApiError(400, 'Bad Request', 'Datos inválidos.', [
      { field: 'password', message: 'muy corta' },
      { field: 'email', message: 'formato inválido' },
      { field: 'otro', message: 'ignorado' },
    ]);
    expect(erroresDeApi({ email, password: pass }, e)).toBe(true);
    expect(email.error.textContent).toBe('formato inválido');
    expect(pass.error.textContent).toBe('muy corta');
    expect(document.activeElement).toBe(email.input);
  });

  it('sin errors por campo devuelve false', () => {
    const email = campo({ name: 'email', label: 'Email' });
    expect(erroresDeApi({ email }, new ApiError(429, 'Too Many', 'Esperá un momento.'))).toBe(false);
  });
});

describe('alEnviar', () => {
  it('un doble submit envía una sola vez y el botón queda ocupado hasta la respuesta', async () => {
    const boton = el('button', { attrs: { type: 'submit' }, text: 'Ingresar' });
    const form = el('form', {}, el('input'), boton);
    document.body.replaceChildren(form);
    let llamadas = 0;
    let resolver: () => void = () => {};
    alEnviar(form, boton, 'Ingresando…', () => {
      llamadas++;
      return new Promise<void>((r) => (resolver = r));
    });
    form.requestSubmit();
    form.requestSubmit();
    expect(llamadas).toBe(1);
    expect(boton.disabled).toBe(true);
    expect(boton.getAttribute('aria-busy')).toBe('true');
    expect(boton.textContent).toBe('Ingresando…');
    expect(form.querySelector('input')?.readOnly).toBe(true);
    resolver();
    await new Promise((r) => setTimeout(r, 0));
    expect(boton.disabled).toBe(false);
    expect(boton.textContent).toBe('Ingresar');
    expect(form.querySelector('input')?.readOnly).toBe(false);
  });
});
