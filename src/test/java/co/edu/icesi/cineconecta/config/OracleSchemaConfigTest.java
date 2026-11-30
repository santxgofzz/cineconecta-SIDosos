package co.edu.icesi.cineconecta.config;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OracleSchemaConfigTest {

    @Test
    void normalizesValidOracleSchemaAndRejectsInvalidIdentifiers() {
        assertEquals("", OracleSchemaConfig.normalizeSchema(null));
        assertEquals("", OracleSchemaConfig.normalizeSchema("   "));
        assertEquals("CINECONECTA_OWNER", OracleSchemaConfig.normalizeSchema(" cineconecta_owner "));

        assertThrows(IllegalArgumentException.class,
                () -> OracleSchemaConfig.normalizeSchema("CINECONECTA_OWNER; DROP TABLE ACCOUNTS"));
        assertThrows(IllegalArgumentException.class,
                () -> OracleSchemaConfig.normalizeSchema("1BAD_NAME"));
    }

    @Test
    void appliesCurrentSchemaAndHibernateDefaultSchemaOnlyWhenConfigured() {
        var configuredEnv = new MockEnvironment().withProperty("cineconecta.oracle.schema", "cineconecta_owner");
        var postProcessor = OracleSchemaConfig.oracleCurrentSchemaDataSourcePostProcessor(configuredEnv);
        var customizer = OracleSchemaConfig.oracleHibernateDefaultSchemaCustomizer(configuredEnv);

        var hikari = new HikariDataSource();
        postProcessor.postProcessAfterInitialization(hikari, "dataSource");
        assertEquals("ALTER SESSION SET CURRENT_SCHEMA = CINECONECTA_OWNER", hikari.getConnectionInitSql());

        Map<String, Object> props = new HashMap<>();
        customizer.customize(props);
        assertEquals("CINECONECTA_OWNER", props.get("hibernate.default_schema"));

        var emptyEnv = new MockEnvironment();
        var emptyPostProcessor = OracleSchemaConfig.oracleCurrentSchemaDataSourcePostProcessor(emptyEnv);
        var emptyCustomizer = OracleSchemaConfig.oracleHibernateDefaultSchemaCustomizer(emptyEnv);

        var untouchedHikari = new HikariDataSource();
        emptyPostProcessor.postProcessAfterInitialization(untouchedHikari, "dataSource");
        assertNull(untouchedHikari.getConnectionInitSql());

        Map<String, Object> emptyProps = new HashMap<>();
        emptyCustomizer.customize(emptyProps);
        assertFalse(emptyProps.containsKey("hibernate.default_schema"));
    }
}
