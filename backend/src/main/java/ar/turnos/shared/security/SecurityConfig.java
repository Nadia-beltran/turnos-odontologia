package ar.turnos.shared.security;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.DeferredCsrfToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import ar.turnos.shared.ratelimit.LimiteTasaFilter;
import ar.turnos.shared.web.ProblemResponses;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Seguridad (C-01 D8 y C-06 D5): toda ruta requiere sesión salvo las 5 rutas públicas de autenticación; sin form login
 * ni HTTP Basic; sesión en servidor (Spring Session JDBC) y CSRF para SPA con la cookie {@code XSRF-TOKEN}.
 * Los rechazos responden en formato Problem Details (spec api-errors).
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    /** Únicas rutas públicas sin sesión (C-03 D3; C-14 suma la API pública por slug). Cualquier otra ruta sigue cerrada. */
    static final String[] RUTAS_PUBLICAS_SIN_SESION = {
            "/api/health", "/api/internal/tick", "/api/internal/cookie-probe", "/api/public/**" };

    /**
     * Cadena de las rutas sin sesión: no crea ni lee sesión, no usa CSRF (no hay cookies de
     * sesión que proteger) y el tick se autentica con su propio secreto en el controller.
     * Va primero y con {@code securityMatcher}: la cadena de abajo no tiene matcher y captura todo lo demás.
     */
    @Bean
    @Order(1)
    SecurityFilterChain publicSecurity(HttpSecurity http,
            @Value("${app.public.limite-tasa.reservas.capacidad}") long capacidadReservas,
            @Value("${app.public.limite-tasa.reservas.ventana}") Duration ventanaReservas,
            @Value("${app.public.limite-tasa.consultas.capacidad}") long capacidadConsultas,
            @Value("${app.public.limite-tasa.consultas.ventana}") Duration ventanaConsultas,
            @Value("${app.public.limite-tasa.inscripciones.capacidad}") long capacidadInscripciones,
            @Value("${app.public.limite-tasa.inscripciones.ventana}") Duration ventanaInscripciones) throws Exception {
        PathPatternRequestMatcher.Builder rutas = PathPatternRequestMatcher.withDefaults();
        http
                .securityMatcher(RUTAS_PUBLICAS_SIN_SESION)
                // C-14 D8 / RN-SG-05: reservas y consultas públicas con cupos separados por IP
                .addFilterBefore(new LimiteTasaFilter(rutas.matcher(HttpMethod.POST, "/api/public/c/*/reservas"),
                        capacidadReservas, ventanaReservas), AuthorizationFilter.class)
                // C-17 P9: la inscripción en lista de espera tiene su propio cupo, aparte del de reservas y consultas
                .addFilterBefore(new LimiteTasaFilter(rutas.matcher(HttpMethod.POST, "/api/public/c/*/lista-espera"),
                        capacidadInscripciones, ventanaInscripciones), AuthorizationFilter.class)
                .addFilterBefore(new LimiteTasaFilter(rutas.matcher(HttpMethod.GET, "/api/public/**"),
                        capacidadConsultas, ventanaConsultas), AuthorizationFilter.class)
                // C-15: confirmar, cancelar y reprogramar por token usan el cupo de consultas (su propio balde por IP)
                .addFilterBefore(new LimiteTasaFilter(rutas.matcher(HttpMethod.POST, "/api/public/turnos/*/*"),
                        capacidadConsultas, ventanaConsultas), AuthorizationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .securityContext(c -> c.requireExplicitSave(true))
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .anonymous(Customizer.withDefaults());
        return http.build();
    }

    /** Rutas de {@code /api/auth} accesibles sin sesión. El resto de la API exige autenticación. */
    private static final String[] RUTAS_PUBLICAS = { "/api/auth/registro", "/api/auth/login",
            "/api/auth/verificar-email", "/api/auth/recuperar", "/api/auth/restablecer" };

    @Bean
    @Order(2)
    SecurityFilterChain apiSecurity(HttpSecurity http, SecurityContextRepository contextRepository,
            CookieCsrfTokenRepository csrfRepository, ObjectProvider<SecurityExtension> extensiones) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, RUTAS_PUBLICAS).permitAll()
                        .anyRequest().authenticated())
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .securityContext(sc -> sc.securityContextRepository(contextRepository))
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfRepository))
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, e) -> ProblemResponses.write(
                                request, response, HttpStatus.UNAUTHORIZED, "Se requiere iniciar sesión."))
                        .accessDeniedHandler((request, response, e) -> ProblemResponses.write(
                                request, response, HttpStatus.FORBIDDEN, "No tenés permiso para esta acción.")));
        for (SecurityExtension extension : extensiones.orderedStream().toList()) {
            extension.aplicar(http);
        }
        return http.build();
    }

    /** Punto de enganche para que {@code auth} sume sus filtros sin que esta clase dependa de él. */
    public interface SecurityExtension {

        void aplicar(HttpSecurity http) throws Exception;
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    CookieCsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    /** Al iniciar sesión: cambia el id de sesión y rota el token CSRF (spec user-session). */
    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy(CookieCsrfTokenRepository csrfRepository) {
        return new CompositeSessionAuthenticationStrategy(List.of(
                new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(csrfRepository)));
    }

    /**
     * El handler SPA no carga el token diferido: sin este filtro la cookie {@code XSRF-TOKEN} no sale hasta que alguien
     * lo lea, y el frontend la necesita desde la primera respuesta, incluida la 401 de {@code /me} (design D5).
     */
    static final class CsrfCookieFilter extends OncePerRequestFilter {

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (request.getAttribute(DeferredCsrfToken.class.getName()) instanceof DeferredCsrfToken diferido) {
                diferido.get().getToken();
            }
            chain.doFilter(request, response);
        }
    }
}
