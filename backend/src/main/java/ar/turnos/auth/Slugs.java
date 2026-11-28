package ar.turnos.auth;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Locale;

/** Slug del consultorio (RN-AU-07): minúsculas, sin acentos, solo letras, números y guiones, de 3 a 60 caracteres. */
final class Slugs {

    static final int MAX = 60;
    private static final int MIN = 3;
    private static final String ALFABETO = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Slugs() {
    }

    static String desde(String nombre) {
        String sinAcentos = Normalizer.normalize(nombre, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        String slug = sinAcentos.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (slug.length() > MAX) {
            slug = slug.substring(0, MAX).replaceAll("-+$", "");
        }
        return slug.length() < MIN ? "consultorio" : slug;
    }

    /** Variante para un slug ya tomado: recorta la base para que, con el sufijo, no pase de {@link #MAX}. */
    static String conSufijo(String slug) {
        StringBuilder sufijo = new StringBuilder("-");
        for (int i = 0; i < 5; i++) {
            sufijo.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
        }
        String base = slug.length() + sufijo.length() > MAX ? slug.substring(0, MAX - sufijo.length()) : slug;
        return base.replaceAll("-+$", "") + sufijo;
    }
}
