package ar.turnos.admin;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import ar.turnos.consultorio.EstadoConsultorio;
import ar.turnos.turnos.TurnoEstado;

/**
 * Única clase de {@code admin/} que consulta tablas de negocio de todos los consultorios (C-23 D1).
 *
 * <p><b>Excepción explícita a la regla de consultas nativas</b> ({@code package-info} de {@code shared.tenancy}): el SQL
 * no filtra por {@code consultorio_id} porque agrega la plataforma entera. Por construcción solo devuelve números:
 * {@code count(*)} con {@code GROUP BY}, sobre {@code consultorio}, {@code turno} (solo {@code inicio} y {@code estado})
 * y {@code notificacion} (solo {@code estado}, {@code enviada_at} y {@code programada_para}). Se revisa en el PR y lo
 * vigila {@code AdminFronteraTest}.
 *
 * <p>shortcut: la cuota de hoy replica {@code ProcesadorNotificaciones.enviadosHoy} (privado, de C-05); si cambia su
 * definición, extraer un método compartido en {@code notificaciones/}.
 */
@Repository
class MetricasPlataforma {

    /** Conteos por mes (UTC); los meses sin filas no aparecen. */
    record Conteos(Map<YearMonth, Integer> turnos, Map<YearMonth, Integer> enviados, Map<YearMonth, Integer> fallidos) {
    }

    private static final String ACTIVOS = TurnoEstado.ACTIVOS.stream().map(e -> "'" + e.name() + "'")
            .collect(Collectors.joining(","));

    private final JdbcTemplate jdbc;

    MetricasPlataforma(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Map<EstadoConsultorio, Integer> consultoriosPorEstado() {
        Map<EstadoConsultorio, Integer> r = new EnumMap<>(EstadoConsultorio.class);
        jdbc.query("select estado, count(*) from consultorio group by estado", rs -> {
            r.put(EstadoConsultorio.valueOf(rs.getString(1)), rs.getInt(2));
        });
        return r;
    }

    /** Meses de {@code desde} a {@code hasta} inclusive. */
    Conteos meses(YearMonth desde, YearMonth hasta) {
        OffsetDateTime d = desde.atDay(1).atStartOfDay().atOffset(ZoneOffset.UTC);
        OffsetDateTime h = hasta.plusMonths(1).atDay(1).atStartOfDay().atOffset(ZoneOffset.UTC);
        return new Conteos(
                porMes("select to_char(inicio at time zone 'UTC', 'YYYY-MM'), count(*) from turno where estado in ("
                        + ACTIVOS + ") and inicio >= ? and inicio < ? group by 1", d, h),
                porMes("select to_char(enviada_at at time zone 'UTC', 'YYYY-MM'), count(*) from notificacion "
                        + "where estado = 'ENVIADA' and enviada_at >= ? and enviada_at < ? group by 1", d, h),
                porMes("select to_char(programada_para at time zone 'UTC', 'YYYY-MM'), count(*) from notificacion "
                        + "where estado = 'FALLIDA' and programada_para >= ? and programada_para < ? group by 1", d, h));
    }

    /** Enviados desde las 00:00 UTC del día de {@code ahora}. */
    int enviadosHoy(Instant ahora) {
        Instant inicioDia = ahora.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        return jdbc.queryForObject("select count(*) from notificacion where estado = 'ENVIADA' and enviada_at >= ?",
                Integer.class, OffsetDateTime.ofInstant(inicioDia, ZoneOffset.UTC));
    }

    int pendientesVencidos(Instant ahora) {
        return jdbc.queryForObject("select count(*) from notificacion where estado = 'PENDIENTE' and programada_para <= ?",
                Integer.class, OffsetDateTime.ofInstant(ahora, ZoneOffset.UTC));
    }

    private Map<YearMonth, Integer> porMes(String sql, Object... args) {
        Map<YearMonth, Integer> r = new HashMap<>();
        jdbc.query(sql, rs -> {
            r.put(YearMonth.parse(rs.getString(1)), rs.getInt(2));
        }, args);
        return r;
    }
}
