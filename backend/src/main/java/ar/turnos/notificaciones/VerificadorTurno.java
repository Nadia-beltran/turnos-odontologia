package ar.turnos.notificaciones;

import java.time.Instant;
import java.util.UUID;

/**
 * Puerto que el procesador usa para re-verificar un turno antes de enviar su recordatorio (C-15 D9). Lo implementa
 * {@code turnos}, así la dependencia sigue siendo {@code turnos → notificaciones} y no hay SQL de {@code turno} acá.
 * Se invoca en modo sistema: el procesador recorre todos los consultorios.
 */
public interface VerificadorTurno {

    /** El turno está RESERVADO o CONFIRMADO y todavía no empezó. */
    boolean activo(UUID turnoId, Instant ahora);

    void marcarRecordatorioEnviado(UUID turnoId, Instant ahora);
}
