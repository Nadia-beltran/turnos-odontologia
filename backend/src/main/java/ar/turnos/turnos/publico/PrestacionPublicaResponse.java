package ar.turnos.turnos.publico;

import java.util.UUID;

public record PrestacionPublicaResponse(UUID id, String nombre, int duracionMin) {
}
