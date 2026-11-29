package ar.turnos.reportes;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.auditoria.AuditService;
import ar.turnos.auditoria.Auditoria;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.listaespera.EstadoOferta;
import ar.turnos.listaespera.OfertaHuecoRepository;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.CanceladoPor;
import ar.turnos.turnos.TurnoEstado;
import ar.turnos.turnos.TurnoRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import tools.jackson.databind.json.JsonMapper;

/** Reporte de ausentismo, consulta de auditoría y exportación del consultorio de la sesión (spec clinic-reports). */
@Service
public class ReportesService {

    static final int MAX_DIAS_REPORTE = 366;
    static final int MAX_DIAS_AUDITORIA = 92;

    /** Archivo del ZIP → tabla y orden. Solo constantes: nunca entra texto del cliente al SQL. */
    private static final Map<String, String[]> EXPORTACION = new LinkedHashMap<>();
    static {
        EXPORTACION.put("pacientes.json", new String[] { "paciente", "created_at" });
        EXPORTACION.put("turnos.json", new String[] { "turno", "inicio" });
        EXPORTACION.put("odontograma.json", new String[] { "odontograma_registro", "registrado_at" });
        EXPORTACION.put("evoluciones.json", new String[] { "evolucion_clinica", "created_at" });
        EXPORTACION.put("auditoria.json", new String[] { "auditoria", "created_at" });
    }

    @PersistenceContext
    private EntityManager em;

    private final TurnoRepository turnos;
    private final OfertaHuecoRepository ofertas;
    private final ConsultorioRepository consultorios;
    private final AuditService auditoria;
    private final JsonMapper json;

    ReportesService(TurnoRepository turnos, OfertaHuecoRepository ofertas, ConsultorioRepository consultorios,
            AuditService auditoria, JsonMapper json) {
        this.turnos = turnos;
        this.ofertas = ofertas;
        this.consultorios = consultorios;
        this.auditoria = auditoria;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public ReporteAusentismo ausentismo(LocalDate desde, LocalDate hasta) {
        Periodo p = Periodo.de(desde, hasta, zona(), MAX_DIAS_REPORTE);
        long atendidos = 0, ausentes = 0, porPaciente = 0, porConsultorio = 0, porSistema = 0;
        for (Object[] fila : turnos.conteoPorEstado(p.desde(), p.hasta())) {
            long n = (Long) fila[2];
            switch ((TurnoEstado) fila[0]) {
                case ATENDIDO -> atendidos += n;
                case AUSENTE -> ausentes += n;
                case CANCELADO -> {
                    switch ((CanceladoPor) fila[1]) {
                        case PACIENTE -> porPaciente += n;
                        case CONSULTORIO -> porConsultorio += n;
                        case SISTEMA -> porSistema += n;
                    }
                }
                default -> { } // reservados, confirmados y reprogramados no cuentan (RN-AS-02)
            }
        }
        long liberados = 0, reasignados = 0;
        for (Object[] fila : ofertas.conteoPorEstado(p.desde(), p.hasta())) {
            long n = (Long) fila[1];
            liberados += n;
            if (fila[0] == EstadoOferta.TOMADA) {
                reasignados += n;
            }
        }
        return ReporteAusentismo.de(desde, hasta, atendidos, ausentes,
                new ReporteAusentismo.Cancelados(porPaciente, porConsultorio, porSistema), liberados, reasignados);
    }

    /** Auditoría no tiene filtro de Hibernate (consultorio nullable): el consultorio va explícito (design D4). */
    @Transactional(readOnly = true)
    public List<AuditoriaResponse> auditoria(LocalDate desde, LocalDate hasta) {
        Periodo p = Periodo.de(desde, hasta, zona(), MAX_DIAS_AUDITORIA);
        return em.createQuery("""
                select a, u.email from Auditoria a left join Usuario u on u.id = a.usuarioId
                where a.consultorioId = :consultorio and a.createdAt >= :desde and a.createdAt < :hasta
                order by a.createdAt desc, a.id desc
                """, Object[].class)
                .setParameter("consultorio", TenantContext.requerido())
                .setParameter("desde", p.desde())
                .setParameter("hasta", p.hasta())
                .getResultStream()
                .map(f -> AuditoriaResponse.de((Auditoria) f[0], (String) f[1], json))
                .toList();
    }

    /**
     * ZIP con un JSON por entidad, armado por PostgreSQL (design D5) y auditado en la misma transacción (D6).
     * shortcut: el ZIP vive entero en memoria; alcanza para un consultorio de un sillón, pasar a streaming si supera decenas de MB.
     */
    @Transactional
    public byte[] exportar() {
        UUID consultorio = TenantContext.requerido();
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (var archivo : EXPORTACION.entrySet()) {
                String tabla = archivo.getValue()[0], orden = archivo.getValue()[1];
                String contenido = (String) em.createNativeQuery("select coalesce(json_agg(t order by t." + orden
                        + "), '[]')::text from " + tabla + " t where t.consultorio_id = :consultorio")
                        .setParameter("consultorio", consultorio)
                        .getSingleResult();
                zip.putNextEntry(new ZipEntry(archivo.getKey()));
                zip.write(contenido.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        auditoria.registrar("EXPORTACION", "consultorio", consultorio, Map.of("archivos", EXPORTACION.keySet()));
        return bytes.toByteArray();
    }

    ZoneId zona() {
        return ZoneId.of(consultorios.findById(TenantContext.requerido()).orElseThrow().getZonaHoraria());
    }
}
