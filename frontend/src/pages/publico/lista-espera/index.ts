// Rutas públicas de la lista de espera (C-18). Los links de los emails de C-17 son /o/{token} y
// /lista-espera/baja/{token}; /c/{slug}/lista-espera es el enlace de la reserva online (C-16).
import type { Route } from '../../../router';
import { sinLayout } from '../../auth/comun';
import { paginaBaja } from './baja';
import { paginaInscripcion } from './inscripcion';
import { paginaOferta } from './oferta';

export const rutasListaEspera: Route[] = [
  { path: '/c/:slug/lista-espera', layout: sinLayout, render: paginaInscripcion },
  { path: '/o/:token', layout: sinLayout, render: paginaOferta },
  { path: '/lista-espera/baja/:token', layout: sinLayout, render: paginaBaja },
];
