package ar.turnos.reportes;

import java.time.Instant;
import java.util.UUID;

import ar.turnos.auditoria.ActorTipo;
import ar.turnos.auditoria.Auditoria;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Una fila de auditoría para el panel (US-071). El detalle viaja como JSON, no como texto. */
public record AuditoriaResponse(Instant fecha, ActorTipo actorTipo, String usuarioEmail, String accion, String entidad,
        UUID entidadId, JsonNode datos, String ip) {

    static AuditoriaResponse de(Auditoria a, String usuarioEmail, JsonMapper json) {
        return new AuditoriaResponse(a.getCreatedAt(), a.getActorTipo(), usuarioEmail, a.getAccion(), a.getEntidad(),
                a.getEntidadId(), a.getDatos() == null ? null : json.readTree(a.getDatos()),
                a.getIp() == null ? null : a.getIp().getHostAddress());
    }
}
