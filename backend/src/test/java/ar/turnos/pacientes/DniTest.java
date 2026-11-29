package ar.turnos.pacientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DniTest {

    @Test
    void quitaPuntosEspaciosYGuiones() {
        assertThat(Dni.normalizar("11.111.111")).isEqualTo("11111111");
        assertThat(Dni.normalizar(" 11 111-111 ")).isEqualTo("11111111");
    }

    @Test
    void largosLimite() {
        assertThat(Dni.normalizar("1000000")).isEqualTo("1000000");
        assertThat(Dni.normalizar("100000000")).isEqualTo("100000000");
        assertThatThrownBy(() -> Dni.normalizar("123456")).isInstanceOf(DniInvalidoException.class);
        assertThatThrownBy(() -> Dni.normalizar("1000000000")).isInstanceOf(DniInvalidoException.class);
    }

    @Test
    void letrasNoSeDescartan() {
        assertThatThrownBy(() -> Dni.normalizar("AB111111")).isInstanceOf(DniInvalidoException.class);
        assertThatThrownBy(() -> Dni.normalizar(null)).isInstanceOf(DniInvalidoException.class);
    }
}
