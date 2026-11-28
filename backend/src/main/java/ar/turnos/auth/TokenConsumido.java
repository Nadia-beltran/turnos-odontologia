package ar.turnos.auth;

import java.util.UUID;

public record TokenConsumido(UUID usuarioId, UUID consultorioId) {
}
