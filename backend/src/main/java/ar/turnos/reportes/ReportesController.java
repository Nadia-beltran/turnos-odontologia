package ar.turnos.reportes;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Reportes, auditoría y exportación (épica 8): solo {@code ODONTOLOGO} (03 §matriz de permisos, design D7). */
@RestController
@PreAuthorize("hasRole('ODONTOLOGO')")
class ReportesController {

    private final ReportesService servicio;

    ReportesController(ReportesService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/api/reportes/ausentismo")
    ReporteAusentismo ausentismo(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return servicio.ausentismo(desde, hasta);
    }

    @GetMapping("/api/auditoria")
    List<AuditoriaResponse> auditoria(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return servicio.auditoria(desde, hasta);
    }

    @GetMapping("/api/exportacion")
    ResponseEntity<byte[]> exportacion() {
        String nombre = "exportacion-" + LocalDate.now(servicio.zona()) + ".zip";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nombre).build().toString())
                .body(servicio.exportar());
    }
}
