package ar.turnos.reportes;

import java.time.LocalDate;

/** Reporte de ausentismo del período (US-070). La tasa sigue RN-AS-02 y es nula si no hubo turnos vencidos. */
public record ReporteAusentismo(LocalDate desde, LocalDate hasta, long atendidos, long ausentes, Double tasaAusentismo,
        Cancelados cancelados, long liberados, long reasignados) {

    public record Cancelados(long paciente, long consultorio, long sistema) {
    }

    static ReporteAusentismo de(LocalDate desde, LocalDate hasta, long atendidos, long ausentes, Cancelados cancelados,
            long liberados, long reasignados) {
        long vencidos = atendidos + ausentes;
        Double tasa = vencidos == 0 ? null : (double) ausentes / vencidos;
        return new ReporteAusentismo(desde, hasta, atendidos, ausentes, tasa, cancelados, liberados, reasignados);
    }
}
