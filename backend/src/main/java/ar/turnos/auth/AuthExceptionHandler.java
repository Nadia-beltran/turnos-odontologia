package ar.turnos.auth;

import java.net.URI;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Tokens de cuenta rechazados: 400 con un {@code type} que distingue vencido de inválido. Va antes del handler global
 * (que atrapa {@code Exception}) para que su {@code @ExceptionHandler} específico no quede tapado.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class AuthExceptionHandler {

    static final URI TOKEN_VENCIDO = URI.create("urn:turnos:error:token-vencido");
    static final URI TOKEN_INVALIDO = URI.create("urn:turnos:error:token-invalido");

    @ExceptionHandler(TokenInvalidoException.class)
    ResponseEntity<ProblemDetail> tokenRechazado(TokenInvalidoException e) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                e.isVencido() ? "El link venció. Pedí uno nuevo." : "El link no es válido o ya se usó.");
        body.setType(e.isVencido() ? TOKEN_VENCIDO : TOKEN_INVALIDO);
        return ResponseEntity.badRequest().body(body);
    }
}
