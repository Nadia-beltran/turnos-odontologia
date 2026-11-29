// Helpers de tests: servidor simulado con fetch y arranque del router con las rutas reales.
import '../../../design-system/brand.js';
import { vi } from 'vitest';
import { rutas } from '../rutas';
import { layoutPublico } from '../layouts';
import { paginaNoEncontrada, startRouter, type Router } from '../router';

export interface Llamada {
  metodo: string;
  url: string;
  body: unknown;
}

type Respuesta = Response | (() => Response);
export type Rutas = Record<string, Respuesta>;

export function json(status: number, body: unknown): Response {
  const problem = status >= 400;
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': problem ? 'application/problem+json' : 'application/json' },
  });
}

export const sinSesion = (): Response => json(401, { status: 401, detail: 'Necesitás iniciar sesión.' });

/** Instala un fetch que responde según "MÉTODO /ruta"; lo no previsto responde 404. */
export function servidor(respuestas: Rutas): Llamada[] {
  const llamadas: Llamada[] = [];
  document.cookie = 'XSRF-TOKEN=t; path=/';
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init: RequestInit = {}) => {
      const metodo = init.method ?? 'GET';
      llamadas.push({ metodo, url, body: typeof init.body === 'string' ? JSON.parse(init.body) : undefined });
      const r = respuestas[`${metodo} ${url}`];
      if (!r) return json(404, { status: 404, detail: 'no previsto' });
      return typeof r === 'function' ? r() : r.clone();
    }),
  );
  return llamadas;
}

export function arrancar(path: string): { root: HTMLElement; router: Router } {
  history.replaceState(null, '', path);
  const root = document.createElement('div');
  document.body.replaceChildren(root);
  return { root, router: startRouter(root, rutas, paginaNoEncontrada(layoutPublico)) };
}

export function enviar(root: HTMLElement, valores: Record<string, string>): void {
  for (const [name, valor] of Object.entries(valores)) {
    const input = root.querySelector<HTMLInputElement>(`input[name="${name}"]`);
    if (!input) throw new Error(`falta el campo ${name}`);
    input.value = valor;
  }
  root.querySelector('form')?.requestSubmit();
}

export const texto = (root: HTMLElement): string => root.textContent ?? '';
