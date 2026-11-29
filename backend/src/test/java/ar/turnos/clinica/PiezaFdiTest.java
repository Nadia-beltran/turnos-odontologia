package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PiezaFdiTest {

    @Test
    void los32PermanentesYLos20TemporariosSeAceptan() {
        int permanentes = 0;
        int temporarias = 0;
        for (int c = 1; c <= 99; c++) {
            if (PiezaFdi.esValida(c)) {
                if (new PiezaFdi(c).esPermanente()) {
                    permanentes++;
                } else {
                    temporarias++;
                }
            }
        }
        assertThat(permanentes).isEqualTo(32);
        assertThat(temporarias).isEqualTo(20);
    }

    @Test
    void clasificaPermanenteYTemporaria() {
        assertThat(new PiezaFdi(48).esPermanente()).isTrue();
        assertThat(new PiezaFdi(51).esTemporaria()).isTrue();
        assertThat(new PiezaFdi(85).esTemporaria()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 10, 19, 20, 29, 30, 39, 40, 49, 50, 56, 86, 99, -11 })
    void codigosInexistentesSeRechazan(int codigo) {
        assertThatThrownBy(() -> new PiezaFdi(codigo)).isInstanceOf(PiezaFdiInvalidaException.class);
    }
}
