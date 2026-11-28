package ar.turnos.auth;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import ar.turnos.auditoria.AuditService;
import ar.turnos.shared.tenancy.EntidadPruebaTenant;
import ar.turnos.shared.tenancy.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** Controller solo de test: ejercita el contexto de sesión, la auditoría y {@code @PreAuthorize}. */
@RestController
class PruebaContextoController {

    record NuevoDato(String valor, UUID consultorioId) {
    }

    @PersistenceContext
    EntityManager em;

    private final AuditService auditoria;

    PruebaContextoController(AuditService auditoria) {
        this.auditoria = auditoria;
    }

    @GetMapping("/api/prueba/contexto")
    Map<String, Object> contexto() {
        return Map.of("consultorio", TenantContext.actual().map(UUID::toString).orElse(""));
    }

    @PostMapping("/api/prueba/datos")
    @Transactional
    Map<String, Object> crear(@RequestBody NuevoDato body) {
        EntidadPruebaTenant e = new EntidadPruebaTenant(body.valor()); // consultorioId del cuerpo se ignora a propósito
        em.persist(e);
        em.flush();
        return Map.of("consultorio", e.getConsultorioId().toString());
    }

    @GetMapping("/api/prueba/datos")
    @Transactional(readOnly = true)
    List<String> listar() {
        return em.createQuery("select e.valor from EntidadPruebaTenant e", String.class).getResultList();
    }

    @PostMapping("/api/prueba/auditar")
    @Transactional
    void auditar() {
        auditoria.registrar("PRUEBA_ACCION", "prueba", null, null);
    }

    @GetMapping("/api/prueba/solo-odontologo")
    @PreAuthorize("hasRole('ODONTOLOGO')")
    String soloOdontologo() {
        return "ok";
    }
}
