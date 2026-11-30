package co.edu.icesi.cineconecta.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public record ConsumptionReport(
        List<ConsumptionReportRow> filas,
        long sesionesTotales,
        long segundosTotales,
        long perfilesUnicos,
        String tipoMasConsumido,
        String planConMayorConsumo,
        long suscripcionesSinPlan,
        List<ConsumptionPlanChart> minutosPorPlanYTipo,
        List<ConsumptionBar> distribucionPorTipo,
        List<ConsumptionProfileBar> perfilesPorPlan) {

    public ConsumptionReport {
        filas = List.copyOf(filas);
        minutosPorPlanYTipo = List.copyOf(minutosPorPlanYTipo);
        distribucionPorTipo = List.copyOf(distribucionPorTipo);
        perfilesPorPlan = List.copyOf(perfilesPorPlan);
    }

    public BigDecimal minutosTotales() {
        return minutos(segundosTotales);
    }

    public String minutosTotalesFormateados() {
        return formatMinutes(minutosTotales());
    }

    public String tiempoTotal() {
        return ConsumptionReportRow.formatDuration(segundosTotales);
    }

    public String tipoMasConsumidoLabel() {
        return tipoMasConsumido == null ? "Sin consumo en el período" : tipoMasConsumido;
    }

    public String planConMayorConsumoLabel() {
        return planConMayorConsumo == null ? "Sin consumo en un plan" : planConMayorConsumo;
    }

    static BigDecimal minutos(long seconds) {
        return BigDecimal.valueOf(Math.max(0, seconds)).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
    }

    static String formatMinutes(BigDecimal value) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-CO"));
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(value == null ? BigDecimal.ZERO : value);
    }
}
