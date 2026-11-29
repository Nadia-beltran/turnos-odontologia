package ar.turnos.consultorio;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.auditoria.AuditService;
import ar.turnos.shared.tenancy.TenantContext;

/** Datos, slug y reglas del consultorio de la sesión. El consultorio sale siempre del contexto, nunca del cliente. */
@Service
public class ConsultorioService {

    private static final String MENSAJE_SLUG = "Ese slug ya lo usa otro consultorio.";

    private final ConsultorioRepository consultorios;
    private final AuditService auditoria;

    ConsultorioService(ConsultorioRepository consultorios, AuditService auditoria) {
        this.consultorios = consultorios;
        this.auditoria = auditoria;
    }

    @Transactional(readOnly = true)
    public ConsultorioResponse obtener() {
        return ConsultorioResponse.de(propio());
    }

    @Transactional
    public ConsultorioResponse actualizar(ConsultorioRequest req) {
        Consultorio c = propio();
        ConsultorioResponse previo = ConsultorioResponse.de(c);
        if (consultorios.existsBySlugAndIdNot(req.slug(), c.getId())) {
            throw new ConflictoException(MENSAJE_SLUG);
        }
        c.actualizarDatos(req.nombre().strip(), req.slug(), req.emailContacto().strip(), req.telefono(), req.direccion());
        c.actualizarReglas(req.anticipacionMinimaReservaMin(), req.horizonteReservaDias(), req.horasRecordatorio());
        try {
            consultorios.saveAndFlush(c);
        } catch (DataIntegrityViolationException e) { // dos ediciones simultáneas con el mismo slug
            throw ConflictoException.traducir(e, "consultorio_slug_key", MENSAJE_SLUG);
        }
        auditoria.registrar("CONSULTORIO_ACTUALIZADO", "consultorio", c.getId(), previo);
        return ConsultorioResponse.de(c);
    }

    private Consultorio propio() {
        return consultorios.findById(TenantContext.requerido()).orElseThrow();
    }
}
