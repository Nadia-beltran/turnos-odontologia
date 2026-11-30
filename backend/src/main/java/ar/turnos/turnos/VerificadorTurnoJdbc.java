package ar.turnos.turnos;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import ar.turnos.notificaciones.VerificadorTurno;

/**
 * Lectura y marca del turno para el procesador del outbox (C-15 D9). <b>Excepción explícita a la regla de consultas
 * nativas</b>: no filtra por consultorio porque el procesador corre en modo sistema y recorre todos; solo se llama
 * con el {@code turnoId} de una notificación ya vinculada a su turno por la FK compuesta. Se revisa en el PR.
 */
@Component
class VerificadorTurnoJdbc implements VerificadorTurno {

    private final JdbcTemplate jdbc;

    VerificadorTurnoJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean activo(UUID turnoId, Instant ahora) {
        Integer n = jdbc.queryForObject(
                "select count(*) from turno where id = ? and estado in ('RESERVADO', 'CONFIRMADO') and inicio > ?",
                Integer.class, turnoId, OffsetDateTime.ofInstant(ahora, ZoneOffset.UTC));
        return n != null && n > 0;
    }

    @Override
    public void marcarRecordatorioEnviado(UUID turnoId, Instant ahora) {
        jdbc.update("update turno set recordatorio_enviado_at = ? where id = ?",
                OffsetDateTime.ofInstant(ahora, ZoneOffset.UTC), turnoId);
    }
}
