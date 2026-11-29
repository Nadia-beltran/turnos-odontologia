// Arranque: design system (sin copiarlo, design D2), estilos y router.
import '../../design-system/tokens.css';
import '../../design-system/brand.js';
import './styles/base.css';
import './styles/components.css';

import { rutas } from './rutas';
import { layoutPublico } from './layouts';
import { navegar, paginaNoEncontrada, startRouter } from './router';
import { alSesionVencida } from './shared/api';

// Sesión vencida durante el uso: al login, conservando la ruta (spec panel-shell).
alSesionVencida(() => {
  const volver = encodeURIComponent(location.pathname + location.search);
  navegar(`/login?volver=${volver}&vencida=1`);
});

const root = document.getElementById('app');
if (!root) throw new Error('Falta el elemento #app en index.html');
startRouter(root, rutas, paginaNoEncontrada(layoutPublico));
