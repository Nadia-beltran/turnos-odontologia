package ar.turnos.auth;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.ConsultorioRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Sesión: login, logout y usuario actual (US-003). */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 200) String password) {
    }

    private final LoginService login;
    private final UsuarioRepository usuarios;
    private final ConsultorioRepository consultorios;
    private final JdbcTemplate jdbc;
    private final SessionAuthenticationStrategy sesionStrategy;
    private final SecurityContextRepository contextRepository;

    AuthController(LoginService login, UsuarioRepository usuarios, ConsultorioRepository consultorios,
            JdbcTemplate jdbc, SessionAuthenticationStrategy sesionStrategy, SecurityContextRepository contextRepository) {
        this.login = login;
        this.usuarios = usuarios;
        this.consultorios = consultorios;
        this.jdbc = jdbc;
        this.sesionStrategy = sesionStrategy;
        this.contextRepository = contextRepository;
    }

    @PostMapping("/login")
    ResponseEntity<?> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request,
            HttpServletResponse response) {
        Usuario u = login.autenticar(body.email(), body.password());
        if (u == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Email o contraseña incorrectos."));
        }
        UsuarioSesion principal = new UsuarioSesion(u.getId(), u.getConsultorioId(), u.getRol(), u.getEmail());
        Authentication auth = UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + u.getRol().name())));
        sesionStrategy.onAuthentication(auth, request, response); // cambia el id de sesión y rota el CSRF
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        return ResponseEntity.ok(UsuarioActualResponse.de(u, consultorioDe(u)));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response, Authentication auth) {
        new SecurityContextLogoutHandler().logout(request, response, auth);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    ResponseEntity<?> me(@AuthenticationPrincipal UsuarioSesion sesion) {
        if (sesion.consultorioId() == null) {
            return adminActual(sesion.usuarioId());
        }
        Optional<Usuario> usuario = usuarios.findById(sesion.usuarioId());
        if (usuario.isEmpty()) {
            return sinSesion();
        }
        return ResponseEntity.ok(UsuarioActualResponse.de(usuario.get(), consultorioDe(usuario.get())));
    }

    /** El ADMIN_SAAS no tiene consultorio, así que no pasa por el filtro de tenant: se lee por JDBC (design D2). */
    private ResponseEntity<?> adminActual(UUID id) {
        return jdbc.query("select nombre, email, email_verificado from usuario where id = ? and activo",
                rs -> rs.next()
                        ? ResponseEntity.ok(new UsuarioActualResponse(id, rs.getString("nombre"), rs.getString("email"),
                                Rol.ADMIN_SAAS, rs.getBoolean("email_verificado"), null))
                        : sinSesion(),
                id);
    }

    private Consultorio consultorioDe(Usuario u) {
        return u.getConsultorioId() == null ? null : consultorios.findById(u.getConsultorioId()).orElse(null);
    }

    private static ResponseEntity<ProblemDetail> sinSesion() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Se requiere iniciar sesión."));
    }
}
