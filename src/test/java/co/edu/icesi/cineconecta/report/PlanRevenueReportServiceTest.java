package co.edu.icesi.cineconecta.report;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlanRevenueReportServiceTest {
    private PlanRevenueReportRepository repository;
    private PlanRevenueReportService service;

    @BeforeEach
    void setUp() {
        repository = mock(PlanRevenueReportRepository.class);
        service = new PlanRevenueReportService(repository, "America/Bogota");
    }

    @Test
    void convertsInclusiveLocalDatesToUtcSemiOpenRangeAndBuildsIndicatorsFromRows() {
        when(repository.findByPeriod(any(), any())).thenReturn(List.of(
                row(1, "Básico", "29900.00", 2),
                row(2, "Familiar", "99800.00", 3),
                row(3, "Premium", "0.00", 0)));

        PlanRevenueReport report = service.generate(LocalDate.parse("2026-11-29"), LocalDate.parse("2026-11-30"));

        ArgumentCaptor<Instant> bounds = ArgumentCaptor.forClass(Instant.class);
        verify(repository).findByPeriod(bounds.capture(), bounds.capture());
        assertEquals(Instant.parse("2026-11-29T05:00:00Z"), bounds.getAllValues().get(0));
        assertEquals(Instant.parse("2026-12-01T05:00:00Z"), bounds.getAllValues().get(1));
        assertEquals(new BigDecimal("129700.00"), report.ingresosTotales());
        assertEquals(5, report.suscripcionesTotales());
        assertEquals("Familiar", report.planMayorIngresos().nombrePlan());
        assertEquals("Familiar", report.planMasContrataciones().nombrePlan());
        assertEquals(3, report.barras().size());
        assertEquals("COP 0", report.barras().get(2).ingresosCop());
    }

    @Test
    void rejectsInvalidAndOverflowingRangesBeforeQueryingOracle() {
        assertThrows(IllegalArgumentException.class,
                () -> service.generate(LocalDate.parse("2026-12-02"), LocalDate.parse("2026-12-01")));
        assertThrows(IllegalArgumentException.class,
                () -> service.generate(LocalDate.parse("2026-12-01"), LocalDate.MAX));
        verifyNoInteractions(repository);
    }

    @Test
    void emptyPeriodAndPlansWithoutActivityProduceZeroIndicators() {
        when(repository.findByPeriod(any(), any())).thenReturn(List.of(
                row(1, "Básico", "0.00", 0), row(2, "Familiar", "0.00", 0)));

        PlanRevenueReport report = service.generate(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-01"));

        assertEquals(BigDecimal.ZERO.setScale(2), report.ingresosTotales());
        assertEquals(0, report.suscripcionesTotales());
        assertNull(report.planMayorIngresos());
        assertNull(report.planMasContrataciones());
        assertEquals("Sin ingresos en el período", report.planMayorIngresosNombre());
        assertEquals(2, report.filas().size());
        assertTrue(report.barras().stream().allMatch(row -> row.ingresosPorcentaje() == 0
                && row.suscripcionesPorcentaje() == 0));
    }

    private static PlanRevenueReportRow row(long id, String name, String amount, long subscriptions) {
        return new PlanRevenueReportRow(id, name, new BigDecimal(amount), subscriptions);
    }
}
