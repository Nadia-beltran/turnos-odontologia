package ar.turnos.clinica;

/** El registro o la evolución ya fue corregido (409): hay que corregir el último de la cadena (design D5). */
public class CorreccionYaExisteException extends RuntimeException {

    public CorreccionYaExisteException(String mensaje) {
        super(mensaje);
    }
}
