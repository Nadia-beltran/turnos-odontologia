package ar.turnos.listaespera;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tick.TareaPeriodica;

/**
 * Pasa a {@code VENCIDA} las inscripciones activas cuyo {@code fecha_hasta} es anterior a hoy en la zona de su consultorio
 * (RN-LE-07, C-17 D8). Idempotente; corre en modo sistema.
 */
@Component
class VencerInscripcionesTarea implements TareaPeriodica {

    private final InscripcionEsperaRepository inscripciones;
    private final TransactionTemplate tx;
    private final Clock clock;

    VencerInscripcionesTarea(InscripcionEsperaRepository inscripciones, TransactionTemplate tx, Clock clock) {
        this.inscripciones = inscripciones;
        this.tx = tx;
        this.clock = clock;
    }

    @Override
    public void ejecutar() {
        TenantContext.comoSistema(() -> {
            List<UUID> vencidas = inscripciones.vencidas(clock.instant());
            tx.executeWithoutResult(s -> inscripciones.findAllById(vencidas).forEach(i -> {
                if (i.getEstado() == EstadoInscripcion.ACTIVA) {
                    i.vencer();
                }
            }));
        });
    }
}
