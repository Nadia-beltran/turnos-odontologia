package ar.turnos.listaespera;

/** Rango de fechas fuera de las reglas de RN-LE-01; {@code campo} es el que se informa en el 400. */
class RangoInvalidoException extends RuntimeException {

    private final String campo;

    RangoInvalidoException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    String campo() {
        return campo;
    }
}
