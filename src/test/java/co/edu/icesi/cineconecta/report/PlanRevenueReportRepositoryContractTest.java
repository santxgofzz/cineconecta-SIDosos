package co.edu.icesi.cineconecta.report;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlanRevenueReportRepositoryContractTest {
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void bindsUtcTimestampAndUsesExistsForPaidSubscriptionsWithoutJoinFanout() {
        NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(RowMapper.class))).thenReturn(java.util.List.of());
        PlanRevenueReportRepository repository = new PlanRevenueReportRepository(jdbc);

        repository.findByPeriod(Instant.parse("2026-11-01T05:00:00Z"), Instant.parse("2026-12-01T05:00:00Z"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<MapSqlParameterSource> params = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(jdbc).query(sql.capture(), params.capture(), any(RowMapper.class));
        assertTrue(sql.getValue().contains("AND EXISTS"));
        assertTrue(sql.getValue().contains("pago_confirmado.SUBSCRIPTIONS_subscriptionId = s.subscriptionId"));
        assertTrue(sql.getValue().contains("LEFT JOIN ingresos_periodo"));
        assertEquals(LocalDateTime.parse("2026-11-01T05:00:00"), params.getValue().getValue("fecha_inicio"));
        assertEquals(LocalDateTime.parse("2026-12-01T05:00:00"), params.getValue().getValue("fecha_fin"));
    }
}
