package ar.turnos.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Emite y consume tokens de cuenta (design D4). El token en claro nunca se guarda ni se loguea. */
@Service
public class TokenCuentaService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final TokenCuentaRepository repo;
    private final Clock clock;
    private final Duration venceVerificacion;
    private final Duration venceRecuperacion;

    TokenCuentaService(TokenCuentaRepository repo, Clock clock,
            @Value("${app.auth.verificacion-vence}") Duration venceVerificacion,
            @Value("${app.auth.recuperacion-vence}") Duration venceRecuperacion) {
        this.repo = repo;
        this.clock = clock;
        this.venceVerificacion = venceVerificacion;
        this.venceRecuperacion = venceRecuperacion;
    }

    /** SHA-256 en hexadecimal (64 caracteres). */
    public static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @return el token en claro, para armar el link; en la base queda solo su hash */
    @Transactional
    public String emitir(Usuario usuario, TipoToken tipo) {
        byte[] bytes = new byte[32]; // 256 bits
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Duration vence = tipo == TipoToken.VERIFICACION_EMAIL ? venceVerificacion : venceRecuperacion;
        repo.save(new TokenCuenta(usuario.getId(), usuario.getConsultorioId(), tipo, hash(token),
                clock.instant().plus(vence)));
        return token;
    }

    /** @throws TokenInvalidoException si no existe, ya se usó o venció */
    @Transactional
    public TokenConsumido consumir(String token, TipoToken tipo) {
        TokenCuenta t = repo.findByTokenHashAndTipo(hash(token), tipo)
                .filter(x -> x.getUsadoAt() == null)
                .orElseThrow(() -> new TokenInvalidoException(false));
        Instant ahora = clock.instant();
        if (!t.getExpiraAt().isAfter(ahora)) {
            throw new TokenInvalidoException(true);
        }
        if (repo.marcarUsado(t.getId(), ahora) != 1) {
            throw new TokenInvalidoException(false);
        }
        return new TokenConsumido(t.getUsuarioId(), t.getConsultorioId());
    }
}
