package ar.turnos.turnos.gestion;

import ar.turnos.turnos.publico.Contacto;

/** El paciente no puede hacer esto por link y tiene que llamar al consultorio (409 con su contacto). */
public class GestionRechazadaException extends RuntimeException {

    private final String tipo;
    private final Contacto contacto;

    GestionRechazadaException(String tipo, String detalle, Contacto contacto) {
        super(detalle);
        this.tipo = tipo;
        this.contacto = contacto;
    }

    public String tipo() {
        return tipo;
    }

    public Contacto contacto() {
        return contacto;
    }

    static GestionRechazadaException fueraDePlazo(Contacto contacto) {
        return new GestionRechazadaException("/problems/fuera-de-plazo",
                "Ya no se puede cancelar ni reprogramar por acá: faltan 24 horas o menos. Comunicate con el consultorio.", contacto);
    }

    static GestionRechazadaException prestacionNoReservable(Contacto contacto) {
        return new GestionRechazadaException("/problems/reprogramacion-no-disponible",
                "Este turno no se puede reprogramar online. Comunicate con el consultorio.", contacto);
    }
}
