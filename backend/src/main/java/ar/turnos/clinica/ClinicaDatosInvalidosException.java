package ar.turnos.clinica;

/** Referencia o dato incoherente de la ficha (400). El mensaje nunca incluye texto clínico ni notas. */
public class ClinicaDatosInvalidosException extends RuntimeException {

    public ClinicaDatosInvalidosException(String mensaje) {
        super(mensaje);
    }
}
