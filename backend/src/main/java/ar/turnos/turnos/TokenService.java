package ar.turnos.turnos;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.auth.TokenCuentaService;
import ar.turnos.shared.persistence.Restricciones;
import ar.turnos.shared.tenancy.TenantContext;

/**
 * Tokens de gestión del turno (design D5). El token en claro solo existe como valor de retorno de {@link #emitir}:
 * no se guarda, no se loguea y no va a {@code auditoria}.
 */
@Service
public class TokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String UNICO_VIGENTE = "token_gestion_vigente_idx";

    /** Turno y consultorio a los que apunta un token vigente; el llamador sigue con {@code TenantContext.ejecutarCon}. */
    public record TokenResuelto(UUID turnoId, UUID consultorioId) {
    }

    private final TokenGestionRepository tokens;
    private final TurnoRepository turnos;
    private final Clock clock;

    TokenService(TokenGestionRepository tokens, TurnoRepository turnos, Clock clock) {
        this.tokens = tokens;
        this.turnos = turnos;
        this.clock = clock;
    }

    /**
     * @return el token en claro, para armar el link; vence en el inicio del turno
     * @throws TurnoNoEncontradoException si el turno no existe o es de otro consultorio
     * @throws TokenVigenteExistenteException si el turno ya tiene un token sin revocar
     */
    @Transactional
    public String emitir(UUID turnoId) {
        Turno turno = turnos.findById(turnoId).orElseThrow(TurnoNoEncontradoException::new);
        byte[] bytes = new byte[32]; // 256 bits
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        try {
            tokens.saveAndFlush(new TokenGestion(turno.getId(), TokenCuentaService.hash(token), turno.getInicio()));
        } catch (DataIntegrityViolationException e) {
            if (Restricciones.viola(e, Restricciones.UNICA, UNICO_VIGENTE)) {
                throw new TokenVigenteExistenteException();
            }
            throw e;
        }
        return token;
    }

    /** Sin token vigente no hace nada. @throws TurnoNoEncontradoException si el turno no existe o es ajeno */
    @Transactional
    public void revocar(UUID turnoId) {
        turnos.findById(turnoId).orElseThrow(TurnoNoEncontradoException::new);
        tokens.revocarVigente(turnoId, clock.instant());
    }

    /**
     * Busca por hash sin consultorio en el contexto, porque todavía no se conoce (RN-MT-02): único modo sistema de C-10.
     *
     * @throws TokenGestionInvalidoException inexistente, revocado o vencido (desde el inicio del turno)
     */
    public TokenResuelto resolver(String token) {
        TokenGestion t = TenantContext.comoSistema(() -> tokens.findByTokenHash(TokenCuentaService.hash(token)))
                .orElseThrow(() -> new TokenGestionInvalidoException(TokenGestionInvalidoException.Motivo.INEXISTENTE));
        if (t.getRevocadoAt() != null) {
            throw new TokenGestionInvalidoException(TokenGestionInvalidoException.Motivo.REVOCADO, t.getConsultorioId());
        }
        Instant ahora = clock.instant();
        if (!ahora.isBefore(t.getExpiraAt())) {
            throw new TokenGestionInvalidoException(TokenGestionInvalidoException.Motivo.VENCIDO, t.getConsultorioId());
        }
        return new TokenResuelto(t.getTurnoId(), t.getConsultorioId());
    }
}
