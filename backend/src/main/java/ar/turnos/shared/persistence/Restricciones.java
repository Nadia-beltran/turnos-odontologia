package ar.turnos.shared.persistence;

import java.sql.SQLException;

import org.springframework.dao.DataIntegrityViolationException;

/** Reconoce qué restricción de PostgreSQL provocó una {@link DataIntegrityViolationException}. */
public final class Restricciones {

    /** SQLState de una restricción de exclusión (EXCLUDE) violada. */
    public static final String EXCLUSION = "23P01";
    /** SQLState de una UNIQUE violada. */
    public static final String UNICA = "23505";

    private Restricciones() {
    }

    /** {@code true} si la causa es la restricción {@code nombre} con ese SQLState (el nombre va citado en el mensaje, con comillas distintas según el idioma del servidor). */
    public static boolean viola(DataIntegrityViolationException e, String sqlState, String nombre) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException sql && sqlState.equals(sql.getSQLState())
                    && sql.getMessage() != null && sql.getMessage().contains(nombre)) {
                return true;
            }
        }
        return false;
    }
}
