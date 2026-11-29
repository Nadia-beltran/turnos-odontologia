package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ar.turnos.shared.tenancy.BaseTenantEntity;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tenancy.TenantContextAusenteException;
import ar.turnos.shared.tenancy.TenantViolationException;

/** Spec waitlist, "Datos de lista de espera aislados por consultorio": las tres entidades. */
class ListaEsperaAislamientoIntegrationTest extends AbstractListaEsperaTest {

    private UUID inscripcionA;
    private UUID inscripcionB;
    private UUID ofertaA;
    private UUID ofertaB;
    private UUID envioA;
    private UUID envioB;

    private void datos() {
        inscripcionA = inscripcion(a.consultorio(), a.paciente(), "2026-12-02", "2026-12-20");
        inscripcionB = inscripcion(b.consultorio(), b.paciente(), "2026-12-02", "2026-12-20");
        ofertaA = oferta(a, turno(a, a.paciente(), z("2026-12-03", "13:00"), "CANCELADO", false), z("2026-12-03", "13:00"), "ABIERTA",
                z("2026-12-03", "12:00"));
        ofertaB = oferta(b, turno(b, b.paciente(), z("2026-12-03", "13:00"), "CANCELADO", false), z("2026-12-03", "13:00"), "ABIERTA",
                z("2026-12-03", "12:00"));
        envioA = envio(a.consultorio(), ofertaA, inscripcionA);
        envioB = envio(b.consultorio(), ofertaB, inscripcionB);
    }

    @Test
    void listadoPropio() {
        datos();
        assertThat(comoConsultorio(a.consultorio(), () -> em.createQuery("select i.id from InscripcionEspera i", UUID.class).getResultList()))
                .contains(inscripcionA).doesNotContain(inscripcionB);
        assertThat(comoConsultorio(a.consultorio(), () -> em.createQuery("select o.id from OfertaHueco o", UUID.class).getResultList()))
                .contains(ofertaA).doesNotContain(ofertaB);
        assertThat(comoConsultorio(a.consultorio(), () -> em.createQuery("select e.id from OfertaEnvio e", UUID.class).getResultList()))
                .contains(envioA).doesNotContain(envioB);
    }

    @Test
    void busquedaPorIdAjeno() {
        datos();
        assertThat(comoConsultorio(a.consultorio(), () -> em.find(InscripcionEspera.class, inscripcionB))).isNull();
        assertThat(comoConsultorio(a.consultorio(), () -> em.find(OfertaHueco.class, ofertaB))).isNull();
        assertThat(comoConsultorio(a.consultorio(), () -> em.find(OfertaEnvio.class, envioB))).isNull();
        assertThat(comoConsultorio(b.consultorio(), () -> em.find(InscripcionEspera.class, inscripcionB))).isNotNull();
    }

    @Test
    void altaEnElContextoDeASeGuardaEnA() {
        UUID id = comoConsultorio(a.consultorio(), () -> {
            InscripcionEspera i = new InscripcionEspera(a.paciente(), null, LocalDate.parse("2026-12-02"), LocalDate.parse("2026-12-20"),
                    hash(UUID.randomUUID()));
            em.persist(i);
            em.flush();
            return i.getId();
        });
        assertThat(jdbc.queryForObject("select consultorio_id from inscripcion_espera where id = ?", UUID.class, id))
                .isEqualTo(a.consultorio());
    }

    @Test
    void altaConConsultorioAjenoFalla() throws Exception {
        InscripcionEspera i = new InscripcionEspera(a.paciente(), null, LocalDate.parse("2026-12-02"), LocalDate.parse("2026-12-20"),
                hash(UUID.randomUUID()));
        var campo = BaseTenantEntity.class.getDeclaredField("consultorioId");
        campo.setAccessible(true);
        campo.set(i, b.consultorio());

        assertThatThrownBy(() -> comoConsultorio(a.consultorio(), () -> {
            em.persist(i);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void modificacionAjenaFalla() {
        datos();
        assertThatThrownBy(() -> comoConsultorio(b.consultorio(), () -> {
            InscripcionEspera i = em.find(InscripcionEspera.class, inscripcionB);
            OfertaHueco o = em.find(OfertaHueco.class, ofertaB);
            TenantContext.ejecutarCon(a.consultorio(), () -> {
                i.cancelar();
                o.expirar();
                em.flush();
            });
            return null;
        })).isInstanceOf(TenantViolationException.class);
        assertThat(jdbc.queryForObject("select estado from inscripcion_espera where id = ?", String.class, inscripcionB)).isEqualTo("ACTIVA");
        assertThat(jdbc.queryForObject("select estado from oferta_hueco where id = ?", String.class, ofertaB)).isEqualTo("ABIERTA");
    }

    @Test
    void consultaSinContextoFalla() {
        for (String entidad : List.of("InscripcionEspera", "OfertaHueco", "OfertaEnvio")) {
            assertThatThrownBy(() -> tx.execute(status -> em.createQuery("select x from " + entidad + " x").getResultList()))
                    .isInstanceOf(TenantContextAusenteException.class);
        }
    }

    @Test
    void ofertaDeBNoApareceEnLasVencidasDeA() {
        datos();
        List<UUID> vencidas = comoConsultorio(a.consultorio(), () -> em.createQuery("select o.id from OfertaHueco o where o.expiraAt <= :t", UUID.class)
                .setParameter("t", Instant.parse("2026-12-04T00:00:00Z")).getResultList());
        assertThat(vencidas).containsExactly(ofertaA);
    }
}
