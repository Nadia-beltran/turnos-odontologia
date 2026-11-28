package ar.turnos.auth;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
class RegistroController {

    /** Mismo cuerpo para alta nueva y para email existente (US-001: no revela si la cuenta existe). */
    private static final Map<String, String> RESPUESTA = Map.of(
            "mensaje", "Si el email puede registrarse, te enviamos un link para confirmarlo.");

    private final RegistroService registro;

    RegistroController(RegistroService registro) {
        this.registro = registro;
    }

    @PostMapping("/registro")
    ResponseEntity<Map<String, String>> registrar(@Valid @RequestBody RegistroRequest body) {
        registro.registrar(body);
        return ResponseEntity.accepted().body(RESPUESTA);
    }
}
