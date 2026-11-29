package ar.turnos.clinica;

import java.util.List;

/** {@code vigente}: último registro por pieza y cara (derivado). {@code historial}: todos, por pieza y fecha. */
public record OdontogramaResponse(List<RegistroOdontogramaResponse> vigente, List<RegistroOdontogramaResponse> historial) {

    static OdontogramaResponse de(OdontogramaVista v) {
        return new OdontogramaResponse(v.vigente().stream().map(RegistroOdontogramaResponse::de).toList(),
                v.historial().stream().map(RegistroOdontogramaResponse::de).toList());
    }
}
