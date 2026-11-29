package ar.turnos.auth;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import ar.turnos.shared.ratelimit.LimiteTasaFilter;
import ar.turnos.shared.security.SecurityConfig.SecurityExtension;

@Configuration(proxyBeanMethods = false)
class AuthConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Los filtros no son beans: así Boot no los registra además en la cadena de servlets. */
    @Bean
    SecurityExtension filtrosDeAuth(@Value("${app.auth.limite-tasa.capacidad}") long capacidad,
            @Value("${app.auth.limite-tasa.ventana}") Duration ventana) {
        // Solo POST: GET /api/auth/me no recibe credenciales y el guard del panel lo llama en cada navegación.
        return http -> http
                .addFilterBefore(new LimiteTasaFilter(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/auth/**"), capacidad, ventana), CsrfFilter.class)
                .addFilterAfter(new TenantSesionFilter(), AuthorizationFilter.class);
    }
}
