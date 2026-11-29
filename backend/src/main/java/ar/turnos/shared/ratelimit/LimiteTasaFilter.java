package ar.turnos.shared.ratelimit;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import ar.turnos.shared.web.ProblemResponses;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Límite de requests por IP sobre las rutas que cumplan el matcher (KB 08 §Seguridad; C-06 D9 y C-14 D8). Cada instancia tiene sus propios baldes. En memoria: se pierde al reiniciar
 * y no se comparte entre instancias (v1 corre una sola). Responde 429 antes de procesar el pedido.
 */
public class LimiteTasaFilter extends OncePerRequestFilter {

    /** Por encima de esta cantidad de IPs se descartan los baldes llenos (sin actividad reciente). */
    private static final int MAX_BALDES = 10_000;

    private final RequestMatcher matcher;
    private final long capacidad;
    private final Duration ventana;
    private final ConcurrentHashMap<String, Bucket> baldes = new ConcurrentHashMap<>();

    public LimiteTasaFilter(RequestMatcher matcher, long capacidad, Duration ventana) {
        this.matcher = matcher;
        this.capacidad = capacidad;
        this.ventana = ventana;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !matcher.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (baldes.size() > MAX_BALDES) {
            baldes.values().removeIf(b -> b.getAvailableTokens() >= capacidad);
        }
        // shortcut: IP directa del socket; detrás de un proxy es la del proxy, hasta que C-03 configure las cabeceras reenviadas.
        Bucket balde = baldes.computeIfAbsent(request.getRemoteAddr(), ip -> Bucket.builder()
                .addLimit(Bandwidth.builder().capacity(capacidad).refillIntervally(capacidad, ventana).build())
                .build());
        if (balde.tryConsume(1)) {
            chain.doFilter(request, response);
        } else {
            ProblemResponses.write(request, response, HttpStatus.TOO_MANY_REQUESTS,
                    "Demasiados pedidos. Probá de nuevo en unos minutos.");
        }
    }
}
