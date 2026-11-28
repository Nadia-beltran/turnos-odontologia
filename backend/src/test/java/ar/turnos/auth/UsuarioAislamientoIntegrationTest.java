package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tenancy.TenantContextAusenteException;
import ar.turnos.shared.tenancy.TenantViolationException;

/** Spec user-session "Usuarios y sillones aislados por consultorio" para {@link Usuario}. */
class UsuarioAislamientoIntegrationTest extends AbstractTenantIsolationTest {

    private UUID insertar(UUID consultorio, Rol rol) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol) values (?, ?, ?, 'x', 'Ana Ficticia', ?)",
                id, consultorio, id + "@example.com", rol.name());
        return id;
    }

    private List<Usuario> listar() {
        return em.createQuery("select u from Usuario u", Usuario.class).getResultList();
    }

    @Test
    void listadoPropioSinAdminSaas() {
        UUID a = insertar(consultorioA(), Rol.ODONTOLOGO);
        UUID b = insertar(consultorioB(), Rol.ODONTOLOGO);
        UUID admin = insertar(null, Rol.ADMIN_SAAS);

        List<Usuario> vistos = comoConsultorio(consultorioA(), this::listar);

        assertThat(vistos).extracting(Usuario::getId).contains(a).doesNotContain(b, admin);
        assertThat(vistos).allMatch(u -> consultorioA().equals(u.getConsultorioId()));
    }

    @Test
    void busquedaPorIdAjenoNoLoEncuentra() {
        UUID idB = insertar(consultorioB(), Rol.ODONTOLOGO);
        assertThat(comoConsultorio(consultorioA(), () -> em.find(Usuario.class, idB))).isNull();
        assertThat(comoConsultorio(consultorioB(), () -> em.find(Usuario.class, idB))).isNotNull();
    }

    @Test
    void altaEnElContextoDeA() {
        Usuario u = new Usuario(consultorioA(), UUID.randomUUID() + "@example.com", "hash", "Ana Ficticia", Rol.ODONTOLOGO);
        comoConsultorio(consultorioA(), () -> {
            em.persist(u);
            return null;
        });
        assertThat(jdbc.queryForObject("select consultorio_id from usuario where id = ?", UUID.class, u.getId()))
                .isEqualTo(consultorioA());
    }

    @Test
    void altaConConsultorioAjenoFalla() {
        String email = UUID.randomUUID() + "@example.com";
        Usuario u = new Usuario(consultorioB(), email, "hash", "Ana Ficticia", Rol.ODONTOLOGO);
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.persist(u);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
        assertThat(jdbc.queryForObject("select count(*) from usuario where email = ?", Integer.class, email)).isZero();
    }

    @Test
    void altaSinConsultorioSoloParaAdminSaas() {
        Usuario noAdmin = new Usuario(null, UUID.randomUUID() + "@example.com", "hash", "Ana Ficticia", Rol.ODONTOLOGO);
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.persist(noAdmin);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);

        Usuario admin = new Usuario(null, UUID.randomUUID() + "@example.com", "hash", "Admin Ficticio", Rol.ADMIN_SAAS);
        comoConsultorio(consultorioA(), () -> {
            em.persist(admin);
            return null;
        });
        assertThat(jdbc.queryForObject("select count(*) from usuario where id = ? and consultorio_id is null",
                Integer.class, admin.getId())).isEqualTo(1);
    }

    @Test
    void modificacionAjenaFallaYLaFilaQuedaIgual() {
        UUID id = insertar(consultorioB(), Rol.ODONTOLOGO);
        assertThatThrownBy(() -> comoConsultorio(consultorioB(), () -> {
            Usuario u = em.find(Usuario.class, id);
            TenantContext.ejecutarCon(consultorioA(), () -> {
                u.cambiarPassword("otro-hash");
                em.flush();
            });
            return null;
        })).isInstanceOf(TenantViolationException.class);
        assertThat(jdbc.queryForObject("select password_hash from usuario where id = ?", String.class, id)).isEqualTo("x");
    }

    @Test
    void borradoRechazado() {
        UUID id = insertar(consultorioA(), Rol.ODONTOLOGO);
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.remove(em.find(Usuario.class, id));
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
        assertThat(jdbc.queryForObject("select count(*) from usuario where id = ?", Integer.class, id)).isEqualTo(1);
    }

    @Test
    void consultaSinContextoFalla() {
        assertThatThrownBy(() -> tx.execute(status -> listar())).isInstanceOf(TenantContextAusenteException.class);
    }
}
