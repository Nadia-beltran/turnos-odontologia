package ar.turnos.turnos;

import java.net.URI;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ar.turnos.pacientes.DniDuplicadoException;
import ar.turnos.pacientes.DniInvalidoException;
import ar.turnos.pacientes.PacienteNoEncontradoException;

/** Errores de turnos y pacientes en Problem Details (design D5). Va antes del handler global. */
@RestControllerAdvice(basePackages = { "ar.turnos.turnos", "ar.turnos.pacientes" })
@Order(Ordered.HIGHEST_PRECEDENCE + 1) // el handler de la reserva publica (publico) va antes para DniInvalidoException
class TurnosExceptionHandler {

    static final URI HORARIO_OCUPADO = URI.create("/problems/horario-ocupado");
    private static final URI ABOUT_BLANK = URI.create("about:blank");

    @ExceptionHandler({ TurnoNoEncontradoException.class, PacienteNoEncontradoException.class,
            PrestacionNoEncontradaException.class })
    ResponseEntity<ProblemDetail> noEncontrado(RuntimeException e) {
        return respuesta(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(HorarioOcupadoException.class)
    ResponseEntity<ProblemDetail> horarioOcupado(HorarioOcupadoException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        p.setType(HORARIO_OCUPADO);
        p.setProperty("sobreturnoPosible", e.isSobreturnoPosible());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(p);
    }

    @ExceptionHandler({ TransicionInvalidaException.class, DniDuplicadoException.class })
    ResponseEntity<ProblemDetail> conflicto(RuntimeException e) {
        return respuesta(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> concurrencia() {
        return respuesta(HttpStatus.CONFLICT, "El dato cambió mientras se guardaba. Volvé a cargarlo e intentá de nuevo.");
    }

    @ExceptionHandler(DniInvalidoException.class)
    ResponseEntity<ProblemDetail> dniInvalido(DniInvalidoException e) {
        return respuesta(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    private static ResponseEntity<ProblemDetail> respuesta(HttpStatus status, String detalle) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalle);
        p.setType(ABOUT_BLANK);
        return ResponseEntity.status(status).body(p);
    }
}
