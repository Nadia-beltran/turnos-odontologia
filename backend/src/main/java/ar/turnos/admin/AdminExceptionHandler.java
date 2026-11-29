package ar.turnos.admin;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ar.turnos.consultorio.TransicionConsultorioInvalidaException;

/** 404 y 409 de la administración en Problem Details. Va antes del handler global, que atrapa {@code Exception}. */
@RestControllerAdvice(assignableTypes = AdminController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class AdminExceptionHandler {

    @ExceptionHandler(ConsultorioNoEncontradoException.class)
    ResponseEntity<ProblemDetail> noEncontrado(ConsultorioNoEncontradoException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage()));
    }

    @ExceptionHandler(TransicionConsultorioInvalidaException.class)
    ResponseEntity<ProblemDetail> conflicto(TransicionConsultorioInvalidaException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage()));
    }
}
