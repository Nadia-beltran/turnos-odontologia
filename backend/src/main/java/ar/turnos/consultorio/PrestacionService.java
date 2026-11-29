package ar.turnos.consultorio;

import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import ar.turnos.auditoria.AuditService;

/** Catálogo de prestaciones del consultorio de la sesión. Una ajena es inexistente (404) por el filtro de tenant. */
@Service
public class PrestacionService {

    private static final String MENSAJE_NOMBRE = "Ya existe una prestación con ese nombre.";
    private static final String UNIQUE_NOMBRE = "prestacion_consultorio_nombre_key";

    private final PrestacionRepository prestaciones;
    private final AuditService auditoria;

    PrestacionService(PrestacionRepository prestaciones, AuditService auditoria) {
        this.prestaciones = prestaciones;
        this.auditoria = auditoria;
    }

    @Transactional(readOnly = true)
    public List<PrestacionResponse> listar() {
        return prestaciones.findAllByOrderByNombreAsc().stream().map(PrestacionResponse::de).toList();
    }

    @Transactional
    public PrestacionResponse crear(PrestacionRequest req) {
        String nombre = req.nombre().strip();
        if (prestaciones.existsByNombre(nombre)) {
            throw new ConflictoException(MENSAJE_NOMBRE);
        }
        Prestacion p = guardar(new Prestacion(nombre, req.duracionMin(), req.reservableOnline()));
        auditoria.registrar("PRESTACION_CREADA", "prestacion", p.getId(), PrestacionResponse.de(p));
        return PrestacionResponse.de(p);
    }

    @Transactional
    public PrestacionResponse actualizar(UUID id, PrestacionRequest req) {
        Prestacion p = existente(id);
        PrestacionResponse previo = PrestacionResponse.de(p);
        String nombre = req.nombre().strip();
        if (prestaciones.existsByNombreAndIdNot(nombre, id)) {
            throw new ConflictoException(MENSAJE_NOMBRE);
        }
        p.actualizar(nombre, req.duracionMin(), req.reservableOnline(), req.activa() != null ? req.activa() : p.isActiva());
        guardar(p);
        auditoria.registrar("PRESTACION_ACTUALIZADA", "prestacion", id, previo);
        return PrestacionResponse.de(p);
    }

    /** Baja lógica (design D4): la prestación seguirá referenciada por turnos. */
    @Transactional
    public void desactivar(UUID id) {
        Prestacion p = existente(id);
        PrestacionResponse previo = PrestacionResponse.de(p);
        p.desactivar();
        prestaciones.saveAndFlush(p);
        auditoria.registrar("PRESTACION_DESACTIVADA", "prestacion", id, previo);
    }

    private Prestacion existente(UUID id) {
        return prestaciones.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "La prestación no existe."));
    }

    private Prestacion guardar(Prestacion p) {
        try {
            return prestaciones.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) { // dos altas simultáneas con el mismo nombre
            throw ConflictoException.traducir(e, UNIQUE_NOMBRE, MENSAJE_NOMBRE);
        }
    }
}
