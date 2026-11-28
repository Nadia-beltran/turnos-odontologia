package ar.turnos.auth;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Pedido y uso del link de recuperación de contraseña (US-004). */
@RestController
@RequestMapping("/api/auth")
class RecuperacionController {

    record RecuperarRequest(@NotBlank @Email @Size(max = 254) String email) {

        RecuperarRequest {
            email = email == null ? null : email.strip();
        }
    }

    record RestablecerRequest(@NotBlank @Size(max = 200) String token, @NotBlank @Size(min = 10, max = 72) String password) {

        /** BCrypt ignora lo que pase de 72 bytes (pregunta abierta 9). */
        @AssertTrue(message = "La contraseña es demasiado larga")
        boolean isPasswordEnBytesValida() {
            return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }

    /** Mismo cuerpo exista o no la cuenta (US-004). */
    private static final Map<String, String> RESPUESTA = Map.of(
            "mensaje", "Si el email tiene una cuenta, te enviamos un link para restablecer la contraseña.");

    private final RecuperacionService recuperacion;

    RecuperacionController(RecuperacionService recuperacion) {
        this.recuperacion = recuperacion;
    }

    @PostMapping("/recuperar")
    ResponseEntity<Map<String, String>> recuperar(@Valid @RequestBody RecuperarRequest body) {
        recuperacion.solicitar(body.email());
        return ResponseEntity.accepted().body(RESPUESTA);
    }

    @PostMapping("/restablecer")
    ResponseEntity<Map<String, String>> restablecer(@Valid @RequestBody RestablecerRequest body) {
        recuperacion.restablecer(body.token(), body.password());
        return ResponseEntity.ok(Map.of("mensaje", "Tu contraseña se actualizó."));
    }
}
