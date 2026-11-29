package ar.turnos.turnos.publico;

import java.util.Map;

import org.springframework.http.HttpStatus;

/** Rechazo de negocio de la reserva pública, con el status, el {@code type} del problema y sus propiedades extra. */
public class ReservaRechazadaException extends RuntimeException {

    private final HttpStatus status;
    private final String tipo;
    private final Map<String, Object> propiedades;

    ReservaRechazadaException(HttpStatus status, String tipo, String detalle, Map<String, Object> propiedades) {
        super(detalle);
        this.status = status;
        this.tipo = tipo;
        this.propiedades = propiedades;
    }

    public HttpStatus status() {
        return status;
    }

    public String tipo() {
        return tipo;
    }

    public Map<String, Object> propiedades() {
        return propiedades;
    }

    static ReservaRechazadaException reservasNoDisponibles(Contacto contacto) {
        return new ReservaRechazadaException(HttpStatus.CONFLICT, "/problems/reservas-no-disponibles",
                "Este consultorio no recibe reservas online por ahora. Comunicate con el consultorio.", Map.of("contacto", contacto));
    }

    static ReservaRechazadaException apellidoNoCoincide(Contacto contacto) {
        return new ReservaRechazadaException(HttpStatus.UNPROCESSABLE_ENTITY, "/problems/contactar-consultorio",
                "No pudimos reservar con esos datos. Comunicate con el consultorio.", Map.of("contacto", contacto));
    }

    static ReservaRechazadaException limiteDeTurnos() {
        return new ReservaRechazadaException(HttpStatus.UNPROCESSABLE_ENTITY, "/problems/limite-turnos-dni",
                "Ya tenés 2 turnos online pendientes en este consultorio.", Map.of());
    }
}
