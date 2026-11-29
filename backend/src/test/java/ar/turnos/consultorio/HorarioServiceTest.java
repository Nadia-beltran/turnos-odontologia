package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Validación pura de franjas (design D3): intervalos semiabiertos por día. */
class HorarioServiceTest {

    private static FranjaRequest f(int dia, String inicio, String fin) {
        return new FranjaRequest(dia, LocalTime.parse(inicio), LocalTime.parse(fin));
    }

    @Test
    void franjasSuperpuestasSeRechazan() {
        assertThatThrownBy(() -> HorarioService.validar(List.of(f(2, "09:00", "13:00"), f(2, "12:00", "16:00"))))
                .isInstanceOf(ConfiguracionInvalidaException.class);
        // una contenida dentro de otra, enviadas en desorden
        assertThatThrownBy(() -> HorarioService.validar(List.of(f(3, "10:00", "11:00"), f(3, "09:00", "18:00"))))
                .isInstanceOf(ConfiguracionInvalidaException.class);
    }

    @Test
    void franjasContiguasSeAceptan() {
        assertThatCode(() -> HorarioService.validar(List.of(f(2, "13:00", "17:00"), f(2, "09:00", "13:00"))))
                .doesNotThrowAnyException();
    }

    @Test
    void finAnteriorOIgualAlInicioSeRechaza() {
        assertThatThrownBy(() -> HorarioService.validar(List.of(f(1, "18:00", "09:00"))))
                .isInstanceOf(ConfiguracionInvalidaException.class);
        assertThatThrownBy(() -> HorarioService.validar(List.of(f(1, "09:00", "09:00"))))
                .isInstanceOf(ConfiguracionInvalidaException.class);
    }

    @Test
    void mismoHorarioEnDiasDistintosSeAcepta() {
        assertThatCode(() -> HorarioService.validar(List.of(f(1, "09:00", "18:00"), f(2, "09:00", "18:00"))))
                .doesNotThrowAnyException();
    }

    @Test
    void listaVaciaSeAcepta() {
        assertThatCode(() -> HorarioService.validar(List.of())).doesNotThrowAnyException();
    }
}
