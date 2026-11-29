package ar.turnos.listaespera;

import java.security.SecureRandom;
import java.util.Base64;

/** Tokens de baja y de oferta: 256 bits en Base64 URL; en la base solo el hash (RN-SG-01). */
final class TokensListaEspera {

    private static final SecureRandom RANDOM = new SecureRandom();

    private TokensListaEspera() {
    }

    static String nuevo() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
