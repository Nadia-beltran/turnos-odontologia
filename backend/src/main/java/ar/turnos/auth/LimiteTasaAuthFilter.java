package ar.turnos.auth;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import ar.turnos.shared.web.ProblemResponses;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Límite de requests por IP en {@code /api/auth/**} (KB 08 §Seguridad; design D9). En memoria: se pierde al reiniciar
 * y no se comparte entre instancias (v1 corre una sola). Responde 429 antes de procesar el pedido.
 */
public class LimiteTasaAuthFilter extends OncePerRequestFilter {

    /** Por encima de esta cantidad de IPs se descartan los baldes llenos (sin actividad reciente). */
    private static final int MAX_BALDES = 10_000;

    private final long capacidad;
    private final Duration ventana;
    private final ConcurrentHashMap<String, Bucket> baldes = new ConcurrentHashMap<>();

    public LimiteTasaAuthFilter(long capacidad, Duration ventana) {
        this.capacidad = capacidad;
        this.ventana = ventana;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/auth/");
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
                    "Demasiados intentos. Probá de nuevo en unos minutos.");
        }
    }
}
