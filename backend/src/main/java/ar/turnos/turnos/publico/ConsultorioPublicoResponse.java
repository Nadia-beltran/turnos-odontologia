package ar.turnos.turnos.publico;

/** Datos públicos del consultorio (RN-MT-02): sin configuración interna ni datos de pacientes. */
public record ConsultorioPublicoResponse(String nombre, String direccion, String telefono, String emailContacto,
        String zonaHoraria, boolean aceptaReservas) {
}
