package ar.turnos.consultorio;

import java.util.UUID;

/**
 * Se publica de forma síncrona dentro de la transacción del alta y del contexto del consultorio (C-06 D6).
 * C-08 lo escucha con un {@code @EventListener} para crear prestaciones sugeridas y horario por defecto;
 * si el listener falla, se revierte el alta completa (RN-AU-01).
 */
public record ConsultorioRegistrado(UUID consultorioId) {
}
