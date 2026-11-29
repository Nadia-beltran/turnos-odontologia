package ar.turnos.listaespera;

import java.net.URI;
import java.util.List;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ar.turnos.pacientes.DniInvalidoException;
import ar.turnos.turnos.PrestacionNoEncontradaException;
import ar.turnos.turnos.publico.ReservaRechazadaException;

/** Errores de la lista de espera en Problem Details (C-17 D10). */
@RestControllerAdvice(basePackages = "ar.turnos.listaespera")
@Order(Ordered.HIGHEST_PRECEDENCE)
class ListaEsperaExceptionHandler {

    private static final String ABOUT_BLANK = "about:blank";

    @ExceptionHandler(InscripcionActivaException.class)
    ResponseEntity<ProblemDetail> inscripcionActiva(InscripcionActivaException e) {
        return respuesta(HttpStatus.CONFLICT, "/problems/inscripcion-activa", e.getMessage());
    }

    @ExceptionHandler(OfertaTomadaException.class)
    ResponseEntity<ProblemDetail> ofertaTomada(OfertaTomadaException e) {
        return respuesta(HttpStatus.CONFLICT, "/problems/oferta-tomada", e.getMessage());
    }

    @ExceptionHandler(OfertaExpiradaException.class)
    ResponseEntity<ProblemDetail> ofertaExpirada(OfertaExpiradaException e) {
        return respuesta(HttpStatus.GONE, "/problems/oferta-expirada", e.getMessage());
    }

    @ExceptionHandler(InscripcionNoCancelableException.class)
    ResponseEntity<ProblemDetail> noCancelable(InscripcionNoCancelableException e) {
        return respuesta(HttpStatus.CONFLICT, ABOUT_BLANK, e.getMessage());
    }

    @ExceptionHandler({ NoEncontradoListaEsperaException.class, PrestacionNoEncontradaException.class })
    ResponseEntity<ProblemDetail> noEncontrado(RuntimeException e) {
        return respuesta(HttpStatus.NOT_FOUND, ABOUT_BLANK, e.getMessage());
    }

    @ExceptionHandler(RangoInvalidoException.class)
    ResponseEntity<ProblemDetail> rango(RangoInvalidoException e) {
        return campoInvalido(e.campo(), e.getMessage());
    }

    @ExceptionHandler(DniInvalidoException.class)
    ResponseEntity<ProblemDetail> dniInvalido(DniInvalidoException e) {
        return campoInvalido("dni", e.getMessage());
    }

    /** 422 de RN-RE-04: la misma respuesta que la reserva online. */
    @ExceptionHandler(ReservaRechazadaException.class)
    ResponseEntity<ProblemDetail> rechazada(ReservaRechazadaException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
        p.setType(URI.create(e.tipo()));
        e.propiedades().forEach(p::setProperty);
        return ResponseEntity.status(e.status()).body(p);
    }

    /** Mismo formato que la validación de campos (spec api-errors). */
    private static ResponseEntity<ProblemDetail> campoInvalido(String campo, String mensaje) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "La solicitud tiene campos inválidos.");
        p.setType(URI.create(ABOUT_BLANK));
        p.setProperty("errors", List.of(Map.of("field", campo, "message", mensaje)));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(p);
    }

    private static ResponseEntity<ProblemDetail> respuesta(HttpStatus status, String tipo, String detalle) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalle);
        p.setType(URI.create(tipo));
        return ResponseEntity.status(status).body(p);
    }
}
