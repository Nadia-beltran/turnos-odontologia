package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import ar.turnos.shared.AbstractIntegrationTest;
import ar.turnos.shared.tenancy.TenantContext;

/** Spec user-session: contexto de consultorio desde la sesión, actor de auditoría y autorización por rol. */
@AutoConfigureMockMvc
class ContextoSesionIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private UUID consultorio() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                id, "ctx-" + id.toString().substring(0, 8));
        return id;
    }

    private UsuarioSesion usuario(UUID consultorio, Rol rol) {
        UUID id = UUID.randomUUID();
        String email = id + "@example.com";
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol) values (?, ?, ?, 'x', 'Ana Ficticia', ?)",
                id, consultorio, email, rol.name());
        return new UsuarioSesion(id, consultorio, rol, email);
    }

    private static UsernamePasswordAuthenticationToken auth(UsuarioSesion u) {
        return UsernamePasswordAuthenticationToken.authenticated(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + u.rol().name())));
    }

    @Test
    void consultorioAjenoEnElCuerpoSeIgnora() throws Exception {
        UUID a = consultorio();
        UUID b = consultorio();
        UsuarioSesion odontologoA = usuario(a, Rol.ODONTOLOGO);
        String valor = "dato-" + UUID.randomUUID();

        mvc.perform(post("/api/prueba/datos").with(authentication(auth(odontologoA))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valor\":\"" + valor + "\",\"consultorioId\":\"" + b + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consultorio").value(a.toString()));

        assertThat(jdbc.queryForObject("select consultorio_id from prueba_tenant where valor = ?", UUID.class, valor))
                .isEqualTo(a);
        assertThat(jdbc.queryForObject("select count(*) from prueba_tenant where consultorio_id = ?", Integer.class, b))
                .isZero();
    }

    @Test
    void elContextoNoSeHeredaEntreRequests() throws Exception {
        UUID a = consultorio();
        UsuarioSesion odontologoA = usuario(a, Rol.ODONTOLOGO);
        UsuarioSesion admin = usuario(null, Rol.ADMIN_SAAS);

        mvc.perform(get("/api/prueba/contexto").with(authentication(auth(odontologoA))))
                .andExpect(jsonPath("$.consultorio").value(a.toString()));
        assertThat(TenantContext.actual()).isEmpty();

        mvc.perform(get("/api/prueba/contexto").with(authentication(auth(admin))))
                .andExpect(jsonPath("$.consultorio").value(""));
        assertThat(TenantContext.actual()).isEmpty();
    }

    @Test
    void elAdministradorSinConsultorioNoLeeDatosDeNegocio() throws Exception {
        UUID a = consultorio();
        String valor = "secreto-" + UUID.randomUUID();
        jdbc.update("insert into prueba_tenant (id, consultorio_id, valor) values (?, ?, ?)", UUID.randomUUID(), a, valor);
        UsuarioSesion admin = usuario(null, Rol.ADMIN_SAAS);

        mvc.perform(get("/api/prueba/datos").with(authentication(auth(admin))))
                .andExpect(status().is5xxServerError())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(valor))));
    }

    @Test
    void conSesionElActorEsElUsuario() throws Exception {
        UUID a = consultorio();
        UsuarioSesion odontologoA = usuario(a, Rol.ODONTOLOGO);

        mvc.perform(post("/api/prueba/auditar").with(authentication(auth(odontologoA))).with(csrf()))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForObject(
                "select count(*) from auditoria where accion = 'PRUEBA_ACCION' and actor_tipo = 'USUARIO' and usuario_id = ?",
                Integer.class, odontologoA.usuarioId())).isEqualTo(1);
    }

    @Test
    void sinSesionElActorEsElSistema() {
        assertThat(new ActorSesionProvider().actual()).isEqualTo(ar.turnos.auditoria.ActorAuditoria.SISTEMA);
    }

    @Test
    void rolNoPermitidoResponde403YPermitidoEjecuta() throws Exception {
        UUID a = consultorio();
        mvc.perform(get("/api/prueba/solo-odontologo").with(authentication(auth(usuario(a, Rol.RECEPCION)))))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get("/api/prueba/solo-odontologo").with(authentication(auth(usuario(a, Rol.ODONTOLOGO)))))
                .andExpect(status().isOk());
    }
}
