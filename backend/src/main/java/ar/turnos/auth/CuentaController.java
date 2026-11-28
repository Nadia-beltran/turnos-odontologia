package ar.turnos.auth;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Verificación de email y reenvío del link (US-002). */
@RestController
@RequestMapping("/api/auth")
class CuentaController {

    record TokenRequest(@NotBlank @Size(max = 200) String token) {
    }

    private final VerificacionService verificacion;

    CuentaController(VerificacionService verificacion) {
        this.verificacion = verificacion;
    }

    @PostMapping("/verificar-email")
    ResponseEntity<Map<String, String>> verificar(@Valid @RequestBody TokenRequest body) {
        verificacion.verificar(body.token());
        return ResponseEntity.ok(Map.of("mensaje", "Tu email quedó verificado."));
    }

    @PostMapping("/verificar-email/reenviar")
    @PreAuthorize("hasRole('ODONTOLOGO')")
    ResponseEntity<Map<String, String>> reenviar(@AuthenticationPrincipal UsuarioSesion sesion) {
        verificacion.reenviar(sesion);
        return ResponseEntity.accepted().body(Map.of("mensaje", "Te enviamos un link nuevo."));
    }
}
