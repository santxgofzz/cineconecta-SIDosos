package co.edu.icesi.cineconecta.report;

import java.math.BigDecimal;

public record ConsumptionReportRow(
        Long planId,
        String nombrePlan,
        String tipoContenido,
        long sesiones,
        long segundosConsumidos,
        long perfilesUnicos) {

    public String tiempoConsumido() {
        return formatDuration(segundosConsumidos);
    }

    public BigDecimal minutosVisualizados() {
        return ConsumptionReport.minutos(segundosConsumidos);
    }

    public String minutosFormateados() {
        return ConsumptionReport.formatMinutes(minutosVisualizados());
    }

    static String formatDuration(long totalSeconds) {
        long safeSeconds = Math.max(0L, totalSeconds);
        long hours = safeSeconds / 3600;
        long minutes = (safeSeconds % 3600) / 60;
        long seconds = safeSeconds % 60;
        return "%02d:%02d:%02d".formatted(hours, minutes, seconds);
    }

    static String typeLabel(String contentType) {
        if (contentType == null) return "Sin tipo";
        return switch (contentType) {
            case "movie" -> "Película";
            case "series" -> "Serie";
            case "documentary" -> "Documental";
            default -> "Tipo desconocido (" + contentType + ")";
        };
    }
}
