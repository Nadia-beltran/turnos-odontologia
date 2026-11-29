package ar.turnos.clinica;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ar.turnos.pacientes.PacienteNoEncontradoException;

/**
 * 404, 400 y 409 de la ficha como Problem Details. Los mensajes nunca llevan texto clínico (design D10). Acotado al
 * controller de la ficha para no cambiar cómo otros módulos responden a {@link PacienteNoEncontradoException}.
 */
@RestControllerAdvice(assignableTypes = FichaClinicaController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class ClinicaExceptionHandler {

    @ExceptionHandler(PacienteNoEncontradoException.class)
    ResponseEntity<ProblemDetail> pacienteNoEncontrado(PacienteNoEncontradoException e) {
        return respuesta(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({ PiezaFdiInvalidaException.class, ClinicaDatosInvalidosException.class })
    ResponseEntity<ProblemDetail> datosInvalidos(RuntimeException e) {
        return respuesta(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(CorreccionYaExisteException.class)
    ResponseEntity<ProblemDetail> yaCorregido(CorreccionYaExisteException e) {
        return respuesta(HttpStatus.CONFLICT, e.getMessage());
    }

    private static ResponseEntity<ProblemDetail> respuesta(HttpStatus status, String detalle) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detalle));
    }
}
