package co.edu.icesi.cineconecta.report;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

public record PlanRevenueReportRow(
        long planId,
        String nombrePlan,
        BigDecimal ingresos,
        long cantidadSuscripciones) {

    public String ingresosCop() {
        return formatCop(ingresos);
    }

    static String formatCop(BigDecimal amount) {
        NumberFormat number = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-CO"));
        number.setMinimumFractionDigits(0);
        number.setMaximumFractionDigits(2);
        return "COP " + number.format(amount == null ? BigDecimal.ZERO : amount);
    }
}
