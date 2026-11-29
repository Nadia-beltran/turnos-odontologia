package ar.turnos.consultorio;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import ar.turnos.auditoria.AuditService;
import ar.turnos.shared.tenancy.TenantContext;

/** Bloqueos de la agenda del consultorio de la sesión. Hora local en la entrada, UTC en la base, offset en la salida. */
@Service
public class BloqueoService {

    private final BloqueoRepository bloqueos;
    private final ConsultorioRepository consultorios;
    private final TurnosAfectadosPorBloqueo turnosAfectados;
    private final AuditService auditoria;

    BloqueoService(BloqueoRepository bloqueos, ConsultorioRepository consultorios, TurnosAfectadosPorBloqueo turnosAfectados,
            AuditService auditoria) {
        this.bloqueos = bloqueos;
        this.consultorios = consultorios;
        this.turnosAfectados = turnosAfectados;
        this.auditoria = auditoria;
    }

    @Transactional(readOnly = true)
    public List<BloqueoResponse> listar() {
        ZoneId zona = zona();
        return bloqueos.findAllByOrderByInicioAsc().stream().map(b -> BloqueoResponse.de(b, zona)).toList();
    }

    @Transactional
    public BloqueoCreadoResponse crear(BloqueoRequest req, UUID usuarioId) {
        ZoneId zona = zona();
        Instant inicio = req.inicio().atZone(zona).toInstant();
        Instant fin = req.fin().atZone(zona).toInstant();
        if (!fin.isAfter(inicio)) {
            throw new ConfiguracionInvalidaException("El fin del bloqueo debe ser posterior al inicio.");
        }
        Bloqueo b = bloqueos.saveAndFlush(new Bloqueo(inicio, fin, req.tipo(), req.motivo(), usuarioId));
        BloqueoResponse creado = BloqueoResponse.de(b, zona);
        auditoria.registrar("BLOQUEO_CREADO", "bloqueo", b.getId(), creado);
        return new BloqueoCreadoResponse(creado, turnosAfectados.buscar(inicio, fin));
    }

    @Transactional
    public void eliminar(UUID id) {
        Bloqueo b = bloqueos.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El bloqueo no existe."));
        BloqueoResponse previo = BloqueoResponse.de(b, zona());
        bloqueos.delete(b);
        bloqueos.flush();
        auditoria.registrar("BLOQUEO_ELIMINADO", "bloqueo", id, previo);
    }

    private ZoneId zona() {
        return ZoneId.of(consultorios.findById(TenantContext.requerido()).orElseThrow().getZonaHoraria());
    }
}
