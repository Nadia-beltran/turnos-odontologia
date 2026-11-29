package ar.turnos.admin;

/** Solo números agregados (C-23 D4). {@code mes} es {@code yyyy-MM} en UTC. */
public record MetricasResponse(Consultorios consultorios, java.util.List<Mes> meses, CuotaHoy cuotaHoy) {

    public record Consultorios(int activos, int pendientesVerificacion, int suspendidos) {
    }

    public record Mes(String mes, int turnos, int emailsEnviados, int emailsFallidos) {
    }

    public record CuotaHoy(int enviados, int cuotaDiaria, int porcentaje, int pendientesVencidos) {
    }
}
