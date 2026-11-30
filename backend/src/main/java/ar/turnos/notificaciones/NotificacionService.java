package ar.turnos.notificaciones;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import ar.turnos.shared.tenancy.TenantContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Encola emails en el outbox dentro de la transacción de quien llama (RN-NO-01). Ver {@code package-info}.
 */
@Service
public class NotificacionService {

    private static final int MAX_DESTINATARIO = 254;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+$");

    private final NotificacionRepository repo;
    private final PlantillasEmail plantillas;
    private final JsonMapper json;
    private final Clock clock;

    public NotificacionService(NotificacionRepository repo, PlantillasEmail plantillas, JsonMapper json, Clock clock) {
        this.repo = repo;
        this.plantillas = plantillas;
        this.json = json;
        this.clock = clock;
    }

    /**
     * El consultorio sale del contexto de tenancy, nunca de un parámetro (RN-MT-02).
     *
     * @param programadaPara cuándo enviar; {@code null} = ahora
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Notificacion encolar(TipoNotificacion tipo, String destinatario, Map<String, Object> payload,
            Instant programadaPara) {
        return crear(tipo, destinatario, payload, programadaPara, null, null);
    }

    /**
     * Igual, vinculando el email con un turno del consultorio del contexto (C-15). La FK compuesta de la base rechaza
     * un turno de otro consultorio. Aparte de {@code encolar} por la misma razón que {@code encolarDeOferta}.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Notificacion encolarDeTurno(TipoNotificacion tipo, String destinatario, Map<String, Object> payload,
            Instant programadaPara, UUID turnoId) {
        if (turnoId == null) {
            throw new IllegalArgumentException("El turno es obligatorio");
        }
        return crear(tipo, destinatario, payload, programadaPara, null, turnoId);
    }

    /**
     * Descarta los emails PENDIENTES de un turno y tipo, del consultorio del contexto (RN-MT-02).
     *
     * @return cuántos descartó; una ENVIADA o FALLIDA nunca se toca
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int descartarPendientes(UUID turnoId, TipoNotificacion tipo) {
        return repo.cambiarEstadoDeTurno(turnoId, tipo, EstadoNotificacion.PENDIENTE, EstadoNotificacion.DESCARTADA,
                TenantContext.requerido());
    }

    /**
     * Igual, vinculando el email con el envío de oferta que lo originó (C-17). Con otro nombre a propósito: {@code encolar}
     * nunca recibe un {@code UUID}, para que un consultorio no entre por parámetro (RN-MT-02).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Notificacion encolarDeOferta(TipoNotificacion tipo, String destinatario, Map<String, Object> payload,
            Instant programadaPara, UUID ofertaEnvioId) {
        return crear(tipo, destinatario, payload, programadaPara, ofertaEnvioId, null);
    }

    private Notificacion crear(TipoNotificacion tipo, String destinatario, Map<String, Object> payload,
            Instant programadaPara, UUID ofertaEnvioId, UUID turnoId) {
        if (tipo == null) {
            throw new IllegalArgumentException("El tipo de notificación es obligatorio");
        }
        if (payload == null) {
            throw new IllegalArgumentException("El contenido de la notificación es obligatorio");
        }
        if (destinatario == null || destinatario.length() > MAX_DESTINATARIO || !EMAIL.matcher(destinatario).matches()) {
            throw new IllegalArgumentException("El destinatario no es un email válido");
        }
        if (!plantillas.existen(tipo)) {
            throw new IllegalArgumentException("El tipo " + tipo + " no tiene plantillas HTML y de texto plano");
        }
        Notificacion n = new Notificacion(tipo, destinatario, serializar(payload),
                programadaPara != null ? programadaPara : clock.instant(), ofertaEnvioId, turnoId);
        return repo.save(n);
    }

    private String serializar(Map<String, Object> payload) {
        try {
            return json.writeValueAsString(payload);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("El contenido de la notificación no se puede serializar", e);
        }
    }
}
