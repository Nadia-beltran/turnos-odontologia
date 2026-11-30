package ar.turnos.turnos.gestion;

import ar.turnos.turnos.TokenGestionInvalidoException.Motivo;
import ar.turnos.turnos.publico.Contacto;

/** El link no sirve (404): lleva el motivo y, si se conoce el consultorio (revocado o vencido), su contacto. */
public class LinkNoValidoException extends RuntimeException {

    private final Motivo motivo;
    private final Contacto contacto;

    LinkNoValidoException(Motivo motivo, Contacto contacto) {
        super("Este link no es válido.");
        this.motivo = motivo;
        this.contacto = contacto;
    }

    public Motivo motivo() {
        return motivo;
    }

    /** @return el contacto del consultorio, o {@code null} si el token no existe */
    public Contacto contacto() {
        return contacto;
    }
}
