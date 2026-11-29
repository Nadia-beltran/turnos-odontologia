package ar.turnos.consultorio;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.auditoria.AuditService;
import ar.turnos.shared.tenancy.TenantContext;

/** Horario semanal del consultorio de la sesión: se reemplaza completo y de forma atómica (design D3). */
@Service
public class HorarioService {

    private final HorarioAtencionRepository horarios;
    private final ConsultorioRepository consultorios;
    private final AuditService auditoria;

    HorarioService(HorarioAtencionRepository horarios, ConsultorioRepository consultorios, AuditService auditoria) {
        this.horarios = horarios;
        this.consultorios = consultorios;
        this.auditoria = auditoria;
    }

    @Transactional(readOnly = true)
    public List<FranjaResponse> listar() {
        return horarios.findAllByOrderByDiaSemanaAscHoraInicioAsc().stream().map(FranjaResponse::de).toList();
    }

    @Transactional
    public List<FranjaResponse> reemplazar(List<FranjaRequest> franjas) {
        validar(franjas);
        // Serializa dos reemplazos simultáneos del mismo consultorio: el segundo ve el resultado del primero.
        consultorios.findByIdForUpdate(TenantContext.requerido()).orElseThrow();
        List<HorarioAtencion> actuales = horarios.findAllByOrderByDiaSemanaAscHoraInicioAsc();
        List<FranjaResponse> previo = actuales.stream().map(FranjaResponse::de).toList();
        horarios.deleteAll(actuales);
        horarios.flush(); // Hibernate inserta antes de borrar: sin esto las franjas viejas coexistirían con las nuevas
        horarios.saveAll(franjas.stream()
                .map(f -> new HorarioAtencion(f.diaSemana(), f.horaInicio(), f.horaFin())).toList());
        auditoria.registrar("HORARIOS_REEMPLAZADOS", "horario_atencion", TenantContext.requerido(), previo);
        return listar();
    }

    /** Fin posterior al inicio y sin superposición dentro de cada día; dos franjas contiguas no se superponen. */
    static void validar(List<FranjaRequest> franjas) {
        for (FranjaRequest f : franjas) {
            if (!f.horaFin().isAfter(f.horaInicio())) {
                throw new ConfiguracionInvalidaException("La hora de fin debe ser posterior a la de inicio.");
            }
        }
        List<FranjaRequest> ordenadas = franjas.stream()
                .sorted(Comparator.comparing(FranjaRequest::diaSemana).thenComparing(FranjaRequest::horaInicio)).toList();
        for (int i = 1; i < ordenadas.size(); i++) {
            FranjaRequest anterior = ordenadas.get(i - 1);
            FranjaRequest actual = ordenadas.get(i);
            if (anterior.diaSemana().equals(actual.diaSemana()) && actual.horaInicio().isBefore(anterior.horaFin())) {
                throw new ConfiguracionInvalidaException("Las franjas de un mismo día no pueden superponerse.");
            }
        }
    }
}
