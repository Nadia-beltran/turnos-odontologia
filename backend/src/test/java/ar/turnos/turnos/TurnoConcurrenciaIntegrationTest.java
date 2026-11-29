package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import ar.turnos.shared.tenancy.TenantContext;

/** Spec "Altas concurrentes por el mismo horario": exactamente una se confirma, 20 veces seguidas. */
class TurnoConcurrenciaIntegrationTest extends AbstractTurnosTest {

    @Test
    void dosHilosPorElMismoHorarioConfirmaUnoSolo() throws Exception {
        UUID otroPaciente = paciente(a.consultorio(), "22222222");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 20; i++) {
                Instant inicio = z("00:00").plus(i, ChronoUnit.HOURS);
                CountDownLatch largada = new CountDownLatch(1);
                List<Future<Object>> resultados = new ArrayList<>();
                for (UUID paciente : List.of(a.paciente(), otroPaciente)) {
                    resultados.add(pool.submit(() -> {
                        largada.await();
                        try {
                            return TenantContext.ejecutarCon(a.consultorio(),
                                    () -> turnos.crear(paciente, a.consulta(), inicio, OrigenTurno.ONLINE, false));
                        } catch (RuntimeException e) {
                            return e;
                        }
                    }));
                }
                largada.countDown();

                long confirmados = 0;
                long ocupados = 0;
                for (Future<Object> r : resultados) {
                    Object v = r.get();
                    if (v instanceof Turno) {
                        confirmados++;
                    } else if (v instanceof HorarioOcupadoException) {
                        ocupados++;
                    }
                }
                assertThat(confirmados).as("iteración %d: confirmados", i).isEqualTo(1);
                assertThat(ocupados).as("iteración %d: horario ocupado", i).isEqualTo(1);
                assertThat(jdbc.queryForObject("select count(*) from turno where sillon_id = ? and inicio = ?", Integer.class,
                        a.sillon(), java.sql.Timestamp.from(inicio))).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
