package ar.turnos.consultorio;

import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;

/** Un dato choca con otro ya existente (slug tomado, nombre de prestación repetido): responde 409 (design D8). */
public class ConflictoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ConflictoException(String mensaje) {
        super(mensaje);
    }

    /**
     * Traduce la violación de un UNIQUE concreto (la carrera que el chequeo previo no vio) a 409; cualquier otra
     * violación se devuelve tal cual para que siga siendo un error interno.
     */
    static RuntimeException traducir(DataIntegrityViolationException e, String restriccion, String mensaje) {
        String causa = String.valueOf(NestedExceptionUtils.getMostSpecificCause(e).getMessage());
        return causa.contains(restriccion) ? new ConflictoException(mensaje) : e;
    }
}
