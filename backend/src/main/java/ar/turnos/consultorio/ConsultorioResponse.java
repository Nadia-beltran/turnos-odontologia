package ar.turnos.consultorio;

/** Datos y reglas del consultorio de la sesión. También es el estado previo que se guarda en la auditoría. */
public record ConsultorioResponse(String nombre, String slug, String emailContacto, String telefono, String direccion,
        String zonaHoraria, EstadoConsultorio estado, int anticipacionMinimaReservaMin, int horizonteReservaDias,
        int horasRecordatorio) {

    static ConsultorioResponse de(Consultorio c) {
        return new ConsultorioResponse(c.getNombre(), c.getSlug(), c.getEmailContacto(), c.getTelefono(), c.getDireccion(),
                c.getZonaHoraria(), c.getEstado(), c.getAnticipacionMinimaReservaMin(), c.getHorizonteReservaDias(),
                c.getHorasRecordatorio());
    }
}
