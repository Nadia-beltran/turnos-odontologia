// Destino seguro después del login (design D7 de C-07): solo rutas del panel en el mismo origen.
export function destinoSeguro(volver: string | null): string {
  if (!volver) return '/panel';
  try {
    const url = new URL(volver, location.origin);
    if (url.origin !== location.origin) return '/panel';
    if (url.pathname !== '/panel' && !url.pathname.startsWith('/panel/')) return '/panel';
    return url.pathname + url.search + url.hash;
  } catch {
    return '/panel';
  }
}
