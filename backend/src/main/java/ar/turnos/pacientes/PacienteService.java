package ar.turnos.pacientes;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.auditoria.AuditService;
import ar.turnos.shared.persistence.Restricciones;

/**
 * Único punto que crea y modifica pacientes: audita en la misma transacción (design D6). Nunca loguea DNI, email ni
 * teléfono (RN-SG-06).
 */
@Service
public class PacienteService {

    private static final String UNIQUE_DNI = "paciente_consultorio_dni_key";

    private final PacienteRepository pacientes;
    private final AuditService auditoria;

    PacienteService(PacienteRepository pacientes, AuditService auditoria) {
        this.pacientes = pacientes;
        this.auditoria = auditoria;
    }

    /** @throws DniInvalidoException DNI fuera de formato; @throws DniDuplicadoException ya existe en el consultorio */
    @Transactional
    public Paciente alta(String dni, String nombre, String apellido, String email, String telefono, LocalDate fechaNacimiento) {
        Paciente p = new Paciente(Dni.normalizar(dni), nombre, apellido, email, telefono, fechaNacimiento);
        try {
            pacientes.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {
            if (Restricciones.viola(e, Restricciones.UNICA, UNIQUE_DNI)) {
                throw new DniDuplicadoException();
            }
            throw e;
        }
        auditoria.registrar("PACIENTE_CREADO", "paciente", p.getId(), null);
        return p;
    }

    /** Modifica nombre, apellido, email, teléfono y fecha de nacimiento. El DNI no cambia. */
    @Transactional
    public Paciente actualizarContacto(UUID id, String nombre, String apellido, String email, String telefono,
            LocalDate fechaNacimiento) {
        Paciente p = obtener(id);
        Map<String, Object> previos = new LinkedHashMap<>();
        if (!Objects.equals(p.getNombre(), nombre)) {
            previos.put("nombre", p.getNombre());
        }
        if (!Objects.equals(p.getApellido(), apellido)) {
            previos.put("apellido", p.getApellido());
        }
        if (!Objects.equals(p.getEmail(), email)) {
            previos.put("email", p.getEmail());
        }
        if (!Objects.equals(p.getTelefono(), telefono)) {
            previos.put("telefono", p.getTelefono());
        }
        if (!Objects.equals(p.getFechaNacimiento(), fechaNacimiento)) {
            previos.put("fechaNacimiento", p.getFechaNacimiento());
        }
        p.actualizar(nombre, apellido, email, telefono, fechaNacimiento);
        pacientes.saveAndFlush(p);
        auditoria.registrar("PACIENTE_ACTUALIZADO", "paciente", p.getId(), previos);
        return p;
    }

    /** @throws PacienteNoEncontradoException si no existe o es de otro consultorio */
    @Transactional(readOnly = true)
    public Paciente obtener(UUID id) {
        return pacientes.findById(id).orElseThrow(PacienteNoEncontradoException::new);
    }

    /** Normaliza el DNI antes de buscar (RN-PA-02). */
    @Transactional(readOnly = true)
    public Optional<Paciente> buscarPorDni(String dni) {
        return pacientes.findByDni(Dni.normalizar(dni));
    }
}
