package co.edu.icesi.cineconecta.report;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

@Service
public class PlanRevenueReportService {
    private final PlanRevenueReportRepository repository;
    private final ZoneId reportZone;

    public PlanRevenueReportService(PlanRevenueReportRepository repository,
                                    @Value("${cineconecta.report.time-zone:America/Bogota}") String reportTimeZone) {
        this.repository = repository;
        this.reportZone = ZoneId.of(reportTimeZone);
    }

    public PlanRevenueReport generate(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde) || LocalDate.MAX.equals(hasta)) {
            throw new IllegalArgumentException("El rango de fechas no es válido.");
        }

        try {
            var desdeIncluido = desde.atStartOfDay(reportZone).toInstant();
            var hastaExclusivo = hasta.plusDays(1).atStartOfDay(reportZone).toInstant();
            List<PlanRevenueReportRow> rows = repository.findByPeriod(desdeIncluido, hastaExclusivo);
            return PlanRevenueReport.from(rows);
        } catch (DateTimeException ex) {
            throw new IllegalArgumentException("El rango de fechas está fuera del intervalo admitido.", ex);
        }
    }
}
