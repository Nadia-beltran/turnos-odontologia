package ar.turnos.turnos.gestion;

import java.util.UUID;
import java.util.function.Function;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.TokenGestionInvalidoException;
import ar.turnos.turnos.TokenService;
import ar.turnos.turnos.TokenService.TokenResuelto;
import jakarta.validation.Valid;

/** API pública sin sesión: el consultorio sale solo del token (RN-MT-02). El token va en el path y nunca se loguea ni se devuelve. */
@RestController
@RequestMapping("/api/public/turnos/{token}")
class GestionTurnoController {

    private final TokenService tokens;
    private final GestionTurnoService servicio;

    GestionTurnoController(TokenService tokens, GestionTurnoService servicio) {
        this.tokens = tokens;
        this.servicio = servicio;
    }

    @GetMapping
    GestionTurnoResponse consultar(@PathVariable String token) {
        return conToken(token, servicio::consultar);
    }

    @PostMapping("/confirmar")
    GestionTurnoResponse confirmar(@PathVariable String token) {
        return conToken(token, servicio::confirmar);
    }

    @PostMapping("/cancelar")
    GestionTurnoResponse cancelar(@PathVariable String token) {
        return conToken(token, servicio::cancelar);
    }

    @PostMapping("/reprogramar")
    ReprogramacionResponse reprogramar(@PathVariable String token, @Valid @RequestBody ReprogramarTokenRequest req) {
        return conToken(token, turnoId -> servicio.reprogramar(turnoId, req.nuevoInicio().toInstant()));
    }

    /** Resuelve el token (único dato que elige el tenant) y corre el bloque dentro del contexto de su consultorio. */
    private <T> T conToken(String token, Function<UUID, T> bloque) {
        TokenResuelto r;
        try {
            r = tokens.resolver(token);
        } catch (TokenGestionInvalidoException e) {
            // Revocado o vencido: se conoce el consultorio y se informa su contacto; inexistente: ningún dato (D2).
            throw new LinkNoValidoException(e.getMotivo(),
                    e.getConsultorioId() == null ? null : servicio.contactoDe(e.getConsultorioId()));
        }
        return TenantContext.ejecutarCon(r.consultorioId(), () -> bloque.apply(r.turnoId()));
    }
}
