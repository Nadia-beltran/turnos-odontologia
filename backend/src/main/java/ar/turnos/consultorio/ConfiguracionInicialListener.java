package ar.turnos.consultorio;

import java.time.LocalTime;
import java.util.List;

import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Siembra las prestaciones sugeridas y el horario por defecto al registrar un consultorio (design D7). Corre de forma
 * síncrona en la transacción y el contexto del alta: si falla, se revierte el alta completa (RN-AU-01).
 * La lista se repite a propósito en el backfill de V6.
 */
@Component
class ConfiguracionInicialListener {

    private record Sugerida(String nombre, int duracionMin) {
    }

    private static final List<Sugerida> SUGERIDAS = List.of(new Sugerida("Consulta", 30), new Sugerida("Limpieza", 45),
            new Sugerida("Arreglo/obturación", 45), new Sugerida("Extracción", 60), new Sugerida("Control", 20));

    private final PrestacionRepository prestaciones;
    private final HorarioAtencionRepository horarios;

    ConfiguracionInicialListener(PrestacionRepository prestaciones, HorarioAtencionRepository horarios) {
        this.prestaciones = prestaciones;
        this.horarios = horarios;
    }

    @EventListener
    @Order(0)
    void alRegistrar(ConsultorioRegistrado evento) {
        SUGERIDAS.forEach(s -> prestaciones.save(new Prestacion(s.nombre(), s.duracionMin(), true)));
        for (int dia = 1; dia <= 5; dia++) {
            horarios.save(new HorarioAtencion(dia, LocalTime.of(9, 0), LocalTime.of(18, 0)));
        }
    }
}
