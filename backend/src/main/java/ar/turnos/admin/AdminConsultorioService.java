package ar.turnos.admin;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.admin.MetricasPlataforma.Conteos;
import ar.turnos.auditoria.AuditService;
import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.consultorio.EstadoConsultorio;
import ar.turnos.consultorio.PlanConsultorio;
import ar.turnos.shared.tenancy.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** Administración de la plataforma por el ADMIN_SAAS (C-23). Sin modo sistema: {@code Consultorio} no tiene filtro. */
@Service
@PreAuthorize("hasRole('ADMIN_SAAS')")
class AdminConsultorioService {

    private static final int MESES = 6;
    private static final String VISTA = "select new ar.turnos.admin.ConsultorioAdminResponse(c.id, c.nombre, c.slug, "
            + "c.emailContacto, c.plan, c.estado, c.createdAt) from Consultorio c";

    @PersistenceContext
    private EntityManager em;

    private final ConsultorioRepository consultorios;
    private final AuditService auditoria;
    private final MetricasPlataforma metricas;
    private final Clock clock;
    private final int cuotaDiaria;

    AdminConsultorioService(ConsultorioRepository consultorios, AuditService auditoria, MetricasPlataforma metricas,
            Clock clock, @Value("${app.mail.daily-quota}") int cuotaDiaria) {
        this.consultorios = consultorios;
        this.auditoria = auditoria;
        this.metricas = metricas;
        this.clock = clock;
        this.cuotaDiaria = cuotaDiaria;
    }

    @Transactional(readOnly = true)
    List<ConsultorioAdminResponse> listar() {
        return em.createQuery(VISTA + " order by c.createdAt desc", ConsultorioAdminResponse.class).getResultList();
    }

    @Transactional
    ConsultorioAdminResponse actualizar(UUID id, ActualizarConsultorioRequest req) {
        Consultorio c = consultorios.findByIdForUpdate(id).orElseThrow(ConsultorioNoEncontradoException::new);
        PlanConsultorio planAnterior = c.getPlan();
        EstadoConsultorio estadoAnterior = c.getEstado();

        // El estado va primero: una transición inválida lanza antes de tocar el plan (todo o nada).
        if (req.estado() == EstadoAdministrable.SUSPENDIDO && estadoAnterior != EstadoConsultorio.SUSPENDIDO) {
            c.suspender();
        } else if (req.estado() == EstadoAdministrable.ACTIVO && estadoAnterior != EstadoConsultorio.ACTIVO) {
            c.reactivar();
        }
        if (req.plan() != null && req.plan() != planAnterior) {
            c.cambiarPlan(req.plan());
            auditar("CONSULTORIO_PLAN_CAMBIADO", id, planAnterior, req.plan());
        }
        if (c.getEstado() != estadoAnterior) {
            auditar(c.getEstado() == EstadoConsultorio.SUSPENDIDO ? "CONSULTORIO_SUSPENDIDO" : "CONSULTORIO_REACTIVADO",
                    id, estadoAnterior, c.getEstado());
        }
        em.flush();
        return em.createQuery(VISTA + " where c.id = :id", ConsultorioAdminResponse.class).setParameter("id", id)
                .getSingleResult();
    }

    /** El ADMIN_SAAS no tiene consultorio propio: la fila se guarda con el afectado, para su auditoría (C-23 D3). */
    private void auditar(String accion, UUID id, Enum<?> anterior, Enum<?> nuevo) {
        TenantContext.ejecutarCon(id,
                () -> auditoria.registrar(accion, "consultorio", id, Map.of("anterior", anterior.name(), "nuevo", nuevo.name())));
    }

    @Transactional(readOnly = true)
    MetricasResponse metricas() {
        YearMonth actual = YearMonth.now(clock.withZone(ZoneOffset.UTC));
        YearMonth desde = actual.minusMonths(MESES - 1L);
        Conteos conteos = metricas.meses(desde, actual);
        List<MetricasResponse.Mes> meses = new ArrayList<>();
        for (YearMonth m = desde; !m.isAfter(actual); m = m.plusMonths(1)) {
            meses.add(new MetricasResponse.Mes(m.toString(), conteos.turnos().getOrDefault(m, 0),
                    conteos.enviados().getOrDefault(m, 0), conteos.fallidos().getOrDefault(m, 0)));
        }
        Map<EstadoConsultorio, Integer> porEstado = metricas.consultoriosPorEstado();
        int enviados = metricas.enviadosHoy(clock.instant());
        return new MetricasResponse(
                new MetricasResponse.Consultorios(porEstado.getOrDefault(EstadoConsultorio.ACTIVO, 0),
                        porEstado.getOrDefault(EstadoConsultorio.PENDIENTE_VERIFICACION, 0),
                        porEstado.getOrDefault(EstadoConsultorio.SUSPENDIDO, 0)),
                meses, new MetricasResponse.CuotaHoy(enviados, cuotaDiaria, enviados * 100 / cuotaDiaria,
                        metricas.pendientesVencidos(clock.instant())));
    }
}
