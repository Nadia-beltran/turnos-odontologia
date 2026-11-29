package ar.turnos.consultorio;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 400 y 409 de la configuración en Problem Details. Va antes del handler global, que atrapa {@code Exception}. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ConfiguracionExceptionHandler {

    @ExceptionHandler(ConfiguracionInvalidaException.class)
    ResponseEntity<ProblemDetail> invalida(ConfiguracionInvalidaException e) {
        return ResponseEntity.badRequest().body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage()));
    }

    @ExceptionHandler(ConflictoException.class)
    ResponseEntity<ProblemDetail> conflicto(ConflictoException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage()));
    }
}
