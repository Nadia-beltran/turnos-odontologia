package ar.turnos.consultorio;

/** Regla de negocio de la configuración incumplida (franjas superpuestas, fin antes del inicio): responde 400. */
public class ConfiguracionInvalidaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ConfiguracionInvalidaException(String mensaje) {
        super(mensaje);
    }
}
