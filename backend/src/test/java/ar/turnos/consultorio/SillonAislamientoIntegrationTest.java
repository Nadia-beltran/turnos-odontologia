package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;
import ar.turnos.shared.tenancy.BaseTenantEntity;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tenancy.TenantContextAusenteException;
import ar.turnos.shared.tenancy.TenantViolationException;

/** Spec user-session "Usuarios y sillones aislados por consultorio" para {@link Sillon}. */
class SillonAislamientoIntegrationTest extends AbstractTenantIsolationTest {

    private UUID insertar(UUID consultorio) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into sillon (id, consultorio_id) values (?, ?)", id, consultorio);
        return id;
    }

    private List<Sillon> listar() {
        return em.createQuery("select s from Sillon s", Sillon.class).getResultList();
    }

    @Test
    void listadoPropio() {
        UUID a = insertar(consultorioA());
        UUID b = insertar(consultorioB());
        List<Sillon> vistos = comoConsultorio(consultorioA(), this::listar);
        assertThat(vistos).extracting(Sillon::getId).contains(a).doesNotContain(b);
        assertThat(vistos).allMatch(s -> consultorioA().equals(s.getConsultorioId()));
    }

    @Test
    void sillonAjenoPorIdNoSeEncuentra() {
        UUID idB = insertar(consultorioB());
        assertThat(comoConsultorio(consultorioA(), () -> em.find(Sillon.class, idB))).isNull();
        assertThat(comoConsultorio(consultorioB(), () -> em.find(Sillon.class, idB))).isNotNull();
    }

    @Test
    void altaEnElContextoDeA() {
        Sillon s = new Sillon("Sillón 1");
        comoConsultorio(consultorioA(), () -> {
            em.persist(s);
            return null;
        });
        assertThat(jdbc.queryForObject("select consultorio_id from sillon where id = ?", UUID.class, s.getId()))
                .isEqualTo(consultorioA());
    }

    @Test
    void altaConConsultorioAjenoFalla() throws Exception {
        Sillon s = new Sillon("Sillón 1");
        var campo = BaseTenantEntity.class.getDeclaredField("consultorioId");
        campo.setAccessible(true);
        campo.set(s, consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.persist(s);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void modificacionAjenaFalla() {
        UUID id = insertar(consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioB(), () -> {
            Sillon s = em.find(Sillon.class, id);
            TenantContext.ejecutarCon(consultorioA(), () -> {
                s.renombrar("Ajeno");
                em.flush();
            });
            return null;
        })).isInstanceOf(TenantViolationException.class);
        assertThat(jdbc.queryForObject("select nombre from sillon where id = ?", String.class, id)).isEqualTo("Sillón 1");
    }

    @Test
    void consultaSinContextoFalla() {
        assertThatThrownBy(() -> tx.execute(status -> listar())).isInstanceOf(TenantContextAusenteException.class);
    }
}
