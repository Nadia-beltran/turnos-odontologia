package ar.turnos.auth;

import java.util.UUID;

import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.EstadoConsultorio;

/** Datos del usuario en sesión (login y {@code /me}). {@code consultorio} es null para el ADMIN_SAAS. */
public record UsuarioActualResponse(UUID id, String nombre, String email, Rol rol, boolean emailVerificado,
        ConsultorioResumen consultorio) {

    public record ConsultorioResumen(UUID id, String nombre, String slug, EstadoConsultorio estado) {

        static ConsultorioResumen de(Consultorio c) {
            return c == null ? null : new ConsultorioResumen(c.getId(), c.getNombre(), c.getSlug(), c.getEstado());
        }
    }

    static UsuarioActualResponse de(Usuario u, Consultorio c) {
        return new UsuarioActualResponse(u.getId(), u.getNombre(), u.getEmail(), u.getRol(), u.isEmailVerificado(),
                ConsultorioResumen.de(c));
    }
}
