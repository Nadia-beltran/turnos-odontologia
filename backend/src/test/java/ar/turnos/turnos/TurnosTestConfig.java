package ar.turnos.turnos;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Reloj fijable y un oyente AFTER_COMMIT de {@link TurnoLiberado}, solo para los tests de C-10. */
@TestConfiguration
public class TurnosTestConfig {

    /** Reloj que sigue la hora real hasta que un test lo fija con {@link #fijar}. */
    public static class RelojDePrueba extends Clock {

        private volatile Instant fijo;

        public void fijar(Instant instante) {
            fijo = instante;
        }

        public void liberar() {
            fijo = null;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            Instant f = fijo;
            return f != null ? f : Instant.now();
        }
    }

    /** Lo que recibió un interesado posterior al commit. */
    public static class AvisosDePrueba {

        private final List<TurnoLiberado> recibidos = new CopyOnWriteArrayList<>();

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        void alLiberarse(TurnoLiberado aviso) {
            recibidos.add(aviso);
        }

        public List<TurnoLiberado> recibidos() {
            return recibidos;
        }
    }

    @Bean
    @Primary
    RelojDePrueba relojDePrueba() {
        return new RelojDePrueba();
    }

    @Bean
    AvisosDePrueba avisosDePrueba() {
        return new AvisosDePrueba();
    }
}
