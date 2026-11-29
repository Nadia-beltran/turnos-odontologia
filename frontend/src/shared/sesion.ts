// Usuario actual (GET /api/auth/me, spec user-session de C-06).
import { api, ApiError } from './api';

export type Rol = 'ODONTOLOGO' | 'RECEPCION' | 'ADMIN_SAAS';

export interface UsuarioActual {
  id: string;
  nombre: string;
  email: string;
  rol: Rol;
  emailVerificado: boolean;
  consultorio: { id: string; nombre: string; slug: string; estado: string } | null;
}

/** Devuelve el usuario en sesión, o null si no hay sesión (401). Otros errores se propagan. */
export async function consultarSesion(): Promise<UsuarioActual | null> {
  try {
    return await api<UsuarioActual>('/api/auth/me');
  } catch (e) {
    if (e instanceof ApiError && e.status === 401) return null;
    throw e;
  }
}
