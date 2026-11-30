package co.edu.icesi.cineconecta.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcAccountDataGatewayTest {
    @ParameterizedTest
    @CsvSource(value = {"A,true", "a,true", "I,false", "1,true", "Y,true", "s,true", "T,true", "0,false", "N,false", "NULL,false"},
            nullValues = "NULL")
    void parsesActiveFlag(String raw, boolean expected) {
        assertEquals(expected, JdbcAccountDataGateway.isActive(raw));
    }

    @ParameterizedTest
    @CsvSource({"STARTSAT <= ?", "ENDSAT > ?"})
    void subscriptionWindowIsStartInclusiveEndExclusive(String fragment) {
        assertTrue(JdbcAccountDataGateway.SQL_ACTIVE_SUBSCRIPTION.contains(fragment));
    }

    @Test
    void convertsInstantToUtcWallClockTimestampForOracle() {
        Instant instant = Instant.parse("2026-11-30T00:13:05.032Z");
        Timestamp ts = JdbcAccountDataGateway.asUtcTimestamp(instant);
        assertEquals(LocalDateTime.of(2026, 11, 30, 0, 13, 5, 32_000_000), ts.toLocalDateTime());
    }
}
