package ar.turnos.clinica;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * Único punto de escritura y lectura del odontograma (design D4, D5 y D9). Nunca loguea estado ni notas (RN-SG-06).
 *
 * <p>ATENCIÓN: los métodos de lectura NO pueden ser {@code readOnly = true}: auditan {@code FICHA_LEIDA} con un insert.
 */
@Service
public class OdontogramaService {

    private static final Logger log = LoggerFactory.getLogger(OdontogramaService.class);
    private static final String UNIQUE_REEMPLAZA = "odontograma_registro_reemplaza_key";

    private final OdontogramaRepository registros;
    private final PacienteService pacientes;
    private final AuditService auditoria;
    private final Clock clock;

    OdontogramaService(OdontogramaRepository registros, PacienteService pacientes, AuditService auditoria, Clock clock) {
        this.registros = registros;
        this.pacientes = pacientes;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /**
     * @param reemplazaId registro que se corrige (opcional): debe ser del mismo paciente, pieza y cara
     * @throws ar.turnos.pacientes.PacienteNoEncontradoException paciente inexistente o ajeno
     * @throws PiezaFdiInvalidaException pieza que no existe en FDI
     * @throws ClinicaDatosInvalidosException referencia inexistente o de otra pieza, cara o paciente
     * @throws CorreccionYaExisteException el registro ya fue corregido
     */
    @Transactional
    public OdontogramaRegistro registrar(UUID pacienteId, int pieza, CaraDental cara, EstadoPieza estado,
            SituacionPieza situacion, String nota, UUID reemplazaId) {
        pacientes.obtener(pacienteId);
        PiezaFdi fdi = new PiezaFdi(pieza);
        if (reemplazaId != null) {
            OdontogramaRegistro anterior = registros.findById(reemplazaId)
                    .orElseThrow(() -> new ClinicaDatosInvalidosException("El registro a corregir no existe."));
            if (!anterior.getPacienteId().equals(pacienteId) || anterior.getPieza() != pieza || anterior.getCara() != cara) {
                throw new ClinicaDatosInvalidosException(
                        "El registro a corregir debe ser del mismo paciente, pieza y cara.");
            }
        }
        OdontogramaRegistro r = new OdontogramaRegistro(pacienteId, fdi, cara, estado, situacion, nota,
                AutorActual.usuarioId(), clock.instant(), reemplazaId);
        try {
            registros.saveAndFlush(r);
        } catch (DataIntegrityViolationException e) {
            if (Restricciones.viola(e, Restricciones.UNICA, UNIQUE_REEMPLAZA)) {
                throw new CorreccionYaExisteException("El registro ya fue corregido: corregí el último de la cadena.");
            }
            throw e;
        }
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("pieza", pieza);
        datos.put("cara", cara.name());
        auditoria.registrar("ODONTOGRAMA_REGISTRO", "odontograma_registro", r.getId(), datos);
        log.info("Odontograma: registro creado pacienteId={} registroId={}", pacienteId, r.getId());
        return r;
    }

    /** Estado vigente del paciente. Audita {@code FICHA_LEIDA}; no es {@code readOnly} a propósito. */
    @Transactional
    public List<OdontogramaRegistro> vigente(UUID pacienteId) {
        pacientes.obtener(pacienteId);
        List<OdontogramaRegistro> resultado = registros.vigentes(pacienteId);
        auditarLectura(pacienteId);
        return resultado;
    }

    /** Historial de una pieza. Audita {@code FICHA_LEIDA}; no es {@code readOnly} a propósito. */
    @Transactional
    public List<OdontogramaRegistro> historial(UUID pacienteId, int pieza) {
        pacientes.obtener(pacienteId);
        PiezaFdi fdi = new PiezaFdi(pieza);
        List<OdontogramaRegistro> resultado = registros.historial(pacienteId, (short) fdi.codigo());
        auditarLectura(pacienteId);
        return resultado;
    }

    /** Estado vigente más todo el historial en una sola lectura: una única fila {@code FICHA_LEIDA}. */
    @Transactional
    public OdontogramaVista consultar(UUID pacienteId) {
        pacientes.obtener(pacienteId);
        OdontogramaVista vista = new OdontogramaVista(registros.vigentes(pacienteId), registros.todos(pacienteId));
        auditarLectura(pacienteId);
        return vista;
    }

    private void auditarLectura(UUID pacienteId) {
        auditoria.registrar("FICHA_LEIDA", "paciente", pacienteId, Map.of("seccion", "ODONTOGRAMA"));
    }
}
