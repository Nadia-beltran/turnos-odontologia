package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Spec account-registration "Slug único derivado del nombre" (RN-AU-07). */
class SlugsTest {

    @Test
    void quitaAcentosYNormaliza() {
        assertThat(Slugs.desde("Consultorio Ñandú Sur")).isEqualTo("consultorio-nandu-sur");
    }

    @Test
    void nombreSinCaracteresUtilizablesDaUnSlugValido() {
        assertThat(Slugs.desde("**")).isEqualTo("consultorio");
        assertThat(Slugs.desde("ab")).hasSizeBetween(3, 60);
    }

    @Test
    void recortaA60YElSufijoNoLoPasa() {
        String largo = Slugs.desde("a".repeat(100));
        assertThat(largo).hasSize(60);

        String conSufijo = Slugs.conSufijo(largo);

        assertThat(conSufijo).hasSizeLessThanOrEqualTo(60).matches("[a-z0-9]+(-[a-z0-9]+)*").isNotEqualTo(largo);
    }

    @Test
    void sinGuionesSobrantesEnLosExtremos() {
        assertThat(Slugs.desde("  --Hola   Mundo--  ")).isEqualTo("hola-mundo");
    }
}
