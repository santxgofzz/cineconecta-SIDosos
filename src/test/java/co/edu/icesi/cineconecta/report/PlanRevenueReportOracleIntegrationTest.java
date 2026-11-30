package co.edu.icesi.cineconecta.report;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

/** Read-only integration of the revenue report against an explicitly enabled Oracle instance. */
@JdbcTest(properties = "cineconecta.report.time-zone=America/Bogota")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PlanRevenueReportRepository.class, PlanRevenueReportService.class})
@EnabledIfEnvironmentVariable(named = "RUN_REPORT_ORACLE_IT", matches = "(?i)true")
class PlanRevenueReportOracleIntegrationTest {
    @Autowired
    private PlanRevenueReportService service;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void queriesRealOracleAndKeepsReportIndicatorsConsistentWithRows() {
        LocalDate desde = LocalDate.of(2026, 11, 1);
        LocalDate hasta = LocalDate.of(2026, 11, 30);
        PlanRevenueReport report = service.generate(desde, hasta);

        assertNotNull(report);
        assertEquals(report.filas().size(),
                new HashSet<>(report.filas().stream().map(PlanRevenueReportRow::planId).toList()).size(),
                "Oracle report must return each plan once");
        assertTrue(report.filas().stream().allMatch(row ->
                        row.nombrePlan() != null && !row.nombrePlan().isBlank()
                                && row.ingresos() != null && row.ingresos().signum() >= 0
                                && row.cantidadSuscripciones() >= 0),
                "Real rows must have a plan name and non-negative measures");

        BigDecimal revenueFromRows = report.filas().stream()
                .map(PlanRevenueReportRow::ingresos)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long subscriptionsFromRows = report.filas().stream()
                .mapToLong(PlanRevenueReportRow::cantidadSuscripciones)
                .sum();
        assertEquals(0, revenueFromRows.compareTo(report.ingresosTotales()));
        assertEquals(subscriptionsFromRows, report.suscripcionesTotales());

        ZoneId bogota = ZoneId.of("America/Bogota");
        LocalDateTime startUtc = LocalDateTime.ofInstant(desde.atStartOfDay(bogota).toInstant(), ZoneId.of("UTC"));
        LocalDateTime endUtc = LocalDateTime.ofInstant(hasta.plusDays(1).atStartOfDay(bogota).toInstant(), ZoneId.of("UTC"));
        Timestamp start = Timestamp.valueOf(startUtc);
        Timestamp end = Timestamp.valueOf(endUtc);
        long orphanPayments = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM PAYMENTS p
                LEFT JOIN SUBSCRIPTIONS s
                  ON s.subscriptionId = p.SUBSCRIPTIONS_subscriptionId
                WHERE s.subscriptionId IS NULL
                  AND p.paidAt >= ? AND p.paidAt < ?
                """, Long.class, start, end);
        long duplicatePaymentSubscriptions = jdbc.queryForObject("""
                SELECT COUNT(*) FROM (
                    SELECT p.SUBSCRIPTIONS_subscriptionId
                    FROM PAYMENTS p
                    WHERE p.paidAt >= ? AND p.paidAt < ?
                    GROUP BY p.SUBSCRIPTIONS_subscriptionId
                    HAVING COUNT(*) > 1
                )
                """, Long.class, start, end);
        assertEquals(0, orphanPayments, "Paid rows must reference an existing subscription");
        org.slf4j.LoggerFactory.getLogger(getClass()).info(
                "Read-only Oracle revenue evidence: rows={}, totalRevenueCOP={}, acquisitions={}, orphanPayments={}, subscriptionsWithMultiplePayments={}",
                report.filas().size(), report.ingresosTotales(), report.suscripcionesTotales(),
                orphanPayments, duplicatePaymentSubscriptions);
    }
}
