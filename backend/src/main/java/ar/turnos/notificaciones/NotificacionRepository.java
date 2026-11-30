package ar.turnos.notificaciones;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificacionRepository extends JpaRepository<Notificacion, UUID> {

    /**
     * UPDATE condicional por estado: si el procesador tiene la fila bloqueada espera y la vuelve a evaluar, así que
     * una ya enviada no se toca (C-15 D8). El consultorio es condición explícita porque un UPDATE masivo no pasa
     * por el filtro de Hibernate.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Notificacion n set n.estado = :nuevo where n.turnoId = :turnoId and n.tipo = :tipo "
            + "and n.estado = :actual and n.consultorioId = :consultorioId")
    int cambiarEstadoDeTurno(@Param("turnoId") UUID turnoId, @Param("tipo") TipoNotificacion tipo,
            @Param("actual") EstadoNotificacion actual, @Param("nuevo") EstadoNotificacion nuevo,
            @Param("consultorioId") UUID consultorioId);
}
