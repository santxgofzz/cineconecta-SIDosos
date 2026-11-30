package co.edu.icesi.cineconecta.report;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class ConsumptionReportServiceTest {
    private MongoConsumptionReportRepository mongo;
    private HistoricalPlanReportRepository oracle;
    private ConsumptionReportService service;

    @BeforeEach
    void setUp() {
        mongo = mock(MongoConsumptionReportRepository.class);
        oracle = mock(HistoricalPlanReportRepository.class);
        service = new ConsumptionReportService(mongo, oracle, "America/Bogota");
    }

    @Test
    void groupsHistoricalPlansTypesAndDeduplicatesProfilesAtEveryLevel() {
        when(mongo.summarizeBySubscriptionAndType(any(), any())).thenReturn(List.of(
                bucket(100, "movie", 2, 3600, 11, 12),
                bucket(100, "series", 1, 1200, 11),
                bucket(101, "movie", 1, 600, 11),
                bucket(200, "documentary", 1, 540, 11, 12),
                bucket(999, "movie", 1, 60, 13)));
        when(oracle.findPlans(anyList())).thenReturn(List.of(
                new HistoricalSubscriptionPlan(100, 2, "Familiar"),
                new HistoricalSubscriptionPlan(101, 2, "Familiar"),
                new HistoricalSubscriptionPlan(200, 3, "Premium")));

        ConsumptionReport report = service.generate(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"));

        ArgumentCaptor<Instant> bounds = ArgumentCaptor.forClass(Instant.class);
        verify(mongo).summarizeBySubscriptionAndType(bounds.capture(), bounds.capture());
        assertEquals(Instant.parse("2026-11-01T05:00:00Z"), bounds.getAllValues().get(0));
        assertEquals(Instant.parse("2026-12-01T05:00:00Z"), bounds.getAllValues().get(1));
        assertEquals(6, report.sesionesTotales());
        assertEquals(6000, report.segundosTotales());
        assertEquals(new BigDecimal("100.00"), report.minutosTotales());
        assertEquals(3, report.perfilesUnicos());
        assertEquals("Película", report.tipoMasConsumido());
        assertEquals("Familiar", report.planConMayorConsumo());
        assertEquals(1, report.suscripcionesSinPlan());

        ConsumptionReportRow familiarMovies = report.filas().stream()
                .filter(row -> "Familiar".equals(row.nombrePlan()) && "Película".equals(row.tipoContenido()))
                .findFirst().orElseThrow();
        assertEquals(3, familiarMovies.sesiones());
        assertEquals(4200, familiarMovies.segundosConsumidos());
        assertEquals(2, familiarMovies.perfilesUnicos());
        assertEquals(new BigDecimal("70.00"), familiarMovies.minutosVisualizados());
        assertTrue(report.filas().stream().anyMatch(row -> row.nombrePlan().contains("Sin plan histórico (suscripción 999)")));

        assertEquals(2, report.perfilesPorPlan().stream()
                .filter(bar -> bar.nombrePlan().equals("Familiar")).findFirst().orElseThrow().perfilesUnicos());
        assertEquals(2, report.perfilesPorPlan().stream()
                .filter(bar -> bar.nombrePlan().equals("Premium")).findFirst().orElseThrow().perfilesUnicos());
        assertEquals(4, report.perfilesPorPlan().stream().mapToLong(ConsumptionProfileBar::perfilesUnicos).sum());
        assertEquals(3, report.perfilesUnicos(), "El perfil 11/12 repetido entre planes no se vuelve a sumar al KPI global.");
        assertEquals(3, report.distribucionPorTipo().size());
        ConsumptionPlanChart familiarChart = report.minutosPorPlanYTipo().stream()
                .filter(chart -> chart.nombrePlan().equals("Familiar")).findFirst().orElseThrow();
        assertEquals(List.of("Película", "Serie", "Documental"),
                familiarChart.tipos().stream().map(ConsumptionBar::etiqueta).toList());
    }

    @Test
    void emptyPeriodDoesNotQueryOracleAndHasZeroIndicators() {
        when(mongo.summarizeBySubscriptionAndType(any(), any())).thenReturn(List.of());

        ConsumptionReport report = service.generate(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-01"));

        assertTrue(report.filas().isEmpty());
        assertEquals(0, report.minutosTotales().compareTo(BigDecimal.ZERO));
        assertEquals(0, report.perfilesUnicos());
        assertNull(report.tipoMasConsumido());
        assertNull(report.planConMayorConsumo());
        verifyNoInteractions(oracle);
    }

    @Test
    void invalidAndOverflowingRangesAreRejectedWithoutDatabaseCalls() {
        assertThrows(IllegalArgumentException.class,
                () -> service.generate(LocalDate.parse("2026-11-02"), LocalDate.parse("2026-11-01")));
        assertThrows(IllegalArgumentException.class,
                () -> service.generate(LocalDate.parse("2026-11-01"), LocalDate.MAX));
        verifyNoInteractions(mongo, oracle);
    }

    @Test
    void fetchesHistoricalSubscriptionPlansInChunksBelowOracleInLimit() {
        List<SubscriptionConsumptionBucket> buckets = LongStream.rangeClosed(1, 901)
                .mapToObj(id -> bucket(id, "movie", 1, 60, id)).toList();
        when(mongo.summarizeBySubscriptionAndType(any(), any())).thenReturn(buckets);
        when(oracle.findPlans(anyList())).thenAnswer(call -> {
            @SuppressWarnings("unchecked") List<Long> ids = call.getArgument(0);
            return ids.stream().map(id -> new HistoricalSubscriptionPlan(id, 1, "Básico")).toList();
        });

        ConsumptionReport report = service.generate(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-01"));

        ArgumentCaptor<List<Long>> batches = ArgumentCaptor.forClass(List.class);
        verify(oracle, times(2)).findPlans(batches.capture());
        assertEquals(900, batches.getAllValues().get(0).size());
        assertEquals(1, batches.getAllValues().get(1).size());
        assertEquals(901, report.sesionesTotales());
        assertEquals(901, report.perfilesUnicos());
        assertEquals(1, report.filas().size());
        assertEquals(901, report.filas().get(0).perfilesUnicos());
    }

    private static SubscriptionConsumptionBucket bucket(long subscriptionId, String type, long sessions,
                                                        long seconds, long... profileIds) {
        Set<Long> profiles = new HashSet<>();
        for (long profileId : profileIds) profiles.add(profileId);
        return new SubscriptionConsumptionBucket(subscriptionId, type, sessions, seconds, Set.copyOf(profiles));
    }
}
