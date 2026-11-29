package ar.turnos.clinica;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.auditoria.AuditService;
import ar.turnos.pacientes.PacienteService;
import ar.turnos.shared.persistence.Restricciones;

/**
 * Único punto de escritura y lectura de las evoluciones clínicas (design D5, D8 y D9). El texto es dato de salud: no
 * se loguea, no va en mensajes de error ni en {@code auditoria}.
 *
 * <p>ATENCIÓN: {@link #listar} NO puede ser {@code readOnly = true}: audita {@code FICHA_LEIDA} con un insert.
 */
@Service
public class EvolucionService {

    /** Largo máximo del texto (Open Question 6); el mismo límite está en el {@code CHECK} de V9. */
    public static final int MAX_TEXTO = 5000;

    private static final Logger log = LoggerFactory.getLogger(EvolucionService.class);
    private static final String UNIQUE_RECTIFICA = "evolucion_clinica_rectifica_key";

    private final EvolucionRepository evoluciones;
    private final PacienteService pacientes;
    private final AuditService auditoria;
    private final Clock clock;

    EvolucionService(EvolucionRepository evoluciones, PacienteService pacientes, AuditService auditoria, Clock clock) {
        this.evoluciones = evoluciones;
        this.pacientes = pacientes;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /**
     * @param turnoId     turno asociado (opcional): debe ser del paciente
     * @param rectificaId evolución que se rectifica (opcional): debe ser del mismo paciente
     * @throws ClinicaDatosInvalidosException texto vacío o excedido, turno o evolución inválidos
     * @throws CorreccionYaExisteException    la evolución ya fue rectificada
     */
    @Transactional
    public EvolucionClinica registrar(UUID pacienteId, String texto, UUID turnoId, UUID rectificaId) {
        pacientes.obtener(pacienteId);
        if (texto == null || texto.isBlank() || texto.strip().length() > MAX_TEXTO) {
            throw new ClinicaDatosInvalidosException("El texto es obligatorio y de hasta " + MAX_TEXTO + " caracteres.");
        }
        if (turnoId != null && !evoluciones.turnoEsDelPaciente(turnoId, pacienteId)) {
            throw new ClinicaDatosInvalidosException("El turno no existe o no es de este paciente.");
        }
        if (rectificaId != null) {
            EvolucionClinica anterior = evoluciones.findById(rectificaId)
                    .orElseThrow(() -> new ClinicaDatosInvalidosException("La evolución a rectificar no existe."));
            if (!anterior.getPacienteId().equals(pacienteId)) {
                throw new ClinicaDatosInvalidosException("La evolución a rectificar es de otro paciente.");
            }
        }
        EvolucionClinica e = new EvolucionClinica(pacienteId, turnoId, texto, AutorActual.usuarioId(), clock.instant(),
                rectificaId);
        try {
            evoluciones.saveAndFlush(e);
        } catch (DataIntegrityViolationException ex) {
            if (Restricciones.viola(ex, Restricciones.UNICA, UNIQUE_RECTIFICA)) {
                throw new CorreccionYaExisteException("La evolución ya fue rectificada: rectificá la última de la cadena.");
            }
            throw ex;
        }
        // Sin datos: la fila ya es inmutable y contiene todo; el texto nunca va a auditoria (design D9).
        auditoria.registrar("EVOLUCION_REGISTRO", "evolucion_clinica", e.getId(), null);
        log.info("Evolución clínica creada pacienteId={} evolucionId={}", pacienteId, e.getId());
        return e;
    }

    /** Evoluciones en orden cronológico. Audita {@code FICHA_LEIDA}; no es {@code readOnly} a propósito. */
    @Transactional
    public List<EvolucionConEstado> listar(UUID pacienteId) {
        pacientes.obtener(pacienteId);
        Set<UUID> rectificadas = new HashSet<>(evoluciones.idsRectificados(pacienteId));
        List<EvolucionConEstado> resultado = evoluciones.cronologicas(pacienteId).stream()
                .map(e -> new EvolucionConEstado(e, rectificadas.contains(e.getId()))).toList();
        auditoria.registrar("FICHA_LEIDA", "paciente", pacienteId, Map.of("seccion", "EVOLUCIONES"));
        return resultado;
    }
}
