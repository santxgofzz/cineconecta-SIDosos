package co.edu.icesi.cineconecta.report;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

public record PlanRevenueReport(
        List<PlanRevenueReportRow> filas,
        BigDecimal ingresosTotales,
        long suscripcionesTotales,
        PlanRevenueReportRow planMayorIngresos,
        PlanRevenueReportRow planMasContrataciones,
        List<PlanRevenueChartRow> barras) {

    public static PlanRevenueReport from(List<PlanRevenueReportRow> rows) {
        List<PlanRevenueReportRow> safeRows = List.copyOf(rows);
        BigDecimal revenue = safeRows.stream().map(PlanRevenueReportRow::ingresos)
                .filter(value -> value != null).reduce(BigDecimal.ZERO, BigDecimal::add);
        long subscriptions = safeRows.stream().mapToLong(PlanRevenueReportRow::cantidadSuscripciones).sum();
        PlanRevenueReportRow topRevenue = safeRows.stream()
                .filter(row -> row.ingresos() != null && row.ingresos().signum() > 0)
                .min(Comparator.comparing(PlanRevenueReportRow::ingresos).reversed()
                        .thenComparing(PlanRevenueReportRow::nombrePlan, String.CASE_INSENSITIVE_ORDER))
                .orElse(null);
        PlanRevenueReportRow topSubscriptions = safeRows.stream()
                .filter(row -> row.cantidadSuscripciones() > 0)
                .min(Comparator.comparingLong(PlanRevenueReportRow::cantidadSuscripciones).reversed()
                        .thenComparing(PlanRevenueReportRow::nombrePlan, String.CASE_INSENSITIVE_ORDER))
                .orElse(null);
        BigDecimal maxRevenue = safeRows.stream().map(PlanRevenueReportRow::ingresos)
                .filter(value -> value != null).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        long maxSubscriptions = safeRows.stream().mapToLong(PlanRevenueReportRow::cantidadSuscripciones)
                .max().orElse(0L);
        List<PlanRevenueChartRow> bars = safeRows.stream().map(row -> new PlanRevenueChartRow(
                row.nombrePlan(), row.ingresos() == null ? BigDecimal.ZERO : row.ingresos(),
                row.ingresosCop(), percent(row.ingresos(), maxRevenue), row.cantidadSuscripciones(),
                percent(row.cantidadSuscripciones(), maxSubscriptions))).toList();

        return new PlanRevenueReport(safeRows, revenue, subscriptions, topRevenue, topSubscriptions, bars);
    }

    public String ingresosTotalesCop() {
        return PlanRevenueReportRow.formatCop(ingresosTotales);
    }

    public String ingresosMaximosCop() {
        return planMayorIngresos == null ? PlanRevenueReportRow.formatCop(BigDecimal.ZERO)
                : planMayorIngresos.ingresosCop();
    }

    public long suscripcionesMaximas() {
        return planMasContrataciones == null ? 0 : planMasContrataciones.cantidadSuscripciones();
    }

    public boolean periodoSinActividad() {
        return ingresosTotales.signum() == 0 && suscripcionesTotales == 0;
    }

    public String planMayorIngresosNombre() {
        return planMayorIngresos == null ? "Sin ingresos en el período" : leaderLabel(row ->
                row.ingresos() != null && row.ingresos().compareTo(planMayorIngresos.ingresos()) == 0);
    }

    public String planMasContratacionesNombre() {
        return planMasContrataciones == null ? "Sin contrataciones en el período" :
                leaderLabel(row -> row.cantidadSuscripciones() == suscripcionesMaximas());
    }

    private String leaderLabel(Predicate<PlanRevenueReportRow> match) {
        List<String> names = filas.stream().filter(match).map(PlanRevenueReportRow::nombrePlan)
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        String label = String.join(", ", names);
        return names.size() > 1 ? "Empate: " + label : label;
    }

    private static int percent(BigDecimal value, BigDecimal max) {
        if (value == null || max == null || max.signum() <= 0) return 0;
        return Math.max(0, Math.min(100, value.multiply(BigDecimal.valueOf(100))
                .divide(max, 0, java.math.RoundingMode.HALF_UP).intValue()));
    }

    private static int percent(long value, long max) {
        if (value <= 0 || max <= 0) return 0;
        return (int) Math.max(0, Math.min(100,
                BigDecimal.valueOf(value).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(max), 0, java.math.RoundingMode.HALF_UP).longValue()));
    }
}
