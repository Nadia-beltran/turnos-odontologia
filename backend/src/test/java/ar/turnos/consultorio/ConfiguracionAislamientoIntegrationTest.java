package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;
import ar.turnos.shared.tenancy.BaseTenantEntity;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tenancy.TenantContextAusenteException;
import ar.turnos.shared.tenancy.TenantViolationException;

/** Aislamiento por consultorio de {@link Prestacion}, {@link HorarioAtencion} y {@link Bloqueo} (como Sillón). */
class ConfiguracionAislamientoIntegrationTest extends AbstractTenantIsolationTest {

    private UUID insertarPrestacion(UUID consultorio, String nombre) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into prestacion (id, consultorio_id, nombre, duracion_min) values (?, ?, ?, 30)", id, consultorio, nombre);
        return id;
    }

    private UUID insertarHorario(UUID consultorio) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, 1, '09:00', '18:00')",
                id, consultorio);
        return id;
    }

    private UUID insertarBloqueo(UUID consultorio) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into bloqueo (id, consultorio_id, inicio, fin, tipo) values (?, ?, '2026-12-25T03:00Z', '2026-12-26T03:00Z', 'FERIADO')",
                id, consultorio);
        return id;
    }

    private void forzarConsultorio(BaseTenantEntity e, UUID consultorio) throws Exception {
        var campo = BaseTenantEntity.class.getDeclaredField("consultorioId");
        campo.setAccessible(true);
        campo.set(e, consultorio);
    }

    // --- Prestacion ---

    @Test
    void prestacionListadoPropio() {
        UUID a = insertarPrestacion(consultorioA(), "Propia");
        UUID b = insertarPrestacion(consultorioB(), "Ajena");
        List<Prestacion> vistas = comoConsultorio(consultorioA(),
                () -> em.createQuery("select p from Prestacion p", Prestacion.class).getResultList());
        assertThat(vistas).extracting(Prestacion::getId).contains(a).doesNotContain(b);
        assertThat(vistas).allMatch(p -> consultorioA().equals(p.getConsultorioId()));
    }

    @Test
    void prestacionAjenaPorIdNoSeEncuentra() {
        UUID idB = insertarPrestacion(consultorioB(), "Ajena");
        assertThat(comoConsultorio(consultorioA(), () -> em.find(Prestacion.class, idB))).isNull();
        assertThat(comoConsultorio(consultorioB(), () -> em.find(Prestacion.class, idB))).isNotNull();
    }

    @Test
    void prestacionAltaEnElContextoDeA() {
        Prestacion p = new Prestacion("Blanqueamiento", 90, false);
        comoConsultorio(consultorioA(), () -> {
            em.persist(p);
            return null;
        });
        assertThat(jdbc.queryForMap("select consultorio_id, activa, reservable_online from prestacion where id = ?", p.getId()))
                .containsEntry("consultorio_id", consultorioA()).containsEntry("activa", true)
                .containsEntry("reservable_online", false);
    }

    @Test
    void prestacionAltaConConsultorioAjenoFalla() throws Exception {
        Prestacion p = new Prestacion("Ajena", 30, true);
        forzarConsultorio(p, consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.persist(p);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void prestacionModificacionAjenaFalla() {
        UUID id = insertarPrestacion(consultorioB(), "Original");
        assertThatThrownBy(() -> comoConsultorio(consultorioB(), () -> {
            Prestacion p = em.find(Prestacion.class, id);
            TenantContext.ejecutarCon(consultorioA(), () -> {
                p.actualizar("Ajeno", 30, true, true);
                em.flush();
            });
            return null;
        })).isInstanceOf(TenantViolationException.class);
        assertThat(jdbc.queryForObject("select nombre from prestacion where id = ?", String.class, id)).isEqualTo("Original");
    }

    @Test
    void prestacionSinContextoFalla() {
        assertThatThrownBy(() -> tx.execute(s -> em.createQuery("select p from Prestacion p", Prestacion.class).getResultList()))
                .isInstanceOf(TenantContextAusenteException.class);
    }

    // --- HorarioAtencion ---

    @Test
    void horarioListadoPropioYAjenoPorId() {
        UUID a = insertarHorario(consultorioA());
        UUID b = insertarHorario(consultorioB());
        List<HorarioAtencion> vistos = comoConsultorio(consultorioA(),
                () -> em.createQuery("select h from HorarioAtencion h", HorarioAtencion.class).getResultList());
        assertThat(vistos).extracting(HorarioAtencion::getId).contains(a).doesNotContain(b);
        assertThat(comoConsultorio(consultorioA(), () -> em.find(HorarioAtencion.class, b))).isNull();
    }

    @Test
    void horarioAltaEnElContextoDeA() {
        HorarioAtencion h = new HorarioAtencion(2, LocalTime.of(9, 0), LocalTime.of(13, 0));
        comoConsultorio(consultorioA(), () -> {
            em.persist(h);
            return null;
        });
        assertThat(jdbc.queryForObject("select consultorio_id from horario_atencion where id = ?", UUID.class, h.getId()))
                .isEqualTo(consultorioA());
        assertThat(h.getDiaSemana()).isEqualTo(2);
        assertThat(h.getHoraFin()).isEqualTo(LocalTime.of(13, 0));
    }

    @Test
    void horarioAltaConConsultorioAjenoFalla() throws Exception {
        HorarioAtencion h = new HorarioAtencion(1, LocalTime.of(9, 0), LocalTime.of(10, 0));
        forzarConsultorio(h, consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.persist(h);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void horarioBorradoAjenoFalla() {
        UUID id = insertarHorario(consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioB(), () -> {
            HorarioAtencion h = em.find(HorarioAtencion.class, id);
            TenantContext.ejecutarCon(consultorioA(), () -> {
                em.remove(h);
                em.flush();
            });
            return null;
        })).isInstanceOf(TenantViolationException.class);
        assertThat(jdbc.queryForObject("select count(*) from horario_atencion where id = ?", Integer.class, id)).isEqualTo(1);
    }

    // --- Bloqueo ---

    @Test
    void bloqueoListadoPropioYAjenoPorId() {
        UUID a = insertarBloqueo(consultorioA());
        UUID b = insertarBloqueo(consultorioB());
        List<Bloqueo> vistos = comoConsultorio(consultorioA(),
                () -> em.createQuery("select b from Bloqueo b", Bloqueo.class).getResultList());
        assertThat(vistos).extracting(Bloqueo::getId).contains(a).doesNotContain(b);
        assertThat(comoConsultorio(consultorioA(), () -> em.find(Bloqueo.class, b))).isNull();
        assertThat(comoConsultorio(consultorioB(), () -> em.find(Bloqueo.class, b))).isNotNull();
    }

    @Test
    void bloqueoAltaEnElContextoDeA() {
        Bloqueo bl = new Bloqueo(Instant.parse("2026-12-25T03:00:00Z"), Instant.parse("2026-12-26T03:00:00Z"),
                TipoBloqueo.FERIADO, "Navidad", null);
        comoConsultorio(consultorioA(), () -> {
            em.persist(bl);
            return null;
        });
        assertThat(jdbc.queryForMap("select consultorio_id, tipo, motivo from bloqueo where id = ?", bl.getId()))
                .containsEntry("consultorio_id", consultorioA()).containsEntry("tipo", "FERIADO")
                .containsEntry("motivo", "Navidad");
    }

    @Test
    void bloqueoAltaConConsultorioAjenoFalla() throws Exception {
        Bloqueo bl = new Bloqueo(Instant.parse("2026-12-25T03:00:00Z"), Instant.parse("2026-12-26T03:00:00Z"),
                TipoBloqueo.OTRO, null, null);
        forzarConsultorio(bl, consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.persist(bl);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void bloqueoBorradoAjenoFalla() {
        UUID id = insertarBloqueo(consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioB(), () -> {
            Bloqueo bl = em.find(Bloqueo.class, id);
            TenantContext.ejecutarCon(consultorioA(), () -> {
                em.remove(bl);
                em.flush();
            });
            return null;
        })).isInstanceOf(TenantViolationException.class);
        assertThat(jdbc.queryForObject("select count(*) from bloqueo where id = ?", Integer.class, id)).isEqualTo(1);
    }
}
