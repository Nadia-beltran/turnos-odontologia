package ar.turnos.auth;

import java.nio.charset.StandardCharsets;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Alta de consultorio (US-001). Nunca lleva consultorioId: lo asigna el servidor (RN-MT-02). */
public record RegistroRequest(
        @NotBlank @Size(max = 120) String nombreConsultorio,
        @NotBlank @Size(max = 120) String nombre,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 10, max = 72) String password) {

    /** Los espacios alrededor del email se descartan antes de validar (US-001: el email se normaliza). */
    public RegistroRequest {
        email = email == null ? null : email.strip();
    }

    /** BCrypt ignora lo que pase de 72 bytes (pregunta abierta 9): se rechaza en lugar de truncar sin avisar. */
    @AssertTrue(message = "La contraseña es demasiado larga")
    boolean isPasswordEnBytesValida() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
