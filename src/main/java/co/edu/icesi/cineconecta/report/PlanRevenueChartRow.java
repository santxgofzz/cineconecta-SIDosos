package co.edu.icesi.cineconecta.report;

import java.math.BigDecimal;

public record PlanRevenueChartRow(
        String nombrePlan,
        BigDecimal ingresos,
        String ingresosCop,
        int ingresosPorcentaje,
        long cantidadSuscripciones,
        int suscripcionesPorcentaje) {
}
