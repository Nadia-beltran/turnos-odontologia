package ar.turnos.listaespera;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tick.TareaPeriodica;

/**
 * Pasa a {@code EXPIRADA} las ofertas abiertas cuyo vencimiento ya pasó (RN-LE-05, C-17 D8). Idempotente. Corre en modo
 * sistema (recorre todos los consultorios) y carga cada oferta por entidad para respetar {@code @Version}.
 * shortcut: carga por entidad; pasar a UPDATE por lotes con control de versión si el tick supera algunos segundos.
 */
@Component
class ExpirarOfertasTarea implements TareaPeriodica {

    private final OfertaHuecoRepository ofertas;
    private final TransactionTemplate tx;
    private final Clock clock;

    ExpirarOfertasTarea(OfertaHuecoRepository ofertas, TransactionTemplate tx, Clock clock) {
        this.ofertas = ofertas;
        this.tx = tx;
        this.clock = clock;
    }

    @Override
    public void ejecutar() {
        Instant ahora = clock.instant();
        TenantContext.comoSistema(() -> {
            List<UUID> vencidas = ofertas.idsVencidas(ahora);
            for (UUID id : vencidas) {
                try {
                    tx.executeWithoutResult(s -> ofertas.findById(id).ifPresent(o -> {
                        if (o.getEstado() == EstadoOferta.ABIERTA) {
                            o.expirar();
                            ofertas.saveAndFlush(o);
                        }
                    }));
                } catch (OptimisticLockingFailureException e) {
                    // La tomaron en paralelo: queda en el estado que ganó.
                }
            }
        });
    }
}
