// Contratos de la API de C-12 que usan la agenda y los pacientes (spec clinic-agenda y patient-registry).

export type EstadoTurno = 'RESERVADO' | 'CONFIRMADO' | 'ATENDIDO' | 'AUSENTE' | 'CANCELADO' | 'REPROGRAMADO';

/** Turno de GET /api/agenda: instantes con el desplazamiento del consultorio, sin DNI ni contacto. */
export interface TurnoAgenda {
  id: string;
  inicio: string;
  fin: string;
  estado: EstadoTurno;
  esSobreturno: boolean;
  origen: string;
  pacienteId: string;
  pacienteNombre: string;
  pacienteApellido: string;
  prestacionId: string;
  prestacionNombre: string;
  pendienteRegistrar: boolean;
}

export interface Paciente {
  id: string;
  dni: string;
  nombre: string;
  apellido: string;
  email: string;
  telefono: string;
  fechaNacimiento: string | null;
}

/** GET /api/pacientes/{id}: turnos de todos los estados, del más reciente al más antiguo. */
export interface FichaPaciente {
  paciente: Paciente;
  ausencias: number;
  turnos: TurnoAgenda[];
}

/** Texto y clase de cada estado (design-system: tokens --turno-*). */
export const ESTADOS: Record<EstadoTurno, string> = {
  RESERVADO: 'Sin confirmar',
  CONFIRMADO: 'Confirmado',
  ATENDIDO: 'Atendido',
  AUSENTE: 'Ausente',
  CANCELADO: 'Cancelado',
  REPROGRAMADO: 'Reprogramado',
};

export const PENDIENTE = 'Pendiente de registrar';

export function textoEstado(t: Pick<TurnoAgenda, 'estado' | 'pendienteRegistrar'>): string {
  return t.pendienteRegistrar ? PENDIENTE : ESTADOS[t.estado];
}

export function nombreCompleto(p: { nombre: string; apellido: string }): string {
  return `${p.nombre} ${p.apellido}`;
}

/** Turno que todavía se puede cancelar o reprogramar: activo y antes de su inicio (RN-TU-04). */
export function esModificable(t: TurnoAgenda, ahora: number = Date.now()): boolean {
  return (t.estado === 'RESERVADO' || t.estado === 'CONFIRMADO') && Date.parse(t.inicio) > ahora;
}

/** Turno al que se le puede marcar o corregir la asistencia: desde su inicio (RN-AS-01). */
export function admiteAsistencia(t: TurnoAgenda, ahora: number = Date.now()): boolean {
  return t.estado !== 'CANCELADO' && t.estado !== 'REPROGRAMADO' && Date.parse(t.inicio) <= ahora;
}
